package com.yelora.testeloper.sdk;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Bounded on-disk queue of sessions, crashes and process exits waiting to be sent. Survives process death and
 * offline days. Oldest entries are dropped first when a kind is full.
 */
final class EventQueue {
    static final String SESSIONS = "sessions";
    static final String CRASHES = "crashes";
    static final String EXITS = "exits";
    private static final String[] KINDS = {SESSIONS, CRASHES, EXITS};

    private final File file;
    private final int maxSessions;
    private final int maxCrashes;
    private final int maxExits;

    EventQueue(File file, int maxSessions, int maxCrashes, int maxExits) {
        this.file = file;
        this.maxSessions = maxSessions;
        this.maxCrashes = maxCrashes;
        this.maxExits = maxExits;
    }

    synchronized void addSession(SessionTracker.Session s) throws IOException, JSONException {
        JSONObject q = read();
        append(q.getJSONArray(SESSIONS), Json.session(s), maxSessions);
        Disk.writeAtomic(file, q.toString());
    }

    /**
     * @param fatal true when the app died of it (a crash), false for an error the app handled and reported. The server
     *              counts only fatal ones as crashes.
     */
    synchronized void addCrash(long at, String type, String message, String stack, boolean fatal) throws IOException, JSONException {
        addCrash(at, type, message, stack, fatal, null);
    }

    /** @param state how the app stood at that moment; may be null, and its unread parts are left out. */
    synchronized void addCrash(long at, String type, String message, String stack, boolean fatal, Crashes.State state) throws IOException, JSONException {
        JSONObject q = read();
        JSONObject crash = new JSONObject()
            .put("at", Iso.format(at))
            .put("exceptionType", Text.limit(type, 200, "unknown"))
            .put("message", Text.limit(message, 1000, ""))
            .put("stackTrace", Text.limit(stack, 16000, ""))
            .put("fatal", fatal);
        if (state != null) state.writeTo(crash);
        append(q.getJSONArray(CRASHES), crash, maxCrashes);
        Disk.writeAtomic(file, q.toString());
    }

    synchronized void addExit(long at, String reason, String description) throws IOException, JSONException {
        JSONObject q = read();
        append(q.getJSONArray(EXITS), new JSONObject()
            .put("at", Iso.format(at))
            .put("reason", Text.limit(reason, 40, "unknown"))
            .put("description", Text.limit(description, 500, "")), maxExits);
        Disk.writeAtomic(file, q.toString());
    }

    /** What is queued now. Remove it with {@link #acknowledge} only after the server accepted it. */
    synchronized JSONObject peek() {
        return read();
    }

    /** Drops the oldest entries that were sent (new ones may have arrived meanwhile, after them). */
    synchronized void acknowledge(int sessions, int crashes, int exits) throws IOException, JSONException {
        JSONObject q = read();
        q.put(SESSIONS, drop(q.getJSONArray(SESSIONS), sessions));
        q.put(CRASHES, drop(q.getJSONArray(CRASHES), crashes));
        q.put(EXITS, drop(q.getJSONArray(EXITS), exits));
        Disk.writeAtomic(file, q.toString());
    }

    static boolean isEmpty(JSONObject q) {
        for (String kind : KINDS) if (q.optJSONArray(kind) != null && q.optJSONArray(kind).length() > 0) return false;
        return true;
    }

    private JSONObject read() {
        try {
            if (file.exists()) {
                JSONObject q = new JSONObject(Disk.read(file));
                for (String kind : KINDS) if (!q.has(kind)) q.put(kind, new JSONArray());
                return q;
            }
        } catch (Exception ignored) {
            // A damaged queue is worth less than a working SDK: start over.
        }
        return empty();
    }

    private static JSONObject empty() {
        JSONObject q = new JSONObject();
        try {
            for (String kind : KINDS) q.put(kind, new JSONArray());
        } catch (JSONException ignored) {
        }
        return q;
    }

    private static void append(JSONArray a, JSONObject item, int max) {
        a.put(item);
        while (a.length() > max) a.remove(0);
    }

    private static JSONArray drop(JSONArray a, int count) throws JSONException {
        JSONArray out = new JSONArray();
        for (int i = count; i < a.length(); i++) out.put(a.get(i));
        return out;
    }
}

/**
 * The session still open, saved while the app runs. If the process dies before the session closes normally (swiped
 * away, force-stopped, crash, power cut), the next start recovers it. The server keeps a session once, so one saved
 * here and also sent normally is not counted twice.
 */
final class OpenSessionStore {
    private final File file;

    OpenSessionStore(File file) {
        this.file = file;
    }

    synchronized void save(SessionTracker.Session s) throws IOException {
        Disk.writeAtomic(file, Json.session(s).toString());
    }

    synchronized void clear() {
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    synchronized SessionTracker.Session take() {
        if (!file.exists()) return null;
        SessionTracker.Session s = null;
        try {
            JSONObject o = new JSONObject(Disk.read(file));
            s = new SessionTracker.Session(Iso.parse(o.getString("startedAt")), Iso.parse(o.getString("endedAt")), o.getLong("foregroundMs"), o.optInt("screens"));
        } catch (Exception ignored) {
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
        return s;
    }
}

final class Json {
    private Json() {
    }

    static JSONObject session(SessionTracker.Session s) {
        try {
            return new JSONObject()
                .put("startedAt", Iso.format(s.startedAt))
                .put("endedAt", Iso.format(s.endedAt))
                .put("foregroundMs", s.foregroundMs)
                .put("screens", s.screens)
                .put("touches", 0);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }
}

final class Disk {
    private Disk() {
    }

    /**
     * Write, flush to the storage device, then rename, so neither a crash nor a power cut leaves a broken or missing
     * file. Without the sync, a power cut can drop writes still in the page cache (measured in the experiment).
     */
    static void writeAtomic(File file, String text) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.exists()) throw new IOException("Cannot create " + parent);
        File tmp = new File(file.getPath() + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try {
            out.write(text.getBytes("UTF-8"));
            out.getFD().sync();
        } finally {
            out.close();
        }
        if (!tmp.renameTo(file)) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
            if (!tmp.renameTo(file)) throw new IOException("Cannot replace " + file);
        }
    }

    static String read(File file) throws IOException {
        InputStream in = new FileInputStream(file);
        try {
            return Text.read(in);
        } finally {
            in.close();
        }
    }
}

final class Iso {
    private static final SimpleDateFormat FORMAT = create();

    private Iso() {
    }

    private static SimpleDateFormat create() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f;
    }

    static synchronized String format(long ms) {
        return FORMAT.format(new Date(ms));
    }

    static synchronized long parse(String s) throws ParseException {
        return FORMAT.parse(s).getTime();
    }
}

final class Text {
    private Text() {
    }

    static String limit(String s, int max, String fallback) {
        if (s == null || s.isEmpty()) return fallback;
        return s.length() <= max ? s : s.substring(0, max);
    }

    static String read(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        return out.toString("UTF-8");
    }
}
