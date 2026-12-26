package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class EventQueueTest {
    private File file() throws Exception {
        File dir = Files.createTempDirectory("testeloper").toFile();
        return new File(dir, "queue.json");
    }

    @Test
    public void entries_survive_a_new_queue_and_go_only_when_acknowledged() throws Exception {
        File file = file();
        EventQueue queue = new EventQueue(file, 200, 20, 20);
        queue.addSession(new SessionTracker.Session(1_000, 61_000, 60_000, 2));
        queue.addCrash(2_000, "java.lang.IllegalStateException", "boom", "at x.y()", true);
        queue.addExit(3_000, "anr", "Input dispatching timed out");

        JSONObject q = new EventQueue(file, 200, 20, 20).peek();
        assertEquals(1, q.getJSONArray("sessions").length());
        assertEquals("1970-01-01T00:00:01.000Z", q.getJSONArray("sessions").getJSONObject(0).getString("startedAt"));
        assertEquals("boom", q.getJSONArray("crashes").getJSONObject(0).getString("message"));
        assertEquals("anr", q.getJSONArray("exits").getJSONObject(0).getString("reason"));

        // A session that arrived while uploading stays queued.
        queue.addSession(new SessionTracker.Session(100_000, 101_000, 1_000, 1));
        queue.acknowledge(1, 1, 1);
        JSONObject left = queue.peek();
        assertEquals(1, left.getJSONArray("sessions").length());
        assertEquals(100_000, Iso.parse(left.getJSONArray("sessions").getJSONObject(0).getString("startedAt")));
        assertEquals(0, left.getJSONArray("crashes").length());
    }

    @Test
    public void a_full_kind_drops_its_oldest_and_long_text_is_cut_to_what_the_api_takes() throws Exception {
        EventQueue queue = new EventQueue(file(), 2, 20, 20);
        for (int i = 0; i < 3; i++) queue.addSession(new SessionTracker.Session(i * 1_000L, i * 1_000L + 10, 10, 1));
        assertEquals(1_000, Iso.parse(queue.peek().getJSONArray("sessions").getJSONObject(0).getString("startedAt")));

        StringBuilder huge = new StringBuilder();
        for (int i = 0; i < 20_000; i++) huge.append('x');
        queue.addCrash(1, null, huge.toString(), huge.toString(), false);
        JSONObject crash = queue.peek().getJSONArray("crashes").getJSONObject(0);
        assertEquals("unknown", crash.getString("exceptionType"));
        assertEquals(1_000, crash.getString("message").length());
        assertEquals(16_000, crash.getString("stackTrace").length());
    }

    @Test
    public void every_error_says_whether_the_app_died_of_it() throws Exception {
        EventQueue queue = new EventQueue(file(), 200, 20, 20);
        queue.addCrash(1_000, "java.lang.IllegalStateException", "uncaught", "at a.b()", true);
        queue.addCrash(2_000, "FormatException", "handled", "at c.d()", false);

        JSONObject crash = queue.peek().getJSONArray("crashes").getJSONObject(0);
        JSONObject handled = queue.peek().getJSONArray("crashes").getJSONObject(1);
        // Sent as a JSON boolean, never left out: a missing flag means a crash to the server (older SDKs).
        assertEquals(Boolean.TRUE, crash.get("fatal"));
        assertEquals(Boolean.FALSE, handled.get("fatal"));
        assertFalse(handled.getBoolean("fatal"));
        assertEquals("1970-01-01T00:00:02.000Z", handled.getString("at"));
        assertEquals("FormatException", handled.getString("exceptionType"));
    }

    @Test
    public void an_error_carries_how_the_app_stood_at_that_moment() throws Exception {
        Crashes.State state = new Crashes.State();
        state.memory(true, 300L * 1024 * 1024 + 5);
        state.foreground = true;
        state.sinceStart(10_000, 52_500);
        EventQueue queue = new EventQueue(file(), 200, 20, 20);
        queue.addCrash(1_000, "java.lang.OutOfMemoryError", "oom", "at a.b()", true, state);

        JSONObject crash = queue.peek().getJSONArray("crashes").getJSONObject(0);
        assertEquals(Boolean.TRUE, crash.get("lowMemory"));
        assertEquals(300, crash.getLong("availableMemoryMb"));
        assertEquals(Boolean.TRUE, crash.get("foreground"));
        assertEquals(42_500, crash.getLong("msSinceStart"));
    }

    @Test
    public void an_error_carries_its_version_thread_page_and_steps_cut_to_what_the_api_takes() throws Exception {
        Trail trail = new Trail();
        trail.add(500, Trail.SCREEN, "Main");
        Crashes.State state = new Crashes.State();
        state.versionCode = 42;
        state.versionName = text('v', 80);
        state.thread = text('t', 150);
        state.page = "menu";
        state.trail = trail.snapshot();
        EventQueue queue = new EventQueue(file(), 200, 20, 20);
        queue.addCrash(1_000, "E", "m", null, true, state);

        JSONObject crash = queue.peek().getJSONArray("crashes").getJSONObject(0);
        assertEquals(42, crash.getLong("versionCode"));
        assertEquals(text('v', 64), crash.getString("versionName"));
        assertEquals(text('t', 100), crash.getString("thread"));
        assertEquals("menu", crash.getString("page"));
        assertEquals(1, crash.getJSONArray("trail").length());
        JSONObject step = crash.getJSONArray("trail").getJSONObject(0);
        assertEquals("1970-01-01T00:00:00.500Z", step.getString("at"));
        assertEquals("screen", step.getString("kind"));
        assertEquals("Main", step.getString("name"));
    }

    @Test
    public void an_unknown_version_and_an_empty_trail_are_left_out() throws Exception {
        Crashes.State state = new Crashes.State();
        state.versionName = " ";
        state.trail = new Trail().snapshot();
        EventQueue queue = new EventQueue(file(), 200, 20, 20);
        queue.addCrash(1_000, "E", "m", null, true, state);
        assertEquals(5, queue.peek().getJSONArray("crashes").getJSONObject(0).length());
    }

    @Test
    public void a_long_stack_trace_keeps_its_beginning_and_its_last_cause() throws Exception {
        String stack = "java.lang.IllegalStateException: top\n" + text('x', 30_000) + "\nCaused by: java.net.UnknownHostException: api";
        EventQueue queue = new EventQueue(file(), 200, 20, 20);
        queue.addCrash(1_000, "E", "m", stack, true);
        String kept = queue.peek().getJSONArray("crashes").getJSONObject(0).getString("stackTrace");
        assertEquals(EventQueue.MAX_STACK, kept.length());
        assertTrue(kept.startsWith("java.lang.IllegalStateException: top\n"));
        assertTrue(kept.endsWith("Caused by: java.net.UnknownHostException: api"));
    }

    @Test
    public void text_is_cut_in_the_middle_only_when_too_long_and_never_above_the_limit() {
        assertEquals("none", Text.limitMiddle(null, 100, "none"));
        assertEquals("none", Text.limitMiddle("", 100, "none"));
        assertEquals("short", Text.limitMiddle("short", 100, "none"));
        assertEquals(text('a', 100), Text.limitMiddle(text('a', 100), 100, "none"));

        // Around the lengths where the number of characters left out gets another digit.
        for (int length = 101; length < 1_300; length++) {
            String cut = Text.limitMiddle(text('a', length), 100, "none");
            assertTrue(cut.length() <= 100);
            String[] lines = cut.split("\n");
            assertEquals(3, lines.length);
            assertEquals("... " + (length - lines[0].length() - lines[2].length()) + " characters left out ...", lines[1]);
            assertTrue(Math.abs(lines[0].length() - 2 * lines[2].length()) <= 2);
        }
        assertEquals("a limit too small for the note", "aaaaa", Text.limitMiddle(text('a', 50), 5, "none"));
    }

    private static String text(char c, int length) {
        return new String(new char[length]).replace('\0', c);
    }

    @Test
    public void what_could_not_be_read_is_left_out() throws Exception {
        Crashes.State state = new Crashes.State();
        state.foreground = false;
        state.sinceStart(0, 52_500); // the SDK never started in this process
        EventQueue queue = new EventQueue(file(), 200, 20, 20);
        queue.addCrash(1_000, "E", "handled", null, false, state);
        queue.addCrash(2_000, "E", "no state", null, false, null);
        queue.addCrash(3_000, "E", "older call", null, false);

        JSONObject partial = queue.peek().getJSONArray("crashes").getJSONObject(0);
        assertEquals(Boolean.FALSE, partial.get("foreground"));
        assertFalse(partial.has("lowMemory"));
        assertFalse(partial.has("availableMemoryMb"));
        assertFalse(partial.has("msSinceStart"));
        for (int i = 1; i < 3; i++) {
            JSONObject bare = queue.peek().getJSONArray("crashes").getJSONObject(i);
            assertEquals(5, bare.length()); // at, exceptionType, message, stackTrace, fatal
            assertFalse(bare.has("foreground"));
        }
    }

    @Test
    public void crashes_queued_by_an_older_sdk_are_still_sent() throws Exception {
        File file = file();
        Files.write(file.toPath(), ("{\"sessions\":[],\"exits\":[],\"crashes\":[{\"at\":\"1970-01-01T00:00:01.000Z\","
            + "\"exceptionType\":\"E\",\"message\":\"old\",\"stackTrace\":\"\",\"fatal\":true}]}").getBytes("UTF-8"));
        EventQueue queue = new EventQueue(file, 200, 20, 20);
        Crashes.State state = new Crashes.State();
        state.foreground = true;
        queue.addCrash(2_000, "E", "new", null, true, state);

        JSONObject q = queue.peek();
        assertEquals(2, q.getJSONArray("crashes").length());
        assertEquals("old", q.getJSONArray("crashes").getJSONObject(0).getString("message"));
        assertFalse(q.getJSONArray("crashes").getJSONObject(0).has("foreground"));
        assertTrue(q.getJSONArray("crashes").getJSONObject(1).getBoolean("foreground"));
    }

    @Test
    public void the_time_since_start_needs_a_start_and_a_clock_that_moved_forward() {
        Crashes.State state = new Crashes.State();
        state.sinceStart(5_000, 5_000);
        assertEquals(Long.valueOf(0), state.msSinceStart);
        state.sinceStart(5_000, 4_000);
        assertEquals(null, state.msSinceStart);
        state.memory(false, -1);
        assertEquals(Boolean.FALSE, state.lowMemory);
        assertEquals(null, state.availableMemoryMb);
    }

    @Test
    public void nothing_queued_before_a_new_pairing_is_left_to_send() throws Exception {
        File file = file();
        EventQueue queue = new EventQueue(file, 200, 20, 20);
        queue.clear(); // nothing queued yet: no error
        queue.addSession(new SessionTracker.Session(1_000, 2_000, 1_000, 1));
        queue.addCrash(1_500, "E", "before", null, true);
        queue.addExit(1_600, "anr", null);
        queue.clear();
        assertTrue(EventQueue.isEmpty(queue.peek()));
        assertTrue(EventQueue.isEmpty(new EventQueue(file, 200, 20, 20).peek()));

        queue.addSession(new SessionTracker.Session(5_000, 6_000, 1_000, 1));
        JSONObject q = queue.peek();
        assertEquals(1, q.getJSONArray("sessions").length());
        assertEquals("1970-01-01T00:00:05.000Z", q.getJSONArray("sessions").getJSONObject(0).getString("startedAt"));
        assertEquals(0, q.getJSONArray("crashes").length());
        assertEquals(0, q.getJSONArray("exits").length());
    }

    @Test
    public void a_damaged_file_starts_over_instead_of_breaking_the_sdk() throws Exception {
        File file = file();
        Files.write(file.toPath(), "{not json".getBytes("UTF-8"));
        EventQueue queue = new EventQueue(file, 200, 20, 20);
        assertTrue(EventQueue.isEmpty(queue.peek()));
        queue.addExit(1, "low_memory", null);
        assertEquals(1, queue.peek().getJSONArray("exits").length());
    }

    @Test
    public void the_open_session_is_taken_once() throws Exception {
        OpenSessionStore store = new OpenSessionStore(file());
        store.save(new SessionTracker.Session(5_000, 9_000, 4_000, 1));
        SessionTracker.Session s = store.take();
        assertEquals(4_000, s.foregroundMs);
        assertEquals(null, store.take());
    }

    private static SessionTracker.Session withDetails(long startedAt, int entries) {
        List<SessionTracker.Page> pages = new ArrayList<>();
        List<SessionTracker.Tap> taps = new ArrayList<>();
        for (int i = 0; i < entries; i++) {
            pages.add(new SessionTracker.Page("r\u00e9sum\u00e9 detail " + i, 1_000 + i, 1 + i));
            taps.add(new SessionTracker.Tap(i == 0 ? null : "r\u00e9sum\u00e9 detail " + i, "caf\u00e9 buy", 1 + i));
        }
        return new SessionTracker.Session(startedAt, startedAt + 9_000, 9_000, 2, 17, pages, taps, 41);
    }

    @Test
    public void a_killed_process_keeps_touches_pages_and_taps() throws Exception {
        File open = file();
        new OpenSessionStore(open).save(withDetails(5_000, 2));
        EventQueue queue = new EventQueue(file(), 200, 20, 20);
        queue.addSession(new OpenSessionStore(open).take());

        JSONObject s = queue.peek().getJSONArray("sessions").getJSONObject(0);
        assertEquals(17, s.getInt("touches"));
        assertEquals(2, s.getJSONArray("pages").length());
        JSONObject page = s.getJSONArray("pages").getJSONObject(1);
        assertEquals("r\u00e9sum\u00e9 detail 1", page.getString("name"));
        assertEquals(1_001, page.getLong("ms"));
        assertEquals(2, page.getInt("visits"));
        assertFalse(s.getJSONArray("taps").getJSONObject(0).has("page"));
        JSONObject tap = s.getJSONArray("taps").getJSONObject(1);
        assertEquals("r\u00e9sum\u00e9 detail 1", tap.getString("page"));
        assertEquals("caf\u00e9 buy", tap.getString("name"));
        assertEquals(2, tap.getInt("count"));
    }

    @Test
    public void a_session_without_details_comes_back_without_them() throws Exception {
        OpenSessionStore store = new OpenSessionStore(file());
        store.save(new SessionTracker.Session(5_000, 9_000, 4_000, 1));
        SessionTracker.Session s = store.take();
        assertEquals(null, s.pages);
        assertEquals(null, s.taps);
    }

    @Test
    public void past_64_kb_the_oldest_sessions_lose_their_details_but_stay() throws Exception {
        EventQueue queue = new EventQueue(file(), 200, 20, 20);
        int each = EventQueue.detailBytes(Json.session(withDetails(0, 60)));
        int fit = EventQueue.MAX_DETAIL_BYTES / each;
        for (int i = 0; i < fit; i++) queue.addSession(withDetails(i * 10_000L, 60));
        assertTrue(queue.peek().getJSONArray("sessions").getJSONObject(0).has("pages"));
        for (int i = fit; i < fit + 2; i++) queue.addSession(withDetails(i * 10_000L, 60));

        JSONArray sessions = queue.peek().getJSONArray("sessions");
        assertEquals(fit + 2, sessions.length());
        int total = 0;
        for (int i = 0; i < sessions.length(); i++) {
            JSONObject s = sessions.getJSONObject(i);
            assertEquals(i >= 2, s.has("pages"));
            assertEquals(i >= 2, s.has("taps"));
            assertEquals(17, s.getInt("touches"));
            total += EventQueue.detailBytes(s);
        }
        assertTrue(total <= EventQueue.MAX_DETAIL_BYTES);
    }

    @Test
    public void a_session_keeps_the_app_version_it_was_recorded_on() throws Exception {
        File open = file();
        SessionTracker before = new SessionTracker(2_000);
        before.setVersionCode(41);
        before.activityStarted("Main", 5_000, 0);
        new OpenSessionStore(open).save(before.snapshot(4_000));

        // The next process runs version 42 and only passes the recovered session on.
        EventQueue queue = new EventQueue(file(), 200, 20, 20);
        queue.addSession(new OpenSessionStore(open).take());
        assertEquals(41, queue.peek().getJSONArray("sessions").getJSONObject(0).getLong("versionCode"));
    }

    @Test
    public void a_session_stored_by_an_older_sdk_is_sent_without_a_version() throws Exception {
        File open = file();
        Files.write(open.toPath(), ("{\"startedAt\":\"1970-01-01T00:00:05.000Z\",\"endedAt\":\"1970-01-01T00:00:09.000Z\","
            + "\"foregroundMs\":4000,\"screens\":1,\"touches\":0}").getBytes("UTF-8"));
        EventQueue queue = new EventQueue(file(), 200, 20, 20);
        queue.addSession(new OpenSessionStore(open).take());
        JSONObject s = queue.peek().getJSONArray("sessions").getJSONObject(0);
        assertEquals(4_000, s.getLong("foregroundMs"));
        assertFalse(s.has("versionCode"));
    }
}
