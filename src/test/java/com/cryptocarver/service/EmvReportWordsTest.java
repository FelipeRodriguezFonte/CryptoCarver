package com.cryptocarver.service;

import com.cryptocarver.crypto.EmvTlv;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.ResourceBundle;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The inspector names every tag in the language of the interface, also those with parentheses in their name. */
class EmvReportWordsTest {
    @Test
    void everyTagHasItsNameInSpanish() {
        ResourceBundle english = ResourceBundle.getBundle("i18n.messages", java.util.Locale.ENGLISH);
        var words = english.keySet().stream().filter(key -> key.startsWith("report.text.")).map(english::getString).collect(Collectors.toSet());
        var missing = new TreeSet<String>();
        for (int first = 0; first < 256; first++) {
            String one = String.format("%02X", first);
            if ((first & 0x1F) != 0x1F) check(one, words, missing);
            else for (int second = 0; second < 128; second++) check(one + String.format("%02X", second), words, missing);
        }
        assertEquals(new TreeSet<>(), missing);
    }

    private static void check(String tag, java.util.Set<String> words, TreeSet<String> missing) {
        String name = EmvTlv.parseDol(tag + "01").get(0).name();
        if (!words.contains(name) && !name.startsWith("Unknown")) missing.add(tag + " " + name);
    }

    @Test
    void parenthesesInTheNameAreNotItsSize() {
        I18nService spanish = I18nService.getInstance();
        var before = spanish.getPreference();
        try {
            spanish.setPreference(com.cryptocarver.model.LanguagePreference.ES);
            assertEquals(List.of("6F — Plantilla de información de control de archivo (FCI) (26 bytes)"),
                    List.of(ReportWords.sentence("6F — File Control Information (FCI) Template (26 bytes)")));
        } finally {
            spanish.setPreference(before);
        }
    }
}
