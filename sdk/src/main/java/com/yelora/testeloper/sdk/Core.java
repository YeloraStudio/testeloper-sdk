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
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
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
    /** The trail is saved at most this often while the app is in front. */
    private static final long TRAIL_SAVE_MS = 1_000L;
    /** How long a fatal error of another runtime may hold its caller until it is on disk. */
    private static final long FATAL_WAIT_MS = 300L;
    private static final long[] RETRY_DELAYS_MS = {15_000L, 60_000L, 300_000L};

    static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** Main thread only. */
    static final SessionTracker TRACKER = new SessionTracker(SESSION_GAP_MS);
    /** Any thread. */
    static final Trail TRAIL = new Trail();

    private static volatile Thread workerThread;
    private static final ScheduledExecutorService WORKER = Executors.newSingleThreadScheduledExecutor(new ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "testeloper");
            t.setDaemon(true);
            workerThread = t;
            return t;
        }
    });

    private static Application app;
    private static Config config;
    private static Http http;
    private static EventQueue queue;
    private static OpenSessionStore openSession;
    private static TrailStore trailStore;
    private static BugReportQueue reports;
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
    /** Wall clock at the same moment. */
    private static volatile long startWall;
    /** The installed version, read once at start: it cannot change while the process lives. 0 and null when unknown. */
    private static volatile long versionCode;
    private static volatile String versionName;
    /** Set and cleared on the main thread: steps are recorded from here on. */
    private static volatile boolean stepsStarted;
    /** The steps of the previous process were read, or are not wanted. Guarded by {@link #TRAIL}. */
    private static boolean trailRestored;
    private static final AtomicBoolean TRAIL_SAVE_DUE = new AtomicBoolean();
    /** SystemClock.elapsedRealtime of the last save; 0 before the first. */
    private static volatile long trailSavedAt;
    /** Whether the app asked for pages and taps; null until the SDK started and read it. */
    private static volatile Boolean detailedStats;
    /** Whether the app asked for the report screen to open on a shake. */
    private static volatile boolean shakeToReport;
    /** Held while a pairing replaces the one before and while a bug report is saved, so none ends up under the wrong one. */
    private static final Object REPORTS = new Object();
    /** The report just sent, whose tester waits to hear how it went. */
    private static volatile Reporter.Answer awaited;
    /** Worker thread only: the server is older than this SDK and does not take bug reports. */
    private static boolean reportsUnknown;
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
            startWall = System.currentTimeMillis();
            app = application;
            readVersion();
            boolean detailed = Config.detailedStats(application);
            TRACKER.setDetailed(detailed);
            TRACKER.setVersionCode(versionCode);
            detailedStats = detailed;
            shakeToReport = Config.shakeToReport(application);
            if (shakeToReport) Reporter.listenForShakes(application);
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
        // Left by a process that died with the report screen open.
        Reporter.deletePicture(app);
        // Left by a process that died before its report got out.
        sendStartCrash();
        if (prefs.getString("token", null) != null) {
            recoverPreviousProcess();
            restoreTrail();
            becamePaired(false);
            trailChanged();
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
        PlayUpdate.ask(app, versionCode, new PlayUpdate.Callback() {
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
        long version = versionCode;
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
        long version = versionCode;
        if (!startCrashDue(version)) return;
        Disk.writeAtomic(startCrashFile(), StartCrash.record(version, error, Stacks.of(error)).toString());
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
        long version = versionCode;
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
        Signals.start(app);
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
                    // The new pairing gets a first upload of its own, even with nothing queued.
                    sentOnce = false;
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
        clearTrail();
        synchronized (REPORTS) {
            reports().clear();
            earlierUse = true;
            pairing++;
            // Committed before reporting anything. Null removes the language of the tester before.
            prefs().edit()
                .putString("token", token)
                .putLong("pairedAt", System.currentTimeMillis())
                .putBoolean("signed", signed)
                .putLong("sequence", 0)
                .putString("language", language(response))
                .commit();
        }
        Log.i(TAG, "Paired with the test platform (" + (signed ? "signed" : "unsigned") + ")");
        return true;
    }

    /** The platform retired this install (paired again elsewhere): stop sending. */
    private static void revoked() {
        prefs().edit().remove("token").remove("signed").remove("language").apply();
        InstallKey.delete();
        paired = false;
        Signals.stop(app);
        try {
            clearTrail();
        } catch (Throwable t) {
            Log.w(TAG, "Ignored: " + t);
        }
        try {
            synchronized (REPORTS) {
                reports().clear();
            }
        } catch (Throwable t) {
            Log.w(TAG, "Ignored: " + t);
        }
        // Whichever upload was refused: the report the tester just sent will not go out any more.
        tellTester(ReportTexts.FAILED);
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                TRACKER.recordingStopped();
                stepsStarted = false;
                Reporter.paired(false);
                // Again: a step may have come in while the worker cleared it.
                TRAIL.clear();
            }
        });
    }

    // ---- Sessions, crashes, errors ----

    /** Main thread, once the tracker started over. */
    static void earlierUseDropped() {
        TRAIL.clear();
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
    static void recordCrash(Thread thread, Throwable error) {
        recordPairedCrash(thread, error);
        try {
            if (!opened) recordStartCrash(error);
        } catch (Throwable ignored) {
        }
    }

    private static void recordPairedCrash(Thread thread, Throwable error) {
        try {
            if (!paired && (app == null || prefs().getString("token", null) == null)) return;
            long at = System.currentTimeMillis();
            String type = error.getClass().getName();
            // Steps from before a new pairing belong to nobody's test.
            boolean steps = !earlierUse;
            // The app may have died before the worker got to it.
            if (steps) restoreTrail();
            queue().addCrash(at, type, String.valueOf(error.getMessage()), Stacks.of(error), true, state(thread, steps));
            if (steps) {
                TRAIL.error(at, type, true);
                saveTrailOnCrash();
            }
            SessionTracker.Session snapshot = earlierUse ? null : TRACKER.snapshot(SystemClock.elapsedRealtime());
            if (snapshot != null) openSession().save(snapshot);
        } catch (Throwable ignored) {
            // Never stand between the app and its own crash handling.
        }
    }

    private static void saveTrailOnCrash() {
        try {
            trailStore().save(TRAIL.snapshot());
        } catch (Throwable ignored) {
        }
    }

    /**
     * How the app stands right now, read on the calling thread (the crashing one too): one quick system call for memory,
     * the rest from memory. Each part that cannot be read is left out; this never throws.
     *
     * @param thread where the error happened
     * @param steps  whether the page in front and the steps so far go with it
     */
    private static Crashes.State state(Thread thread, boolean steps) {
        Crashes.State state = new Crashes.State();
        state.versionCode = versionCode;
        state.versionName = versionName;
        try {
            if (thread != null) state.thread = thread.getName();
            if (steps) {
                state.page = TRAIL.page();
                state.trail = TRAIL.snapshot();
            }
        } catch (Throwable ignored) {
        }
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

    /**
     * Any thread. Only a fatal error holds its caller, for a moment: its runtime may end the process right after, and the
     * error would be gone.
     */
    static void reportError(final String type, final String message, final String stack, final boolean fatal) {
        try {
            final int now = pairing;
            if (!paired) return;
            final long at = System.currentTimeMillis();
            boolean steps = !earlierUse;
            final Crashes.State state = state(Thread.currentThread(), steps);
            if (steps && now == pairing) {
                TRAIL.error(at, type, fatal);
                trailChanged();
            }
            final CountDownLatch written = new CountDownLatch(1);
            run(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (now != pairing) return;
                        queue().addCrash(at, type, message, stack, fatal, state);
                        if (fatal) writeTrail();
                    } catch (Throwable t) {
                        Log.w(TAG, "Ignored: " + t);
                    } finally {
                        written.countDown();
                    }
                    flush();
                }
            });
            if (fatal && Thread.currentThread() != workerThread) written.await(FATAL_WAIT_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Throwable t) {
            Log.w(TAG, "Ignored: " + t);
        }
    }

    // ---- Bug reports ----

    static Application app() {
        return app;
    }

    /** The language of the Testeloper app, as the platform last said; null when unknown. */
    static String language() {
        return prefs().getString("language", null);
    }

    /** Null unless the answer names a language there are texts for. */
    private static String language(Http.Response response) {
        return response.body == null ? null : ReportTexts.known(response.body.optString("language", ""));
    }

    /** Tells one pairing from another, also after a restart. Any thread. */
    static long pairedAt() {
        return prefs().getLong("pairedAt", 0);
    }

    /** What a bug report says about this very moment; the text and the picture come later. */
    static JSONObject startReport() throws Exception {
        long at = System.currentTimeMillis();
        // Steps from before a new pairing belong to nobody's test.
        Crashes.State state = state(null, !earlierUse);
        return state.writeTo(new JSONObject()
            .put("clientId", UUID.randomUUID().toString())
            .put("at", Iso.format(at))
            .put("sdkVersion", Testeloper.VERSION));
    }

    /**
     * Any thread but the main one. Returns once the report is on disk; the answer is told when the server gives one. Throws
     * when it could not be saved, or belongs to a pairing that is no longer there.
     */
    static void sendReport(JSONObject report, long reportPairedAt, Reporter.Answer answer) throws Exception {
        synchronized (REPORTS) {
            if (!paired || pairedAt() != reportPairedAt) throw new IllegalStateException("No longer paired");
            reports().add(report);
            awaited = answer;
        }
        flushLater();
    }

    /** Worker thread. Says how the report just sent went, if this is the one. */
    private static void tellTester(String clientId, String text) {
        Reporter.Answer answer = awaited;
        if (answer != null && answer.clientId.equals(clientId)) tellTester(text);
    }

    /** Worker thread. Says how the report just sent went, if one is still waited for. */
    private static void tellTester(final String text) {
        final Reporter.Answer answer = awaited;
        if (answer == null) return;
        awaited = null;
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                answer.tell(text);
            }
        });
    }

    // ---- Steps before an error ----

    static boolean recordsSteps() {
        return stepsStarted && paired;
    }

    /** Main thread, once the install is known to be paired and, after a new pairing, earlier use was dropped. */
    static void stepsStarted(String page) {
        TRAIL.pageInFront(page);
        stepsStarted = true;
    }

    /** Any thread. */
    static void step(String kind, String name) {
        try {
            if (recordsSteps() && TRAIL.add(System.currentTimeMillis(), kind, name)) trailChanged();
        } catch (Throwable ignored) {
        }
    }

    /** Any thread: a step that turned out to be one only some time after {@code at}. */
    static void earlierStep(long at, String kind) {
        try {
            if (!recordsSteps()) return;
            TRAIL.addEarlier(at, kind);
            trailChanged();
        } catch (Throwable ignored) {
        }
    }

    /** Main thread. Not worth a save of its own: it is saved with the next step, or when the app leaves the front. */
    static void touched() {
        if (recordsSteps()) TRAIL.touched(System.currentTimeMillis());
    }

    /** Any thread: saves soon, but not again within TRAIL_SAVE_MS of the last time. */
    private static void trailChanged() {
        if (!TRAIL_SAVE_DUE.compareAndSet(false, true)) return;
        try {
            long last = trailSavedAt;
            long wait = last == 0 ? 0 : Math.max(0, last + TRAIL_SAVE_MS - SystemClock.elapsedRealtime());
            // On the worker's own clock, not the main thread's: that one may be the thing that hangs.
            WORKER.schedule(new Runnable() {
                @Override
                public void run() {
                    TRAIL_SAVE_DUE.set(false);
                    writeTrail();
                }
            }, wait, TimeUnit.MILLISECONDS);
        } catch (Throwable t) {
            TRAIL_SAVE_DUE.set(false);
        }
    }

    /** Main thread, when the app leaves the front: it may be killed at any moment now. */
    static void saveTrail() {
        run(new Runnable() {
            @Override
            public void run() {
                writeTrail();
            }
        });
    }

    /** Worker thread only, as pairing is: a new pairing cannot come between the check and the write. */
    private static void writeTrail() {
        try {
            if (!paired || earlierUse) return;
            trailSavedAt = SystemClock.elapsedRealtime();
            trailStore().save(TRAIL.snapshot());
        } catch (Throwable t) {
            Log.w(TAG, "Ignored: " + t);
        }
    }

    /** Once per process, on the worker or on a thread that crashed before it: the steps of the last process, then this start. */
    private static void restoreTrail() {
        synchronized (TRAIL) {
            if (trailRestored) return;
            trailRestored = true;
            try {
                TRAIL.restore(trailStore().read(), System.currentTimeMillis());
                TRAIL.add(startWall, Trail.APP_STARTED, null);
            } catch (Throwable t) {
                Log.w(TAG, "Ignored: " + t);
            }
        }
    }

    /** Worker thread. Throws when the saved steps cannot be removed. */
    private static void clearTrail() throws IOException {
        synchronized (TRAIL) {
            trailRestored = true;
        }
        TRAIL.clear();
        trailStore().clear();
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
            // Noted at once: the click that names a button may be the one that crashes.
            final Trail.Step call = recordsSteps() ? TRAIL.expect(System.currentTimeMillis(), name, page) : new Trail.Step(0, page ? Trail.PAGE : Trail.TAP, name, null, 0);
            MAIN.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (page) TRACKER.screen(name, at);
                        else if (paired) TRACKER.tap(name);
                        if (recordsSteps() && TRAIL.settle(call, System.currentTimeMillis())) trailChanged();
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
        boolean ok = true;
        try {
            ok = upload();
        } catch (Throwable t) {
            Log.i(TAG, "Upload failed (offline?): " + t);
            ok = false;
        }
        // On their own: neither the events nor the bug reports wait for the others to get through.
        try {
            ok &= uploadReports();
        } catch (Throwable t) {
            Log.i(TAG, "Bug report not sent yet (offline?): " + t);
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
            .put("versionCode", versionCode)
            .put("sdkVersion", Testeloper.VERSION)
            .put("sessions", part.sessions)
            .put("crashes", part.crashes)
            .put("exits", part.exits)
            // The Testeloper app tells testers that they can shake only where it works.
            .put("shakeToReport", shakeToReport && ShakeListener.available(app));
        // Left out while unknown.
        if (update != null) body.put("playUpdate", update.json());
        Http.Response response = http.post("/api/v1/sdk/events", body, token, SIGNER);
        if (response.ok()) sentOnce = true;
        else if (response.code != 401) Log.w(TAG, "Upload refused: HTTP " + response.code);
        if (response.ok() || response.code == 400) PLAY_UPDATE.delivered();
        String language = response.ok() ? language(response) : null;
        if (language != null && !language.equals(language())) prefs().edit().putString("language", language).apply();
        return response.code;
    }

    /** Oldest first; one that has to wait does not hold up the next. False when it is worth trying again soon. */
    private static boolean uploadReports() throws Exception {
        if (http == null || reportsUnknown) return true;
        boolean settled = true;
        for (String id : reports().ids()) {
            String token = prefs().getString("token", null);
            if (token == null) return true;
            JSONObject report = reports().get(id);
            if (report == null) continue;
            Http.Response response = http.post("/api/v1/sdk/bug-reports", report, token, SIGNER);
            String error = response.body == null ? "" : response.body.optString("code", "");
            BugReportQueue.Next next = BugReportQueue.after(response.code, error);
            if (next == BugReportQueue.Next.DONE) {
                reports().remove(id);
                tellTester(id, ReportTexts.SENT);
                continue;
            }
            // Only the code: the server's words may repeat the tester's.
            Log.w(TAG, "Bug report not accepted: HTTP " + response.code + " " + error);
            if (next == BugReportQueue.Next.DROP) {
                reports().remove(id);
                tellTester(id, ReportTexts.FAILED);
            } else if (next == BugReportQueue.Next.REVOKED) {
                revoked();
                return true;
            } else if (next == BugReportQueue.Next.NEXT_START) {
                reportsUnknown = true;
                return settled;
            } else {
                settled = false;
            }
        }
        return settled;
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

    private static synchronized TrailStore trailStore() {
        if (trailStore == null) trailStore = new TrailStore(new File(dir(), "trail.json"));
        return trailStore;
    }

    private static synchronized BugReportQueue reports() {
        if (reports == null) reports = new BugReportQueue(new File(dir(), "reports"));
        return reports;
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
    private static void readVersion() {
        PackageInfo info = packageInfo();
        if (info == null) return;
        versionCode = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        versionName = info.versionName;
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
