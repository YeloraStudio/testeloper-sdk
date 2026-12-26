package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class TrailTest {
    private static final long NOW = 1_800_000_000_000L;

    private final Trail trail = new Trail();

    /** "kind name@page xcount", one per step. */
    private static String text(List<Trail.Step> steps) {
        StringBuilder out = new StringBuilder();
        for (Trail.Step s : steps) {
            if (out.length() > 0) out.append(", ");
            out.append(s.kind);
            if (s.name != null) out.append(' ').append(s.name);
            if (s.page != null) out.append('@').append(s.page);
            if (s.count > 0) out.append(" x").append(s.count);
        }
        return out.toString();
    }

    private void page(String name, long at) {
        trail.settle(trail.expect(at, name, true), at);
    }

    private void tap(String name, long at) {
        trail.settle(trail.expect(at, name, false), at);
    }

    private static TrailStore store() throws Exception {
        return new TrailStore(new File(Files.createTempDirectory("testeloper").toFile(), "trail.json"));
    }

    @Test
    public void only_the_last_40_steps_stay() {
        for (int i = 0; i < 45; i++) trail.add(i * 1_000L, Trail.SCREEN, "S" + i);
        List<Trail.Step> steps = trail.snapshot();
        assertEquals(40, steps.size());
        assertEquals("S5", steps.get(0).name);
        assertEquals("S44", steps.get(39).name);

        trail.touched(50_000);
        steps = trail.snapshot();
        assertEquals("the touches count as one of them", 40, steps.size());
        assertEquals("S6", steps.get(0).name);
        assertEquals(Trail.TOUCHES, steps.get(39).kind);
    }

    @Test
    public void touches_become_one_step_before_the_next_other_one() {
        trail.add(0, Trail.SCREEN, "Main");
        for (int i = 1; i <= 3; i++) trail.touched(i * 1_000L);
        assertEquals("screen Main, touches x3", text(trail.snapshot()));
        assertEquals("looking changes nothing", "screen Main, touches x3", text(trail.snapshot()));
        trail.touched(4_000);
        trail.add(5_000, Trail.SCREEN, "Second");
        trail.touched(6_000);
        assertEquals("screen Main, touches x4, screen Second, touches x1", text(trail.snapshot()));
        assertEquals(4_000, trail.snapshot().get(1).at);
    }

    @Test
    public void the_same_step_again_at_once_is_one_step() {
        assertTrue(trail.add(0, Trail.SCREEN, "Main"));
        assertFalse(trail.add(499, Trail.SCREEN, "Main"));
        assertTrue("a different name", trail.add(500, Trail.SCREEN, "Second"));
        assertTrue("a different kind", trail.add(501, Trail.BACKGROUND, null));
        assertTrue(trail.add(1_001, Trail.BACKGROUND, null));
        trail.touched(1_010);
        assertTrue("touches in between", trail.add(1_020, Trail.BACKGROUND, null));
        assertEquals("screen Main, screen Second, background, background, touches x1, background", text(trail.snapshot()));
    }

    @Test
    public void a_page_is_a_step_only_when_it_changes_and_taps_carry_it() {
        trail.pageInFront("Main");
        page("Main", 1_000);
        tap("play", 2_000);
        page("menu", 3_000);
        page("menu", 9_000);
        tap("play", 10_000);
        assertEquals("tap play@Main, page menu, tap play@menu", text(trail.snapshot()));
        assertEquals("menu", trail.page());
    }

    @Test
    public void a_tap_is_there_before_the_main_thread_got_to_it() {
        trail.pageInFront("Main");
        Trail.Step menu = trail.expect(1_000, "menu", true);
        Trail.Step play = trail.expect(1_001, "play", false);
        String expected = "page menu, tap play@menu";
        assertEquals(expected, text(trail.snapshot()));
        assertEquals("menu", trail.page());
        assertTrue(trail.settle(menu, 1_005));
        assertEquals(expected, text(trail.snapshot()));
        assertTrue(trail.settle(play, 1_006));
        assertEquals(expected, text(trail.snapshot()));
    }

    @Test
    public void a_step_known_late_goes_where_it_belongs() {
        trail.add(1_000, Trail.SCREEN, "Main");
        trail.touched(2_000);
        trail.addEarlier(3_000, Trail.NETWORK_LOST);
        trail.add(6_000, Trail.SCREEN, "Second");
        trail.touched(7_000);
        trail.addEarlier(5_000, Trail.BACKGROUND);
        assertEquals("screen Main, touches x1, network_lost, background, screen Second, touches x1", text(trail.snapshot()));
    }

    @Test
    public void an_error_does_not_list_itself_but_the_next_one_does() {
        trail.add(0, Trail.FOREGROUND, null);
        String before = text(trail.snapshot());
        trail.error(1_000, "FormatException", false);
        trail.error(2_000, null, true);
        assertEquals("foreground", before);
        assertEquals("foreground, error FormatException, crash unknown", text(trail.snapshot()));
        trail.error(3_000, new String(new char[300]).replace('\0', 'E'), true);
        assertEquals(200, trail.snapshot().get(3).name.length());
    }

    @Test
    public void clear_leaves_nothing_behind() {
        trail.pageInFront("Main");
        trail.add(0, Trail.SCREEN, "Main");
        trail.touched(1_000);
        trail.expect(1_100, "play", false);
        trail.clear();
        assertEquals(0, trail.snapshot().size());
        assertNull(trail.page());
        trail.add(2_000, Trail.FOREGROUND, null);
        assertEquals("foreground", text(trail.snapshot()));
    }

    @Test
    public void steps_come_back_from_disk_as_they_were() throws Exception {
        trail.pageInFront("r\u00e9sum\u00e9");
        trail.add(NOW, Trail.APP_STARTED, null);
        tap("buy", NOW + 1_000);
        trail.error(NOW + 2_000, "com.example.Outer$Inner", false);
        trail.touched(NOW + 3_000);
        TrailStore store = store();
        store.save(trail.snapshot());
        List<Trail.Step> read = store.read();
        assertEquals("app_started, tap buy@r\u00e9sum\u00e9, error com.example.Outer$Inner, touches x1", text(read));
        assertEquals(NOW + 1_000, read.get(1).at);

        JSONObject first = Trail.json(read).getJSONObject(0);
        assertEquals("only what the step has", 2, first.length());
        assertEquals(Iso.format(NOW), first.getString("at"));
        store.clear();
        assertEquals(0, store.read().size());
        store.clear(); // nothing there: no error
    }

    @Test
    public void after_a_restart_only_the_last_30_minutes_stay_before_the_new_steps() {
        trail.add(NOW - Trail.KEEP_MS, Trail.SCREEN, "Old");
        trail.add(NOW - Trail.KEEP_MS + 1, Trail.SCREEN, "Recent");
        trail.error(NOW - 1_000, "E", true);
        trail.add(NOW + 1_000, Trail.SCREEN, "ClockSetBack");
        trail.add(NOW + Trail.KEEP_MS, Trail.SCREEN, "Future");
        Trail next = new Trail();
        next.add(NOW, Trail.APP_STARTED, null);
        next.restore(trail.snapshot(), NOW);
        assertEquals("screen Recent, crash E, screen ClockSetBack, app_started", text(next.snapshot()));
    }

    @Test
    public void a_damaged_file_is_deleted() throws Exception {
        for (String damaged : new String[] {"", "[{\"at\":", "{}", "[1]", "[{\"kind\":\"tap\"}]", "[{\"at\":\"yesterday\",\"kind\":\"tap\"}]"}) {
            File file = new File(Files.createTempDirectory("testeloper").toFile(), "trail.json");
            Files.write(file.toPath(), damaged.getBytes("UTF-8"));
            assertEquals(damaged, 0, new TrailStore(file).read().size());
            assertFalse(damaged, file.exists());
        }
    }

    @Test
    public void a_step_the_api_would_refuse_is_skipped() throws Exception {
        String at = "{\"at\":\"" + Iso.format(NOW) + "\",\"kind\":";
        assertEquals("screen Main", text(Trail.parse("[" + at + "\"dance\"}," + at + "\"touches\"}," + at + "\"tap\",\"name\":\"a@b\"}," + at + "\"screen\",\"name\":\"Main\"}]")));
    }

    @Test
    public void a_trail_stays_within_6_kb() throws Exception {
        trail.pageInFront(new String(new char[40]).replace('\0', 'p'));
        for (int i = 0; i < 40; i++) tap(new String(new char[40]).replace('\0', (char) ('a' + i % 2)), NOW + i * 1_000L);
        JSONArray full = Trail.json(trail.snapshot());
        assertEquals("the longest names still fit", 40, full.length());
        assertTrue(full.toString().getBytes("UTF-8").length <= Trail.MAX_BYTES);

        for (int i = 0; i < 40; i++) trail.error(NOW + 60_000L + i * 1_000L, new String(new char[199]).replace('\0', '\u20ac') + i, false);
        JSONArray cut = Trail.json(trail.snapshot());
        assertTrue(cut.length() > 0 && cut.length() < 40);
        assertTrue(cut.toString().getBytes("UTF-8").length <= Trail.MAX_BYTES);
        assertEquals("the newest stay", Iso.format(NOW + 99_000L), cut.getJSONObject(cut.length() - 1).getString("at"));
    }

    @Test
    public void any_thread_can_read_while_another_adds() throws Exception {
        final AtomicBoolean done = new AtomicBoolean();
        final AtomicReference<Throwable> failed = new AtomicReference<>();
        Thread writer = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    for (int i = 0; i < 20_000; i++) {
                        trail.touched(i);
                        trail.add(i, Trail.SCREEN, "S" + i);
                        if (i % 100 == 0) trail.clear();
                    }
                } catch (Throwable t) {
                    failed.set(t);
                }
                done.set(true);
            }
        });
        writer.start();
        while (!done.get()) {
            List<Trail.Step> steps = trail.snapshot();
            assertTrue(steps.size() <= Trail.MAX_STEPS);
            for (int i = 1; i < steps.size(); i++) assertTrue(steps.get(i - 1).at <= steps.get(i).at);
        }
        writer.join();
        assertNull(failed.get());
        assertEquals(40, trail.snapshot().size());
    }

    @Test
    public void a_short_loss_of_the_connection_is_no_step() {
        Signals.Outage outage = new Signals.Outage();
        assertFalse("the first connection is no change", outage.ended());

        int shortLoss = outage.began();
        assertFalse(outage.ended());
        assertFalse("it was back in time", outage.lasted(shortLoss));

        int loss = outage.began();
        assertFalse("the timer of the one before", outage.lasted(shortLoss));
        assertEquals("still the same loss", loss, outage.began());
        assertTrue(outage.lasted(loss));
        assertFalse("once", outage.lasted(loss));
        assertTrue(outage.ended());
        assertFalse(outage.ended());
    }
}
