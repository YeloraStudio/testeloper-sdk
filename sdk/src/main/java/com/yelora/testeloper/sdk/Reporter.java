package com.yelora.testeloper.sdk;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.StrictMode;
import android.util.Base64;
import android.util.Log;
import android.widget.Toast;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Takes a bug report from the shake, or the app's call, to the queue: notes how the app stands, takes the picture, opens
 * {@link ReportActivity} and saves what the tester sends. One report at a time. Main thread only, except where noted.
 */
final class Reporter {
    /** How long the tester waits for the server's answer before hearing that the report is saved. */
    private static final long ANSWER_WAIT_MS = 3_000L;
    /** The picture and the screen take less than this; past it the screen never opened. */
    private static final long OPEN_WAIT_MS = 5_000L;

    /** Null while the app has shaking switched off: then nothing here ever touches the sensor. */
    private static ShakeListener shake;
    /** The clientId of the report being prepared or written; null when there is none. */
    private static String current;
    /** The screen it is written on; empty while it is being prepared. */
    private static WeakReference<ReportActivity> screen = new WeakReference<>(null);

    private Reporter() {
    }

    // ---- Shaking ----

    /** At start, only when the app switched shaking on. */
    static void listenForShakes(Context app) {
        shake = new ShakeListener(true, new ShakeListener.Phone(app, new Runnable() {
            @Override
            public void run() {
                open();
            }
        }));
    }

    static void paired(boolean paired) {
        try {
            if (shake != null) shake.paired(paired);
        } catch (Throwable t) {
            Log.w(Core.TAG, "Ignored: " + t);
        }
    }

    /** An activity of the app, never one of ours, came to the front or left it. */
    static void inFront(boolean inFront) {
        try {
            if (shake != null) shake.inFront(inFront);
        } catch (Throwable t) {
            Log.w(Core.TAG, "Ignored: " + t);
        }
    }

    // ---- Opening ----

    /** Any thread: the app asks for the screen. Posted, so a call from onCreate finds its activity in front. */
    static void request() {
        try {
            if (!Core.isPaired()) {
                if (Log.isLoggable(Core.TAG, Log.DEBUG)) Log.d(Core.TAG, "reportBug (not paired: nothing opened)");
                return;
            }
            Core.MAIN.post(new Runnable() {
                @Override
                public void run() {
                    open();
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void open() {
        String id = null;
        try {
            Activity activity = Lifecycle.INSTANCE.resumed();
            if (current != null || activity == null || activity.isFinishing() || !Core.isPaired()) return;
            // First: a pairing made while the rest is read makes this report void.
            final long pairedAt = Core.pairedAt();
            final JSONObject report = Core.startReport();
            id = report.getString("clientId");
            current = id;
            final String opening = id;
            Core.MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (screen.get() == null) closed(opening);
                }
            }, OPEN_WAIT_MS);
            ScreenCapture.take(activity, picture(activity), new ScreenCapture.Callback() {
                @Override
                public void done(boolean taken) {
                    show(opening, report, pairedAt, taken);
                }
            });
        } catch (Throwable t) {
            Log.w(Core.TAG, "Report screen not opened: " + t);
            if (id != null) closed(id);
        }
    }

    private static void show(String id, JSONObject report, long pairedAt, boolean picture) {
        try {
            Activity activity = Lifecycle.INSTANCE.resumed();
            if (activity == null || activity.isFinishing() || !Core.isPaired()) {
                // The tester left the app meanwhile.
                closed(id);
                return;
            }
            activity.startActivity(new Intent(activity, ReportActivity.class)
                .putExtra(ReportActivity.EXTRA_REPORT, report.toString())
                .putExtra(ReportActivity.EXTRA_PAIRED_AT, pairedAt)
                .putExtra(ReportActivity.EXTRA_PICTURE, picture));
        } catch (Throwable t) {
            Log.w(Core.TAG, "Report screen not opened: " + t);
            closed(id);
        }
    }

    // ---- The screen ----

    /**
     * The screen was created, for the first time or again after a rotation. Returns the picture taken for it, or null; also
     * null when Android rebuilt the screen in a new process, whose start deletes the file.
     */
    static byte[] shown(ReportActivity activity, String id, boolean picture) {
        boolean sameProcess = id.equals(current);
        current = id;
        screen = new WeakReference<>(activity);
        if (!sameProcess || !picture) return null;
        StrictMode.ThreadPolicy policy = StrictMode.allowThreadDiskReads();
        try {
            return read(picture(activity));
        } catch (Throwable t) {
            return null;
        } finally {
            StrictMode.setThreadPolicy(policy);
        }
    }

    /** Safe to call twice, and late: only the report it was called for ends. */
    static void closed(String id) {
        if (!id.equals(current)) return;
        current = null;
        screen = new WeakReference<>(null);
        StrictMode.ThreadPolicy policy = StrictMode.allowThreadDiskWrites();
        try {
            deletePicture(Core.app());
        } finally {
            StrictMode.setThreadPolicy(policy);
        }
    }

    /** Any thread. */
    static void deletePicture(Context context) {
        try {
            //noinspection ResultOfMethodCallIgnored
            picture(context).delete();
        } catch (Throwable ignored) {
        }
    }

    private static File picture(Context context) {
        return new File(context.getCacheDir(), "testeloper-report.jpg");
    }

    private static byte[] read(File file) throws Exception {
        byte[] bytes = new byte[(int) file.length()];
        InputStream in = new FileInputStream(file);
        try {
            int n = 0;
            while (n < bytes.length) {
                int read = in.read(bytes, n, bytes.length - n);
                if (read < 0) return null;
                n += read;
            }
        } finally {
            in.close();
        }
        return bytes.length == 0 ? null : bytes;
    }

    // ---- Sending ----

    /**
     * Saves the report, closes the screen and says how it went. A thread of its own saves it: the SDK's worker may be
     * waiting for the network, and the tester is only told "saved" once it is.
     *
     * @param picture null unless the tester ticked the box
     */
    static void send(final JSONObject report, final long pairedAt, final byte[] picture, final ReportTexts texts) {
        final Answer answer = new Answer(report.optString("clientId"), texts);
        new Thread("testeloper-report") {
            @Override
            public void run() {
                boolean saved = false;
                try {
                    if (picture != null) {
                        report.put("attachments", new JSONArray().put(new JSONObject()
                            .put("kind", "image")
                            .put("contentType", "image/jpeg")
                            .put("data", Base64.encodeToString(picture, Base64.NO_WRAP))));
                    }
                    Core.sendReport(report, pairedAt, answer);
                    saved = true;
                } catch (Throwable t) {
                    Log.w(Core.TAG, "Bug report not saved: " + t.getClass().getName());
                }
                final boolean ok = saved;
                Core.MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        ReportActivity open = screen.get();
                        if (ok) {
                            Core.MAIN.postDelayed(answer, ANSWER_WAIT_MS);
                            if (open != null) open.finish();
                        } else {
                            answer.tell(ReportTexts.FAILED);
                            if (open != null) open.notSaved();
                        }
                    }
                });
            }
        }.start();
    }

    /** Tells the tester once, whichever comes first: the server's answer, or that it takes too long. */
    static final class Answer implements Runnable {
        final String clientId;
        private final ReportTexts texts;
        private boolean told;

        private Answer(String clientId, ReportTexts texts) {
            this.clientId = clientId;
            this.texts = texts;
        }

        /** No answer in time. */
        @Override
        public void run() {
            tell(ReportTexts.SAVED);
        }

        /** Main thread. */
        void tell(String key) {
            if (told) return;
            told = true;
            try {
                Core.MAIN.removeCallbacks(this);
                Toast.makeText(Core.app(), texts.get(key), ReportTexts.SENT.equals(key) ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
            } catch (Throwable ignored) {
            }
        }
    }
}
