package com.yelora.testeloper.sdk;

/**
 * Recognises a shake: two strong jolts shortly after each other trigger once, then nothing for a while. A phone put down
 * on a table or carried in a pocket stays below the threshold. Pure logic, unit tested.
 */
final class ShakeDetector {
    /** m/s², as SensorManager.GRAVITY_EARTH. */
    private static final double GRAVITY = 9.80665;
    static final double THRESHOLD_G = 2.5;
    /** Strong samples closer than this belong to the same jolt. */
    static final long SAME_JOLT_MS = 100;
    static final long WINDOW_MS = 800;
    static final long PAUSE_MS = 3_000;

    private boolean jolted;
    private long joltAt;
    private boolean triggered;
    private long triggeredAt;

    /** Acceleration in m/s², gravity included. True when a shake is recognised. */
    boolean onAcceleration(float x, float y, float z, long nowMs) {
        double g = Math.sqrt((double) x * x + (double) y * y + (double) z * z) / GRAVITY;
        // Written so that a broken sample (NaN) does not count.
        if (!(g >= THRESHOLD_G)) return false;
        if (triggered && nowMs - triggeredAt < PAUSE_MS) return false;
        if (!jolted || nowMs - joltAt > WINDOW_MS) {
            jolted = true;
            joltAt = nowMs;
            return false;
        }
        if (nowMs - joltAt < SAME_JOLT_MS) return false;
        jolted = false;
        triggered = true;
        triggeredAt = nowMs;
        return true;
    }
}
