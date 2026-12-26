package com.yelora.testeloper.sdk;

import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * The full stack trace of an error, every cause included. Not Log.getStackTraceString: that one answers with an empty
 * text as soon as an UnknownHostException is among the causes. Pure logic, unit tested.
 */
final class Stacks {
    private Stacks() {
    }

    /** Never throws; an exception class that cannot print itself gives what it printed until then, or its name. */
    static String of(Throwable error) {
        if (error == null) return "";
        StringWriter text = new StringWriter();
        try {
            PrintWriter out = new PrintWriter(text);
            error.printStackTrace(out);
            out.flush();
        } catch (Throwable ignored) {
        }
        try {
            String printed = text.toString();
            return printed.isEmpty() ? error.getClass().getName() : printed;
        } catch (Throwable outOfMemory) {
            return "";
        }
    }
}
