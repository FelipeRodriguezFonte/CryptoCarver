package com.cryptocarver.crypto;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * ISO/IEC 9797-1 algorithms 2, 4 and 6 with the keys and the data of the examples of the standard:
 * K=0123456789ABCDEF, K'=FEDCBA9876543210 and "Now is the time for all ", which fills three blocks exactly.
 *
 * <p>The expected values were calculated with OpenSSL, block by block, and not copied from the annex. The same
 * calculation gives A1C72E74EA3FA9B6 for algorithm 3 with padding method 1, the published X9.19 example.</p>
 */
class MACOperationsIso9797Test {
    private static final byte[] KEY = hex("0123456789ABCDEFFEDCBA9876543210");
    private static final byte[] DATA = "Now is the time for all ".getBytes(StandardCharsets.US_ASCII);

    @Test
    void algorithm2UsesAllThreePaddingMethods() throws Exception {
        assertArrayEquals(hex("541567CB"), MACOperations.generateISO9797Alg2(DATA, KEY, MACOperations.Iso9797Padding.METHOD_1, 32));
        assertArrayEquals(hex("A888D311"), MACOperations.generateISO9797Alg2(DATA, KEY, MACOperations.Iso9797Padding.METHOD_2, 32));
        assertArrayEquals(hex("B3031918"), MACOperations.generateISO9797Alg2(DATA, KEY, MACOperations.Iso9797Padding.METHOD_3, 32));
    }

    @Test
    void algorithm4UsesInitialAndFinalTransformations() throws Exception {
        assertArrayEquals(hex("AD3502B7"), MACOperations.generateISO9797Alg4(DATA, KEY, MACOperations.Iso9797Padding.METHOD_1, 32));
        assertArrayEquals(hex("61C333E3"), MACOperations.generateISO9797Alg4(DATA, KEY, MACOperations.Iso9797Padding.METHOD_2, 32));
        assertArrayEquals(hex("952AF838"), MACOperations.generateISO9797Alg4(DATA, KEY, MACOperations.Iso9797Padding.METHOD_3, 32));
    }

    @Test
    void algorithm6XorsTheTwoAlgorithm4Chains() throws Exception {
        assertArrayEquals(hex("0F55A76576D045E7"), MACOperations.generateISO9797Alg6(DATA, KEY, MACOperations.Iso9797Padding.METHOD_1, 64));
        assertArrayEquals(hex("629F4A0400BD51AF"), MACOperations.generateISO9797Alg6(DATA, KEY, MACOperations.Iso9797Padding.METHOD_2, 64));
        assertArrayEquals(hex("058AAED787CFB80B"), MACOperations.generateISO9797Alg6(DATA, KEY, MACOperations.Iso9797Padding.METHOD_3, 64));
    }

    /** 22 bytes: the zeros that complete the last block are still added. */
    @Test
    void dataThatLeavesABlockHalfFullIsCompleted() throws Exception {
        byte[] data = "Now is the time for it".getBytes(StandardCharsets.US_ASCII);
        assertArrayEquals(hex("9EBC16438BAD047C"), MACOperations.generateISO9797Alg2(data, KEY, 1, 64));
        assertArrayEquals(hex("A9878BCC5DE3DB73"), MACOperations.generateISO9797Alg2(data, KEY, 3, 64));
        assertArrayEquals(hex("05F1084C1DE3A33D"), MACOperations.generateISO9797Alg4(data, KEY, 1, 64));
        assertArrayEquals(hex("F3552B36FE885BE6"), MACOperations.generateISO9797Alg6(data, KEY, 3, 64));
    }

    /** Eight bytes are one block, and algorithms 4 and 6 need two: padding method 1 no longer adds the second. */
    @Test
    void aSingleFullBlockIsTooShortForAlgorithms4And6() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> MACOperations.generateISO9797Alg4(new byte[8], KEY, 1, 64));
        assertThrows(IllegalArgumentException.class, () -> MACOperations.generateISO9797Alg6(new byte[8], KEY, 1, 64));
        org.junit.jupiter.api.Assertions.assertEquals(8, MACOperations.generateISO9797Alg2(new byte[8], KEY, 1, 64).length);
        org.junit.jupiter.api.Assertions.assertEquals(8, MACOperations.generateISO9797Alg4(new byte[8], KEY, 3, 64).length);
    }

    @Test
    void algorithmsRejectInvalidKeyAndTooShortAlgorithm4Input() {
        assertThrows(IllegalArgumentException.class, () -> MACOperations.generateISO9797Alg2(DATA, new byte[8], 1, 64));
        assertThrows(IllegalArgumentException.class, () -> MACOperations.generateISO9797Alg4(new byte[0], KEY, 1, 64));
        assertThrows(IllegalArgumentException.class, () -> MACOperations.generateISO9797Alg6(DATA, KEY, 1, 65));
    }

    private static byte[] hex(String value) {
        return java.util.HexFormat.of().parseHex(value);
    }
}
