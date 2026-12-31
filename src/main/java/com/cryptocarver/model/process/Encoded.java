package com.cryptocarver.model.process;

import java.util.Base64;
import java.util.HexFormat;
import java.util.function.Supplier;

/** Reads a value written in Hex or Base64, and says so when it is not: the JDK names a character and its position. */
public final class Encoded {
    private Encoded() { }

    public static byte[] hex(String value) {
        return read(() -> HexFormat.of().parseHex(value), "hexadecimal");
    }

    public static byte[] base64(String value) {
        return read(() -> Base64.getDecoder().decode(value), "Base64");
    }

    public static byte[] base64Url(String value) {
        return read(() -> Base64.getUrlDecoder().decode(value), "Base64URL");
    }

    private static byte[] read(Supplier<byte[]> decoder, String encoding) {
        try {
            return decoder.get();
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("The value is not valid " + encoding, e);
        }
    }
}
