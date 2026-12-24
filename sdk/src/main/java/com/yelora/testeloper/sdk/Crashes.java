package com.yelora.testeloper.sdk;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Records uncaught exceptions of paired installs (and, on any install, a crash before the first screen), then hands them on to whatever handler was there before (the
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

    /**
     * How the app stood when an error happened. Pure logic, unit tested; Core reads the values. Every part is optional:
     * what could not be read stays null and is left out of the report.
     */
    static final class State {
        Boolean lowMemory;
        Long availableMemoryMb;
        Boolean foreground;
        Long msSinceStart;

        void memory(boolean low, long availableBytes) {
            lowMemory = low;
            availableMemoryMb = availableBytes < 0 ? null : availableBytes / (1024L * 1024L);
        }

        /** Both on SystemClock.elapsedRealtime; a start of 0 means the SDK never started in this process. */
        void sinceStart(long startElapsed, long nowElapsed) {
            msSinceStart = startElapsed > 0 && nowElapsed >= startElapsed ? nowElapsed - startElapsed : null;
        }

        JSONObject writeTo(JSONObject crash) throws JSONException {
            if (lowMemory != null) crash.put("lowMemory", lowMemory.booleanValue());
            if (availableMemoryMb != null) crash.put("availableMemoryMb", availableMemoryMb.longValue());
            if (foreground != null) crash.put("foreground", foreground.booleanValue());
            if (msSinceStart != null) crash.put("msSinceStart", msSinceStart.longValue());
            return crash;
        }
    }
}
