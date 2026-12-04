package com.cryptocarver.model.practice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PracticeManifestTest {
    static final String FIXTURE = "synthetic-input";

    static String json(String criteria) {
        return json("cryptocarver-practice", PracticeManifest.sha256(FIXTURE), criteria);
    }

    static String json(String format, String hash, String criteria) {
        return "{\"format\":\"" + format + "\",\"formatVersion\":1,\"id\":\"demo-practice\",\"version\":2,"
                + "\"title\":{\"es\":\"Titulo\",\"en\":\"Title\"},\"instructions\":{\"es\":\"Haz esto\",\"en\":\"Do this\"},"
                + "\"tutorial\":\"15-tr31-avanzado.md\",\"operation\":\"Demo Op\",\"fixture\":\"" + FIXTURE + "\","
                + "\"fixtureSha256\":\"" + hash + "\",\"criteria\":" + criteria + "}";
    }

    static String criterion(String id, String type, String extra) {
        return "{\"id\":\"" + id + "\",\"type\":\"" + type + "\",\"description\":{\"es\":\"d\",\"en\":\"d\"}" + extra + "}";
    }

    @Test void validManifestParses() throws Exception {
        PracticeManifest manifest = PracticeManifest.parse(json("[" + criterion("a", "STEP_PRESENT", "") + ","
                + criterion("b", "DETAIL_EQUALS", ",\"detail\":\"Version\",\"expected\":\"C\"") + "]"));
        assertEquals("demo-practice@2", manifest.exerciseCode());
        assertEquals(2, manifest.criteria().size());
        assertEquals(CriterionType.DETAIL_EQUALS, manifest.criteria().get(1).type());
        assertEquals("Title", manifest.title().get(Locale.ENGLISH));
        assertEquals("Titulo", manifest.title().get(Locale.forLanguageTag("es")));
    }

    @Test void problemsAreReportedNotIgnored() {
        String ok = "[" + criterion("a", "STEP_PRESENT", "") + "]";
        assertThrows(InvalidPracticeException.class, () -> PracticeManifest.parse(json("other-format", PracticeManifest.sha256(FIXTURE), ok)));
        assertThrows(InvalidPracticeException.class, () -> PracticeManifest.parse(json("cryptocarver-practice", "00", ok)));
        assertThrows(InvalidPracticeException.class, () -> PracticeManifest.parse("not json"));
        assertThrows(InvalidPracticeException.class, () -> PracticeManifest.parse(json("[" + criterion("a", "MAGIC", "") + "]")));
        assertThrows(InvalidPracticeException.class, () -> PracticeManifest.parse(json("[]")));
        assertThrows(InvalidPracticeException.class, () -> PracticeManifest.parse(json("[" + criterion("a", "DETAIL_EQUALS", ",\"expected\":\"C\"") + "]")));
        assertThrows(InvalidPracticeException.class, () -> PracticeManifest.parse(json("[" + criterion("a", "OUTPUT_EQUALS", "") + "]")));
        assertThrows(InvalidPracticeException.class, () -> PracticeManifest.parse(json("["
                + criterion("a", "STEP_PRESENT", "") + "," + criterion("a", "STEP_PRESENT", "") + "]")));
    }

    @Test void refParsesTheConvention() {
        assertEquals(Optional.of(new PracticeRef("icsf-provenance", 1)), PracticeRef.parse(" icsf-provenance@1 "));
        assertEquals("icsf-provenance@1", new PracticeRef("icsf-provenance", 1).code());
        for (String free : new String[] {"LAB-1", "", "x@", "@1", "x@0", "x@v1", "X Y@1"}) {
            assertTrue(PracticeRef.parse(free).isEmpty(), free);
        }
        assertTrue(PracticeRef.parse(null).isEmpty());
    }

    @Test void catalogReportsInvalidManifestsWithoutThrowing() {
        Map<String, String> files = Map.of(
                "practices/index.json", "[\"good.json\",\"bad.json\",\"missing.json\"]",
                "practices/good.json", json("[" + criterion("a", "STEP_PRESENT", "") + "]"),
                "practices/bad.json", json("cryptocarver-practice", "00", "[" + criterion("a", "STEP_PRESENT", "") + "]"));
        PracticeCatalog catalog = new PracticeCatalog(files::get);
        assertEquals(1, catalog.practices().size());
        assertEquals(2, catalog.problems().size());
        assertTrue(catalog.forExercise("demo-practice@1").isPresent());
        assertTrue(catalog.forExercise("LAB-1").isEmpty());
        assertFalse(new PracticeCatalog(path -> null).problems().isEmpty());
    }
}
