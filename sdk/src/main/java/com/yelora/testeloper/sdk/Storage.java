package com.yelora.testeloper.sdk;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Bounded on-disk queue of sessions, crashes and process exits waiting to be sent. Survives process death and
 * offline days. Oldest entries are dropped first when a kind is full. Pages and taps have a size limit of their own:
 * past it the oldest sessions lose them, but stay queued.
 */
final class EventQueue {
    static final String SESSIONS = "sessions";
    static final String CRASHES = "crashes";
    static final String EXITS = "exits";
    /** Most bytes of JSON all queued pages and taps may take together: the server refuses a report that is too large. */
    static final int MAX_DETAIL_BYTES = 64 * 1024;
    /** Longest stack trace the server takes, in characters. */
    static final int MAX_STACK = 16000;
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
        limitDetails(q.getJSONArray(SESSIONS));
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
            .put("stackTrace", Text.limitMiddle(stack, MAX_STACK, ""))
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

    /** Drops everything: it was recorded before a new pairing. Throws when the file cannot be removed. */
    synchronized void clear() throws IOException {
        if (file.exists() && !file.delete()) throw new IOException("Cannot delete " + file);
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

    private static void limitDetails(JSONArray sessions) throws IOException {
        int[] sizes = new int[sessions.length()];
        int total = 0;
        for (int i = 0; i < sizes.length; i++) {
            sizes[i] = detailBytes(sessions.optJSONObject(i));
            total += sizes[i];
        }
        for (int i = 0; i < sizes.length && total > MAX_DETAIL_BYTES; i++) {
            if (sizes[i] == 0) continue;
            sessions.optJSONObject(i).remove("pages");
            sessions.optJSONObject(i).remove("taps");
            total -= sizes[i];
        }
    }

    /** What pages and taps add to the report, their keys included. */
    static int detailBytes(JSONObject session) throws IOException {
        int bytes = 0;
        for (String key : new String[] {"pages", "taps"}) {
            Object value = session == null ? null : session.opt(key);
            if (value != null) bytes += (",\"" + key + "\":" + value).getBytes("UTF-8").length;
        }
        return bytes;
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
            s = new SessionTracker.Session(Iso.parse(o.getString("startedAt")), Iso.parse(o.getString("endedAt")), o.getLong("foregroundMs"), o.optInt("screens"),
                o.optInt("touches"), Json.pages(o.optJSONArray("pages")), Json.taps(o.optJSONArray("taps")), o.optLong("versionCode"));
        } catch (Exception ignored) {
        }
        //noinspection ResultOfMethodCallIgnored
        file.delete();
        return s;
    }
}

/**
 * The trail as last saved, so an error reported after the app was opened again still shows the steps before it closed.
 */
final class TrailStore {
    private final File file;

    TrailStore(File file) {
        this.file = file;
    }

    synchronized void save(List<Trail.Step> steps) throws IOException, JSONException {
        Disk.writeAtomic(file, Trail.json(steps).toString());
    }

    /** Empty when there is none. A damaged file is deleted. */
    synchronized List<Trail.Step> read() {
        if (!file.exists()) return new ArrayList<>();
        try {
            return Trail.parse(Disk.read(file));
        } catch (Exception damaged) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
            return new ArrayList<>();
        }
    }

    /** Throws when the file cannot be removed. */
    synchronized void clear() throws IOException {
        if (file.exists() && !file.delete()) throw new IOException("Cannot delete " + file);
    }
}

final class Json {
    private Json() {
    }

    static JSONObject session(SessionTracker.Session s) {
        try {
            JSONObject o = new JSONObject()
                .put("startedAt", Iso.format(s.startedAt))
                .put("endedAt", Iso.format(s.endedAt))
                .put("foregroundMs", s.foregroundMs)
                .put("screens", s.screens)
                .put("touches", s.touches);
            // The report's own version is the one installed when it is sent, which may be a later one.
            if (s.versionCode > 0) o.put("versionCode", s.versionCode);
            if (s.pages != null) {
                JSONArray pages = new JSONArray();
                for (SessionTracker.Page p : s.pages) pages.put(new JSONObject().put("name", p.name).put("ms", p.ms).put("visits", p.visits));
                o.put("pages", pages);
            }
            if (s.taps != null) {
                JSONArray taps = new JSONArray();
                // A null page is left out by put().
                for (SessionTracker.Tap t : s.taps) taps.put(new JSONObject().put("page", t.page).put("name", t.name).put("count", t.count));
                o.put("taps", taps);
            }
            return o;
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    static List<SessionTracker.Page> pages(JSONArray a) throws JSONException {
        if (a == null) return null;
        List<SessionTracker.Page> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            out.add(new SessionTracker.Page(o.getString("name"), o.getLong("ms"), o.getInt("visits")));
        }
        return out;
    }

    static List<SessionTracker.Tap> taps(JSONArray a) throws JSONException {
        if (a == null) return null;
        List<SessionTracker.Tap> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            out.add(new SessionTracker.Tap(o.isNull("page") ? null : o.getString("page"), o.getString("name"), o.getInt("count")));
        }
        return out;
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

    /**
     * Like {@link #limit}, but cuts out of the middle: the first two thirds and the last third stay, so a long stack trace
     * keeps its last cause. Never longer than {@code max}.
     */
    static String limitMiddle(String s, int max, String fallback) {
        if (s == null || s.isEmpty()) return fallback;
        if (s.length() <= max) return s;
        int room = max;
        while (true) {
            String marker = "\n... " + (s.length() - room) + " characters left out ...\n";
            int next = max - marker.length();
            if (next <= 0) return s.substring(0, max);
            if (next == room) {
                int head = room * 2 / 3;
                return s.substring(0, head) + marker + s.substring(s.length() - (room - head));
            }
            // Fewer characters stay, so the number in the marker may have grown by a digit.
            room = next;
        }
    }

    static String read(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        return out.toString("UTF-8");
    }
}
