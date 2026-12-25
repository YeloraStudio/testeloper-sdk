package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class NamesTest {
    private static final String FORTY = "1234567890123456789012345678901234567890";

    @Test
    public void letters_of_any_language_digits_and_a_few_marks_are_accepted() {
        for (String name : new String[] {"odeme", "\u00d6deme sayfas\u0131", "\u0130\u011e\u00dc\u015e\u00c7\u0131\u011f\u00fc\u015f\u00e7", "shop/cart_2.item-1", "\u8cfc\u5165", "a", FORTY}) {
            assertEquals(name, Names.clean(name));
        }
    }

    @Test
    public void names_are_trimmed_before_they_are_checked() {
        assertEquals("cart", Names.clean("  cart\n"));
        assertEquals(FORTY, Names.clean(" " + FORTY + " "));
    }

    @Test
    public void anything_else_is_refused() {
        for (String name : new String[] {null, "", "   ", FORTY + "1", "someone@example.com", "id=5", "a,b", "a\nb", "caf\u00e9!", "\ud83d\ude00"}) {
            assertNull(name, Names.clean(name));
        }
    }

    @Test
    public void an_activity_is_a_page_named_after_its_class() {
        assertEquals("Main", Names.page("MainActivity"));
        assertEquals("Activity", Names.page("Activity"));
        assertEquals("Checkout", Names.page("Checkout"));
        assertEquals("Shop_Cart", Names.page("Shop$CartActivity"));
        assertEquals(FORTY, Names.page(FORTY + "56Activity"));
        assertEquals("Activity", Names.page(""));
    }
}
