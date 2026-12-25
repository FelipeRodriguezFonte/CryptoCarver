package com.cryptocarver.model;

import com.cryptocarver.model.ClipboardEntry.Format;
import com.cryptocarver.model.OperationDetail.Classification;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

/**
 * One datum of an operation: what it is called, what it holds and whether it went in or came out.
 *
 * <p>The name is kept in English and said in the language of the interface by
 * {@link com.cryptocarver.service.FactNames}. The id never changes with the language: it is what a
 * program that reads an exported session looks for.</p>
 */
public record OperationFact(String id, String name, String value, Kind kind, Classification classification,
                            Format encoding) {
    public enum Kind { INPUT, SETTING, OUTPUT }

    /** Shorter than this, two equal values say nothing about one coming from the other. */
    private static final int TELLING_BYTES = 4;

    public OperationFact {
        if (name == null || name.isBlank()) name = "Value";
        if (id == null || id.isBlank()) id = idOf(name);
        if (value == null) value = "";
        if (kind == null) kind = Kind.OUTPUT;
        if (classification == null) classification = Classification.PUBLIC;
        if (encoding == null) encoding = formatOf(name, value);
    }

    /**
     * How a value is written, judged with its name. By its looks alone a card number is hexadecimal and the name of a
     * server is Base64URL, and nobody would write them to be decoded.
     */
    public static Format formatOf(String name, String value) {
        String text = value.strip();
        Format looks = Format.inferFormat(text);
        return switch (looks) {
            case HEX -> text.length() >= 32 || text.length() >= 6 && (!text.matches("[\\d\\s]+") || BYTES.matcher(name).find()) ? looks : Format.TEXT;
            // Sixteen capitals and digits in a row are a code of something, as the header of a key block.
            case BASE64 -> text.length() >= 16 && !text.matches("[A-Z0-9]+") ? looks : Format.TEXT;
            case BASE64URL -> text.startsWith("ey") && text.indexOf('.') > 0
                    || text.length() >= 32 && text.indexOf('.') < 0 && !text.matches("[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-.*|[A-Z_-]+") ? looks : Format.TEXT;
            case JSON -> text.startsWith("{") || text.indexOf('{') > 0 || text.indexOf('"') > 0 ? looks : Format.TEXT;
            case UNKNOWN, BINARY_DESCRIPTION -> Format.TEXT;
            default -> looks;
        };
    }

    private static final java.util.regex.Pattern BYTES = java.util.regex.Pattern.compile(
            "(?i)kcv|key$|\\bmac\\b|\\biv\\b|block|component|hash|sha-|fingerprint|cryptogram|ar[qp]c|tag|nonce|salt|ciphertext");

    public static OperationFact of(String name, String value, Kind kind, Classification classification) {
        return new OperationFact(null, name, value, kind, classification, null);
    }

    public OperationFact named(String newId, String newName) {
        return new OperationFact(newId, newName, value, kind, classification, encoding);
    }

    public OperationFact classified(Classification other) {
        return new OperationFact(id, name, value, kind, ResultPresentationPolicy.max(classification, other), encoding);
    }

    /** How many bytes it holds, or null when it is not data but a choice. */
    public Integer byteCount() {
        return kind == Kind.SETTING ? null : ClipboardEntry.byteLength(value, encoding);
    }

    /** Whether both hold the same bytes, however each is written. */
    public boolean sameValueAs(OperationFact other) {
        if (other == null || value.isBlank() || other.value.isBlank()) return false;
        return value.equals(other.value) || canonical().equals(other.canonical());
    }

    /** Whether finding the same value in another step means that it was taken from there. */
    public boolean isTelling() {
        Integer bytes = byteCount();
        return bytes != null && bytes >= TELLING_BYTES;
    }

    private String canonical() {
        String compact = value.replaceAll("\\s", "");
        try {
            return switch (encoding) {
                case HEX -> compact.replaceAll("[^0-9A-Fa-f]", "").toUpperCase(Locale.ROOT);
                case BASE64 -> hex(Base64.getDecoder().decode(compact));
                case BASE64URL -> compact.indexOf('.') >= 0 ? hex(compact.getBytes(StandardCharsets.UTF_8))
                        : hex(Base64.getUrlDecoder().decode(compact));
                default -> hex(value.strip().getBytes(StandardCharsets.UTF_8));
            };
        } catch (IllegalArgumentException notWhatItLookedLike) {
            return hex(value.strip().getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String hex(byte[] bytes) { return HexFormat.of().withUpperCase().formatHex(bytes); }

    /** "KCV (VISA)" is {@code kcvVisa}. */
    public static String idOf(String name) {
        if (name.matches("\\d+(?:\\.\\d+)+")) return "oid_" + name.replace('.', '_');
        StringBuilder id = new StringBuilder();
        String plain = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        for (String word : plain.split("[^\\p{Alnum}]+")) {
            if (word.isEmpty()) continue;
            boolean initials = word.equals(word.toUpperCase(Locale.ROOT));
            String rest = initials ? word.substring(1).toLowerCase(Locale.ROOT) : word.substring(1);
            id.append(id.isEmpty() ? word.substring(0, 1).toLowerCase(Locale.ROOT) : word.substring(0, 1).toUpperCase(Locale.ROOT)).append(rest);
        }
        return id.isEmpty() ? "value" : Character.isDigit(id.charAt(0)) ? "n" + id : id.toString();
    }
}
