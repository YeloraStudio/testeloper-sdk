package com.yelora.testeloper.sdk;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.SystemClock;
import java.lang.ref.WeakReference;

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
    /** Main thread only: the activity in front and its name, known while unpaired too so that the steps can start with it. */
    private WeakReference<Activity> front = new WeakReference<>(null);
    private String frontName;
    /** Main thread only: the activity of the app the user can use right now; empty while one of ours is in front. */
    private WeakReference<Activity> resumed = new WeakReference<>(null);
    /** Main thread only: what the steps last said, that the app is in front or not. */
    private boolean saidInFront;
    /** Main thread only: wall clock when the last activity stopped. */
    private long leftAt;

    private Lifecycle() {
    }

    /** The SDK's own activities are not part of the app: no session, page, touch or step comes from them, and no shake. */
    private static boolean isOurs(Activity activity) {
        return activity instanceof PairActivity || activity instanceof ReportActivity;
    }

    /** Main thread. Null when the app is not in front, or one of our own activities is. */
    Activity resumed() {
        return resumed.get();
    }

    @Override
    public void onActivityStarted(Activity activity) {
        if (isOurs(activity)) return;
        try {
            boolean cameToFront = !Core.TRACKER.inForeground();
            SessionTracker.Session finished = Core.TRACKER.activityStarted(activity.getClass().getName(), System.currentTimeMillis(), SystemClock.elapsedRealtime());
            if (finished != null) {
                Core.sessionFinished(finished);
                wentToBackground();
            }
            // Still true after a quick hop between activities.
            if (!saidInFront && Core.recordsSteps()) {
                saidInFront = true;
                Core.step(Trail.FOREGROUND, null);
            }
            shown(activity, true);
            if (Core.isPaired()) Core.startCheckpoints();
            if (cameToFront) Core.appShown();
        } catch (Throwable ignored) {
        }
    }

    /** @param started false when it was only resumed: a step then only if another activity was in front until now. */
    private void shown(Activity activity, boolean started) {
        String name = Names.page(activity.getClass().getSimpleName());
        Core.TRACKER.activityShown(activity, activity.getClass().getName(), name, SystemClock.elapsedRealtime());
        boolean another = front.get() != activity;
        if (another) front = new WeakReference<>(activity);
        frontName = name;
        if (!Core.recordsSteps()) return;
        Core.TRAIL.pageInFront(Core.TRACKER.page());
        if (started || another) Core.step(Trail.SCREEN, name);
    }

    /** Known only once the pause was too long for a hop between activities; the step carries the time the app was left. */
    private void wentToBackground() {
        if (!saidInFront) return;
        saidInFront = false;
        Core.earlierStep(leftAt, Trail.BACKGROUND);
    }

    @Override
    public void onActivityStopped(Activity activity) {
        if (isOurs(activity)) return;
        try {
            Core.TRACKER.activityStopped(SystemClock.elapsedRealtime());
            leftAt = System.currentTimeMillis();
            if (!Core.isPaired()) return;
            // Saved now: being swiped away or killed in the background kills the process before the close below.
            if (!Core.TRACKER.inForeground()) {
                Core.checkpoint();
                Core.saveTrail();
            }
            Core.MAIN.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        SessionTracker.Session closed = Core.TRACKER.closeIfIdle(SystemClock.elapsedRealtime());
                        if (closed != null) {
                            wentToBackground();
                            Core.sessionFinished(closed);
                        } else {
                            Core.flushLater();
                        }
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
        firstSteps();
        if (Core.TRACKER.inForeground()) Core.startCheckpoints();
        Reporter.paired(true);
    }

    /** What is in front now; it was there before anything was recorded. */
    private void firstSteps() {
        String page = Core.TRACKER.page();
        Core.stepsStarted(page);
        saidInFront = Core.TRACKER.inForeground();
        if (!saidInFront) return;
        Core.step(Trail.FOREGROUND, null);
        if (frontName != null) Core.step(Trail.SCREEN, frontName);
        if (page != null && !page.equals(frontName)) Core.step(Trail.PAGE, page);
    }

    @Override
    public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
    }

    /** Also after the first screen of this process: if the app is still alive a moment later, it opened. */
    @Override
    public void onActivityResumed(Activity activity) {
        if (isOurs(activity)) return;
        try {
            TouchCounter.install(activity);
        } catch (Throwable ignored) {
        }
        try {
            // Back from a translucent activity: this one never stopped, so it does not start again.
            shown(activity, false);
        } catch (Throwable ignored) {
        }
        resumed = new WeakReference<>(activity);
        Reporter.inFront(true);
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
        // With two windows side by side another activity of the app may have taken over already.
        if (isOurs(activity) || resumed.get() != activity) return;
        resumed = new WeakReference<>(null);
        Reporter.inFront(false);
    }

    @Override
    public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
    }

    @Override
    public void onActivityDestroyed(Activity activity) {
    }
}
