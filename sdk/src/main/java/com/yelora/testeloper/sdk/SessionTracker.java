package com.yelora.testeloper.sdk;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Turns activity start/stop callbacks into foreground sessions. Pure logic, unit tested. A session spans from the
 * first started activity to the last stopped one; a quick hop between activities (stop, then start within the gap)
 * stays one session. Single-activity engines (Flutter, Unity, React Native) give one screen per session.
 *
 * <p>A session also carries the number of touches and, at the detailed level, the pages in visit order and the taps on
 * the buttons the app names. The page in front is remembered even while nothing is recorded, so recording can start
 * with it.
 *
 * <p>Durations use a monotonic clock (SystemClock.elapsedRealtime) so changing the phone's time cannot stretch or
 * shrink a session; the wall clock is read once, when the session starts. Main thread only.
 */
final class SessionTracker {
    static final int MAX_PAGES = 60;
    static final int MAX_TAPS = 60;
    /** A page named automatically this recently takes the app's own name instead of becoming a visit of its own. */
    static final long RENAME_MS = 5_000L;

    static final class Session {
        final long startedAt;
        final long endedAt;
        final long foregroundMs;
        final int screens;
        final int touches;
        /** In visit order; null when the detailed level is off. */
        final List<Page> pages;
        /** Null when the detailed level is off. */
        final List<Tap> taps;
        /** The app version it was recorded on; 0 when unknown (stored by an older SDK). */
        final long versionCode;

        Session(long startedAt, long endedAt, long foregroundMs, int screens) {
            this(startedAt, endedAt, foregroundMs, screens, 0, null, null, 0);
        }

        Session(long startedAt, long endedAt, long foregroundMs, int screens, int touches, List<Page> pages, List<Tap> taps, long versionCode) {
            this.startedAt = startedAt;
            this.endedAt = endedAt;
            this.foregroundMs = foregroundMs;
            this.screens = screens;
            this.touches = touches;
            this.pages = pages;
            this.taps = taps;
            this.versionCode = versionCode;
        }
    }

    static final class Page {
        final String name;
        long ms;
        int visits;

        Page(String name, long ms, int visits) {
            this.name = name;
            this.ms = ms;
            this.visits = visits;
        }
    }

    static final class Tap {
        /** Null when no page was known. */
        final String page;
        final String name;
        int count;

        Tap(String page, String name, int count) {
            this.page = page;
            this.name = name;
            this.count = count;
        }
    }

    private final long gapMs;
    private long versionCode;
    private int started;
    private boolean open;
    private long startWall;
    private long startElapsed;
    private long foregroundSince;
    private long foregroundMs;
    private long lastStop;
    private final Set<String> screens = new HashSet<>();
    private String screenInFront;

    private int touches;
    private long lastDownTime = -1;

    private boolean detailed;
    private boolean recording;

    /** The activity in front, and the last name the app gave each activity's page. */
    private WeakReference<Object> front = new WeakReference<>(null);
    private final Map<Object, String> givenNames = new WeakHashMap<>();
    private String page;
    private boolean pageAuto;
    private long pageNamedAt;

    /** Finished visits; the running one is kept apart until it ends, so it can still be renamed. */
    private final List<Page> pages = new ArrayList<>();
    private final List<Tap> taps = new ArrayList<>();
    private String lastVisited;
    private boolean visiting;
    private long visitMs;
    /** Foreground time up to here is already in {@link #visitMs}. */
    private long countedUntil;

    SessionTracker(long gapMs) {
        this.gapMs = gapMs;
    }

    boolean inForeground() {
        return started > 0;
    }

    /** Returns the previous session when this start begins a new one after a pause longer than the gap. */
    Session activityStarted(String screen, long wall, long elapsed) {
        Session finished = null;
        if (started == 0) {
            if (open && elapsed - lastStop > gapMs) finished = close();
            if (!open) {
                open = true;
                startWall = wall;
                startElapsed = elapsed;
            }
            foregroundSince = elapsed;
            countedUntil = elapsed;
        }
        started++;
        screenSeen(screen);
        return finished;
    }

    private void screenSeen(String screen) {
        screenInFront = screen;
        screens.add(screen);
    }

    void activityStopped(long elapsed) {
        if (started == 0) return;
        if (started == 1) {
            countVisit(elapsed);
            foregroundMs += Math.max(0, elapsed - foregroundSince);
            lastStop = elapsed;
        }
        started--;
    }

    /** Closes the open session once the app has been in the background longer than the gap. */
    Session closeIfIdle(long elapsed) {
        return open && started == 0 && elapsed - lastStop > gapMs ? close() : null;
    }

    /** The open session as it would be if the process died now; saved so a kill or power cut loses little. */
    Session snapshot(long elapsed) {
        if (!open) return null;
        long end = started > 0 ? elapsed : lastStop;
        long fg = foregroundMs + (started > 0 ? Math.max(0, elapsed - foregroundSince) : 0);
        return build(end, fg, visitMs + (started > 0 ? Math.max(0, elapsed - countedUntil) : 0));
    }

    // ---- Recording ----

    /** Set once, before the first activity. An update ends the process, so it holds for every session of this one. */
    void setVersionCode(long versionCode) {
        this.versionCode = versionCode;
    }

    /** Set once, before the first activity: whether pages and taps are recorded at all. */
    void setDetailed(boolean detailed) {
        this.detailed = detailed;
    }

    /**
     * A tester was paired just now. Use before this moment belongs to nobody's test: an app in front starts a new
     * session here, with the screen in front; one in the background starts it when it is opened again.
     */
    void pairedNow(long wall, long elapsed) {
        foregroundMs = 0;
        screens.clear();
        clearDetails();
        open = started > 0;
        if (!open) return;
        startWall = wall;
        startElapsed = elapsed;
        foregroundSince = elapsed;
        screens.add(screenInFront);
    }

    /** The install is paired: touches and taps count from now, pages from the one in front. */
    void recordingStarted(long elapsed) {
        clearDetails();
        recording = true;
        countedUntil = elapsed;
        beginVisit(elapsed);
    }

    void recordingStopped() {
        clearDetails();
        recording = false;
    }

    /**
     * A finger went down. The same gesture can arrive through two wrapped callbacks; it is recognised by its down time.
     * Returns whether it counted.
     */
    boolean touched(long downTime) {
        if (!open || downTime == lastDownTime) return false;
        lastDownTime = downTime;
        touches++;
        return true;
    }

    // ---- Pages and taps ----

    /** The page in front, or the last one while in the background; null when the detailed level is off. */
    String page() {
        return page;
    }

    /** An activity started or came back to the front. The page is the name the app last gave it, else {@code autoName}. */
    void activityShown(Object activity, String screen, String autoName, long elapsed) {
        if (started > 0) screenSeen(screen);
        if (!detailed) return;
        if (front.get() != activity) front = new WeakReference<>(activity);
        String given = givenNames.get(activity);
        showPage(given != null ? given : autoName, given == null, false, elapsed);
    }

    /** The app says which page the user is on. */
    void screen(String name, long elapsed) {
        if (!detailed) return;
        Object activity = front.get();
        if (activity != null) givenNames.put(activity, name);
        showPage(name, false, pageAuto && elapsed - pageNamedAt < RENAME_MS, elapsed);
    }

    /** The app says the user pressed a button. */
    void tap(String name) {
        if (!detailed || !recording || !open) return;
        addTap(taps, page, name, 1);
    }

    /** @param rename the page in front only gets a better name; it is not a new visit. */
    private void showPage(String name, boolean auto, boolean rename, long elapsed) {
        if (name.equals(page)) {
            if (!auto) pageAuto = false;
            // Back in a new session: the visit that begins now is named now.
            else if (pageAuto && !visiting) pageNamedAt = elapsed;
        } else {
            String old = page;
            if (visiting && !rename) endVisit(elapsed);
            page = name;
            pageAuto = auto;
            pageNamedAt = elapsed;
            if (visiting) moveTaps(old, name);
        }
        if (!visiting) beginVisit(elapsed);
    }

    private void beginVisit(long elapsed) {
        if (!detailed || !recording || started == 0 || page == null) return;
        visiting = true;
        visitMs = 0;
        // A call made just before the activity started must not count time from before the foreground.
        countedUntil = Math.max(countedUntil, elapsed);
    }

    private void countVisit(long elapsed) {
        if (!visiting || started == 0) return;
        visitMs += Math.max(0, elapsed - countedUntil);
        countedUntil = Math.max(countedUntil, elapsed);
    }

    private void endVisit(long elapsed) {
        countVisit(elapsed);
        addVisit(pages, visitMs);
        lastVisited = page;
        visiting = false;
        visitMs = 0;
    }

    /** Adds the running visit to {@code list}. The same page twice in a row is one visit. */
    private void addVisit(List<Page> list, long ms) {
        boolean continued = page.equals(lastVisited);
        if (!continued && list.size() < MAX_PAGES) {
            list.add(new Page(page, ms, 1));
            return;
        }
        for (int i = list.size() - 1; i >= 0; i--) {
            Page p = list.get(i);
            if (!p.name.equals(page)) continue;
            p.ms += ms;
            if (!continued) p.visits++;
            return;
        }
    }

    /** The running visit got another name: its taps go with it, unless an earlier visit keeps the old name. */
    private void moveTaps(String from, String to) {
        for (Page p : pages) if (p.name.equals(from)) return;
        List<Tap> before = new ArrayList<>(taps);
        taps.clear();
        for (Tap t : before) addTap(taps, from.equals(t.page) ? to : t.page, t.name, t.count);
    }

    private static void addTap(List<Tap> list, String page, String name, int count) {
        for (Tap t : list) {
            if (t.name.equals(name) && (page == null ? t.page == null : page.equals(t.page))) {
                t.count += count;
                return;
            }
        }
        if (list.size() < MAX_TAPS) list.add(new Tap(page, name, count));
    }

    private void clearDetails() {
        touches = 0;
        pages.clear();
        taps.clear();
        lastVisited = null;
        visiting = false;
        visitMs = 0;
    }

    private Session close() {
        Session s = build(lastStop, foregroundMs, visitMs);
        open = false;
        foregroundMs = 0;
        screens.clear();
        clearDetails();
        return s;
    }

    private Session build(long endElapsed, long fg, long runningVisitMs) {
        List<Page> pagesNow = null;
        List<Tap> tapsNow = null;
        if (detailed) {
            pagesNow = new ArrayList<>();
            for (Page p : pages) pagesNow.add(new Page(p.name, p.ms, p.visits));
            if (visiting) addVisit(pagesNow, runningVisitMs);
            tapsNow = new ArrayList<>();
            for (Tap t : taps) tapsNow.add(new Tap(t.page, t.name, t.count));
        }
        return new Session(startWall, startWall + Math.max(0, endElapsed - startElapsed), fg, screens.size(), touches, pagesNow, tapsNow, versionCode);
    }
}
