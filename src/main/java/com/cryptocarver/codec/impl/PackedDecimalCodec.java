package com.cryptocarver.codec.impl;

import com.cryptocarver.codec.ByteFormat;
import com.cryptocarver.codec.Codec;
import com.cryptocarver.codec.CodecException;
import com.cryptocarver.util.DataConverter;

/** The number held by packed decimal bytes: two digits in each one, and in COMP-3 the sign in the last half. */
public class PackedDecimalCodec implements Codec {
    private final ByteFormat format;

    public PackedDecimalCodec(ByteFormat format) {
        this.format = format;
    }

    @Override
    public byte[] decode(String value) throws CodecException {
        String number = value.replaceAll("\\s", "");
        if (number.isEmpty()) return new byte[0];
        try {
            return format == ByteFormat.COMP3 ? DataConverter.decimalToComp3(number) : DataConverter.decimalToPackedBcd(number);
        } catch (IllegalArgumentException e) {
            throw new CodecException(e.getMessage(), e, format);
        }
    }

    @Override
    public String encode(byte[] bytes) throws CodecException {
        if (bytes.length == 0) return "";
        try {
            return format == ByteFormat.COMP3 ? DataConverter.comp3ToDecimal(bytes) : DataConverter.packedBcdToDecimal(bytes);
        } catch (IllegalArgumentException e) {
            throw new CodecException(e.getMessage(), e, format);
        }
    }
}
