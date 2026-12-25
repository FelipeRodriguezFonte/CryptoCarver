package com.cryptocarver.service;

import com.cryptocarver.model.HistoryCommand;
import com.cryptocarver.model.HistoryManager;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.OperationDetail.Classification;
import com.cryptocarver.model.OperationFact;
import com.cryptocarver.model.OperationFact.Kind;
import com.cryptocarver.model.OperationFacts;
import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.service.SessionExport.Format;
import com.cryptocarver.service.SessionExport.Scope;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class HistoryExportTest {
    private static final String KEY = "000102030405060708090A0B0C0D0E0F";
    private static final String BLOCK = "9F8E7D6C5B4A39281706F5E4D3C2B1A0";
    private static final Scope EVERYTHING = new Scope(true, true);

    @TempDir Path folder;
    private LanguagePreference before;

    @BeforeEach
    void inEnglish() {
        before = I18nService.getInstance().getPreference();
        I18nService.getInstance().setPreference(LanguagePreference.EN);
    }

    @AfterEach
    void asItWas() { I18nService.getInstance().setPreference(before); }

    /** The history has the last one first; whoever reads a report expects the first one first. */
    @Test
    void theRunsComeInTheOrderInWhichTheyWereMadeAndLeadToOneAnother() {
        HistoryManager history = new HistoryManager(folder.resolve("history.json"));
        HistoryCommand encrypt = run("Symmetric Encrypt"), hash = run("Hashing: SHA-256");
        history.addHistoryItem(encrypt);
        history.describe(encrypt.getId(), encryptFacts());
        history.addHistoryItem(hash);
        history.describe(hash.getId(), List.of(OperationFact.of("Input", BLOCK, Kind.INPUT, Classification.PUBLIC),
                OperationFact.of("Hash", "AB".repeat(32), Kind.OUTPUT, Classification.PUBLIC).named("output", "Hash")));

        // As they are read back from the file.
        JsonObject json = json(SessionExport.of(new HistoryManager(folder.resolve("history.json")).getHistoryItems(), EVERYTHING, "now"));
        assertEquals("Symmetric Encrypt", step(json, 0).get("operation").getAsString());
        assertEquals(KEY, step(json, 0).getAsJsonObject("inputs").getAsJsonObject("key").get("value").getAsString());
        assertEquals(1, step(json, 1).getAsJsonObject("inputs").getAsJsonObject("input").getAsJsonObject("from").get("step").getAsInt());
        assertEquals("history", json.getAsJsonObject("session").get("source").getAsString());
        assertFalse(json.has("integrity"), "The history does not prove that nothing has changed");
        String html = SessionExport.of(history.getHistoryItems(), EVERYTHING, "now").write(Format.HTML);
        assertTrue(html.contains("<h1>CryptoCarver operations</h1>"));
        assertFalse(html.contains("Integrity check"));
    }

    @Test
    void whatTheVisibilityHidIsNotKeptAndTheFileSaysThatItWasThere() {
        List<OperationFact> kept = OperationFacts.forHistory(run("Symmetric Encrypt"), encryptFacts(), SecretVisibilityProfile.MASKED);
        assertTrue(kept.stream().noneMatch(fact -> fact.value().contains(KEY)));
        HistoryCommand run = run("Symmetric Encrypt");
        HistoryManager history = new HistoryManager(folder.resolve("history.json"));
        history.addHistoryItem(run);
        history.describe(run.getId(), kept);
        for (Format format : Format.values()) {
            String text = SessionExport.of(history.getHistoryItems(), EVERYTHING, "now").write(format);
            assertFalse(text.contains("***MASKED***"), format + " gives the asterisks as if they were the value");
            assertTrue(text.contains(BLOCK), format + " lost what could be seen");
        }
        JsonObject key = step(json(SessionExport.of(history.getHistoryItems(), EVERYTHING, "now")), 0).getAsJsonObject("inputs").getAsJsonObject("key");
        assertTrue(key.get("hidden").getAsBoolean());
        assertFalse(key.has("bytes"), "Nobody kept how long it was");
    }

    @Test
    void aPasswordIsNeverKept() {
        List<OperationFact> typed = List.of(OperationFact.of("Password", "correct horse", Kind.INPUT, Classification.SECRET),
                OperationFact.of("Salt", KEY, Kind.INPUT, Classification.PUBLIC));
        assertEquals(List.of("Salt"), OperationFacts.forHistory(run("Derive"), typed, SecretVisibilityProfile.FULL_LAB).stream().map(OperationFact::name).toList());
    }

    /** The page of a new key pair can leave its private key out of the history, and then it stays out. */
    @Test
    void aSecretThatTheRecordLeavesOutIsNotBroughtInByItsData() {
        HistoryCommand run = new HistoryCommand("Symmetric Encrypt", "", Map.of("CipherController.symmetricKeyField", KEY.toLowerCase(java.util.Locale.ROOT)));
        List<OperationFact> kept = OperationFacts.forHistory(run, List.of(OperationFact.of("Key", KEY, Kind.INPUT, Classification.SECRET),
                OperationFact.of("Private Key", "-----BEGIN PRIVATE KEY-----\nAAAA", Kind.OUTPUT, Classification.SECRET),
                OperationFact.of("Report", "Private key: AAAA", Kind.OUTPUT, Classification.SECRET).named(OperationFacts.REPORT_ID, "Report")), SecretVisibilityProfile.FULL_LAB);
        assertEquals(2, kept.size(), "The report goes with the secret that it tells");
        assertEquals(KEY, kept.get(0).value());
        assertTrue(OperationFacts.isHidden(kept.get(1).value()));
    }

    /** What 2.5.0 and earlier versions wrote: the details of the operation and the fields of every page. */
    @Test
    void aRunOfAnEarlierVersionIsToldByItsDetails() {
        HistoryCommand run = new HistoryCommand("TR-31 Export", "", Map.of("KeysController.tr31KbpkExportField", KEY, "KeysController.kdfIterationsField", "1"));
        run.setStructuredDetails(List.of(
                OperationDetail.publicDetail("Version", "B"),
                OperationDetail.secretDetail("KBPK", KEY),
                OperationDetail.sensitiveDetail("Input (16 bytes)", BLOCK),
                OperationDetail.sensitiveDetail("Output (12 bytes)", "B0080B0TB00E")));
        JsonObject step = step(json(SessionExport.of(List.of(run), EVERYTHING, "now")), 0);
        assertEquals("B", step.getAsJsonObject("settings").get("version").getAsString());
        assertEquals(KEY, step.getAsJsonObject("inputs").getAsJsonObject("kbpk").get("value").getAsString());
        assertEquals(BLOCK, step.getAsJsonObject("inputs").getAsJsonObject("input").get("value").getAsString());
        assertEquals("B0080B0TB00E", step.getAsJsonObject("outputs").getAsJsonObject("output").get("value").getAsString());
        assertFalse(step.toString().contains("kdfIterations"), "That field was of another page");
    }

    @Test
    void theReportToPasteIsATableAndWhatHasLinesGoesApart() {
        HistoryCommand run = new HistoryCommand("ICSF Token Analysis", "", Map.of());
        run.setStructuredDetails(List.of(OperationDetail.publicDetail("Token family", "SYM_FIXED_AES"),
                OperationDetail.secretDetail("Key", KEY),
                OperationDetail.publicDetail("Analysis report", "line one\nline | two", true, "text")));
        run.setLabel("Nightly");
        String report = SessionExport.of(List.of(run), new Scope(false, true), "").markdown();
        assertTrue(report.startsWith("## Nightly\n"), report);
        assertTrue(report.contains("- **Token family:** SYM\\_FIXED\\_AES") || report.contains("- **Token family:** SYM_FIXED_AES"), report);
        assertTrue(report.contains("| Analysis report | (below) |"), report);
        assertTrue(report.contains("```text\nline one\nline | two\n```"), report);
        assertTrue(report.contains("| Key | Hidden |"), report);
        assertFalse(report.contains(KEY), report);
    }

    private static List<OperationFact> encryptFacts() {
        return List.of(OperationFact.of("Key", KEY, Kind.INPUT, Classification.SECRET),
                OperationFact.of("Algorithm", "AES-128", Kind.SETTING, Classification.PUBLIC),
                OperationFact.of("Ciphertext", BLOCK, Kind.OUTPUT, Classification.PUBLIC).named("output", "Ciphertext"));
    }

    private static HistoryCommand run(String operation) {
        HistoryCommand run = new HistoryCommand(operation, "", Map.of());
        run.setStructuredDetails(List.of(OperationDetail.publicDetail("Algorithm", "AES-128")));
        return run;
    }

    private static JsonObject json(SessionExport export) { return JsonParser.parseString(export.write(Format.JSON)).getAsJsonObject(); }

    private static JsonObject step(JsonObject session, int index) { return session.getAsJsonArray("steps").get(index).getAsJsonObject(); }
}
