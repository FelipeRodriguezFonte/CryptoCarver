package com.cryptocarver.crypto;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AES-CCM against NIST SP 800-38C appendix C, RFC 3610 section 8 and the NIST CAVP CCM vectors. */
class AesCcmOfficialVectorsTest {
    private static final String SP800_38C_KEY = "404142434445464748494a4b4c4d4e4f";

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "SP 800-38C example 1, " + SP800_38C_KEY + ", 10111213141516, 0001020304050607, 20212223, 7162015b4dac255d, 4",
            "SP 800-38C example 2, " + SP800_38C_KEY + ", 1011121314151617, 000102030405060708090a0b0c0d0e0f, "
                    + "202122232425262728292a2b2c2d2e2f, d2a1f0e051ea5f62081a7792073d593d1fc64fbfaccd, 6",
            "SP 800-38C example 3, " + SP800_38C_KEY + ", 101112131415161718191a1b, 000102030405060708090a0b0c0d0e0f10111213, "
                    + "202122232425262728292a2b2c2d2e2f3031323334353637, "
                    + "e3b201a9f5b71a7a9b1ceaeccd97e70b6176aad9a4428aa5484392fbc1b09951, 8",
            "RFC 3610 packet vector 1, c0c1c2c3c4c5c6c7c8c9cacbcccdcecf, 00000003020100a0a1a2a3a4a5, 0001020304050607, "
                    + "08090a0b0c0d0e0f101112131415161718191a1b1c1d1e, "
                    + "588c979a61c663d2f066d0c2c0f989806d5f6b61dac38417e8d12cfdf926e0, 8",
            "CAVP DVPT256 count 225, 314a202f836f9f257e22d8c11757832ae5131d357a72df88f3eff0ffcee0da4e, a544218dadd3c10583db49cf39, "
                    + "3c0e2815d37d844f7ac240ba9d6e3a0b2a86f706e885959e09a1005e024f6907, "
                    + "e8de970f6ee8e80ede933581b5bcf4d837e2b72baa8b00c3, "
                    + "8d34cdca37ce77be68f65baf3382e31efa693e63f914a781367f30f2eaad8c063ca50795acd90203, 16"
    })
    void matchesThePublishedCiphertextAndTag(String name, String key, String nonce, String aad, String plain,
            String expected, int tagLength) throws Exception {
        String algorithm = "AES-" + hex(key).length * 8;
        byte[] sealed = SymmetricCipher.encrypt(hex(plain), hex(key), algorithm, "CCM", "NoPadding", hex(nonce), hex(aad), tagLength);
        assertEquals(expected, HexFormat.of().formatHex(sealed));
        assertArrayEquals(hex(plain), SymmetricCipher.decrypt(sealed, hex(key), algorithm, "CCM", "NoPadding",
                hex(nonce), hex(aad), tagLength));
    }

    /** Example 4 authenticates 65536 bytes of AAD, which changes how CCM encodes their length. */
    @Test
    void matchesSp80038cExample4WithLongAssociatedData() throws Exception {
        byte[] aad = new byte[65536];
        for (int i = 0; i < aad.length; i++) aad[i] = (byte) i;
        byte[] sealed = SymmetricCipher.encrypt(
                hex("202122232425262728292a2b2c2d2e2f303132333435363738393a3b3c3d3e3f"), hex(SP800_38C_KEY),
                "AES-128", "CCM", "NoPadding", hex("101112131415161718191a1b1c"), aad, 14);
        assertEquals("69915dad1e84c6376a68c2967e4dab615ae0fd1faec44cc484828529463ccf72"
                + "b4ac6bec93e8598e7f0dadbcea5b", HexFormat.of().formatHex(sealed));
    }

    @ParameterizedTest
    @ValueSource(strings = {"AES-128", "AES-192", "AES-256"})
    void appendsASixteenByteTagByDefaultForEveryKeySize(String algorithm) throws Exception {
        byte[] key = new byte[SymmetricCipher.getKeyLength(algorithm)];
        byte[] nonce = new byte[SymmetricCipher.getRecommendedIvLength(algorithm, "CCM")];
        byte[] plain = hex("00112233445566778899");
        assertEquals(12, nonce.length);
        byte[] sealed = SymmetricCipher.encrypt(plain, key, algorithm, "CCM", "NoPadding", nonce, hex("aa"));
        assertEquals(plain.length + 16, sealed.length);
        assertArrayEquals(plain, SymmetricCipher.decrypt(sealed, key, algorithm, "CCM", "NoPadding", nonce, hex("aa")));
    }

    @Test
    void rejectsATamperedTagAndOtherAssociatedData() throws Exception {
        byte[] key = new byte[16];
        byte[] nonce = new byte[12];
        byte[] sealed = SymmetricCipher.encrypt(hex("010203"), key, "AES-128", "CCM", "NoPadding", nonce, hex("aa"));
        assertThrows(Exception.class,
                () -> SymmetricCipher.decrypt(sealed, key, "AES-128", "CCM", "NoPadding", nonce, hex("ab")));
        sealed[sealed.length - 1] ^= 1;
        assertThrows(Exception.class,
                () -> SymmetricCipher.decrypt(sealed, key, "AES-128", "CCM", "NoPadding", nonce, hex("aa")));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 6, 14, 16})
    void rejectsANonceOutsideSevenToThirteenBytes(int length) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> SymmetricCipher.encrypt(
                new byte[1], new byte[16], "AES-128", "CCM", "NoPadding", new byte[length], null));
        if (length > 0) assertTrue(error.getMessage().contains("7 to 13 bytes"), error.getMessage());
    }

    @Test
    void rejectsOtherTagLengthsAndCiphersOtherThanAes() {
        for (int tagLength : new int[] {0, 5, 15, 18}) {
            assertThrows(IllegalArgumentException.class, () -> SymmetricCipher.encrypt(
                    new byte[1], new byte[16], "AES-128", "CCM", "NoPadding", new byte[12], null, tagLength));
        }
        assertThrows(IllegalArgumentException.class, () -> SymmetricCipher.encrypt(
                new byte[1], new byte[16], "AES-128", "GCM", "NoPadding", new byte[12], null, 12));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> SymmetricCipher.encrypt(
                new byte[8], new byte[24], "3DES (Triple DES)", "CCM", "NoPadding", new byte[12], null));
        assertTrue(error.getMessage().contains("requires AES"), error.getMessage());
    }

    private static byte[] hex(String value) { return HexFormat.of().parseHex(value); }
}
