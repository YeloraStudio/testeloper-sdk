package com.yelora.testeloper.sdk;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import org.json.JSONObject;

/**
 * Bug reports waiting to be sent, one file each, named by the report's {@code clientId}. Apart from {@link EventQueue},
 * because one picture would break the size limit of the events. Also holds the rules for a report's text and for the
 * server's answers. Pure logic, unit tested. Any thread.
 */
final class BugReportQueue {
    static final int MAX = 5;
    /** Characters after {@link #clean}, as the server takes them. */
    static final int MIN_TEXT = 3;
    static final int MAX_TEXT = 2000;
    private static final String SUFFIX = ".json";

    private static final class Entry {
        final String id;
        final long at;

        Entry(String id, long at) {
            this.id = id;
            this.at = at;
        }
    }

    private final File dir;

    BugReportQueue(File dir) {
        this.dir = dir;
    }

    /** Needs {@code clientId} and {@code at}. When full, the oldest goes. */
    synchronized void add(JSONObject report) throws Exception {
        Disk.writeAtomic(file(report.getString("clientId")), report.toString());
        String[] names = dir.list();
        if (names == null || names.length <= MAX) return;
        List<String> ids = ids();
        for (int i = 0; i < ids.size() - MAX; i++) remove(ids.get(i));
    }

    /** Oldest first. A damaged file is deleted, as is one left half written. */
    synchronized List<String> ids() {
        List<Entry> entries = new ArrayList<>();
        File[] files = dir.listFiles();
        if (files != null) {
            for (File file : files) {
                String name = file.getName();
                try {
                    if (!name.endsWith(SUFFIX)) throw new IOException("Not a report");
                    String id = name.substring(0, name.length() - SUFFIX.length());
                    entries.add(new Entry(id, Iso.parse(read(file, id).getString("at"))));
                } catch (Exception damaged) {
                    delete(file);
                }
            }
        }
        Collections.sort(entries, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                return a.at == b.at ? a.id.compareTo(b.id) : a.at < b.at ? -1 : 1;
            }
        });
        List<String> ids = new ArrayList<>();
        for (Entry e : entries) ids.add(e.id);
        return ids;
    }

    /** Null when it is gone or damaged. */
    synchronized JSONObject get(String id) {
        try {
            return read(file(id), id);
        } catch (Exception e) {
            return null;
        }
    }

    synchronized void remove(String id) {
        delete(file(id));
    }

    /** Throws when a file cannot be removed. */
    synchronized void clear() throws IOException {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File file : files) if (!file.delete() && file.exists()) throw new IOException("Cannot delete " + file);
    }

    private static JSONObject read(File file, String id) throws Exception {
        JSONObject report = new JSONObject(Disk.read(file));
        if (!id.equals(report.getString("clientId"))) throw new IOException("Not this report");
        return report;
    }

    private File file(String id) {
        return new File(dir, id + SUFFIX);
    }

    private static void delete(File file) {
        //noinspection ResultOfMethodCallIgnored
        file.delete();
    }

    // ---- Text ----

    /** The text without the white space around it. */
    static String clean(CharSequence text) {
        if (text == null) return "";
        int from = 0;
        int to = text.length();
        while (from < to && blank(text.charAt(from))) from++;
        while (to > from && blank(text.charAt(to - 1))) to--;
        return text.subSequence(from, to).toString();
    }

    /** Whether the text can be sent. */
    static boolean longEnough(CharSequence text) {
        return clean(text).length() >= MIN_TEXT;
    }

    private static boolean blank(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    // ---- Answers ----

    /** What to do with a report after the server answered. */
    enum Next {
        /** Taken: delete it. */
        DONE,
        /** It will never be taken: delete it. */
        DROP,
        /** The platform retired this install. */
        REVOKED,
        /** The server does not know bug reports yet: keep it for the next start of the process. */
        NEXT_START,
        /** Keep it and try again soon. */
        RETRY
    }

    /** @param error the API's error code; null or empty when the answer has none. */
    static Next after(int code, String error) {
        if (code >= 200 && code < 300) return Next.DONE;
        if (code == 401) return Next.REVOKED;
        if (code == 400 || code == 409 || code == 413) return Next.DROP;
        if (code == 404) return error == null || error.isEmpty() ? Next.NEXT_START : Next.DROP;
        return Next.RETRY;
    }
}
