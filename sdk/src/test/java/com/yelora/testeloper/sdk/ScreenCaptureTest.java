package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class ScreenCaptureTest {
    /** Stands in for the JPEG encoder: the size follows quality and area. */
    private static final class Fake implements ScreenCapture.Encoder {
        final int full;
        final List<int[]> tried = new ArrayList<>();

        Fake(int full) {
            this.full = full;
        }

        @Override
        public byte[] encode(int quality, int percent) {
            tried.add(new int[] {quality, percent});
            return new byte[(int) ((long) full * quality / 100 * percent / 100 * percent / 100)];
        }
    }

    @Test
    public void a_picture_that_fits_is_taken_at_the_best_quality() throws Exception {
        Fake fake = new Fake(100);
        assertEquals(70, ScreenCapture.fit(fake, 70).length);
        assertEquals(1, fake.tried.size());
    }

    @Test
    public void quality_goes_down_first_and_then_the_size() throws Exception {
        Fake fake = new Fake(1_000_000);
        byte[] picture = ScreenCapture.fit(fake, ScreenCapture.MAX_BYTES);
        assertTrue(picture.length <= ScreenCapture.MAX_BYTES);
        assertEquals(70, fake.tried.get(0)[0]);
        boolean smaller = false;
        for (int i = 1; i < fake.tried.size(); i++) {
            int[] before = fake.tried.get(i - 1);
            int[] now = fake.tried.get(i);
            assertTrue(now[0] <= before[0] && now[1] <= before[1]);
            assertTrue(now[0] < before[0] || now[1] < before[1]);
            if (now[1] < 100) smaller = true;
            else assertTrue(!smaller);
        }
        assertTrue(smaller);
    }

    @Test
    public void a_picture_that_never_fits_is_none() throws Exception {
        assertNull(ScreenCapture.fit(new Fake(1_000_000), 1_000));
    }

    @Test
    public void a_failed_try_goes_on_with_the_next() throws Exception {
        final int[] calls = {0};
        byte[] picture = ScreenCapture.fit(new ScreenCapture.Encoder() {
            @Override
            public byte[] encode(int quality, int percent) {
                return calls[0]++ == 0 ? null : new byte[5];
            }
        }, 10);
        assertEquals(5, picture.length);
        assertEquals(2, calls[0]);
    }

    @Test
    public void the_longest_edge_is_limited_and_a_small_window_is_not_enlarged() {
        assertEquals(1280, Math.round(2400 * ScreenCapture.scale(1080, 2400)));
        assertEquals(1280, Math.round(2400 * ScreenCapture.scale(2400, 1080)));
        assertEquals(1f, ScreenCapture.scale(720, 1280), 0);
        assertEquals(1f, ScreenCapture.scale(320, 480), 0);
    }

    @Test
    public void a_surface_behind_the_window_is_drawn_below_the_views_over_it() {
        assertEquals(ScreenCapture.BELOW, ScreenCapture.layer(true, false));
        // A see-through layout over a game covers it and leaves the hole.
        assertEquals(ScreenCapture.BELOW, ScreenCapture.layer(true, true));
    }

    @Test
    public void a_surface_whose_hole_was_filled_by_a_covering_view_stays_out() {
        assertEquals(ScreenCapture.HIDDEN, ScreenCapture.layer(false, true));
    }

    @Test
    public void a_surface_without_a_hole_and_a_cover_lies_on_top() {
        assertEquals(ScreenCapture.ABOVE, ScreenCapture.layer(false, false));
    }

    @Test
    public void only_a_view_over_the_whole_surface_covers_it() {
        int[] surface = {0, 100, 1080, 2000};
        assertTrue(ScreenCapture.covers(surface, surface));
        assertTrue(ScreenCapture.covers(new int[] {0, 0, 1080, 2400}, surface));
        assertFalse(ScreenCapture.covers(new int[] {1, 0, 1080, 2400}, surface));
        assertFalse(ScreenCapture.covers(new int[] {0, 101, 1080, 2400}, surface));
        assertFalse(ScreenCapture.covers(new int[] {0, 0, 1079, 2400}, surface));
        assertFalse(ScreenCapture.covers(new int[] {0, 0, 1080, 1999}, surface));
    }
}
