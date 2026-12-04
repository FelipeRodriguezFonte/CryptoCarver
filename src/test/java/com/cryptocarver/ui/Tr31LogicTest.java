package com.cryptocarver.ui;

import com.cryptocarver.crypto.Tr31TestVectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class Tr31LogicTest {
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3})
    void unwrapsPublishedVectorsAndFormatsTheirAttributesWithoutFxml(int vector) throws Exception {
        var result = Tr31Logic.importBlock(Tr31TestVectors.protectionKeys[vector], Tr31TestVectors.blocks[vector]);
        assertEquals(Tr31TestVectors.keys[vector], result.unwrappedKey());
        assertEquals(String.valueOf(Tr31TestVectors.versions[vector]), result.header().versionId);
        assertTrue(result.report().contains("TR-31 KEY BLOCK IMPORT"));
        assertTrue(result.report().contains("Key Length: 16 bytes (32 hex characters)"));
    }

    @Test
    void validatesMissingProtectionKeyBeforeParsingSelectors() {
        var error = assertThrows(KeyDistributionValidation.class,
                () -> Tr31Logic.export("", "", null, null, null, null, null, "", key -> key));
        assertEquals("module.keys.tr31.required", error.messageKey());
        assertEquals("tr31KbpkExportField", error.fieldKey());
    }

    @Test
    void validatesInvalidKeyAgainstItsFieldWithoutLeakingItsValue() {
        var error = assertThrows(KeyDistributionValidation.class,
                () -> Tr31Logic.export(Tr31TestVectors.protectionKeys[1], "synthetic invalid value", null, null, null, null, null, "", key -> key));
        assertEquals("module.keys.tr31.keyInvalid", error.messageKey());
        assertEquals("tr31KeyToWrapField", error.fieldKey());
        assertFalse(error.toString().contains("synthetic invalid value"));
    }

    @Test
    void headerFormattingUsesSuppliedLocalizationAndPublicOptionalBlocks() throws Exception {
        var result = Tr31Logic.parseHeader(Tr31TestVectors.blocks[2], key -> "translated " + key);
        assertTrue(result.report().contains("translated module.keys.tr31.decoded"));
        assertTrue(result.report().contains("TRANSLATED MODULE.KEYS.TR31.HEADERWARNINGS"));
        assertTrue(result.report().contains("TDEA-DUKPT Key Serial Number"));
    }

    private static final String PIN_KBPK = "1111111111111111222222222222222233333333333333334444444444444444";
    private static final String V0_GENERATE_BLOCK = "D0144V0TG00S0000EA3E8282521A485E04253732E0F8B4160866811DE116135C0628172FA600EA6C4C715D8B5EC1583253A58B153E30E128799DD3493CB14EE9EE171DE59D26C633";

    private static String modeLine(String report) {
        return report.lines().filter(line -> line.startsWith("Mode of Use:")).findFirst().orElseThrow();
    }

    @Test
    void importOfPinVerificationKeyDescribesGenerateOnlyAsPinNotMac() throws Exception {
        var result = Tr31Logic.importBlock(PIN_KBPK, V0_GENERATE_BLOCK);
        String line = modeLine(result.report());
        assertEquals("Mode of Use:       G (PIN generation only)", line);
        assertFalse(line.contains("MAC"));
        assertTrue(result.report().contains("Key Usage:         V0 (PIN Verification Key (other))"));

        String parsed = Tr31Logic.parseHeader(V0_GENERATE_BLOCK, key -> key).report().lines()
                .filter(l -> l.contains("Mode of Use")).findFirst().orElseThrow();
        assertTrue(parsed.contains("PIN generation only"));
        assertFalse(parsed.contains("MAC"));
    }

    @Test
    void parseHeaderReportsTheStructuredBreakdown() throws Exception {
        String block = "B0120P0TE00N02000005EPB130000000000000000C9B9A79FD08660025B8C9108A7F5EF30ABBF825EFC3AA0E94A00191196736300972E67CE66500BA";
        String report = Tr31Logic.parseHeader(block, key -> key).report();
        assertTrue(report.contains("HEADER (16 characters)"));
        assertTrue(report.contains("OPTIONAL BLOCKS (24 characters)"));
        assertTrue(report.contains("ENCRYPTED KEY DATA (64 characters / 32 bytes)"));
        assertTrue(report.contains("KEY BLOCK AUTHENTICATOR (MAC) (16 characters / 8 bytes)"));
        assertTrue(report.contains("Proprietary"));
        assertFalse(report.contains("Unknown optional block"));
        assertTrue(report.contains("module.keys.tr31.parseOnlyNote"));
        // Long values continue on following rows without losing data.
        assertTrue(report.contains(block.substring(40, 88)));
        assertTrue(report.contains(block.substring(88, 104)));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "M3 - Retail MAC, G, MAC generate only",
            "V0 - PIN verification, C, PIN generation and verification",
            "P0 - PIN encryption, B, 'Encrypt/decrypt, wrap/unwrap'"
    })
    void exportReportDescribesModeOfUseInTheContextOfTheKeyUsage(String usage, String mode, String expected) throws Exception {
        var result = Tr31Logic.export(PIN_KBPK, "00112233445566778899AABBCCDDEEFF", "D", usage, "A", mode, "E", "", key -> key);
        assertEquals("Mode of Use:       " + mode + " (" + expected + ")", modeLine(result.report()));
    }
}
