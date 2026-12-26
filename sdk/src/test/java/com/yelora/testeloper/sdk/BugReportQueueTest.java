package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.yelora.testeloper.sdk.BugReportQueue.Next;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;

public class BugReportQueueTest {
    private File dir;
    private BugReportQueue queue;

    @Before
    public void setUp() throws Exception {
        // Not there yet, as on a phone before the first report.
        dir = new File(Files.createTempDirectory("testeloper").toFile(), "reports");
        queue = new BugReportQueue(dir);
    }

    private static JSONObject report(String id, long at) throws Exception {
        return new JSONObject().put("clientId", id).put("at", Iso.format(at)).put("text", "text of " + id);
    }

    @Test
    public void reports_survive_a_new_queue_and_come_oldest_first() throws Exception {
        assertEquals(Collections.<String>emptyList(), queue.ids());
        queue.add(report("a", 3_000));
        queue.add(report("c", 1_000));
        queue.add(report("b", 2_000));
        BugReportQueue again = new BugReportQueue(dir);
        assertEquals(Arrays.asList("c", "b", "a"), again.ids());
        assertEquals("text of b", again.get("b").getString("text"));
    }

    @Test
    public void a_full_queue_drops_its_oldest() throws Exception {
        for (int i = 1; i <= 7; i++) queue.add(report("r" + i, i * 1_000));
        assertEquals(Arrays.asList("r3", "r4", "r5", "r6", "r7"), queue.ids());
    }

    @Test
    public void the_same_report_is_kept_once() throws Exception {
        queue.add(report("a", 1_000));
        queue.add(report("a", 1_000));
        assertEquals(Collections.singletonList("a"), queue.ids());
    }

    @Test
    public void damaged_files_are_deleted_and_the_others_stay() throws Exception {
        queue.add(report("good", 1_000));
        write("broken.json", "{not json");
        write("other.json", report("another", 1_000).toString());
        write("undated.json", "{\"clientId\":\"undated\"}");
        write("half.json.tmp", "{");
        assertEquals(Collections.singletonList("good"), queue.ids());
        assertEquals(1, dir.list().length);
        assertNull(queue.get("broken"));
    }

    private void write(String name, String text) throws Exception {
        Files.write(new File(dir, name).toPath(), text.getBytes("UTF-8"));
    }

    @Test
    public void one_report_is_removed_and_the_rest_stays() throws Exception {
        queue.add(report("a", 1_000));
        queue.add(report("b", 2_000));
        queue.remove("a");
        queue.remove("never there");
        assertEquals(Collections.singletonList("b"), queue.ids());
        assertNull(queue.get("a"));
    }

    @Test
    public void clearing_leaves_nothing() throws Exception {
        queue.clear(); // no folder yet: no error
        queue.add(report("a", 1_000));
        queue.add(report("b", 2_000));
        queue.clear();
        assertEquals(0, dir.list().length);
        queue.add(report("c", 3_000));
        assertEquals(Collections.singletonList("c"), queue.ids());
    }

    // ---- Text ----

    @Test
    public void a_text_counts_without_the_white_space_around_it() {
        assertEquals("a  b", BugReportQueue.clean(" \n\u00a0a  b\t "));
        assertEquals("", BugReportQueue.clean(" \n "));
        assertEquals("", BugReportQueue.clean(null));
        assertFalse(BugReportQueue.longEnough(" ab \n"));
        assertTrue(BugReportQueue.longEnough(" abc "));
    }

    // ---- Answers ----

    @Test
    public void each_answer_says_what_happens_to_the_report() {
        assertEquals(Next.DONE, BugReportQueue.after(200, ""));
        assertEquals(Next.DONE, BugReportQueue.after(201, null));
        assertEquals(Next.REVOKED, BugReportQueue.after(401, "sdk_token_invalid"));
        assertEquals(Next.DROP, BugReportQueue.after(400, ""));
        assertEquals(Next.DROP, BugReportQueue.after(409, "bug_report_limit_reached"));
        assertEquals(Next.DROP, BugReportQueue.after(413, null));
        assertEquals(Next.DROP, BugReportQueue.after(404, "participation_not_found"));
    }

    @Test
    public void a_server_that_does_not_know_the_address_is_asked_again_only_after_a_restart() {
        assertEquals(Next.NEXT_START, BugReportQueue.after(404, null));
        assertEquals(Next.NEXT_START, BugReportQueue.after(404, ""));
    }

    @Test
    public void any_other_answer_keeps_the_report_for_the_next_try() {
        for (int code : new int[] {-1, 302, 403, 405, 408, 429, 500, 502, 503}) {
            assertEquals(Next.RETRY, BugReportQueue.after(code, "x"));
        }
    }
}
