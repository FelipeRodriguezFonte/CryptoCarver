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
        assertTrue(result.report().contains("KS ("));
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

        String parsed = modeLine(Tr31Logic.parseHeader(V0_GENERATE_BLOCK, key -> key).report());
        assertFalse(parsed.contains("MAC"));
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
