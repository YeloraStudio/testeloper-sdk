package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ShakeDetectorTest {
    /** About 3 g. */
    private static final float STRONG = 30f;
    private static final float REST = 9.81f;

    private final ShakeDetector detector = new ShakeDetector();

    private int triggers(float acceleration, long... times) {
        int count = 0;
        for (long at : times) if (detector.onAcceleration(acceleration, 0, 0, at)) count++;
        return count;
    }

    @Test
    public void a_phone_at_rest_never_triggers() {
        for (long at = 0; at < 5_000; at += 60) assertEquals(0, triggers(REST, at));
    }

    @Test
    public void two_jolts_shortly_after_each_other_trigger_once() {
        assertEquals(1, triggers(STRONG, 1_000, 1_300));
    }

    @Test
    public void the_limits_belong_to_the_shake() {
        assertEquals(1, triggers(STRONG, 0, 100));
        assertEquals(1, new ShakeDetectorTest().triggers(STRONG, 0, 800));
        assertEquals(0, new ShakeDetectorTest().triggers(STRONG, 0, 801));
    }

    @Test
    public void one_jolt_never_triggers() {
        assertEquals(0, triggers(STRONG, 1_000));
        assertEquals(0, triggers(REST, 1_060, 1_120, 1_300, 1_500));
    }

    @Test
    public void jolts_too_far_apart_never_trigger() {
        assertEquals(0, triggers(STRONG, 1_000, 2_500, 4_000, 5_500));
    }

    @Test
    public void samples_of_the_same_jolt_count_once() {
        assertEquals(0, triggers(STRONG, 1_000, 1_040, 1_080));
    }

    @Test
    public void nothing_triggers_during_the_pause_and_a_new_shake_does_after_it() {
        assertEquals(1, triggers(STRONG, 1_000, 1_300));
        assertEquals(0, triggers(STRONG, 1_600, 1_900, 3_000, 4_299));
        assertEquals(1, triggers(STRONG, 4_300, 4_600));
    }

    @Test
    public void every_direction_counts_and_a_broken_sample_does_not() {
        assertEquals(false, detector.onAcceleration(Float.NaN, 0, 0, 900));
        assertEquals(false, detector.onAcceleration(0, -STRONG, 0, 1_000));
        assertEquals(true, detector.onAcceleration(18, 18, -18, 1_300));
    }
}
