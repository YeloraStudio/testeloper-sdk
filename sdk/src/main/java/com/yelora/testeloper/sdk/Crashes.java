package com.yelora.testeloper.sdk;

/**
 * Records uncaught exceptions of paired installs, then hands them on to whatever handler was there before (the
 * system's, Crashlytics, Sentry...). Never swallows a crash and never changes how the app dies.
 */
final class Crashes {
    private static boolean installed;

    private Crashes() {
    }

    static synchronized void install() {
        if (installed) return;
        installed = true;
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable error) {
                Core.recordCrash(error);
                if (previous != null) previous.uncaughtException(thread, error);
            }
        });
    }
}
