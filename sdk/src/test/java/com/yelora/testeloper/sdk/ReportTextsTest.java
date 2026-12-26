package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import org.junit.Test;

public class ReportTextsTest {
    private static Reader file(String language) throws Exception {
        return new InputStreamReader(new FileInputStream(new File("src/main/res/raw/testeloper_report_" + language + ".properties")), "UTF-8");
    }

    private static Properties all(String language) throws Exception {
        Properties p = new Properties();
        try (Reader reader = file(language)) {
            p.load(reader);
        }
        return p;
    }

    @Test
    public void both_languages_have_the_texts_the_code_asks_for_and_no_others() throws Exception {
        Set<String> asked = new TreeSet<>();
        for (Field field : ReportTexts.class.getDeclaredFields()) {
            if (field.getType() != String.class || !Modifier.isStatic(field.getModifiers()) || Modifier.isPrivate(field.getModifiers())) continue;
            asked.add((String) field.get(null));
        }
        assertEquals(asked, new TreeSet<>(all("en").stringPropertyNames()));
        assertEquals(asked, new TreeSet<>(all("tr").stringPropertyNames()));
        for (String key : asked) {
            assertFalse(key, all("en").getProperty(key).trim().isEmpty());
            assertFalse(key, all("tr").getProperty(key).trim().isEmpty());
        }
    }

    @Test
    public void turkish_letters_are_read_correctly() throws Exception {
        ReportTexts texts = ReportTexts.read(file("en"), file("tr"));
        assertEquals("G\u00f6nder", texts.get(ReportTexts.SEND));
        assertEquals("Vazge\u00e7", texts.get(ReportTexts.CANCEL));
        assertEquals("Ekran g\u00f6r\u00fcnt\u00fcs\u00fcn\u00fc ekle", texts.get(ReportTexts.ATTACH));
        assertEquals("Bunu uygulaman\u0131n geli\u015ftiricisi g\u00f6r\u00fcr.", texts.get(ReportTexts.NOTICE));
    }

    @Test
    public void english_is_read_alone() throws Exception {
        ReportTexts texts = ReportTexts.read(file("en"), null);
        assertEquals("Report a bug", texts.get(ReportTexts.TITLE));
        assertEquals("The app's developer will see this.", texts.get(ReportTexts.NOTICE));
    }

    @Test
    public void a_missing_text_falls_back_to_english_and_an_unknown_one_to_nothing() throws Exception {
        ReportTexts texts = ReportTexts.read(new StringReader("title=Report\nsend=Send"), new StringReader("title=Bildir"));
        assertEquals("Bildir", texts.get("title"));
        assertEquals("Send", texts.get("send"));
        assertEquals("", texts.get("nowhere"));
    }

    @Test
    public void the_language_of_the_testeloper_app_comes_first_then_the_phones() {
        assertEquals("tr", ReportTexts.choose("tr", "en"));
        assertEquals("en", ReportTexts.choose("en", "tr"));
        assertEquals("tr", ReportTexts.choose(null, "tr"));
        assertEquals("en", ReportTexts.choose(null, "en"));
        assertEquals("en", ReportTexts.choose(null, "de"));
        assertEquals("en", ReportTexts.choose(null, null));
        assertEquals("tr", ReportTexts.choose("de", "tr"));
    }

    @Test
    public void only_languages_with_texts_are_accepted() {
        assertEquals("tr", ReportTexts.known("tr"));
        assertEquals("en", ReportTexts.known("en"));
        for (String other : new String[] {null, "", "TR", "tr-TR", "de"}) assertNull(ReportTexts.known(other));
    }
}
