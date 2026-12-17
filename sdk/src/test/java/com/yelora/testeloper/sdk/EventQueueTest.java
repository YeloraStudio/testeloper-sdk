package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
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
}
