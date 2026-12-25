package com.cryptocarver.service;

import com.cryptocarver.model.OperationDetail.Classification;
import com.cryptocarver.model.OperationFact;
import com.cryptocarver.model.OperationFact.Kind;
import com.cryptocarver.model.OperationResult;
import com.cryptocarver.model.OperationSessionLog;
import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.service.SessionExport.Format;
import com.cryptocarver.service.SessionExport.Scope;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.cryptocarver.model.LanguagePreference;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SessionExportTest {
    private static final String KEY = "000102030405060708090A0B0C0D0E0F";
    private static final String CIPHERTEXT = "9F8E7D6C5B4A39281706F5E4D3C2B1A0";
    private static final Scope EVERYTHING = new Scope(true, true);

    private LanguagePreference before;

    @BeforeEach
    void inEnglish() {
        before = I18nService.getInstance().getPreference();
        I18nService.getInstance().setPreference(LanguagePreference.EN);
    }

    @AfterEach
    void asItWas() { I18nService.getInstance().setPreference(before); }

    @Test
    void eachStepSaysWhatWentInWhatCameOutAndWhereItComesFrom() {
        JsonObject session = json(EVERYTHING);
        assertEquals("cryptocarver-session", session.get("format").getAsString());
        JsonObject encrypt = step(session, 0);
        assertEquals("AES-128", encrypt.getAsJsonObject("settings").get("algorithm").getAsString());
        assertTrue(encrypt.getAsJsonObject("settings").get("padded").getAsBoolean());
        JsonObject key = encrypt.getAsJsonObject("inputs").getAsJsonObject("key");
        assertEquals(KEY, key.get("value").getAsString());
        assertEquals("hex", key.get("encoding").getAsString());
        assertEquals(16, key.get("bytes").getAsInt());
        assertTrue(key.get("secret").getAsBoolean());

        JsonObject hashed = step(session, 1).getAsJsonObject("inputs").getAsJsonObject("input");
        assertEquals(1, hashed.getAsJsonObject("from").get("step").getAsInt());
        assertEquals("output", hashed.getAsJsonObject("from").get("output").getAsString());
        assertFalse(key.has("from"), "The key was typed, no step made it");
    }

    @Test
    void theHashesGoAtTheEndAndOutOfTheSteps() {
        String text = export(EVERYTHING).write(Format.JSON);
        JsonObject session = JsonParser.parseString(text).getAsJsonObject();
        assertTrue(text.indexOf("\"integrity\"") > text.indexOf("\"steps\""));
        assertTrue(session.getAsJsonObject("integrity").get("intact").getAsBoolean());
        assertEquals(3, session.getAsJsonObject("integrity").getAsJsonArray("steps").size());
        assertFalse(step(session, 0).has("hash"));
    }

    @Test
    void withoutKeysTheFileSaysWhereTheyWereButNotWhichTheyAre() {
        Scope scope = new Scope(false, true);
        for (Format format : Format.values()) {
            String text = export(scope).write(format);
            assertFalse(text.contains(KEY), format + " still has the key");
            assertTrue(text.contains(CIPHERTEXT), format + " lost what was not a key");
        }
        JsonObject key = step(json(scope), 0).getAsJsonObject("inputs").getAsJsonObject("key");
        assertTrue(key.get("value").isJsonNull());
        assertTrue(key.get("hidden").getAsBoolean());
        assertFalse(step(json(scope), 0).has("status"), "The message can quote what is hidden");
        assertTrue(step(json(EVERYTHING), 0).has("status"));
    }

    /** The report of the third step quotes the key, although nothing marks the report as secret. */
    @Test
    void aReportThatQuotesWhatIsHiddenIsLeftOutWhole() {
        assertTrue(step(json(EVERYTHING), 2).get("report").getAsString().contains(KEY));
        assertTrue(step(json(new Scope(false, true)), 2).get("report").isJsonNull());
    }

    @Test
    void theVisibilityOfTheApplicationRulesOverWhatIsAsked() {
        assertEquals(new Scope(true, true), Scope.of(SecretVisibilityProfile.FULL_LAB, true));
        assertEquals(new Scope(false, true), Scope.of(SecretVisibilityProfile.FULL_LAB, false));
        assertEquals(new Scope(false, false), Scope.of(SecretVisibilityProfile.MASKED, true));
        assertEquals(new Scope(false, false), Scope.of(SecretVisibilityProfile.REDACTED, true));
        assertFalse(export(new Scope(false, false)).write(Format.HTML).contains("PAYLOAD"));
    }

    @Test
    void theSpreadsheetHasOneDatumInEachRow() {
        String csv = export(EVERYTHING).write(Format.CSV);
        List<String> rows = csv.lines().toList();
        assertEquals("\uFEFF\"step\",\"time\",\"operation\",\"kind\",\"id\",\"name\",\"value\",\"encoding\",\"bytes\",\"secret\",\"from_step\",\"from_id\"", rows.get(0));
        assertTrue(rows.stream().anyMatch(row -> row.contains("\"input\",\"key\",\"Key\",\"" + KEY + "\",\"hex\",\"16\",\"true\"")), csv);
        assertTrue(rows.stream().anyMatch(row -> row.startsWith("\"2\"") && row.endsWith("\"1\",\"output\"")), csv);
        assertTrue(rows.stream().noneMatch(row -> row.contains("\"report\"")), "A report is not a datum");
    }

    @Test
    void aTextThatLooksLikeAFormulaIsNotOneAndBytesAreNotTouched() {
        OperationSessionLog log = new OperationSessionLog();
        String base64 = "+/v7+/v7+/v7+/v7+/v7+w==";
        log.add(result("Hashing"), "Formula", List.of(), Map.of(), List.of(
                OperationFact.of("Input", "=1+1", Kind.INPUT, Classification.PUBLIC), OperationFact.of("Salt", base64, Kind.INPUT, Classification.PUBLIC)));
        String csv = SessionExport.of(log, false, EVERYTHING, "now").write(Format.CSV);
        assertTrue(csv.contains("\"'=1+1\""), csv);
        assertTrue(csv.contains("\"" + base64 + "\""), csv);
    }

    @Test
    void theReportIsOnePageThatAsksNothingOfAnyoneAndRunsNothingOfItsData() {
        String html = export(EVERYTHING).write(Format.HTML);
        assertTrue(html.startsWith("<!DOCTYPE html>"));
        assertFalse(html.contains("<b>PAYLOAD</b>"), "What was typed is text and not part of the page");
        assertTrue(html.contains("&lt;b&gt;PAYLOAD&lt;/b&gt;"));
        assertFalse(html.matches("(?s).*(?:src|href)=\"(?!#).*"), "The page would ask for something outside");
        assertTrue(html.contains("href=\"#s1-output\""), "The value that comes from the first step leads to it");
        assertTrue(html.contains("id=\"s1-output\""));
        assertTrue(html.indexOf("Integrity check") > html.lastIndexOf("<h2><span"));
    }

    @Test
    void theFormatIsTheOneOfTheFile() {
        assertEquals(Format.JSON, Format.of("session.JSON"));
        assertEquals(Format.CSV, Format.of("session.csv"));
        assertEquals(Format.HTML, Format.of("session"));
    }

    /** Sessions saved by earlier versions only have the fields of the page. */
    @Test
    void aStepOfAnEarlierVersionIsAlsoToldByItsData() {
        OperationSessionLog log = new OperationSessionLog();
        log.add(OperationResult.forOperation("MAC Generated").input("CHARACTERS".getBytes(StandardCharsets.UTF_8)).output(new byte[] {1, 2, 3, 4, 5, 6, 7, 8}).build(),
                "Old", List.of("tag"), Map.of("AuthenticationController.authMacKeyField", KEY, "AuthenticationController.unrelatedCheck", "false"));
        JsonObject step = step(JsonParser.parseString(SessionExport.of(log, false, EVERYTHING, "now").write(Format.JSON)).getAsJsonObject(), 0);
        assertEquals("0102030405060708", step.getAsJsonObject("outputs").getAsJsonObject("output").get("value").getAsString());
        assertTrue(step.getAsJsonObject("inputs").entrySet().stream().anyMatch(input -> input.getValue().getAsJsonObject().get("value").getAsString().equals(KEY)));
        assertFalse(step.toString().contains("unrelated"));
    }

    private static SessionExport export(Scope scope) {
        OperationSessionLog log = new OperationSessionLog();
        log.add(result("Symmetric Encrypt"), "Encrypt", List.of(), Map.of(), List.of(
                OperationFact.of("Key", KEY, Kind.INPUT, Classification.SECRET),
                OperationFact.of("Input", "<b>PAYLOAD</b>", Kind.INPUT, Classification.SENSITIVE),
                OperationFact.of("Algorithm", "AES-128", Kind.SETTING, Classification.PUBLIC),
                OperationFact.of("Padded", "true", Kind.SETTING, Classification.PUBLIC),
                OperationFact.of("Ciphertext", CIPHERTEXT, Kind.OUTPUT, Classification.PUBLIC).named("output", "Ciphertext")));
        log.add(result("Hashing: SHA-256"), "Hash", List.of(), Map.of(), List.of(
                OperationFact.of("Input", CIPHERTEXT.toLowerCase(java.util.Locale.ROOT), Kind.INPUT, Classification.PUBLIC),
                OperationFact.of("Hash", "AB".repeat(32), Kind.OUTPUT, Classification.PUBLIC).named("output", "Hash")));
        log.add(result("Key Material Inspection"), "Inspect", List.of(), Map.of(), List.of(
                OperationFact.of("Key", KEY, Kind.INPUT, Classification.SECRET),
                OperationFact.of("Report", "KEY REPORT\nValue: " + KEY + "\nBits: 128", Kind.OUTPUT, Classification.PUBLIC).named("report", "Report")));
        return SessionExport.of(log, false, scope, "2026-01-02 03:04:05");
    }

    private static OperationResult result(String operation) { return OperationResult.forOperation(operation).output(new byte[] {1}).status("Done").build(); }

    private static JsonObject json(Scope scope) { return JsonParser.parseString(export(scope).write(Format.JSON)).getAsJsonObject(); }

    private static JsonObject step(JsonObject session, int index) { return session.getAsJsonArray("steps").get(index).getAsJsonObject(); }
}
