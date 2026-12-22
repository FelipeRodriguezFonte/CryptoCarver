package com.cryptocarver.crypto;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Published values: NIST FIPS 180-4 and FIPS 202 examples, and RFC 7693 appendices A and B. */
class HashOfficialVectorsTest {

    @ParameterizedTest(name = "{0} of ''{1}''")
    @CsvSource({
            "SHA-512/256, abc, 53048e2681941ef99b2e29b76b4c7dabe4c2d0c634fc6d46e0e2f13107e7af23",
            "SHA-512/256, abcdefghbcdefghicdefghijdefghijkefghijklfghijklmghijklmnhijklmnoijklmnopjklmnopqklmnopqrlmnopqrsmnopqrstnopqrstu, "
                    + "3928e184fb8690f840da3988121d31be65cb9d3ef83ee6146feac861e19b563a",
            "SHA3-384, '', 0c63a75b845e4f7d01107d852e4c2485c51a50aaaa94fc61995e71bbee983a2ac3713831264adb47fb6bd1e058d5f004",
            "SHA3-384, abc, ec01498288516fc926459f58e2c6ad8df9b473cb0fc08c2596da7cf0e49be4b298d88cea927ac7f539f1edf228376d25",
            "SHAKE128, '', 7f9c2ba4e88f827d616045507605853ed73b8093f6efbc88eb1a6eacfa66ef26",
            "SHAKE128, abc, 5881092dd818bf5cf8a3ddb793fbcba74097d5c526a6d35f97b83351940f2cc8",
            "SHAKE256, '', 46b9dd2b0ba88d13233b3feb743eeb243fcd52ea62b81b82b50c27646ed5762f"
                    + "d75dc4ddd8c0f200cb05019d67b592f6fc821c49479ab48640292eacb3b7c4be",
            "SHAKE256, abc, 483366601360a8771c6863080cc4114d8db44530f8f1e1ee4f94ea37e78b5739"
                    + "d5a15bef186a5386c75744c0527e1faa9f8726e462a12a4feb06bd8801e751e4",
            "BLAKE2b-512, abc, ba80a53f981c4d0d6a2797b69f12f6e94c212f14685ac4b74b12bb6fdbffa2d1"
                    + "7d87c5392aab792dc252d5de4533cc9518d38aa8dbf1925ab92386edd4009923",
            "BLAKE2s-256, abc, 508c5e8c327c14e2e1a72ba34eeb452f37458b209ed63a294d999b4c86675982"
    })
    void matchesThePublishedValue(String algorithm, String message, String expected) throws Exception {
        assertEquals(expected, hex(HashOperations.calculateHash(ascii(message), algorithm)));
    }

    @Test
    void blake2b256IsParameterisedByItsLengthAndNotATruncatedBlake2b512() throws Exception {
        byte[] short256 = HashOperations.calculateHash(ascii("abc"), "BLAKE2b-256");
        byte[] full512 = HashOperations.calculateHash(ascii("abc"), "BLAKE2b-512");
        // Same value as Python hashlib.blake2b(digest_size=32); the RFC has no BLAKE2b-256 example.
        assertEquals("bddd813c634239723171ef3fee98579b94964e3bb1cb3e427262c8c068d52319", hex(short256));
        assertFalse(Arrays.equals(short256, Arrays.copyOf(full512, 32)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"SHAKE128", "SHAKE256"})
    void aShorterShakeOutputIsThePrefixOfALongerOne(String algorithm) throws Exception {
        byte[] longest = HashOperations.calculateHash(ascii("abc"), algorithm, 200);
        assertEquals(200, longest.length);
        for (int length : new int[] {1, 16, 32, 64, 137}) {
            assertArrayEquals(Arrays.copyOf(longest, length),
                    HashOperations.calculateHash(ascii("abc"), algorithm, length));
        }
    }

    @Test
    void onlyShakeTakesAnOutputLength() throws Exception {
        for (String algorithm : HashOperations.SUPPORTED_ALGORITHMS) {
            assertEquals(algorithm.startsWith("SHAKE"), HashOperations.hasSelectableOutputLength(algorithm), algorithm);
        }
        assertEquals(32, HashOperations.calculateHash(ascii("abc"), "SHA-256", 5).length);
        assertEquals(32, HashOperations.defaultOutputLength("SHAKE128"));
        assertEquals(64, HashOperations.defaultOutputLength("SHAKE256"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0", "-1", "65537", "12.5", "abc", "99999999999"})
    void rejectsAnOutputLengthOutsideTheRange(String value) {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> HashOperations.parseOutputLength(value));
        assertTrue(error.getMessage().contains("between 1 and 65536"), error.getMessage());
    }

    @Test
    void acceptsBothEndsOfTheRange() {
        assertEquals(1, HashOperations.parseOutputLength("1"));
        assertEquals(65536, HashOperations.parseOutputLength(" 65536 "));
    }

    private static byte[] ascii(String text) { return text.getBytes(StandardCharsets.US_ASCII); }

    private static String hex(byte[] bytes) { return HexFormat.of().formatHex(bytes); }
}
