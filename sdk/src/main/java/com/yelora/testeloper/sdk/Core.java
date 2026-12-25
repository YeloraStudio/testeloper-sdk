package com.yelora.testeloper.sdk;

import android.app.ActivityManager;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;
import android.util.Log;
import java.io.File;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The SDK's state and work. Registrations happen on the main thread at app start; everything that touches disk or
 * network runs on the SDK's single background thread. Nothing here may throw into the host app.
 */
final class Core {
    static final String TAG = "Testeloper";
    /** How often the open session is saved while the app is in front: bounds what a power cut can lose. */
    private static final long CHECKPOINT_MS = 5_000L;
    /** A quick hop between activities (or a dialog of another app) stays one session. */
    private static final long SESSION_GAP_MS = 2_000L;
    private static final long[] RETRY_DELAYS_MS = {15_000L, 60_000L, 300_000L};

    static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** Main thread only. */
    static final SessionTracker TRACKER = new SessionTracker(SESSION_GAP_MS);

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(new ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "testeloper");
            t.setDaemon(true);
            return t;
        }
    });

    private static Application app;
    private static Config config;
    private static Http http;
    private static EventQueue queue;
    private static OpenSessionStore openSession;
    /** Worker thread only. */
    private static final PlayUpdate PLAY_UPDATE = new PlayUpdate();
    private static boolean started;
    private static volatile boolean paired;
    /** A tester is being paired and the tracker still holds the use from before: nothing of it may be saved or sent. */
    private static volatile boolean earlierUse;
    /**
     * Counts the pairings made in this process; written on the worker. Work handed to the worker notes it first, before
     * looking at {@link #earlierUse}, and is dropped when a new pairing overtook it.
     */
    private static volatile int pairing;
    private static volatile boolean loaded;
    private static volatile boolean sentOnce;
    private static volatile int retryAttempt;
    /** A screen of the app stayed up in this process: a crash from here on is not a crash at start. */
    private static volatile boolean opened;
    /** SystemClock.elapsedRealtime when the SDK started in this process; errors report the time since. */
    private static volatile long startElapsed;
    /** Whether the app asked for pages and taps; null until the SDK started and read it. */
    private static volatile Boolean detailedStats;
    private static final AtomicBoolean WARNED_OFF = new AtomicBoolean();
    private static final AtomicBoolean WARNED_NAME = new AtomicBoolean();

    private Core() {
    }

    // ---- Start ----

    /** Main thread, during app start: only registrations. The rest is loaded on the worker. */
    static synchronized void start(Application application) {
        if (started || application == null) return;
        try {
            if (!Processes.isMain(application)) return;
            started = true;
            startElapsed = SystemClock.elapsedRealtime();
            app = application;
            boolean detailed = Config.detailedStats(application);
            TRACKER.setDetailed(detailed);
            TRACKER.setVersionCode(versionCode());
            detailedStats = detailed;
            Crashes.install();
            application.registerActivityLifecycleCallbacks(Lifecycle.INSTANCE);
            run(new Runnable() {
                @Override
                public void run() {
                    load();
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "Not started: " + t);
        }
    }

    static boolean isPaired() {
        return paired;
    }

    private static void load() {
        config = Config.read(app);
        http = new Http(config.apiUrl);
        SharedPreferences prefs = prefs();
        if (prefs.getString("installId", null) == null) prefs.edit().putString("installId", UUID.randomUUID().toString()).apply();
        loaded = true;
        // Left by a process that died before its report got out.
        sendStartCrash();
        if (prefs.getString("token", null) != null) {
            recoverPreviousProcess();
            becamePaired(false);
        }
    }

    /** Main thread, once per process: the app's first screen has stayed up. Only now does the build prove itself. */
    static void appOpened() {
        if (opened) return;
        opened = true;
        run(new Runnable() {
            @Override
            public void run() {
                if (!loaded) return;
                // First: it does not wait, the presence report may.
                askPlay();
                reportPresence();
            }
        });
    }

    /** Main thread: the app came to the front. The first time is {@link #appOpened}'s, once the screen has stayed up. */
    static void appShown() {
        if (!opened || !paired) return;
        run(new Runnable() {
            @Override
            public void run() {
                askPlay();
            }
        });
    }

    /**
     * Worker thread. Asks Google Play whether it offers this phone a newer build; the answer is uploaded when it comes.
     * Asks once per process, then again on a later open when the last ask is over an hour old or gave no usable answer.
     * A new pairing asks again too.
     */
    private static void askPlay() {
        if (!paired || !opened || !PLAY_UPDATE.startAsking(SystemClock.elapsedRealtime())) return;
        PlayUpdate.ask(app, versionCode(), new PlayUpdate.Callback() {
            @Override
            public void done(final PlayUpdate.Answer answer) {
                run(new Runnable() {
                    @Override
                    public void run() {
                        PLAY_UPDATE.answered(answer, SystemClock.elapsedRealtime());
                        if (answer != null && paired) flush();
                    }
                });
            }
        });
    }

    /**
     * Tells the platform the SDK is in this build and that the build opens, identified by the app's package name (no key to configure), with proof:
     * a key attested by Android names the package and the certificates that signed the app, so only the Play-signed build
     * counts. Runs on every install, paired or not: the platform's own verification install is what proves it. Sent once
     * per app version; a refused proof is tried again on a later start, at most every few hours (the developer may fix the
     * signing key they entered). Phones that cannot attest (below Android 7) send the old unsigned report.
     */
    private static void reportPresence() {
        long version = versionCode();
        SharedPreferences prefs = prefs();
        if (prefs.getLong("presenceVersion", -1) == version && Testeloper.VERSION.equals(prefs.getString("presenceSdk", ""))) return;
        long now = System.currentTimeMillis();
        if (now - prefs.getLong("presenceTriedAt", 0) < PRESENCE_RETRY_MS) return;
        prefs.edit().putLong("presenceTriedAt", now).apply();
        try {
            JSONObject body = new JSONObject()
                .put("packageName", app.getPackageName())
                .put("sdkVersion", Testeloper.VERSION)
                .put("appVersionCode", Math.max(1, version))
                .put("detailedStats", Boolean.TRUE.equals(detailedStats));
            Http.Response challenge = http.post("/api/v1/sdk/pair/challenge", new JSONObject().put("packageName", app.getPackageName()), null, null);
            String value = challenge.ok() && challenge.body != null ? challenge.body.optString("challenge", "") : "";
            List<String> chain = value.isEmpty() ? null : InstallKey.presence(Base64.decode(value, Base64.NO_WRAP));
            Http.Response response;
            if (chain != null) {
                body.put("attestation", new JSONArray(chain));
                response = http.post("/api/v1/sdk/attest", body, null, null);
            } else {
                response = http.post("/api/v1/sdk/reports", body, null, null);
            }
            if (response.ok()) prefs.edit().putLong("presenceVersion", version).putString("presenceSdk", Testeloper.VERSION).apply();
            else Log.w(TAG, "Presence not accepted: " + refusal(response));
        } catch (Throwable t) {
            Log.i(TAG, "Presence not reported yet (offline?): " + t);
        }
    }

    /** A refused proof is tried again on a later start, but not more often than this. */
    private static final long PRESENCE_RETRY_MS = 6 * 60 * 60 * 1000L;

    /** The platform's error code and reason, e.g. "sdk_attestation_rejected (signing_key)", for the developer's logcat. */
    private static String refusal(Http.Response response) {
        if (response.body == null) return "HTTP " + response.code;
        String detail = response.body.optString("detail", response.body.optString("title", ""));
        return "HTTP " + response.code + " " + response.body.optString("code", "") + (detail.isEmpty() ? "" : ": " + detail);
    }

    // ---- Crash at start ----

    /**
     * On the crashing thread, before the app's first screen. Saved first; then, once per app version, the process waits a
     * few seconds for the report to leave: an app that dies this early may never live long enough on a later start.
     */
    private static void recordStartCrash(Throwable error) throws Exception {
        if (app == null) return;
        long version = versionCode();
        if (!startCrashDue(version)) return;
        Disk.writeAtomic(startCrashFile(), StartCrash.record(version, error, Log.getStackTraceString(error)).toString());
        final CountDownLatch sent = new CountDownLatch(1);
        run(new Runnable() {
            @Override
            public void run() {
                try {
                    sendStartCrash();
                } finally {
                    sent.countDown();
                }
            }
        });
        sent.await(StartCrash.SEND_WAIT_MS, TimeUnit.MILLISECONDS);
    }

    private static boolean startCrashDue(long version) {
        SharedPreferences prefs = prefs();
        return StartCrash.due(version, prefs.getLong("startCrashVersion", -1), prefs.getLong("startCrashRefusedAt", 0), System.currentTimeMillis());
    }

    /** Worker thread. Delivers the saved crash with the same proof as {@link #reportPresence}; kept while offline. */
    private static void sendStartCrash() {
        File file = startCrashFile();
        if (http == null || !file.exists()) return;
        long version = versionCode();
        try {
            if (!startCrashDue(version)) {
                delete(file);
                return;
            }
            JSONObject record = new JSONObject(Disk.read(file));
            Http.Response challenge = http.post("/api/v1/sdk/pair/challenge", new JSONObject().put("packageName", app.getPackageName()), null, null);
            String value = challenge.ok() && challenge.body != null ? challenge.body.optString("challenge", "") : "";
            if (value.isEmpty()) return;
            List<String> chain = InstallKey.presence(Base64.decode(value, Base64.NO_WRAP));
            JSONObject body = chain == null ? null : StartCrash.body(record, version, app.getPackageName(), prefs().getString("installId", ""), chain);
            if (body == null) {
                // A phone that cannot prove the build (below Android 7), or a crash of a version since replaced.
                delete(file);
                return;
            }
            Http.Response response = http.post("/api/v1/sdk/start-crash", body, null, null);
            if (response.ok()) {
                prefs().edit().putLong("startCrashVersion", version).commit();
                delete(file);
                Log.i(TAG, "Crash at start reported");
            } else if (response.code >= 400 && response.code < 500 && response.code != 429) {
                prefs().edit().putLong("startCrashRefusedAt", System.currentTimeMillis()).commit();
                delete(file);
                Log.w(TAG, "Crash at start not accepted: " + refusal(response));
            }
        } catch (Throwable t) {
            Log.i(TAG, "Crash at start not reported yet (offline?): " + t);
        }
    }

    private static File startCrashFile() {
        return new File(dir(), "start-crash.json");
    }

    private static void delete(File file) {
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    /** Once per process: the last process may have died without closing its session, and Android may say why. */
    private static void recoverPreviousProcess() {
        try {
            SessionTracker.Session open = openSession().take();
            if (open != null) queue().addSession(open);
            SharedPreferences prefs = prefs();
            long since = Math.max(prefs.getLong("exitsSeen", 0), prefs.getLong("pairedAt", 0));
            List<Exits.Exit> exits = Exits.since(app, since);
            for (Exits.Exit exit : exits) queue().addExit(exit.at, exit.reason, exit.description);
            if (!exits.isEmpty()) prefs.edit().putLong("exitsSeen", exits.get(exits.size() - 1).at).apply();
        } catch (Throwable t) {
            Log.w(TAG, "Ignored: " + t);
        }
    }

    private static void becamePaired(final boolean now) {
        paired = true;
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                Lifecycle.INSTANCE.onPaired(now);
            }
        });
        // Paired while the app was already open; otherwise appOpened asks.
        askPlay();
        flush();
    }

    // ---- Pairing ----

    interface PairCallback {
        void done(boolean paired);
    }

    /** Pairs this install with the tester whose code the tester app handed over. Calls back on the main thread. */
    static void pair(final String code, final PairCallback callback) {
        run(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                try {
                    ok = tryPair(code);
                } catch (Throwable t) {
                    Log.w(TAG, "Pairing failed: " + t);
                }
                if (ok) {
                    PLAY_UPDATE.reset();
                    becamePaired(true);
                }
                final boolean result = ok;
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        callback.done(result);
                    }
                });
            }
        });
    }

    private static boolean tryPair(String code) throws Exception {
        for (int i = 0; i < 500 && !loaded; i++) Thread.sleep(10);
        if (!loaded) return false;
        // 1. A one-time challenge; 2. a Keystore key attested with it; 3. the chain goes with the code.
        Http.Response challenge = http.post("/api/v1/sdk/pair/challenge", new JSONObject().put("packageName", app.getPackageName()), null, null);
        String value = challenge.ok() && challenge.body != null ? challenge.body.optString("challenge", "") : "";
        List<String> chain = value.isEmpty() ? null : InstallKey.create(Base64.decode(value, Base64.NO_WRAP));
        JSONObject request = new JSONObject()
            .put("code", code)
            .put("packageName", app.getPackageName())
            .put("installId", prefs().getString("installId", ""))
            .put("sdkVersion", Testeloper.VERSION);
        if (chain != null) request.put("attestation", new JSONArray(chain));
        Http.Response response = http.post("/api/v1/sdk/pair", request, null, null);
        String token = response.ok() && response.body != null ? response.body.optString("token", "") : "";
        if (token.isEmpty()) {
            InstallKey.delete();
            Log.w(TAG, "Pairing refused: " + refusal(response));
            return false;
        }
        boolean signed = chain != null && !"none".equals(response.body.optString("attestation", "none"));
        if (!signed) InstallKey.delete();
        // Whatever came before this pairing must not go out under it: count from now. Dropped only once the new token is
        // here, so a failed attempt loses nothing, and before it is stored, so a death in between cannot send it either.
        queue().clear();
        openSession().clear();
        earlierUse = true;
        pairing++;
        // Committed before reporting anything.
        prefs().edit()
            .putString("token", token)
            .putLong("pairedAt", System.currentTimeMillis())
            .putBoolean("signed", signed)
            .putLong("sequence", 0)
            .commit();
        Log.i(TAG, "Paired with the test platform (" + (signed ? "signed" : "unsigned") + ")");
        return true;
    }

    /** The platform retired this install (paired again elsewhere): stop sending. */
    private static void revoked() {
        prefs().edit().remove("token").remove("signed").apply();
        InstallKey.delete();
        paired = false;
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                TRACKER.recordingStopped();
            }
        });
    }

    // ---- Sessions, crashes, errors ----

    /** Main thread, once the tracker started over. */
    static void earlierUseDropped() {
        earlierUse = false;
    }

    /** Main thread: saves the open session so a sudden death loses at most CHECKPOINT_MS. */
    static void checkpoint() {
        final int now = pairing;
        if (!paired || earlierUse) return;
        final SessionTracker.Session snapshot = TRACKER.snapshot(SystemClock.elapsedRealtime());
        if (snapshot == null) return;
        run(new Runnable() {
            @Override
            public void run() {
                if (now != pairing) return;
                try {
                    openSession().save(snapshot);
                } catch (Throwable t) {
                    Log.w(TAG, "Ignored: " + t);
                }
            }
        });
    }

    private static final Runnable CHECKPOINT_LOOP = new Runnable() {
        @Override
        public void run() {
            if (!paired || !TRACKER.inForeground()) return;
            checkpoint();
            MAIN.postDelayed(this, CHECKPOINT_MS);
        }
    };

    /** Main thread. Saves right away (a session that just began is already worth keeping), then every few seconds. */
    static void startCheckpoints() {
        MAIN.removeCallbacks(CHECKPOINT_LOOP);
        checkpoint();
        MAIN.postDelayed(CHECKPOINT_LOOP, CHECKPOINT_MS);
    }

    /** Main thread, with a finished session. Queued first, then the checkpoint dropped: a death in between only means a resend. */
    static void sessionFinished(final SessionTracker.Session session) {
        final int now = pairing;
        if (!paired || earlierUse || session == null) return;
        run(new Runnable() {
            @Override
            public void run() {
                if (now != pairing) return;
                try {
                    queue().addSession(session);
                    openSession().clear();
                } catch (Throwable t) {
                    Log.w(TAG, "Ignored: " + t);
                }
                flush();
            }
        });
    }

    /**
     * On the crashing thread: the process is about to die, so write synchronously. An unpaired install records only a
     * crash before the app's first screen.
     */
    static void recordCrash(Throwable error) {
        recordPairedCrash(error);
        try {
            if (!opened) recordStartCrash(error);
        } catch (Throwable ignored) {
        }
    }

    private static void recordPairedCrash(Throwable error) {
        try {
            if (!paired && (app == null || prefs().getString("token", null) == null)) return;
            Crashes.State state = state();
            queue().addCrash(System.currentTimeMillis(), error.getClass().getName(), String.valueOf(error.getMessage()), Log.getStackTraceString(error), true, state);
            SessionTracker.Session snapshot = earlierUse ? null : TRACKER.snapshot(SystemClock.elapsedRealtime());
            if (snapshot != null) openSession().save(snapshot);
        } catch (Throwable ignored) {
            // Never stand between the app and its own crash handling.
        }
    }

    /**
     * How the app stands right now, read on the calling thread (the crashing one too): one quick system call for memory,
     * the rest from memory. Each part that cannot be read is left out; this never throws.
     */
    private static Crashes.State state() {
        Crashes.State state = new Crashes.State();
        try {
            state.sinceStart(startElapsed, SystemClock.elapsedRealtime());
            // Kept by the main thread; read here without a lock, good enough for a hint.
            state.foreground = TRACKER.inForeground();
        } catch (Throwable ignored) {
        }
        try {
            ActivityManager manager = app == null ? null : (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
            if (manager != null) {
                ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
                manager.getMemoryInfo(info);
                state.memory(info.lowMemory, info.availMem);
            }
        } catch (Throwable ignored) {
        }
        return state;
    }

    static void reportError(final String type, final String message, final String stack, final boolean fatal) {
        final int now = pairing;
        if (!paired) return;
        final long at = System.currentTimeMillis();
        final Crashes.State state = state();
        run(new Runnable() {
            @Override
            public void run() {
                if (now != pairing) return;
                try {
                    queue().addCrash(at, type, message, stack, fatal, state);
                } catch (Throwable t) {
                    Log.w(TAG, "Ignored: " + t);
                }
                flush();
            }
        });
    }

    // ---- Pages and taps ----

    static void screen(String name) {
        named(name, true);
    }

    static void tap(String name) {
        named(name, false);
    }

    /**
     * Any thread. Always posted, never run in place: a call from onCreate then lands after the activity has started and
     * names that activity's page. The page is passed on even while unpaired, only to know where recording starts.
     */
    private static void named(String raw, final boolean page) {
        try {
            final long at = SystemClock.elapsedRealtime();
            Boolean detailed = detailedStats;
            if (detailed == null) return;
            if (!detailed) {
                if (WARNED_OFF.compareAndSet(false, true)) Log.w(TAG, "screen() and tap() do nothing: " + Config.DETAILED_STATS + " is not true in the manifest");
                return;
            }
            final String name = Names.clean(raw);
            if (name == null) {
                // The name itself stays out of the log: it may be something personal.
                if (WARNED_NAME.compareAndSet(false, true)) Log.w(TAG, "Name ignored in " + (page ? "screen()" : "tap()") + ": use 1-40 letters, digits, spaces or _ . - /");
                return;
            }
            if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, (page ? "screen " : "tap ") + name + (paired ? "" : " (not paired: not recorded)"));
            MAIN.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (page) TRACKER.screen(name, at);
                        else if (paired) TRACKER.tap(name);
                    } catch (Throwable t) {
                        Log.w(TAG, "Ignored: " + t);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    // ---- Upload ----

    static void flushLater() {
        if (paired) run(new Runnable() {
            @Override
            public void run() {
                flush();
            }
        });
    }

    /** Worker thread only. On failure, retries a few times while the process lives; the queue is on disk anyway. */
    private static void flush() {
        boolean ok;
        try {
            ok = upload();
        } catch (Throwable t) {
            Log.i(TAG, "Upload failed (offline?): " + t);
            ok = false;
        }
        if (ok) {
            retryAttempt = 0;
            return;
        }
        int attempt = retryAttempt;
        if (paired && attempt < RETRY_DELAYS_MS.length) {
            retryAttempt = attempt + 1;
            MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    flushLater();
                }
            }, RETRY_DELAYS_MS[attempt]);
        }
    }

    /** False when it is worth trying again soon. */
    private static boolean upload() throws Exception {
        final String token = prefs().getString("token", null);
        if (token == null || http == null) return true;
        // The first upload of each process carries the install time even with nothing queued.
        if (!PlayUpdate.uploadDue(EventQueue.isEmpty(queue().peek()), sentOnce, PLAY_UPDATE.pending(SystemClock.elapsedRealtime()))) return true;
        int code = UploadPart.sendAll(queue(), new UploadPart.Sender() {
            @Override
            public int send(UploadPart part) throws Exception {
                return upload(part, token);
            }
        });
        if (code == 401) {
            revoked();
            return true;
        }
        return UploadPart.settled(code);
    }

    private static int upload(UploadPart part, String token) throws Exception {
        PlayUpdate.Answer update = PLAY_UPDATE.pending(SystemClock.elapsedRealtime());
        PackageInfo installed = packageInfo();
        JSONObject body = new JSONObject()
            .put("firstInstallAt", installed == null ? JSONObject.NULL : Iso.format(installed.firstInstallTime))
            .put("lastUpdatedAt", installed == null ? JSONObject.NULL : Iso.format(installed.lastUpdateTime))
            .put("versionCode", versionCode())
            .put("sdkVersion", Testeloper.VERSION)
            .put("sessions", part.sessions)
            .put("crashes", part.crashes)
            .put("exits", part.exits);
        // Left out while unknown.
        if (update != null) body.put("playUpdate", update.json());
        Http.Response response = http.post("/api/v1/sdk/events", body, token, SIGNER);
        if (response.ok()) sentOnce = true;
        else if (response.code != 401) Log.w(TAG, "Upload refused: HTTP " + response.code);
        if (response.ok() || response.code == 400) PLAY_UPDATE.delivered();
        return response.code;
    }

    /**
     * Signs uploads of an attested install. The sequence number is stored before the request leaves, so a retry after
     * a crash or timeout never reuses a number the server may already have seen.
     */
    private static final Http.Signer SIGNER = new Http.Signer() {
        @Override
        public String[] sign(String method, String path, byte[] body) {
            SharedPreferences prefs = prefs();
            if (!prefs.getBoolean("signed", false)) return null;
            long sequence = prefs.getLong("sequence", 0) + 1;
            prefs.edit().putLong("sequence", sequence).commit();
            byte[] message = RequestSigning.message(sequence, method, path, body, new RequestSigning.Base64Encoder() {
                @Override
                public String encode(byte[] bytes) {
                    return Base64.encodeToString(bytes, Base64.NO_WRAP);
                }
            });
            String signature = InstallKey.sign(message);
            return signature == null ? null : new String[] {String.valueOf(sequence), signature};
        }
    };

    // ---- Helpers ----

    static SharedPreferences prefs() {
        return app.getSharedPreferences("com.yelora.testeloper.sdk", Context.MODE_PRIVATE);
    }

    private static synchronized EventQueue queue() {
        if (queue == null) queue = new EventQueue(new File(dir(), "queue.json"), 200, 20, 20);
        return queue;
    }

    private static synchronized OpenSessionStore openSession() {
        if (openSession == null) openSession = new OpenSessionStore(new File(dir(), "open.json"));
        return openSession;
    }

    private static File dir() {
        return new File(app.getFilesDir(), "testeloper");
    }

    private static PackageInfo packageInfo() {
        try {
            return app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
        } catch (Throwable t) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private static long versionCode() {
        try {
            PackageInfo info = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** Runs on the SDK's thread; anything thrown is logged, never passed on. */
    private static void run(final Runnable work) {
        try {
            WORKER.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        work.run();
                    } catch (Throwable t) {
                        Log.w(TAG, "Ignored: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "Ignored: " + t);
        }
    }
}
