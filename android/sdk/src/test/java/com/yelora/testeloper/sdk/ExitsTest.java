package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ExitsTest {
    @Test
    public void reasons_read_by_value_including_ones_newer_than_the_compile_level() {
        assertEquals("anr", Exits.reasonName(6));
        assertEquals("low_memory", Exits.reasonName(3));
        assertEquals("user_requested", Exits.reasonName(10));
        assertEquals("package_updated", Exits.reasonName(16));
        assertEquals("unknown", Exits.reasonName(99));
    }
}
