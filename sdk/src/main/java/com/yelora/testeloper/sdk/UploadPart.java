package com.yelora.testeloper.sdk;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * What one upload carries of the queue. A full queue can be larger than the body the API takes (256 KB), so it leaves in
 * parts, oldest first, with the sessions in the first one. Pure logic, unit tested.
 */
final class UploadPart {
    /** Room for the queued entries; the rest of the API's limit is spare for the fields around them. */
    static final int MAX_BYTES = 200 * 1024;

    /** A body this small is never really too large: a 413 for it is about something else. */
    private static final int SMALL_BYTES = 4 * 1024;

    interface Sender {
        /** The HTTP status the server answered with. */
        int send(UploadPart part) throws Exception;
    }

    final JSONArray sessions = new JSONArray();
    final JSONArray exits = new JSONArray();
    final JSONArray crashes = new JSONArray();
    private int bytes;

    private UploadPart() {
    }

    /** The oldest entries that fit in {@code maxBytes}, and at least one when anything is queued. */
    static UploadPart next(JSONObject queue, int maxBytes) throws Exception {
        UploadPart part = new UploadPart();
        part.fill(part.sessions, queue.getJSONArray(EventQueue.SESSIONS), maxBytes);
        part.fill(part.exits, queue.getJSONArray(EventQueue.EXITS), maxBytes);
        part.fill(part.crashes, queue.getJSONArray(EventQueue.CRASHES), maxBytes);
        return part;
    }

    private void fill(JSONArray to, JSONArray from, int maxBytes) throws Exception {
        for (int i = 0; i < from.length(); i++) {
            int size = from.get(i).toString().getBytes("UTF-8").length + 1;
            if (count() > 0 && bytes + size > maxBytes) return;
            to.put(from.get(i));
            bytes += size;
        }
    }

    int count() {
        return sessions.length() + exits.length() + crashes.length();
    }

    /**
     * Sends the queue part by part; with nothing queued, one empty part. Each part leaves the queue once the server took
     * it or refused it as malformed (400): that will not get better. A part refused as too large (413) is made smaller,
     * and a large entry refused even alone is dropped, so it cannot hold up what comes after it. Any other answer stops
     * here and keeps the rest, as does a 413 for a small part. Returns the last status.
     */
    static int sendAll(EventQueue queue, Sender sender) throws Exception {
        int maxBytes = MAX_BYTES;
        while (true) {
            UploadPart part = next(queue.peek(), maxBytes);
            int code = sender.send(part);
            if (code == 413 && part.bytes < SMALL_BYTES) return code;
            if (code == 413 && part.count() > 1) {
                maxBytes = part.bytes / 2;
                continue;
            }
            if (!settled(code)) return code;
            if (part.count() > 0) queue.acknowledge(part.sessions.length(), part.crashes.length(), part.exits.length());
            if (part.count() == 0 || EventQueue.isEmpty(queue.peek())) return code;
        }
    }

    /** Whether trying again soon would be pointless. The next report still carries what stayed queued. */
    static boolean settled(int code) {
        return code >= 200 && code < 300 || code == 400 || code == 413;
    }
}
