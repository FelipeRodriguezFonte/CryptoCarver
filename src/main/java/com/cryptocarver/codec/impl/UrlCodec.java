package com.cryptocarver.codec.impl;

import com.cryptocarver.codec.ByteFormat;
import com.cryptocarver.codec.Codec;
import com.cryptocarver.codec.CodecException;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** The encoding of a form field in a URL: a space is «+» and any byte that is not a plain letter or digit, «%XX». */
public class UrlCodec implements Codec {
    private static final String PLAIN = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789.-*_";

    @Override
    public byte[] decode(String value) throws CodecException {
        byte[] source = value.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(source.length);
        for (int i = 0; i < source.length; i++) {
            if (source[i] != '%') {
                bytes.write(source[i] == '+' ? ' ' : source[i]);
                continue;
            }
            int high = i + 2 < source.length ? Character.digit(source[i + 1], 16) : -1;
            int low = i + 2 < source.length ? Character.digit(source[i + 2], 16) : -1;
            if (high < 0 || low < 0) {
                throw new CodecException("Incomplete URL escape: % needs two hexadecimal digits", ByteFormat.URL, i);
            }
            bytes.write(high << 4 | low);
            i += 2;
        }
        return bytes.toByteArray();
    }

    @Override
    public String encode(byte[] bytes) throws CodecException {
        StringBuilder result = new StringBuilder(bytes.length * 3);
        for (byte each : bytes) {
            if (each == ' ') result.append('+');
            else if (PLAIN.indexOf(each) >= 0) result.append((char) each);
            else result.append(String.format("%%%02X", each));
        }
        return result.toString();
    }
}
