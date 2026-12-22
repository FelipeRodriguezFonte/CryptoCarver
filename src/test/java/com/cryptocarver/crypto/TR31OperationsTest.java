package com.cryptocarver.crypto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TR31OperationsTest {

    @Test
    void reproducesPublicTr31ExamplesForAllFourVersions() throws Exception {
        // Public solved vectors from TR-31:2018 Annex A, published in
        // OpenEMV tr31 (LGPL-2.1), test/tr31_decrypt_test.c. Its LGPL-compatible
        // data is used as an independent unwrap oracle. The existing writer is
        // also exercised with each vector's attributes and must round-trip.
        var protectionKeys = Tr31TestVectors.protectionKeys;
        var blocks = Tr31TestVectors.blocks;
        var keys = Tr31TestVectors.keys;
        var usages = Tr31TestVectors.usages;
        var versions = Tr31TestVectors.versions;
        var algorithms = Tr31TestVectors.algorithms;
        var modes = Tr31TestVectors.modes;
        var exports = Tr31TestVectors.exports;
        var options = Tr31TestVectors.options;
        for (int i = 0; i < versions.length; i++) {
            assertEquals(keys[i], TR31Operations.unwrapKey(protectionKeys[i], blocks[i]));
            String wrapped = TR31Operations.wrapKey(protectionKeys[i], keys[i], usages[i], versions[i], algorithms[i], modes[i], exports[i], options[i]);
            assertEquals(keys[i], TR31Operations.unwrapKey(protectionKeys[i], wrapped));
        }
    }

    @Test
    void optionalBlockTablesIncludeDocumentedIdentifiersAndNewUsageAssignments() {
        assertTrue(TR31Operations.KEY_USAGES.keySet().containsAll(java.util.List.of("B2", "B3", "D2", "E6", "K3", "M8", "P1", "S2", "V4")));
        assertTrue(TR31Operations.OPTIONAL_BLOCKS.keySet().containsAll(java.util.List.of("CT", "HM", "IK", "KC", "KP", "KS", "KV", "LB", "PB", "TS", "WP", "DA", "BI")));
        assertThrows(IllegalArgumentException.class, () -> TR31Operations.normalizeOptionalBlocks("0100HM0200"));
        assertThrows(IllegalArgumentException.class, () -> TR31Operations.normalizeOptionalBlocks("0100TS04ABCD"));
    }

    @Test
    void everyDocumentedOptionalIdentifierNormalizesAsACompactRoundTrip() {
        TR31Operations.OPTIONAL_BLOCKS.keySet().forEach(id -> {
            String data = switch (id) {
                case "AL" -> "0100";
                case "BI" -> "001122334455";
                case "CT" -> "00QUJD";
                case "DA" -> "01B0TEE";
                case "FL" -> "flag value";
                case "HM" -> "21";
                case "IK" -> "0011223344556677";
                case "KC", "KP", "PK" -> "00000000";
                case "KS" -> "00112233445566778899";
                case "KV" -> "v1XY";
                case "LB" -> "Label With Spaces";
                case "PB" -> "padding  ";
                case "TS", "TC" -> "2026-09-27T10:00:00Z";
                case "WP" -> "000";
                default -> throw new AssertionError("Missing fixture for " + id);
            };
            String encoded = "0100" + id + String.format("%02X", data.length() + 4) + data;
            assertEquals(encoded, TR31Operations.normalizeOptionalBlocks(encoded), id);
        });
    }

    @Test
    void parsesOptionalBlocksIntoStructuredDetails() throws Exception {
        TR31Operations.TR31Header header = TR31Operations.TR31Header.parse("B0024P0TE00E0100KS08ABCD");

        assertEquals("B", header.versionId);
        assertEquals(1, header.optionalBlockDetails.size());
        TR31Operations.OptionalBlock block = header.optionalBlockDetails.get(0);
        assertEquals("KS", block.id());
        assertEquals(4, block.dataCharacters());
        assertEquals("ABCD", block.data());
        assertTrue(TR31Operations.parseHeader("B0024P0TE00E0100KS08ABCD").contains("KS: 4 characters"));
        assertTrue(TR31Operations.parseHeaderJson("B0024P0TE00E0100KS08ABCD")
                .contains("TDEA DUKPT initial key serial number"));
    }

    @Test
    void headerDiagnosticsAcceptAValidOptionalBlock() throws Exception {
        TR31Operations.TR31Header header = TR31Operations.TR31Header.parse("B0040B0TX00N0100KS1800112233445566778899");
        assertTrue(header.getDiagnostics().stream().noneMatch(message -> message.startsWith("ERROR")),
                () -> header.getDiagnostics().toString());
    }

    @Test
    void headerDiagnosticsStillReportInvalidBlockCombinations() throws Exception {
        TR31Operations.TR31Header header = TR31Operations.TR31Header.parse("B0022B0TX00N0100HM0621");
        assertTrue(header.getDiagnostics().contains("ERROR: HM is defined for HMAC algorithm H"),
                () -> header.getDiagnostics().toString());
    }

    @Test
    void rejectsTruncatedOptionalBlock() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> TR31Operations.TR31Header.parse("B0024P0TE00E0100KS02AB"));

        assertTrue(error.getMessage().contains("truncated"));
    }

    @Test
    void rejectsUnsupportedVersion() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> TR31Operations.TR31Header.parse("Z0016P0TE00E0000"));

        assertTrue(error.getMessage().contains("Unsupported TR-31 version"));
    }

    @Test
    void reportsNonFatalHeaderDiagnosticsWithoutPreventingInspection() throws Exception {
        TR31Operations.TR31Header header = TR31Operations.TR31Header.parse("A0016P0TE00E0000EXTRA");

        assertTrue(header.getDiagnostics().stream().anyMatch(message -> message.contains("trailing")));
        assertTrue(header.getDiagnostics().stream().anyMatch(message -> message.contains("legacy")));
    }

    @Test
    void authenticatesAndRecoversKeyBlocksContainingOptionalBlocks() throws Exception {
        String kbpk = "0123456789ABCDEFFEDCBA9876543210";
        String key = "00112233445566778899AABBCCDDEEFF";
        String header = new HeaderBuilder()
                .version('B').keyUsage("P0").algorithm('T').modeOfUse('E').exportability('N')
                .optionalBlocks("0100KS08ABCD").build();

        TR31 tr31 = new TR31(kbpk);
        String block = tr31.wrap(header, key);

        assertEquals(block.length(), Integer.parseInt(block.substring(1, 5)));
        assertEquals(1, TR31Operations.TR31Header.parse(block).optionalBlockDetails.size());
        assertEquals(key, TR31Operations.unwrapKey(kbpk, block));
    }

    @Test
    void validatesCompactOptionalBlocksBeforeWrapping() {
        assertEquals("0100KS08ABCD", TR31Operations.normalizeOptionalBlocks("01 00 KS08ABCD"));
        assertThrows(IllegalArgumentException.class, () -> TR31Operations.normalizeOptionalBlocks("0100KS02AB"));
    }

    @Test
    void preservesCaseAndSpacesInTextOptionalBlockData() throws Exception {
        String lb = "0100LB10Mixed Case  ";
        assertEquals(lb, TR31Operations.normalizeOptionalBlocks(lb));
        String wrapped = TR31Operations.wrapKey("0123456789ABCDEFFEDCBA9876543210",
                "00112233445566778899AABBCCDDEEFF", "P0", 'B', 'T', 'E', 'N', lb);
        assertTrue(wrapped.startsWith("B" + wrapped.substring(1, 5) + "P0TE00N" + lb));
        String ct = "0100CT0E00AbCd+/==";
        assertEquals(ct, TR31Operations.normalizeOptionalBlocks(ct));
        String timestamp = "0100TS18" + "2026-09-27T10:00:00Z";
        assertEquals(timestamp, TR31Operations.normalizeOptionalBlocks(timestamp));
    }

    @Test
    void rejectsMalformedOptionalDataByIdentifier() {
        for (String compact : java.util.List.of(
                "0100AL040102", "0100BI0600AB", "0100CT0600!@@@", "0100DA0701B0TEX",
                "0100IK0801020304", "0100KV040!@#", "0100LB02\u0001x", "0100WP030004")) {
            assertThrows(IllegalArgumentException.class, () -> TR31Operations.normalizeOptionalBlocks(compact), compact);
        }
    }

    @Test
    void warnsWhenParsingSyntheticLegacyKsFixture() throws Exception {
        TR31Operations.TR31Header header = TR31Operations.TR31Header.parse("B0024P0TE00E0100KS08ABCD");
        assertTrue(header.getDiagnostics().stream().anyMatch(message -> message.contains("legacy CryptoCarver KS")));
    }

    @Test
    void wrapRejectsEmptyOddAndNonHexClearKeys() {
        String kbpk = "0123456789ABCDEFFEDCBA9876543210";
        for (String key : java.util.List.of("", "0", "BADHEX", "0011ZZ")) {
            assertThrows(IllegalArgumentException.class,
                    () -> TR31Operations.wrapKey(kbpk, key, "P0", 'B', 'T', 'E', 'N'), key);
        }
    }

    @Test
    void validatesMatrixCombinations() {
        // Impossible: Symmetric TDES algorithm ('T') with Asymmetric Signature mode ('S')
        assertThrows(IllegalArgumentException.class, () -> TR31.validateMatrix('B', 'T', "P0", 'S', 'E'));

        // Impossible: Asymmetric RSA algorithm ('R') with Symmetric Derivation mode ('X')
        assertThrows(IllegalArgumentException.class, () -> TR31.validateMatrix('B', 'R', "P0", 'X', 'E'));

        // Impossible: AES algorithm ('A') using legacy TDES version ('B')
        assertThrows(IllegalArgumentException.class, () -> TR31.validateMatrix('B', 'A', "M3", 'G', 'E'));

        // Legacy warning on DUKPT usage but allowed
        // System.err will print the warning, but no exception thrown
        TR31.validateMatrix('B', 'T', "B1", 'E', 'E');

        // Valid combination
        TR31.validateMatrix('D', 'A', "M3", 'G', 'E');

        // 'V' (verify only) is a symmetric mode for MAC, PIN verification and card verification keys
        for (String usage : new String[]{"M0", "M3", "M6", "V0", "V1", "V2", "C0"}) {
            TR31.validateMatrix('D', 'T', usage, 'V', 'S');
            TR31.validateMatrix('D', 'A', usage, 'V', 'S');
            TR31.validateMatrix('B', 'T', usage, 'V', 'S');
        }
        // 'S' stays impossible on a symmetric algorithm
        assertThrows(IllegalArgumentException.class, () -> TR31.validateMatrix('D', 'A', "M3", 'S', 'E'));
    }

    @Test
    void verifyOnlyPinAndMacKeysRoundTrip() throws Exception {
        String kbpk = "1111111111111111222222222222222233333333333333334444444444444444";
        String key = "CB04A4CE4FA81CA73DBA2C6129C22345";
        for (String usage : new String[]{"V0", "M3", "C0"}) {
            String block = TR31Operations.wrapKey(kbpk, key, usage, 'D', 'T', 'V', 'S');
            String header = TR31Operations.parseHeader(block);
            assertTrue(!header.contains("ERROR"), usage + " V block reported an error: " + header);
        }
    }

    @Test
    void modeLabelsNeverNameTheWrongKeyFamily() {
        for (String usage : TR31Operations.KEY_USAGES.keySet()) {
            for (char mode : TR31Operations.MODES.keySet()) {
                String text = TR31Operations.getModeOfUseDescription(usage, mode);
                if (!usage.matches("M[0-8]")) {
                    assertTrue(!text.contains("MAC"), usage + "/" + mode + " -> " + text);
                }
                if (!usage.matches("V[0-5]")) {
                    assertTrue(!text.contains("PIN"), usage + "/" + mode + " -> " + text);
                }
            }
        }
    }

    @Test
    void modeOfUseDescriptionIsGenericWithoutUsageAndContextualWithIt() {
        assertEquals("Generate only", TR31Operations.getModeOfUseDescription('G'));
        assertEquals("Verify only", TR31Operations.getModeOfUseDescription('V'));
        assertEquals("PIN generation only", TR31Operations.getModeOfUseDescription("V0", 'G'));
        assertEquals("PIN verification only", TR31Operations.getModeOfUseDescription("V2", 'V'));
        assertEquals("MAC generate only", TR31Operations.getModeOfUseDescription("M0", 'G'));
        assertEquals("MAC generate and verify", TR31Operations.getModeOfUseDescription("M8", 'C'));
        assertEquals("Encrypt/decrypt, wrap/unwrap", TR31Operations.getModeOfUseDescription("P0", 'B'));
        assertEquals("Card verification value generation only", TR31Operations.getModeOfUseDescription("C0", 'G'));
        assertEquals("Generate only", TR31Operations.getModeOfUseDescription("D0", 'G'));
        assertTrue(TR31Operations.parseHeaderJson("D0144V0TG00S0000" + "0".repeat(128))
                .contains("\"modeDescription\":\"PIN generation only\""));
    }
}
