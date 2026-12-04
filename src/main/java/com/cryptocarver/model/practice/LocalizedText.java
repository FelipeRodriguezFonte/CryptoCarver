package com.cryptocarver.model.practice;

import java.util.Locale;

/** A short text in Spanish and English; Spanish is the course language and the fallback. */
public final class LocalizedText {
    private String es;
    private String en;

    private LocalizedText() {
        // Gson constructor.
    }

    public static LocalizedText of(String es, String en) {
        LocalizedText text = new LocalizedText();
        text.es = es;
        text.en = en;
        return text;
    }

    boolean complete() {
        return es != null && !es.isBlank() && en != null && !en.isBlank();
    }

    public String get(Locale locale) {
        boolean english = locale != null && "en".equalsIgnoreCase(locale.getLanguage());
        String preferred = english ? en : es;
        if (preferred != null && !preferred.isBlank()) return preferred;
        return es != null && !es.isBlank() ? es : en == null ? "" : en;
    }
}
