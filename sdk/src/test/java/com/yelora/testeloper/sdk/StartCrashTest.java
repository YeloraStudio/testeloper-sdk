package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.json.JSONObject;
import org.junit.Test;

public class StartCrashTest {
    private static final long NOW = 1_800_000_000_000L;

    @Test
    public void reportedOncePerVersion() {
        assertTrue(StartCrash.due(28, -1, 0, NOW));
        assertFalse(StartCrash.due(28, 28, 0, NOW));
        assertTrue("a new version that crashes is news", StartCrash.due(29, 28, 0, NOW));
    }

    @Test
    public void aRefusedReportWaits() {
        assertFalse(StartCrash.due(28, -1, NOW - 60_000, NOW));
        assertTrue(StartCrash.due(28, -1, NOW - StartCrash.REFUSED_RETRY_MS, NOW));
        assertTrue("a clock set back does not block it for good", StartCrash.due(28, -1, NOW + 60_000, NOW));
    }

    @Test
    public void theRequestCarriesTheCrashAndItsProof() throws Exception {
        JSONObject record = new JSONObject(StartCrash.record(28, new IllegalStateException("no database"), "at a.b.C").toString());
        JSONObject body = StartCrash.body(record, 28, "com.example.app", "install-1", Arrays.asList("leaf", "root"));
        assertEquals("java.lang.IllegalStateException", body.getString("exceptionType"));
        assertEquals("no database", body.getString("message"));
        assertEquals("at a.b.C", body.getString("stackTrace"));
        assertEquals(28, body.getLong("appVersionCode"));
        assertEquals(2, body.getJSONArray("attestation").length());
    }

    @Test
    public void aLongTraceKeepsItsLastCause() throws Exception {
        String stack = "java.lang.RuntimeException: start\n" + new String(new char[20_000]).replace('\0', 'x') + "\nCaused by: java.io.IOException: disk";
        String kept = StartCrash.record(28, new RuntimeException(), stack).getString("stackTrace");
        assertEquals(EventQueue.MAX_STACK, kept.length());
        assertTrue(kept.endsWith("Caused by: java.io.IOException: disk"));
    }

    @Test
    public void aCrashWithoutAMessageStillFits() throws Exception {
        JSONObject record = StartCrash.record(28, new RuntimeException(), null);
        assertEquals("", record.getString("message"));
        assertEquals("", record.getString("stackTrace"));
    }

    @Test
    public void aCrashOfAReplacedVersionIsNotBlamedOnTheNewOne() throws Exception {
        JSONObject record = StartCrash.record(28, new RuntimeException("x"), "");
        assertNull(StartCrash.body(record, 29, "com.example.app", "install-1", Arrays.asList("leaf")));
    }
}
