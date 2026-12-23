package com.cryptocarver.service;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The words of the reports are complete in every bundle and say the same things. */
class ReportWordsTest {
    private static final Pattern SLOT = Pattern.compile("\\{\\d}");

    @Test
    void everyPhraseHasItsSpanishWithTheSamePlaceholders() {
        ResourceBundle english = bundle(Locale.ENGLISH);
        ResourceBundle spanish = bundle(Locale.forLanguageTag("es"));
        ResourceBundle base = bundle(Locale.ROOT);
        List<String> keys = english.keySet().stream().filter(key -> key.startsWith(ReportWords.PREFIX)).sorted().toList();
        assertTrue(keys.size() > 800, "the vocabulary of the reports is missing");
        for (String key : keys) {
            assertEquals(english.getString(key), base.getString(key), key);
            assertTrue(spanish.containsKey(key), key);
            assertEquals(slots(english.getString(key)), slots(spanish.getString(key)), key);
            assertTrue(!spanish.getString(key).isBlank(), key);
        }
    }

    @Test
    void noPhraseIsWrittenTwice() {
        ResourceBundle english = bundle(Locale.ENGLISH);
        Map<String, String> seen = new HashMap<>();
        for (String key : english.keySet()) {
            if (key.startsWith(ReportWords.PREFIX)) assertEquals(null, seen.put(english.getString(key), key), key);
        }
    }

    private static TreeSet<String> slots(String text) {
        return new TreeSet<>(SLOT.matcher(text).results().map(MatchResult::group).toList());
    }

    private static ResourceBundle bundle(Locale locale) {
        return ResourceBundle.getBundle(I18nService.BUNDLE_BASE_NAME, locale, ReportWords.class.getClassLoader(),
                ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
    }
}
