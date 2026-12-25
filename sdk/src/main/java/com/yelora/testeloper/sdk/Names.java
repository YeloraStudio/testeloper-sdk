package com.yelora.testeloper.sdk;

/**
 * The rule for page and button names, shared with the platform: 1 to 40 characters, each a letter of any language, a
 * digit, a space or one of {@code _ . - /}. Pure logic, unit tested.
 */
final class Names {
    static final int MAX = 40;
    private static final String SUFFIX = "Activity";

    private Names() {
    }

    /** The trimmed name, or null when it breaks the rule. */
    static String clean(String name) {
        if (name == null) return null;
        String s = name.trim();
        if (s.isEmpty() || s.length() > MAX) return null;
        for (int i = 0; i < s.length(); i++) if (!allowed(s.charAt(i))) return null;
        return s;
    }

    /** The page name of an activity nobody named: its simple class name without a trailing "Activity", made to fit the rule. */
    static String page(String simpleClassName) {
        String s = simpleClassName == null || simpleClassName.isEmpty() ? SUFFIX : simpleClassName;
        if (s.endsWith(SUFFIX) && s.length() > SUFFIX.length()) s = s.substring(0, s.length() - SUFFIX.length());
        if (s.length() > MAX) s = s.substring(0, MAX);
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) out.append(allowed(s.charAt(i)) ? s.charAt(i) : '_');
        return out.toString();
    }

    private static boolean allowed(char c) {
        return Character.isLetter(c) || Character.isDigit(c) || c == ' ' || c == '_' || c == '.' || c == '-' || c == '/';
    }
}
