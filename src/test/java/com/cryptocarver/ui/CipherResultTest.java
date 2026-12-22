package com.cryptocarver.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class CipherResultTest {
    private static final List<String> FORMATS = List.of("Text (UTF-8)", "Hexadecimal", "Base64", "Binary");
    private static final byte[] CIPHERTEXT = {(byte) 0xFF, 0x00, (byte) 0x80, 0x41};

    @Test
    void keepsTheDisplayFormatWhenItHoldsTheSameBytes() {
        assertEquals(new CipherResult.Input("/wCAQQ==", "Base64"), input(CIPHERTEXT, "Base64"));
        assertEquals(new CipherResult.Input("hola ñ", "Text (UTF-8)"),
                input("hola ñ".getBytes(StandardCharsets.UTF_8), "Text (UTF-8)"));
    }

    @Test
    void fallsBackToHexadecimalWhenTheDisplayFormatWouldLoseBytes() {
        assertEquals(new CipherResult.Input("FF008041", "Hexadecimal"), input(CIPHERTEXT, "Text (UTF-8)"));
        assertEquals(new CipherResult.Input("FF008041", "Hexadecimal"), input(CIPHERTEXT, "C Array"));
        assertEquals(new CipherResult.Input("206120", "Hexadecimal"),
                input(" a ".getBytes(StandardCharsets.UTF_8), "Text (UTF-8)"));
    }

    private static CipherResult.Input input(byte[] data, String format) {
        return new CipherResult(data, null, format, "shown").asInput(FORMATS);
    }
}
