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

public class UploadPartTest {
    private static final int API_LIMIT = 256 * 1024;

    /** Answers 413 to a body over its limit and keeps what it accepted. */
    private static final class Server implements UploadPart.Sender {
        final int limit;
        final List<Integer> codes = new ArrayList<>();
        final List<String> accepted = new ArrayList<>();
        int sessions;
        int code = 200;

        Server(int limit) {
            this.limit = limit;
        }

        @Override
        public int send(UploadPart part) throws Exception {
            // The fields around the lists, as Core writes them.
            String body = new JSONObject().put("firstInstallAt", Iso.format(0)).put("lastUpdatedAt", Iso.format(0)).put("versionCode", 1)
                .put("sdkVersion", "0.0.0").put("playUpdate", new JSONObject().put("available", true).put("versionCode", 2))
                .put("sessions", part.sessions).put("crashes", part.crashes).put("exits", part.exits).toString();
            int answer = body.getBytes("UTF-8").length > limit ? 413 : code;
            codes.add(answer);
            if (answer == 200) {
                sessions += part.sessions.length();
                for (int i = 0; i < part.crashes.length(); i++) accepted.add(part.crashes.getJSONObject(i).getString("message"));
            }
            return answer;
        }
    }

    private static String text(char c, int length) {
        return new String(new char[length]).replace('\0', c);
    }

    private static EventQueue full(char stackCharacter) throws Exception {
        JSONArray sessions = new JSONArray();
        JSONArray crashes = new JSONArray();
        JSONArray exits = new JSONArray();
        for (int i = 0; i < 200; i++) sessions.put(Json.session(new SessionTracker.Session(i * 10_000L, i * 10_000L + 5_000, 5_000, 1)));
        for (int i = 0; i < 20; i++) {
            crashes.put(new JSONObject().put("at", Iso.format(i)).put("exceptionType", "E").put("message", "crash " + i)
                .put("stackTrace", text(stackCharacter, 16_000)).put("fatal", true));
            exits.put(new JSONObject().put("at", Iso.format(i)).put("reason", "anr").put("description", text('x', 500)));
        }
        // Written at once: adding one by one syncs the disk each time.
        File file = new File(Files.createTempDirectory("testeloper").toFile(), "queue.json");
        Files.write(file.toPath(), new JSONObject().put("sessions", sessions).put("crashes", crashes).put("exits", exits).toString().getBytes("UTF-8"));
        return new EventQueue(file, 200, 20, 20);
    }

    @Test
    public void a_queue_full_of_crashes_gets_through_with_its_sessions() throws Exception {
        EventQueue queue = full('x');
        Server server = new Server(API_LIMIT);
        assertEquals(200, UploadPart.sendAll(queue, server));
        assertFalse(server.codes.contains(413));
        assertEquals(200, server.sessions);
        assertEquals(20, server.accepted.size());
        for (int i = 0; i < 20; i++) assertEquals("crash " + i, server.accepted.get(i));
        assertTrue(EventQueue.isEmpty(queue.peek()));
    }

    @Test
    public void twenty_crashes_with_a_full_stack_and_a_full_trail_all_get_through() throws Exception {
        Trail trail = new Trail();
        for (int i = 0; i < Trail.MAX_STEPS; i++) {
            trail.pageInFront(text('p', 40));
            trail.settle(trail.expect(i * 1_000L, text((char) ('a' + i % 2), 40), false), i * 1_000L);
        }
        Crashes.State state = new Crashes.State();
        state.versionCode = 42;
        state.versionName = text('v', 64);
        state.thread = text('t', 100);
        state.page = text('p', 40);
        state.trail = trail.snapshot();
        EventQueue queue = new EventQueue(new File(Files.createTempDirectory("testeloper").toFile(), "queue.json"), 200, 20, 20);
        for (int i = 0; i < 20; i++) queue.addCrash(i, "E", "crash " + i, text('x', 20_000), true, state);
        JSONObject first = queue.peek().getJSONArray("crashes").getJSONObject(0);
        assertEquals(EventQueue.MAX_STACK, first.getString("stackTrace").length());
        assertEquals(Trail.MAX_STEPS, first.getJSONArray("trail").length());

        Server server = new Server(API_LIMIT);
        assertEquals(200, UploadPart.sendAll(queue, server));
        assertFalse(server.codes.contains(413));
        assertTrue(server.codes.size() > 1);
        assertEquals(20, server.accepted.size());
        for (int i = 0; i < 20; i++) assertEquals("crash " + i, server.accepted.get(i));
        assertTrue(EventQueue.isEmpty(queue.peek()));
    }

    @Test
    public void the_limit_is_in_bytes_not_characters() throws Exception {
        EventQueue queue = full('\u20ac'); // three bytes each
        Server server = new Server(API_LIMIT);
        assertEquals(200, UploadPart.sendAll(queue, server));
        assertFalse(server.codes.contains(413));
        assertEquals(200, server.sessions);
        assertEquals(20, server.accepted.size());
    }

    @Test
    public void a_server_with_a_lower_limit_gets_smaller_parts() throws Exception {
        EventQueue queue = full('x');
        Server server = new Server(20 * 1024);
        assertEquals(200, UploadPart.sendAll(queue, server));
        assertTrue(server.codes.contains(413));
        assertEquals(200, server.sessions);
        assertEquals(20, server.accepted.size());
    }

    @Test
    public void an_entry_too_large_even_alone_is_dropped_and_the_sessions_still_arrive() throws Exception {
        EventQueue queue = full('x');
        Server server = new Server(10 * 1024);
        assertEquals(413, UploadPart.sendAll(queue, server));
        assertEquals(200, server.sessions);
        assertEquals(0, server.accepted.size());
        assertTrue(EventQueue.isEmpty(queue.peek()));
    }

    @Test
    public void a_server_that_refuses_every_size_is_asked_a_few_times_and_nothing_is_lost() throws Exception {
        EventQueue queue = full('x');
        Server server = new Server(0);
        assertEquals(413, UploadPart.sendAll(queue, server));
        assertTrue(server.codes.size() < 10);
        assertEquals(200, queue.peek().getJSONArray("sessions").length());
        assertTrue(UploadPart.settled(413)); // no retry timer either
    }

    @Test
    public void a_passing_failure_keeps_the_rest_for_later() throws Exception {
        EventQueue queue = full('x');
        Server server = new Server(API_LIMIT);
        server.code = 503;
        assertEquals(503, UploadPart.sendAll(queue, server));
        assertEquals(1, server.codes.size());
        assertEquals(200, queue.peek().getJSONArray("sessions").length());
        assertEquals(20, queue.peek().getJSONArray("crashes").length());
        assertFalse(UploadPart.settled(503));
    }

    @Test
    public void an_empty_queue_still_sends_one_report() throws Exception {
        EventQueue queue = new EventQueue(new File(Files.createTempDirectory("testeloper").toFile(), "queue.json"), 200, 20, 20);
        Server server = new Server(API_LIMIT);
        assertEquals(200, UploadPart.sendAll(queue, server));
        assertEquals(1, server.codes.size());
    }
}
