package com.cryptocarver.crypto.icsf.diff;

import com.cryptocarver.crypto.icsf.DiffTestTokens;
import com.cryptocarver.crypto.icsf.IcsfMessages;
import com.cryptocarver.crypto.icsf.diff.IcsfInventorySnapshots.ParsedSnapshot;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IcsfInventorySnapshotTest {

    private static final String P = InventoryFixtures.PREFIX;

    @Test
    void toJsonAndParseRoundTripExactly() {
        IcsfInventorySnapshot snapshot = InventoryFixtures.after(P);
        String json = IcsfInventorySnapshots.toJson(snapshot);
        ParsedSnapshot parsed = IcsfInventorySnapshots.parse(json);
        assertEquals(snapshot, parsed.snapshot());
        assertTrue(parsed.warnings().isEmpty(), parsed.warnings().toString());
        assertEquals(json, IcsfInventorySnapshots.toJson(parsed.snapshot()));
    }

    @Test
    void theOutputIsStableAndSorted() {
        String json = IcsfInventorySnapshots.toJson(InventoryFixtures.before(P));
        assertEquals(json, IcsfInventorySnapshots.toJson(InventoryFixtures.before(P)));
        assertTrue(json.indexOf("\"entries\"") < json.indexOf("\"generated\""));
        assertTrue(json.indexOf("\"origin\"") < json.indexOf("\"schema\""));
        assertTrue(json.indexOf("\"schema\"") < json.indexOf("\"schemaVersion\""));
        assertTrue(json.contains("\"schema\": \"cryptocarver.icsf-inventory-snapshot\""), json);
        assertTrue(json.contains("\"schemaVersion\": 1"));
    }

    @Test
    void theSnapshotNeverCarriesTheTokenOrAnythingDerivedFromItsSecrets() {
        List<byte[]> tokens = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        for (int number = 1; number <= 6; number++) {
            byte[] token = InventoryFixtures.base(number);
            tokens.add(token);
            lines.add(InventoryFixtures.line(P, number, token));
        }
        String json = IcsfInventorySnapshots.toJson(IcsfInventorySnapshots.fromReport(
                InventoryFixtures.analyse(lines))).toLowerCase(Locale.ROOT);
        for (byte[] token : tokens) {
            assertFalse(json.contains(DiffTestTokens.hex(token).toLowerCase(Locale.ROOT)), "token hex");
            assertFalse(json.contains(DiffTestTokens.hex(Arrays.copyOfRange(token, 32, 48))
                    .toLowerCase(Locale.ROOT)), "control vector");
            assertFalse(json.contains(DiffTestTokens.hex(Arrays.copyOfRange(token, 60, 64))
                    .toLowerCase(Locale.ROOT)), "TVV");
            assertFalse(json.contains(DiffTestTokens.hex(Arrays.copyOfRange(token, 8, 16))
                    .toLowerCase(Locale.ROOT)), "MKVP");
        }
        for (String forbidden : List.of("control_vector", "\"tvv\"", "\"mkvp\"", "\"bytes\"", "hex")) {
            assertFalse(json.contains(forbidden), forbidden);
        }
        assertFalse(java.util.regex.Pattern.compile("[0-9a-f]{16,}").matcher(json).find(),
                "no long hexadecimal run at all");
    }

    @Test
    void findingsAreStoredAsASortedCodeList() {
        IcsfInventorySnapshot.Entry changed = InventoryFixtures.after(P).entries().stream()
                .filter(entry -> entry.id().equals(P + "09")).findFirst().orElseThrow();
        List<String> findings = changed.findings();
        assertFalse(findings.isEmpty());
        assertEquals(findings.stream().sorted().toList(), findings);
    }

    @Test
    void aDifferentSchemaVersionIsRefusedNotReconciled() {
        String json = IcsfInventorySnapshots.toJson(InventoryFixtures.before(P));
        SnapshotFormatException exception = assertThrows(SnapshotFormatException.class,
                () -> IcsfInventorySnapshots.parse(json.replace("\"schemaVersion\": 1",
                        "\"schemaVersion\": 2")));
        assertTrue(exception.getMessage().contains("2"), exception.getMessage());
        assertEquals("icsf.diff.error.version", exception.text().key());
        assertThrows(SnapshotFormatException.class,
                () -> IcsfInventorySnapshots.parse(json.replace("\"schemaVersion\": 1",
                        "\"schemaVersion\": \"1\"")));
    }

    @Test
    void aDifferentSchemaNameIsRefused() {
        String json = IcsfInventorySnapshots.toJson(InventoryFixtures.before(P));
        SnapshotFormatException exception = assertThrows(SnapshotFormatException.class,
                () -> IcsfInventorySnapshots.parse(json.replace("cryptocarver.icsf-inventory-snapshot",
                        "someone.else")));
        assertEquals("icsf.diff.error.schema", exception.text().key());
        assertTrue(IcsfMessages.resolve(exception.text(), new Locale("es")).contains("someone.else"));
        assertThrows(SnapshotFormatException.class, () -> IcsfInventorySnapshots.parse("not json {"));
        assertThrows(SnapshotFormatException.class, () -> IcsfInventorySnapshots.parse("[]"));
    }

    @Test
    void anUnknownColumnIsIgnoredWithAWarning() {
        String json = IcsfInventorySnapshots.toJson(InventoryFixtures.before(P))
                .replace("\"ALGORITHM\"", "\"SECRET_COLUMN\": \"x\",\n        \"ALGORITHM\"");
        ParsedSnapshot parsed = IcsfInventorySnapshots.parse(json);
        assertEquals(1, parsed.warnings().size(), parsed.warnings().toString());
        assertEquals("icsf.diff.warn.unknownField", parsed.warnings().get(0).key());
        assertEquals(List.of("SECRET_COLUMN"), parsed.warnings().get(0).arguments());
        assertFalse(IcsfInventorySnapshots.toJson(parsed.snapshot()).contains("SECRET_COLUMN"));
        assertEquals(InventoryFixtures.before(P).entries(), parsed.snapshot().entries());
    }

    @Test
    void anEntryWithoutStatusOrFieldsIsUnreadableWithAWarning() {
        String json = "{\"schema\":\"cryptocarver.icsf-inventory-snapshot\",\"schemaVersion\":1,"
                + "\"entries\":[{\"id\":\"A\",\"index\":1},{\"id\":\"B\",\"status\":\"OK\","
                + "\"fields\":{\"ALGORITHM\":\"AES\"}}]}";
        ParsedSnapshot parsed = IcsfInventorySnapshots.parse(json);
        assertEquals(1, parsed.warnings().size());
        assertFalse(parsed.snapshot().entries().get(0).ok());
        assertTrue(parsed.snapshot().entries().get(1).ok());
        InventoryDiff diff = IcsfInventoryComparator.compare(parsed.snapshot(), parsed.snapshot());
        assertEquals(1, diff.count(DiffKind.UNREADABLE));
        assertEquals(1, diff.count(DiffKind.UNCHANGED));
    }
}
