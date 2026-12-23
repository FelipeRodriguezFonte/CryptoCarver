package com.cryptocarver.asn1;

import org.bouncycastle.asn1.ASN1InputStream;
import org.bouncycastle.asn1.ASN1Primitive;

import java.io.ByteArrayInputStream;
import java.util.Arrays;

/** Validates that one ASN.1 object is fully consumed and encoded canonically as DER. */
public final class DerValidator {
    private DerValidator() { }

    /** How the bytes are written: canonical, valid but not canonical, with something behind, or not ASN.1. */
    public enum Form { DER, BER, TRAILING, INVALID }

    public record Report(Form form, String message, int inputBytes, int canonicalBytes) {
        public boolean validDer() { return form == Form.DER; }
    }

    public static Report validate(byte[] input) {
        if (input == null || input.length == 0) return new Report(Form.INVALID, "Input is empty", 0, 0);
        try (ASN1InputStream stream = new ASN1InputStream(new ByteArrayInputStream(input))) {
            ASN1Primitive object = stream.readObject();
            if (object == null) return new Report(Form.INVALID, "No ASN.1 object found", input.length, 0);
            if (stream.readObject() != null) return new Report(Form.TRAILING, "Trailing ASN.1 object or bytes found", input.length, 0);
            byte[] canonical = object.getEncoded("DER");
            if (!Arrays.equals(input, canonical)) {
                return new Report(Form.BER, "Valid BER but not canonical DER", input.length, canonical.length);
            }
            return new Report(Form.DER, "Canonical DER", input.length, canonical.length);
        } catch (Exception e) {
            return new Report(Form.INVALID, "Invalid ASN.1: " + e.getMessage(), input.length, 0);
        }
    }

    /** Re-encodes exactly one ASN.1 object as canonical DER; rejects trailing objects. */
    public static byte[] canonicalize(byte[] input) throws Exception {
        if (input == null || input.length == 0) throw new IllegalArgumentException("Input is empty");
        try (ASN1InputStream stream = new ASN1InputStream(new ByteArrayInputStream(input))) {
            ASN1Primitive object = stream.readObject();
            if (object == null || stream.readObject() != null) throw new IllegalArgumentException("Input must contain exactly one ASN.1 object");
            return object.getEncoded("DER");
        }
    }
}
