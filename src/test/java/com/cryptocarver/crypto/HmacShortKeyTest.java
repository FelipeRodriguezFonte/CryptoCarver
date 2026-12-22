package com.cryptocarver.crypto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.cryptocarver.util.DataConverter;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** RFC 4231, test case 2: a four-byte key, which HMAC allows. */
class HmacShortKeyTest {
    private static final byte[] DATA = "what do ya want for nothing?".getBytes(StandardCharsets.US_ASCII);

    @Test
    void acceptsTheShortKeyOfRfc4231() throws Exception {
        byte[] key = "Jefe".getBytes(StandardCharsets.US_ASCII);
        assertEquals("5BDCC146BF60754E6A042426089575C75A003F089D2739839DEC58B964EC3843",
                DataConverter.bytesToHex(MACOperations.generate(DATA, key, "HMAC-SHA256")));
    }

    @Test
    void stillRefusesAnEmptyKey() {
        assertThrows(IllegalArgumentException.class, () -> MACOperations.generate(DATA, new byte[0], "HMAC-SHA256"));
    }
}
