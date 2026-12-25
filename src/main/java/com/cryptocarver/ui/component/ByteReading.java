package com.cryptocarver.ui.component;

import com.cryptocarver.service.I18nService;
import com.cryptocarver.util.DataConverter;
import com.cryptocarver.util.InputValidator;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.stream.Collectors;

/**
 * What a data field holds: its format and size, or what is wrong with it. The message never
 * repeats the content, only its length and positions, so it is safe under a key field.
 */
public record ByteReading(State state, int bytes, String message) {
    public enum State {
        EMPTY,
        READY,
        /** Not usable yet, but typing more can still complete it. */
        UNFINISHED,
        WRONG
    }

    /** What an operation drops before it reads the digits. It differs, so the message must follow it. */
    public enum Separators {
        NONE(""),
        SPACES("\\s+"),
        SPACES_COLONS_DASHES("[\\s:-]+"),
        DUMP("0[xX]|[\\s,:\\u00A0-]+"),
        ANYTHING("0[xX]|[^0-9A-Fa-f]+");

        private final String pattern;

        Separators(String pattern) {
            this.pattern = pattern;
        }

        String strip(String text) {
            return pattern.isEmpty() ? text : text.replaceAll(pattern, "");
        }
    }

    private static final ByteReading NOTHING = new ByteReading(State.EMPTY, 0, "");
    private static final String HEX = "Hexadecimal";

    /** Reads hexadecimal; {@code lengths} are the only sizes in bytes the operation takes, or none for any. */
    public static ByteReading hex(String text, Separators separators, int... lengths) {
        if (text == null || text.isBlank()) return NOTHING;
        if (separators == Separators.ANYTHING && otherFormat(text.strip()) != null) {
            return wrong("bytes.info.notHexButLooksLike", otherFormat(text.strip()));
        }
        String digits = separators.strip(text.strip());
        int wrong = firstNonHex(digits);
        if (wrong >= 0) {
            if (firstNonHex(digits.replaceAll("[\\s:-]", "")) < 0) return wrong("bytes.info.separators");
            String looksLike = otherFormat(text.strip());
            return looksLike == null ? wrong("bytes.info.notHex", positionOf(text, separators))
                    : wrong("bytes.info.notHexButLooksLike", looksLike);
        }
        if (digits.isEmpty()) return NOTHING;
        int bytes = digits.length() / 2;
        int longest = Arrays.stream(lengths).max().orElse(Integer.MAX_VALUE);
        if (digits.length() % 2 != 0) {
            return new ByteReading(bytes < longest ? State.UNFINISHED : State.WRONG, bytes,
                    label(HEX) + " · " + describe("bytes.info.odd", digits.length()));
        }
        if (lengths.length > 0 && Arrays.stream(lengths).noneMatch(length -> length == bytes)) {
            return new ByteReading(bytes < longest ? State.UNFINISHED : State.WRONG, bytes,
                    label(HEX) + " · " + describe("bytes.info.length", count(bytes), listOf(lengths)));
        }
        return ready(HEX, bytes);
    }

    /** Reads {@code text} the way an operation with a format selector does. */
    public static ByteReading of(String text, String format) {
        if (text == null || text.isBlank() || format == null) return NOTHING;
        String value = text.strip();
        return switch (format) {
            case "Hexadecimal", "Hex" -> hex(value, Separators.SPACES);
            case "Base64" -> decoded(format, value, () -> Base64.getDecoder().decode(value.replaceAll("\\s", "")).length);
            case "Base64URL" -> decoded(format, value, () -> Base64.getUrlDecoder().decode(value.replaceAll("\\s", "")).length);
            case "Base64 / Base64URL" -> decoded(value.matches("(?s).*[-_].*") ? "Base64URL" : "Base64", value,
                    () -> DataConverter.decodeBase64Flexible(value.replaceAll("\\s", "")).length);
            case "Base64 (PEM)" -> decoded(format, value, () -> DataConverter.decodeBase64Flexible(value).length);
            case "Binary" -> decoded(format, value, () -> DataConverter.binaryToBytes(value).length);
            case "Text (UTF-8)", "UTF-8", "Text" -> text(value);
            default -> NOTHING;
        };
    }

    /** Text that the operation takes as UTF-8 whatever it looks like. */
    public static ByteReading text(String value) {
        if (value == null || value.isEmpty()) return NOTHING;
        return ready("Text (UTF-8)", value.getBytes(StandardCharsets.UTF_8).length);
    }

    static ByteReading ready(String format, int bytes) {
        return new ByteReading(State.READY, bytes, label(format) + " · " + count(bytes));
    }

    static ByteReading invalid(String format) {
        return wrong("bytes.info.notValid", label(format));
    }

    static String count(int bytes) {
        return bytes == 1 ? describe("bytes.info.one") : describe("bytes.info.many", bytes);
    }

    private interface Decoder {
        int length();
    }

    private static ByteReading decoded(String format, String value, Decoder decoder) {
        try {
            InputValidator.validateInput(value, format);
            return ready(format, decoder.length());
        } catch (RuntimeException unreadable) {
            return invalid(format);
        }
    }

    private static ByteReading wrong(String key, Object... arguments) {
        return new ByteReading(State.WRONG, 0, describe(key, arguments));
    }

    private static int firstNonHex(String text) {
        for (int index = 0; index < text.length(); index++) {
            if (Character.digit(text.charAt(index), 16) < 0 || text.charAt(index) > 'f') return index;
        }
        return -1;
    }

    /** Where the first unusable character is in the field itself, separators included. */
    private static int positionOf(String text, Separators separators) {
        for (int index = 0; index < text.length(); index++) {
            if (firstNonHex(separators.strip(text.substring(index, index + 1))) >= 0) return index + 1;
        }
        return 1;
    }

    /** Only what cannot be a slip while typing hexadecimal. */
    private static String otherFormat(String text) {
        if (text.startsWith("-----BEGIN ")) return "PEM";
        if (text.startsWith("{")) return "JSON";
        String compact = text.replaceAll("\\s", "");
        if (compact.length() < 16 || compact.length() % 4 != 0 || !compact.matches("[A-Za-z0-9+/]+={0,2}")) return null;
        long foreign = compact.chars().filter(character -> Character.digit(character, 16) < 0).count();
        return foreign * 4 >= compact.length() ? "Base64" : null;
    }

    private static String listOf(int... lengths) {
        String all = Arrays.stream(lengths).sorted().distinct().mapToObj(String::valueOf)
                .collect(Collectors.joining(", "));
        int last = all.lastIndexOf(", ");
        return last < 0 ? all : all.substring(0, last) + " " + describe("bytes.info.or") + " " + all.substring(last + 2);
    }

    private static String label(String format) {
        return switch (format) {
            case "Hex" -> HEX;
            case "UTF-8", "Text", "Text (UTF-8)" -> describe("bytes.info.format.text");
            case "ASCII" -> describe("bytes.info.format.ascii");
            case "Binary" -> describe("bytes.info.format.binary");
            default -> format;
        };
    }

    private static String describe(String key, Object... arguments) {
        Object[] plain = Arrays.stream(arguments).map(String::valueOf).toArray();
        return I18nService.getInstance().text(key, plain);
    }
}
