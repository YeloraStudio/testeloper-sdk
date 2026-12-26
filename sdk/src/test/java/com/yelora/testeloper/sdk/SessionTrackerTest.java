package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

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

    // ---- Touches, pages and taps ----

    private final Object main = new Object();
    private final Object second = new Object();

    private SessionTracker detailed() {
        SessionTracker t = new SessionTracker(2_000);
        t.setDetailed(true);
        t.recordingStarted(0);
        return t;
    }

    private static SessionTracker.Session start(SessionTracker t, Object activity, String page, long at) {
        SessionTracker.Session finished = t.activityStarted(page, at, at);
        t.activityShown(activity, page, page, at);
        return finished;
    }

    /** "name ms visits", comma separated. */
    private static String pages(SessionTracker.Session s) {
        StringBuilder out = new StringBuilder();
        for (SessionTracker.Page p : s.pages) out.append(out.length() == 0 ? "" : ", ").append(p.name).append(' ').append(p.ms).append(' ').append(p.visits);
        return out.toString();
    }

    private static String taps(SessionTracker.Session s) {
        StringBuilder out = new StringBuilder();
        for (SessionTracker.Tap t : s.taps) out.append(out.length() == 0 ? "" : ", ").append(t.page).append('>').append(t.name).append(' ').append(t.count);
        return out.toString();
    }

    @Test
    public void a_gesture_counts_once_however_many_callbacks_it_passes() {
        tracker.activityStarted("Main", 0, 0);
        assertTrue(tracker.touched(100));
        assertFalse(tracker.touched(100));
        assertTrue(tracker.touched(250));
        assertEquals(2, tracker.snapshot(1_000).touches);
    }

    @Test
    public void touches_count_only_in_an_open_session_and_start_over_in_the_next() {
        tracker.touched(1);
        tracker.activityStarted("Main", 0, 0);
        tracker.touched(100);
        tracker.activityStopped(5_000);
        SessionTracker.Session previous = tracker.activityStarted("Main", 60_000, 60_000);
        assertEquals(1, previous.touches);
        assertEquals(0, tracker.snapshot(60_500).touches);
        tracker.touched(60_600);
        tracker.activityStopped(61_000);
        assertEquals(1, tracker.closeIfIdle(70_000).touches);
    }

    @Test
    public void the_page_in_front_is_known_only_at_the_detailed_level() {
        start(tracker, main, "Main", 0);
        assertNull(tracker.page());
        SessionTracker t = detailed();
        start(t, main, "Main", 0);
        assertEquals("Main", t.page());
        t.screen("menu", 100);
        assertEquals("menu", t.page());
    }

    @Test
    public void pages_are_kept_in_visit_order_without_the_time_in_the_background() {
        SessionTracker t = detailed();
        start(t, main, "Main", 0);
        start(t, second, "Second", 10_000);
        t.activityStopped(10_300); // Main, after Second started
        t.activityStopped(13_000); // a hop to another app, within the gap
        start(t, second, "Second", 14_500);
        assertEquals("Main 10000 1, Second 3500 1", pages(t.snapshot(15_000)));
        start(t, main, "Main", 16_000);
        t.activityStopped(16_200);
        t.activityStopped(20_000);
        SessionTracker.Session s = t.closeIfIdle(30_000);
        assertEquals("Main 10000 1, Second 4500 1, Main 4000 1", pages(s));
        assertEquals(18_500, s.foregroundMs);
    }

    @Test
    public void pages_and_taps_start_over_in_the_next_session() {
        SessionTracker t = detailed();
        start(t, main, "Main", 0);
        t.tap("buy");
        t.activityStopped(5_000);
        SessionTracker.Session previous = start(t, main, "Main", 60_000);
        assertEquals("Main 5000 1", pages(previous));
        assertEquals("Main>buy 1", taps(previous));
        assertEquals("Main 1000 1", pages(t.snapshot(61_000)));
        assertEquals("", taps(t.snapshot(61_000)));
    }

    @Test
    public void a_name_given_within_5_seconds_renames_the_automatic_page() {
        SessionTracker t = detailed();
        start(t, main, "Main", 1_000);
        t.tap("menu");
        t.screen("home", 5_999);
        t.tap("menu");
        t.screen("cart", 7_000); // home was given, not automatic
        assertEquals("home 6000 1, cart 1000 1", pages(t.snapshot(8_000)));
        assertEquals("home>menu 2", taps(t.snapshot(8_000)));
    }

    @Test
    public void a_name_given_later_opens_a_new_page() {
        SessionTracker t = detailed();
        start(t, main, "Main", 0);
        t.screen("home", 5_000);
        assertEquals("Main 5000 1, home 1000 1", pages(t.snapshot(6_000)));
    }

    @Test
    public void a_call_from_on_create_names_the_page_and_counts_no_earlier_time() {
        SessionTracker t = detailed();
        start(t, main, "Main", 1_000);
        t.screen("home", 900); // called before the start, handled after it
        assertEquals("home 1000 1", pages(t.snapshot(2_000)));
    }

    @Test
    public void a_renamed_page_equal_to_the_one_before_joins_it() {
        SessionTracker t = detailed();
        start(t, main, "Main", 0);
        t.screen("home", 100);
        start(t, second, "Second", 10_000);
        t.screen("home", 10_100);
        assertEquals("home 12000 1", pages(t.snapshot(12_000)));
    }

    @Test
    public void a_given_name_is_used_again_when_its_activity_comes_back() {
        SessionTracker t = detailed();
        start(t, main, "Main", 0);
        t.screen("home", 100);
        start(t, second, "Second", 10_000);
        t.activityShown(main, "Main", "Main", 12_000); // from a translucent activity: resumed, not started
        assertEquals("home 10000 1, Second 2000 1, home 1000 1", pages(t.snapshot(13_000)));
        t.activityStopped(13_000);
        t.activityStopped(13_000);

        start(t, main, "Main", 60_000);
        assertEquals("home 500 1", pages(t.snapshot(60_500)));
    }

    @Test
    public void an_automatic_page_can_be_renamed_again_after_a_long_pause() {
        SessionTracker t = detailed();
        start(t, main, "Main", 0);
        t.activityStopped(20_000);
        start(t, main, "Main", 60_000);
        t.screen("home", 60_100);
        assertEquals("home 1000 1", pages(t.snapshot(61_000)));
    }

    @Test
    public void the_same_name_twice_in_a_row_is_one_page() {
        SessionTracker t = detailed();
        start(t, main, "Main", 0);
        t.screen("home", 100);
        t.screen("home", 7_000);
        t.screen("cart", 8_000);
        t.screen("home", 9_000);
        assertEquals("home 8000 1, cart 1000 1, home 1000 1", pages(t.snapshot(10_000)));
    }

    @Test
    public void after_60_pages_a_visit_joins_the_latest_page_of_that_name() {
        SessionTracker t = detailed();
        start(t, main, "Main", 0);
        for (int i = 0; i < 60; i++) t.screen(i % 2 == 0 ? "a" : "b", i * 1_000);
        t.screen("new", 60_000);
        assertEquals(60, t.snapshot(60_500).pages.size());
        t.screen("a", 61_000);
        t.screen("b", 62_000);
        SessionTracker.Session s = t.snapshot(65_000);
        assertEquals(60, s.pages.size());
        assertEquals("a", s.pages.get(58).name);
        assertEquals(2_000, s.pages.get(58).ms);
        assertEquals(2, s.pages.get(58).visits);
        assertEquals(4_000, s.pages.get(59).ms);
        assertEquals(2, s.pages.get(59).visits);
        for (SessionTracker.Page p : s.pages) assertNotEquals("new", p.name);
    }

    @Test
    public void taps_count_per_page_and_name() {
        SessionTracker t = detailed();
        start(t, main, "Main", 0);
        t.tap("buy");
        t.tap("buy");
        t.screen("cart", 10_000);
        t.tap("buy");
        t.tap("pay");
        assertEquals("Main>buy 2, cart>buy 1, cart>pay 1", taps(t.snapshot(11_000)));
    }

    @Test
    public void after_60_pairs_only_known_taps_keep_counting() {
        SessionTracker t = detailed();
        start(t, main, "Main", 0);
        for (int i = 0; i < 61; i++) t.tap("b" + i);
        t.tap("b0");
        SessionTracker.Session s = t.snapshot(1_000);
        assertEquals(60, s.taps.size());
        assertEquals(2, s.taps.get(0).count);
        assertEquals("b59", s.taps.get(59).name);
    }

    @Test
    public void pairing_while_the_app_is_open_starts_with_the_page_in_front() {
        SessionTracker t = new SessionTracker(2_000);
        t.setDetailed(true);
        start(t, main, "Main", 0);
        t.screen("home", 100);
        t.screen("cart", 8_000);
        t.tap("pay");
        assertEquals("", pages(t.snapshot(9_000)));
        t.recordingStarted(10_000);
        t.tap("pay");
        assertEquals("cart 2000 1", pages(t.snapshot(12_000)));
        assertEquals("cart>pay 1", taps(t.snapshot(12_000)));
    }

    @Test
    public void nothing_is_recorded_with_the_level_off() {
        tracker.recordingStarted(0);
        start(tracker, main, "Main", 0);
        tracker.screen("home", 100);
        tracker.tap("buy");
        SessionTracker.Session s = tracker.snapshot(1_000);
        assertNull(s.pages);
        assertNull(s.taps);
        assertFalse(Json.session(s).has("pages"));
        assertFalse(Json.session(s).has("taps"));
    }

    // ---- Pairing ----

    @Test
    public void use_counts_from_the_moment_of_pairing() {
        tracker.activityStarted("Main", 1_000_000, 0);
        tracker.activityStarted("Second", 1_010_000, 10_000);
        tracker.activityStopped(10_300);
        tracker.touched(11_000);
        tracker.pairedNow(1_060_000, 60_000);
        tracker.recordingStarted(60_000);
        tracker.touched(61_000);
        tracker.activityStopped(90_000);

        SessionTracker.Session s = tracker.closeIfIdle(100_000);
        assertEquals(1_060_000, s.startedAt);
        assertEquals(1_090_000, s.endedAt);
        assertEquals(30_000, s.foregroundMs);
        assertEquals(1, s.screens); // Second, the one in front
        assertEquals(1, s.touches);
    }

    @Test
    public void pairing_in_the_background_drops_the_session_before_it() {
        tracker.activityStarted("Main", 0, 0);
        tracker.activityStopped(5_000);
        tracker.pairedNow(6_000, 6_000);
        assertNull(tracker.snapshot(6_100));
        assertNull(tracker.closeIfIdle(20_000));

        // Opened again within the gap: a new session all the same.
        assertNull(tracker.activityStarted("Main", 6_500, 6_500));
        SessionTracker.Session s = tracker.snapshot(8_500);
        assertEquals(6_500, s.startedAt);
        assertEquals(2_000, s.foregroundMs);
    }

    @Test
    public void an_install_paired_earlier_keeps_the_use_since_the_process_started() {
        tracker.activityStarted("Main", 0, 0);
        tracker.recordingStarted(700);
        SessionTracker.Session s = tracker.snapshot(5_000);
        assertEquals(0, s.startedAt);
        assertEquals(5_000, s.foregroundMs);
    }
}
