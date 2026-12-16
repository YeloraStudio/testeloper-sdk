package com.yelora.testeloper.sdk;

import java.util.HashSet;
import java.util.Set;

/**
 * Turns activity start/stop callbacks into foreground sessions. Pure logic, unit tested. A session spans from the
 * first started activity to the last stopped one; a quick hop between activities (stop, then start within the gap)
 * stays one session. Single-activity engines (Flutter, Unity, React Native) give one screen per session.
 *
 * <p>Durations use a monotonic clock (SystemClock.elapsedRealtime) so changing the phone's time cannot stretch or
 * shrink a session; the wall clock is read once, when the session starts. Main thread only.
 */
final class SessionTracker {
    static final class Session {
        final long startedAt;
        final long endedAt;
        final long foregroundMs;
        final int screens;

        Session(long startedAt, long endedAt, long foregroundMs, int screens) {
            this.startedAt = startedAt;
            this.endedAt = endedAt;
            this.foregroundMs = foregroundMs;
            this.screens = screens;
        }
    }

    private final long gapMs;
    private int started;
    private boolean open;
    private long startWall;
    private long startElapsed;
    private long foregroundSince;
    private long foregroundMs;
    private long lastStop;
    private final Set<String> screens = new HashSet<>();

    SessionTracker(long gapMs) {
        this.gapMs = gapMs;
    }

    boolean inForeground() {
        return started > 0;
    }

    /** Returns the previous session when this start begins a new one after a pause longer than the gap. */
    Session activityStarted(String screen, long wall, long elapsed) {
        Session finished = null;
        if (started == 0) {
            if (open && elapsed - lastStop > gapMs) finished = close();
            if (!open) {
                open = true;
                startWall = wall;
                startElapsed = elapsed;
            }
            foregroundSince = elapsed;
        }
        started++;
        screens.add(screen);
        return finished;
    }

    void activityStopped(long elapsed) {
        if (started == 0) return;
        started--;
        if (started == 0) {
            foregroundMs += Math.max(0, elapsed - foregroundSince);
            lastStop = elapsed;
        }
    }

    /** Closes the open session once the app has been in the background longer than the gap. */
    Session closeIfIdle(long elapsed) {
        return open && started == 0 && elapsed - lastStop > gapMs ? close() : null;
    }

    /** The open session as it would be if the process died now; saved so a kill or power cut loses little. */
    Session snapshot(long elapsed) {
        if (!open) return null;
        long end = started > 0 ? elapsed : lastStop;
        long fg = foregroundMs + (started > 0 ? Math.max(0, elapsed - foregroundSince) : 0);
        return build(end, fg);
    }

    private Session close() {
        Session s = build(lastStop, foregroundMs);
        open = false;
        foregroundMs = 0;
        screens.clear();
        return s;
    }

    private Session build(long endElapsed, long fg) {
        return new Session(startWall, startWall + Math.max(0, endElapsed - startElapsed), fg, screens.size());
    }
}
