package com.cryptocarver.crypto;

import com.cryptocarver.utils.DataConverter;
import org.bouncycastle.asn1.ASN1BitString;
import org.bouncycastle.asn1.ASN1Encodable;
import org.bouncycastle.asn1.ASN1Integer;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.ASN1OctetString;
import org.bouncycastle.asn1.ASN1Primitive;
import org.bouncycastle.asn1.ASN1Sequence;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateFactory;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What goes in a field for the bytes of a file, in the form that the operation of that field reads. The
 * material is never written again: a binary one gets the lines of its PEM, or is shown in hexadecimal or Base64.
 */
public final class FileText {
    public enum Form {
        /** Keys, certificates, requests and revocation lists. */
        MATERIAL,
        /** A CMS, or else text of which not one byte can change. */
        CMS_OR_EXACT_TEXT,
        EXACT_TEXT,
        TEXT,
        HEX,
        BASE64
    }

    public enum Problem { EMPTY, KEYSTORE, NOT_MATERIAL, NOT_TEXT, NOT_EXACT }

    /** The file cannot go in the field without becoming something else. */
    public static final class Unsuitable extends Exception {
        private final Problem problem;

        private Unsuitable(Problem problem) {
            super(problem.name(), null, false, false);
            this.problem = problem;
        }

        public Problem problem() { return problem; }
    }

    private static final Pattern PEM = Pattern.compile("-----BEGIN ([A-Z0-9 ]+)-----([\\s\\S]*?)-----END \\1-----");
    private static final Pattern BASE64_ALONE = Pattern.compile("[A-Za-z0-9+/\\s]+={0,2}\\s*");
    private static final Pattern WRITTEN_BYTES = Pattern.compile("(?:0x)?[0-9A-Fa-f\\s:-]+");

    private FileText() { }

    public static String of(byte[] file, Form form) throws Unsuitable {
        if (file.length == 0) throw new Unsuitable(Problem.EMPTY);
        return switch (form) {
            case MATERIAL -> material(file);
            case CMS_OR_EXACT_TEXT -> {
                String cms = cms(file);
                yield cms == null ? exact(file) : cms;
            }
            case EXACT_TEXT -> exact(file);
            case TEXT -> {
                String text = readable(file);
                if (text == null) throw new Unsuitable(Problem.NOT_TEXT);
                yield tidy(text);
            }
            case HEX -> {
                String text = readable(file);
                yield text != null && (isWritten(tidy(text), WRITTEN_BYTES) || tidy(text).startsWith("-----BEGIN ") || derOf(tidy(text)) != null)
                        ? tidy(text) : DataConverter.bytesToHex(file);
            }
            case BASE64 -> {
                String text = readable(file);
                yield text == null ? Base64.getEncoder().encodeToString(file) : tidy(text);
            }
        };
    }

    private static String material(byte[] file) throws Unsuitable {
        String text = readable(file);
        if (text != null) {
            byte[] der = derOf(tidy(text));
            String label = der == null ? null : label(der);
            return label == null ? tidy(text) : pem(label, der);
        }
        if (isKeystore(file)) throw new Unsuitable(Problem.KEYSTORE);
        String label = label(file);
        if (label == null) throw new Unsuitable(Problem.NOT_MATERIAL);
        return pem(label, file);
    }

    /** The CMS of a file, binary or in any of the PEM it is written in, or null. */
    private static String cms(byte[] file) {
        String text = readable(file);
        if (text == null) return "PKCS7".equals(label(file)) ? pem("PKCS7", file) : null;
        Matcher block = PEM.matcher(text);
        byte[] der = block.find() ? derOf(block.group(2)) : derOf(tidy(text));
        return der != null && "PKCS7".equals(label(der)) ? pem("PKCS7", der) : null;
    }

    private static String exact(byte[] file) throws Unsuitable {
        String text = readable(file);
        if (text == null) throw new Unsuitable(Problem.NOT_TEXT);
        // A field keeps neither of them, so the bytes that are signed or checked would be others.
        if (text.indexOf('\r') >= 0 || text.startsWith("\uFEFF")) throw new Unsuitable(Problem.NOT_EXACT);
        return text;
    }

    /** Its text, or null when it is not text. */
    private static String readable(byte[] file) {
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file)).toString();
            return text.chars().allMatch(letter -> letter >= 32 && letter != 127 || letter == '\n' || letter == '\r' || letter == '\t') ? text : null;
        } catch (CharacterCodingException binary) {
            return null;
        }
    }

    private static String tidy(String text) { return text.replace("\uFEFF", "").replace("\r\n", "\n").strip(); }

    private static boolean isWritten(String text, Pattern form) { return form.matcher(text).matches(); }

    /** A structure written in Base64 without the lines of its PEM. */
    private static byte[] derOf(String text) {
        if (!isWritten(text, BASE64_ALONE) || isWritten(text, WRITTEN_BYTES)) return null;
        try {
            byte[] der = Base64.getDecoder().decode(text.replaceAll("\\s", ""));
            return sequence(der) == null ? null : der;
        } catch (IllegalArgumentException another) {
            return null;
        }
    }

    private static ASN1Sequence sequence(byte[] der) {
        try {
            return ASN1Primitive.fromByteArray(der) instanceof ASN1Sequence sequence ? sequence : null;
        } catch (IOException | RuntimeException notOne) {
            return null;
        }
    }

    private static String pem(String label, byte[] der) {
        return "-----BEGIN " + label + "-----\n" + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(der)
                + "\n-----END " + label + "-----";
    }

    private static boolean isKeystore(byte[] file) {
        if (file.length > 4 && ((file[0] & 0xFF) == 0xFE && (file[1] & 0xFF) == 0xED || (file[0] & 0xFF) == 0xCE && (file[1] & 0xFF) == 0xCE)) return true;
        ASN1Sequence outer = sequence(file);
        return outer != null && outer.size() >= 2 && outer.getObjectAt(0) instanceof ASN1Integer version && version.hasValue(3)
                && outer.getObjectAt(1) instanceof ASN1Sequence content && content.size() > 0
                && content.getObjectAt(0) instanceof ASN1ObjectIdentifier;
    }

    /** The name of its PEM, from what the structure is made of, or null. */
    static String label(byte[] der) {
        ASN1Sequence outer = sequence(der);
        if (outer == null || outer.size() == 0) return null;
        ASN1Encodable first = outer.getObjectAt(0);
        ASN1Encodable second = outer.size() > 1 ? outer.getObjectAt(1) : null;
        if (first instanceof ASN1ObjectIdentifier type) return type.getId().startsWith("1.2.840.113549.1.") ? "PKCS7" : null;
        if (first instanceof ASN1Sequence) {
            if (outer.size() == 2) return second instanceof ASN1BitString ? "PUBLIC KEY" : second instanceof ASN1OctetString ? "ENCRYPTED PRIVATE KEY" : null;
            return outer.size() == 3 ? signed(der) : null;
        }
        if (!(first instanceof ASN1Integer)) return null;
        if (second instanceof ASN1Sequence && outer.size() > 2 && outer.getObjectAt(2) instanceof ASN1OctetString) return "PRIVATE KEY";
        if (second instanceof ASN1OctetString) return "EC PRIVATE KEY";
        if (second instanceof ASN1Integer) return outer.size() == 2 ? "RSA PUBLIC KEY" : outer.size() == 9 ? "RSA PRIVATE KEY"
                : outer.size() == 6 ? "DSA PRIVATE KEY" : null;
        return null;
    }

    private static String signed(byte[] der) {
        try {
            CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der));
            return "CERTIFICATE";
        } catch (Exception another) {
            // It is not that one.
        }
        try {
            CertificateFactory.getInstance("X.509").generateCRL(new ByteArrayInputStream(der));
            return "X509 CRL";
        } catch (Exception another) {
            // Nor that.
        }
        try {
            PKCS10CertificationRequest request = new PKCS10CertificationRequest(der);
            return request.getSubject() != null && request.getSubjectPublicKeyInfo() != null ? "CERTIFICATE REQUEST" : null;
        } catch (IOException | RuntimeException another) {
            return null;
        }
    }
}
