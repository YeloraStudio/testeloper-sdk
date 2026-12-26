package com.yelora.testeloper.sdk;

import android.content.Context;
import android.content.res.Resources;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.util.Properties;

/**
 * The texts of the bug report screen, in the language of the Testeloper app rather than the phone's. They are raw files
 * and not string resources: Google Play delivers only the phone's own languages of an app bundle, and apps may filter
 * languages, so Turkish strings would be missing on an English phone.
 */
final class ReportTexts {
    static final String TITLE = "title";
    static final String QUESTION = "question";
    static final String ATTACH = "attach";
    /** Read out for the preview. */
    static final String PICTURE = "picture";
    static final String NOTICE = "notice";
    static final String SEND = "send";
    static final String CANCEL = "cancel";
    static final String DISCARD_QUESTION = "discard_question";
    static final String DISCARD = "discard";
    static final String KEEP = "keep";
    static final String SENT = "sent";
    static final String SAVED = "saved";
    static final String FAILED = "failed";

    private static final String TURKISH = "tr";
    private static final String ENGLISH = "en";

    private final Properties texts;

    private ReportTexts(Properties texts) {
        this.texts = texts;
    }

    /** @param language what the platform said last, or null. */
    @SuppressWarnings("deprecation")
    static ReportTexts load(Context context, String language) throws IOException {
        // Not Locale.getDefault(): the app may have changed that for itself.
        String phone = Resources.getSystem().getConfiguration().locale.getLanguage();
        Reader english = open(context, R.raw.testeloper_report_en);
        if (ENGLISH.equals(choose(language, phone))) return read(english, null);
        return read(english, open(context, R.raw.testeloper_report_tr));
    }

    private static Reader open(Context context, int file) throws IOException {
        InputStream in = context.getResources().openRawResource(file);
        // Properties.load(InputStream) would read it as Latin-1.
        return new InputStreamReader(in, "UTF-8");
    }

    /** Closes both. A key missing in {@code chosen} falls back to English. */
    static ReportTexts read(Reader english, Reader chosen) throws IOException {
        try {
            Properties texts = new Properties();
            texts.load(english);
            if (chosen != null) {
                texts = new Properties(texts);
                texts.load(chosen);
            }
            return new ReportTexts(texts);
        } finally {
            english.close();
            if (chosen != null) chosen.close();
        }
    }

    String get(String key) {
        return texts.getProperty(key, "");
    }

    // ---- Language ----

    /** The language to show: the one of the Testeloper app when known, else the phone's if there are texts for it, else English. */
    static String choose(String stored, String phone) {
        String known = known(stored);
        if (known == null) known = known(phone);
        return known == null ? ENGLISH : known;
    }

    /** Null for anything but the languages there are texts for. */
    static String known(String language) {
        return TURKISH.equals(language) || ENGLISH.equals(language) ? language : null;
    }
}
