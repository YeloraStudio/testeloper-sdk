package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class SessionTrackerTest {
    private final SessionTracker tracker = new SessionTracker(2_000);

    @Test
    public void a_session_runs_from_the_first_start_to_the_last_stop() {
        assertNull(tracker.activityStarted("Main", 1_000_000, 10_000));
        tracker.activityStopped(70_000);
        SessionTracker.Session s = tracker.closeIfIdle(80_000);
        assertNotNull(s);
        assertEquals(1_000_000, s.startedAt);
        assertEquals(1_060_000, s.endedAt);
        assertEquals(60_000, s.foregroundMs);
        assertEquals(1, s.screens);
    }

    @Test
    public void a_quick_hop_between_activities_stays_one_session() {
        tracker.activityStarted("Main", 0, 0);
        tracker.activityStopped(10_000);
        assertNull(tracker.activityStarted("Detail", 10_500, 10_500));
        tracker.activityStopped(20_000);
        SessionTracker.Session s = tracker.closeIfIdle(30_000);
        assertEquals(19_500, s.foregroundMs);
        assertEquals(2, s.screens);
    }

    @Test
    public void a_start_after_a_long_pause_finishes_the_previous_session() {
        tracker.activityStarted("Main", 0, 0);
        tracker.activityStopped(5_000);
        SessionTracker.Session previous = tracker.activityStarted("Main", 60_000, 60_000);
        assertNotNull(previous);
        assertEquals(5_000, previous.foregroundMs);
    }

    @Test
    public void overlapping_activities_count_once() {
        tracker.activityStarted("A", 0, 0);
        tracker.activityStarted("B", 1_000, 1_000);
        tracker.activityStopped(2_000);
        tracker.activityStopped(9_000);
        assertEquals(9_000, tracker.closeIfIdle(20_000).foregroundMs);
    }

    @Test
    public void a_snapshot_is_what_a_sudden_death_would_keep() {
        tracker.activityStarted("Main", 500_000, 0);
        SessionTracker.Session snap = tracker.snapshot(4_000);
        assertEquals(4_000, snap.foregroundMs);
        assertEquals(504_000, snap.endedAt);
        assertNull(new SessionTracker(2_000).snapshot(1));
    }

    @Test
    public void changing_the_phone_clock_mid_session_changes_nothing() {
        // The wall clock is read only at the start; durations come from the monotonic clock.
        tracker.activityStarted("Main", 1_000_000, 0);
        tracker.activityStopped(30_000);
        SessionTracker.Session s = tracker.closeIfIdle(40_000);
        assertEquals(30_000, s.endedAt - s.startedAt);
    }
}
