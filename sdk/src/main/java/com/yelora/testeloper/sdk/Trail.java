package com.yelora.testeloper.sdk;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The last steps on a paired install, sent only together with an error. Pure logic, unit tested. Any thread may add and
 * read, a crashing one too: the lock is held only to change or copy the list, never while anything is written.
 */
final class Trail {
    static final int MAX_STEPS = 40;
    /** The same step again this soon is the same step. */
    static final long REPEAT_MS = 500L;
    /** After a restart only steps younger than this still explain anything. */
    static final long KEEP_MS = 30 * 60 * 1000L;
    /** Most bytes one trail takes as JSON. 40 steps with the longest ASCII names fit; past it the oldest are left out. */
    static final int MAX_BYTES = 6 * 1024;
    /** Longest exception type, as in the crash itself. */
    private static final int MAX_TYPE = 200;

    static final String APP_STARTED = "app_started";
    static final String FOREGROUND = "foreground";
    static final String BACKGROUND = "background";
    static final String SCREEN = "screen";
    static final String PAGE = "page";
    static final String TAP = "tap";
    static final String TOUCHES = "touches";
    static final String NETWORK_LOST = "network_lost";
    static final String NETWORK_BACK = "network_back";
    static final String LOW_MEMORY = "low_memory";
    static final String ERROR = "error";
    static final String CRASH = "crash";
    private static final Set<String> KINDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        APP_STARTED, FOREGROUND, BACKGROUND, SCREEN, PAGE, TAP, TOUCHES, NETWORK_LOST, NETWORK_BACK, LOW_MEMORY, ERROR, CRASH)));

    static final class Step {
        /** Wall clock, ms. */
        final long at;
        final String kind;
        final String name;
        final String page;
        /** 0 when the step has none. */
        final int count;

        Step(long at, String kind, String name, String page, int count) {
            this.at = at;
            this.kind = kind;
            this.name = name;
            this.page = page;
            this.count = count;
        }

        private boolean same(Step other) {
            return kind.equals(other.kind) && equal(name, other.name) && equal(page, other.page);
        }

        private static boolean equal(String a, String b) {
            return a == null ? b == null : a.equals(b);
        }
    }

    private final Object lock = new Object();
    /** Oldest first. */
    private final List<Step> steps = new ArrayList<>();
    /** Pages and taps the app named which the main thread has not handled yet; a crash must not lose them. */
    private final List<Step> named = new ArrayList<>();
    /** Touches since the newest step. */
    private int touches;
    private long touchedAt;
    /** The page in front; null when unknown or without detailed statistics. */
    private String page;

    // ---- Adding ----

    /** False when it only repeats the newest step. */
    boolean add(long at, String kind, String name) {
        synchronized (lock) {
            return append(new Step(at, kind, name, null, 0));
        }
    }

    /** A handled error, or one the app died of. */
    boolean error(long at, String type, boolean fatal) {
        return add(at, fatal ? CRASH : ERROR, Text.limit(type, MAX_TYPE, "unknown"));
    }

    /** A step known only some time after it happened: it goes where it belongs. */
    void addEarlier(long at, String kind) {
        synchronized (lock) {
            if (touches > 0 && touchedAt <= at) flushTouches();
            int i = steps.size();
            while (i > 0 && steps.get(i - 1).at > at) i--;
            steps.add(i, new Step(at, kind, null, null, 0));
            trim(steps);
        }
    }

    /** Only counted: it becomes a step together with the next other one. */
    void touched(long at) {
        synchronized (lock) {
            touches++;
            touchedAt = at;
        }
    }

    // ---- Pages and taps ----

    void pageInFront(String name) {
        synchronized (lock) {
            page = name;
        }
    }

    /**
     * The app named a page or a button. The main thread handles it a moment later with {@link #settle}, in order with the
     * activities; until then a snapshot shows it as the newest step.
     */
    Step expect(long at, String name, boolean isPage) {
        Step call = new Step(at, isPage ? PAGE : TAP, name, null, 0);
        synchronized (lock) {
            named.add(call);
            trim(named);
        }
        return call;
    }

    /** False when nothing was added: the page was in front already, or the tap repeats the newest step. */
    boolean settle(Step call, long at) {
        synchronized (lock) {
            named.remove(call);
            Step step = resolve(call, at, page);
            if (PAGE.equals(call.kind)) page = call.name;
            return step != null && append(step);
        }
    }

    /** The step a call stands for with {@code page} in front; null for a page that is in front already. */
    private static Step resolve(Step call, long at, String page) {
        if (TAP.equals(call.kind)) return new Step(at, TAP, call.name, page, 0);
        return call.name.equals(page) ? null : new Step(at, PAGE, call.name, null, 0);
    }

    // ---- Reading ----

    /** The steps so far, oldest first, the touches since the last one included. Changes nothing. */
    List<Step> snapshot() {
        synchronized (lock) {
            List<Step> out = new ArrayList<>(steps);
            if (touches > 0) out.add(new Step(touchedAt, TOUCHES, null, null, touches));
            String front = page;
            for (Step call : named) {
                Step step = resolve(call, call.at, front);
                if (step != null) out.add(step);
                if (PAGE.equals(call.kind)) front = call.name;
            }
            trim(out);
            return out;
        }
    }

    /** The page in front, counting the ones the main thread has not handled yet. */
    String page() {
        synchronized (lock) {
            for (int i = named.size() - 1; i >= 0; i--) if (PAGE.equals(named.get(i).kind)) return named.get(i).name;
            return page;
        }
    }

    void clear() {
        synchronized (lock) {
            steps.clear();
            named.clear();
            touches = 0;
            page = null;
        }
    }

    /** Puts what an earlier process saved before the steps of this one, without the ones too old by {@code now}. */
    void restore(List<Step> saved, long now) {
        synchronized (lock) {
            List<Step> kept = new ArrayList<>();
            // Either way: the phone's clock may have been set back a little since.
            for (Step s : saved) if (Math.abs(now - s.at) < KEEP_MS) kept.add(s);
            steps.addAll(0, kept);
            trim(steps);
        }
    }

    // ---- With the lock ----

    private boolean append(Step step) {
        if (touches > 0) {
            flushTouches();
        } else if (!steps.isEmpty()) {
            Step last = steps.get(steps.size() - 1);
            if (step.same(last) && Math.abs(step.at - last.at) < REPEAT_MS) return false;
        }
        steps.add(step);
        trim(steps);
        return true;
    }

    private void flushTouches() {
        steps.add(new Step(touchedAt, TOUCHES, null, null, touches));
        touches = 0;
    }

    private static void trim(List<Step> list) {
        while (list.size() > MAX_STEPS) list.remove(0);
    }

    // ---- JSON ----

    static JSONArray json(List<Step> steps) throws JSONException {
        List<JSONObject> newestFirst = new ArrayList<>();
        int bytes = 2;
        for (int i = steps.size() - 1; i >= 0; i--) {
            Step s = steps.get(i);
            // A null name or page is left out by put().
            JSONObject o = new JSONObject().put("at", Iso.format(s.at)).put("kind", s.kind).put("name", s.name).put("page", s.page);
            if (s.count > 0) o.put("count", s.count);
            bytes += o.toString().getBytes(StandardCharsets.UTF_8).length + 1;
            if (bytes > MAX_BYTES) break;
            newestFirst.add(o);
        }
        JSONArray out = new JSONArray();
        for (int i = newestFirst.size() - 1; i >= 0; i--) out.put(newestFirst.get(i));
        return out;
    }

    /** Throws when it is not a trail. A step that breaks the rules of the API is skipped: it would cost the whole report. */
    static List<Step> parse(String text) throws Exception {
        JSONArray a = new JSONArray(text);
        List<Step> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            long at = Iso.parse(o.getString("at"));
            String kind = o.getString("kind");
            String name = o.isNull("name") ? null : o.getString("name");
            int count = o.optInt("count");
            if (!KINDS.contains(kind) || TOUCHES.equals(kind) != (count > 0)) continue;
            if (ERROR.equals(kind) || CRASH.equals(kind)) name = Text.limit(name, MAX_TYPE, "unknown");
            else if (name != null && Names.clean(name) == null) continue;
            out.add(new Step(at, kind, name, o.isNull("page") ? null : Names.clean(o.getString("page")), count));
        }
        trim(out);
        return out;
    }
}
