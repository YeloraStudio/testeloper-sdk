package com.yelora.testeloper.sdk;

import android.content.Context;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.play.core.appupdate.AppUpdateInfo;
import com.google.android.play.core.appupdate.AppUpdateManagerFactory;
import com.google.android.play.core.install.model.UpdateAvailability;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Whether Google Play offers this phone a newer build of the app. It only asks: it shows nothing and never starts an
 * update. The answer lives in memory until an upload delivers it. Worker thread only, except where noted.
 */
final class PlayUpdate {
    /** A later open of the same process asks again once the last answer is older than this; an older answer is not sent. */
    static final long ASK_AGAIN_MS = 60 * 60 * 1000L;

    /** What Play said. "Unknown" has no object: it is null everywhere and never sent. */
    static final class Answer {
        final boolean available;
        /** Only meaningful when available. */
        final int versionCode;

        Answer(boolean available, int versionCode) {
            this.available = available;
            this.versionCode = versionCode;
        }

        JSONObject json() throws JSONException {
            JSONObject json = new JSONObject().put("available", available);
            if (available) json.put("versionCode", versionCode);
            return json;
        }
    }

    /** The parts of Play's answer the decision reads, each only when it is needed. */
    interface Info {
        int availability();

        int versionCode();
    }

    interface Callback {
        /** Null when Play gave no usable answer. May come on any thread. */
        void done(Answer answer);
    }

    private boolean asked;
    private long askedAt;
    /** Not delivered yet, or null. */
    private Answer pending;
    private long answeredAt;

    // ---- Decision ----

    /** Null means unknown. Play leaves an arbitrary version code when it offers nothing, so it is not read then. */
    static Answer decide(Info info, long installedVersion) {
        try {
            int availability = info.availability();
            if (availability == UpdateAvailability.UPDATE_NOT_AVAILABLE) return new Answer(false, 0);
            if (availability != UpdateAvailability.UPDATE_AVAILABLE
                && availability != UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) return null;
            int offered = info.versionCode();
            // Zero or less: the installed version could not be read, so there is nothing to compare with.
            return installedVersion > 0 && offered > installedVersion ? new Answer(true, offered) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /** The first upload of a process always goes out; later ones need something to say. */
    static boolean uploadDue(boolean queueEmpty, boolean sentOnce, Answer pending) {
        return !queueEmpty || !sentOnce || pending != null;
    }

    // ---- State; times are SystemClock.elapsedRealtime ----

    /** True when Play should be asked now, and counts that as the ask. */
    boolean startAsking(long now) {
        if (asked && now - askedAt < ASK_AGAIN_MS) return false;
        asked = true;
        askedAt = now;
        return true;
    }

    /** Without an answer the next open may ask again. */
    void answered(Answer answer, long now) {
        if (answer == null) {
            asked = false;
            return;
        }
        pending = answer;
        answeredAt = now;
    }

    /** The answer the next upload carries, or null. */
    Answer pending(long now) {
        return pending != null && now - answeredAt < ASK_AGAIN_MS ? pending : null;
    }

    void delivered() {
        pending = null;
    }

    /** A new pairing starts over: what was delivered went to the previous one. */
    void reset() {
        asked = false;
        pending = null;
    }

    // ---- Google Play ----

    /** Never throws and never waits; without the Play Store, or without its library, the answer is null. */
    static void ask(Context context, long installedVersion, Callback callback) {
        try {
            Play.ask(context, installedVersion, callback);
        } catch (Throwable t) {
            callback.done(null);
        }
    }

    /** Everything that touches Play's library, apart so that a host app without it can still load this class. */
    private static final class Play {
        static void ask(Context context, final long installedVersion, final Callback callback) {
            AppUpdateManagerFactory.create(context).getAppUpdateInfo().addOnCompleteListener(new OnCompleteListener<AppUpdateInfo>() {
                /** Main thread. */
                @Override
                public void onComplete(Task<AppUpdateInfo> task) {
                    Answer answer = null;
                    try {
                        if (task.isSuccessful()) answer = decide(info(task.getResult()), installedVersion);
                    } catch (Throwable ignored) {
                        // Unknown.
                    }
                    callback.done(answer);
                }
            });
        }

        private static Info info(final AppUpdateInfo info) {
            return new Info() {
                @Override
                public int availability() {
                    return info.updateAvailability();
                }

                @Override
                public int versionCode() {
                    return info.availableVersionCode();
                }
            };
        }
    }
}
