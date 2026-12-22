package com.cryptocarver.ui;

import com.cryptocarver.util.DataConverter;
import java.util.List;

/**
 * The bytes behind the text shown in the cipher output, so that the result can be reused as
 * input whatever its display format was. The tag is kept apart, and only for AEAD encryption.
 */
record CipherResult(byte[] data, byte[] tag, String format, String shownText) {

    /** Text and format to put in the input, which must decode to exactly the same bytes. */
    record Input(String text, String format) { }

    boolean isShownIn(String text) {
        return shownText != null && shownText.equals(text);
    }

    Input asInput(List<String> inputFormats) {
        if (format != null && inputFormats.contains(format) && !"Hexadecimal".equals(format)) {
            String text = SymmetricCipherCoordinator.formatOutputData(data, format);
            if (survivesInput(text)) return new Input(text, format);
        }
        return new Input(DataConverter.bytesToHex(data), "Hexadecimal");
    }

    /** Ciphertext shown as UTF-8 loses bytes, and the input drops the blanks around a text. */
    private boolean survivesInput(String text) {
        try {
            return java.util.Arrays.equals(data, SymmetricCipherCoordinator.parseInputData(text.trim(), format));
        } catch (IllegalArgumentException notDecodable) {
            return false;
        }
    }
}
