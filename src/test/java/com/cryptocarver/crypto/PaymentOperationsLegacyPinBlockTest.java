package com.cryptocarver.crypto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Legacy clear-block vectors and round trips.  The Visa-2/Visa-3 vectors are
 * the public examples in the EMV.COOL complete PIN-block table; IBM's public
 * PIN-profile documentation and the XFS4IoT pin-pad contract identify the
 * supported legacy names and their PAN-binding properties.
 */
class PaymentOperationsLegacyPinBlockTest {
    private static final String PAN = "43219876543210987";

    @Test
    void visa2PublicVectorAndRoundTrip() throws Exception {
        assertEquals("4123400555555555", PaymentOperations.encodePinBlock("1234", PAN, "VISA-2"));
        assertEquals("1234", PaymentOperations.decodePinBlock("4123400555555555", PAN, "VISA-2"));
    }

    @Test
    void visa3PublicVectorAndRoundTrip() throws Exception {
        assertEquals("1234F55555555555", PaymentOperations.encodePinBlock("1234", PAN, "VISA-3"));
        assertEquals("1234", PaymentOperations.decodePinBlock("1234F55555555555", PAN, "VISA-3"));
    }

    /** ISO 9564-1 format 3: the fill digits are random and only go from A to F. */
    @Test
    void iso3FillsWithRandomLettersOnly() throws Exception {
        java.util.HexFormat hex = java.util.HexFormat.of().withUpperCase();
        byte[] account = hex.parseHex("0000" + PAN.substring(PAN.length() - 13, PAN.length() - 1));
        java.util.Set<Character> used = new java.util.TreeSet<>();
        java.util.Set<String> blocks = new java.util.HashSet<>();
        for (int length = 4; length <= 12; length++) {
            String pin = "123456789012".substring(0, length);
            for (int round = 0; round < 50; round++) {
                String block = PaymentOperations.encodePinBlock(pin, PAN, "ISO-3");
                byte[] clear = hex.parseHex(block);
                for (int index = 0; index < clear.length; index++) clear[index] ^= account[index];
                String field = hex.formatHex(clear);
                assertEquals("3" + Integer.toHexString(length).toUpperCase() + pin, field.substring(0, 2 + length));
                assertTrue(field.substring(2 + length).matches("[A-F]+"), field);
                field.substring(2 + length).chars().forEach(letter -> used.add((char) letter));
                if (length == 4) blocks.add(block);
                assertEquals(pin, PaymentOperations.decodePinBlock(block, PAN, "ISO-3"));
            }
        }
        assertEquals(6, used.size());
        assertTrue(blocks.size() > 45, "only " + blocks.size() + " different blocks");
    }

    /** Blocks made before with digits in the fill are still read. */
    @Test
    void iso3BlocksWithOtherFillAreStillRead() throws Exception {
        byte[] block = java.util.HexFormat.of().parseHex("3412340123456789");
        byte[] account = java.util.HexFormat.of().parseHex("0000" + PAN.substring(PAN.length() - 13, PAN.length() - 1));
        for (int index = 0; index < block.length; index++) block[index] ^= account[index];
        assertEquals("1234", PaymentOperations.decodePinBlock(java.util.HexFormat.of().formatHex(block), PAN, "ISO-3"));
    }

    @Test
    void eciFormatsHaveExpectedLegacyAliases() throws Exception {
        assertEquals(PaymentOperations.encodePinBlock("1234", PAN, "ISO-0"),
                PaymentOperations.encodePinBlock("1234", PAN, "ECI-1"));
        String eci4 = PaymentOperations.encodePinBlock("1234", PAN, "ECI-4");
        assertEquals("1234", PaymentOperations.decodePinBlock(eci4, PAN, "ECI-4"));
        assertEquals("1234FFFFFFFFFFFF", PaymentOperations.encodePinBlock("1234", PAN, "ECI-2"));
        assertEquals("41234" + "F".repeat(11), PaymentOperations.encodePinBlock("1234", PAN, "ECI-3"));
        assertEquals("1234", PaymentOperations.decodePinBlock("1234FFFFFFFFFFFF", PAN, "ECI-2"));
        assertEquals("1234", PaymentOperations.decodePinBlock("41234" + "F".repeat(11), PAN, "ECI-3"));
    }

    @Test
    void translationReportWarnsForNonPanBoundFormats() throws Exception {
        String report = PaymentOperations.getTranslationDetails(
                "4123400555555555", PAN, "VISA-2", "VISA-3");
        assertTrue(report.contains("does not bind the PIN block to the PAN"));
    }

    @Test
    void translatedUiLabelsRemainRecognizedAsNonPanBound() throws Exception {
        String report = PaymentOperations.getTranslationDetails(
                "1234FFFFFFFFFFFF", PAN, "ECI-2 (no PAN binding)", "VISA-3");
        assertTrue(report.contains("does not bind the PIN block to the PAN"));
    }
}
