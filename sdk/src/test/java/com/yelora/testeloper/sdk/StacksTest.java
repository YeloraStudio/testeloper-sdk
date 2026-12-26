package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.PrintWriter;
import java.net.UnknownHostException;
import org.junit.Test;

public class StacksTest {
    @Test
    public void a_trace_with_an_unknown_host_among_its_causes_is_complete() {
        String stack = Stacks.of(new IllegalStateException("no answer", new RuntimeException("call", new UnknownHostException("api.example"))));
        assertTrue(stack.startsWith("java.lang.IllegalStateException: no answer"));
        assertTrue(stack.contains("Caused by: java.lang.RuntimeException: call"));
        assertTrue(stack.contains("Caused by: java.net.UnknownHostException: api.example"));
        assertTrue(stack.contains("StacksTest"));
    }

    @Test
    public void nothing_gives_an_empty_text() {
        assertEquals("", Stacks.of(null));
    }

    @Test
    public void an_exception_that_cannot_print_itself_does_not_get_in_the_way() {
        RuntimeException silent = new RuntimeException() {
            @Override
            public void printStackTrace(PrintWriter out) {
                throw new IllegalStateException("broken");
            }
        };
        assertEquals(silent.getClass().getName(), Stacks.of(silent));
        RuntimeException halfway = new RuntimeException() {
            @Override
            public void printStackTrace(PrintWriter out) {
                out.print("first line");
                out.flush();
                throw new StackOverflowError();
            }
        };
        assertEquals("first line", Stacks.of(halfway));
    }
}
