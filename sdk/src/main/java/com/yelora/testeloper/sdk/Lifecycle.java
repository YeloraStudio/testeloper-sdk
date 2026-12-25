package com.yelora.testeloper.sdk;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.SystemClock;

/**
 * Turns activity callbacks into sessions. Until pairing it only counts starts and stops in memory, and
 * remembers the page in front when the app turned detailed statistics on. The one thing it changes in the app is each
 * activity window's callback, wrapped by {@link TouchCounter} to count touches; every call is handed on to the callback
 * that was there. It never touches views and never reads what is on them.
 */
final class Lifecycle implements Application.ActivityLifecycleCallbacks {
    static final Lifecycle INSTANCE = new Lifecycle();
    /** Close a session this long after the last activity stopped, so a quick hop stays one session. */
    private static final long CLOSE_AFTER_MS = 3_000L;

    /** Main thread only. */
    private boolean firstScreenSeen;

    private Lifecycle() {
    }

    @Override
    public void onActivityStarted(Activity activity) {
        if (activity instanceof PairActivity) return;
        try {
            boolean cameToFront = !Core.TRACKER.inForeground();
            SessionTracker.Session finished = Core.TRACKER.activityStarted(activity.getClass().getName(), System.currentTimeMillis(), SystemClock.elapsedRealtime());
            if (finished != null) Core.sessionFinished(finished);
            shown(activity);
            if (Core.isPaired()) Core.startCheckpoints();
            if (cameToFront) Core.appShown();
        } catch (Throwable ignored) {
        }
    }

    private static void shown(Activity activity) {
        Core.TRACKER.activityShown(activity, activity.getClass().getName(), Names.page(activity.getClass().getSimpleName()), SystemClock.elapsedRealtime());
    }

    @Override
    public void onActivityStopped(Activity activity) {
        if (activity instanceof PairActivity) return;
        try {
            Core.TRACKER.activityStopped(SystemClock.elapsedRealtime());
            if (!Core.isPaired()) return;
            // Saved now: being swiped away or killed in the background kills the process before the close below.
            if (!Core.TRACKER.inForeground()) Core.checkpoint();
            Core.MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        SessionTracker.Session closed = Core.TRACKER.closeIfIdle(SystemClock.elapsedRealtime());
                        if (closed != null) Core.sessionFinished(closed);
                        else Core.flushLater();
                    } catch (Throwable ignored) {
                    }
                }
            }, CLOSE_AFTER_MS);
        } catch (Throwable ignored) {
        }
    }

    /**
     * Main thread, once this process knows the install is paired; the app may be open.
     *
     * @param now true when the tester paired it just now, false when it was paired in an earlier process: then the use
     *            since this process started counts too
     */
    void onPaired(boolean now) {
        if (now) {
            Core.TRACKER.pairedNow(System.currentTimeMillis(), SystemClock.elapsedRealtime());
            Core.earlierUseDropped();
        }
        Core.TRACKER.recordingStarted(SystemClock.elapsedRealtime());
        if (Core.TRACKER.inForeground()) Core.startCheckpoints();
    }

    @Override
    public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
    }

    /** Also after the first screen of this process: if the app is still alive a moment later, it opened. */
    @Override
    public void onActivityResumed(Activity activity) {
        if (activity instanceof PairActivity) return;
        try {
            TouchCounter.install(activity);
        } catch (Throwable ignored) {
        }
        try {
            // Back from a translucent activity: this one never stopped, so it does not start again.
            shown(activity);
        } catch (Throwable ignored) {
        }
        if (firstScreenSeen) return;
        firstScreenSeen = true;
        Core.MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                Core.appOpened();
            }
        }, StartCrash.OPENED_AFTER_MS);
    }

    @Override
    public void onActivityPaused(Activity activity) {
    }

    @Override
    public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
    }

    @Override
    public void onActivityDestroyed(Activity activity) {
    }
}
