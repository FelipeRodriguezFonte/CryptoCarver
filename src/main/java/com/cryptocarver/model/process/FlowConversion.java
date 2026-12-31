package com.cryptocarver.model.process;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

/**
 * The same bytes written in another way, so that a connection takes what the next block reads. Text is never
 * converted: «1234» may be four letters or two bytes, and only who draws the process knows which. For the same
 * reason nothing is converted for a port that also reads text, such as the one of a decoder: a file read as bytes
 * may hold the very text it expects.
 */
public final class FlowConversion {
    /** From the one that says most plainly what it carries. */
    private static final List<Representation> ENCODINGS = List.of(Representation.BINARY, Representation.HEX,
            Representation.BASE64, Representation.BASE64URL);

    private FlowConversion() { }

    /** How {@code outgoing} reaches a port that accepts {@code accepted}: as it is when it can, or null when it does not fit. */
    public static Representation arriving(Representation outgoing, Set<Representation> accepted) {
        if (accepted.isEmpty() || accepted.contains(outgoing)) return outgoing;
        if (!ENCODINGS.contains(outgoing) || accepted.contains(Representation.TEXT_UTF8)) return null;
        return ENCODINGS.stream().filter(accepted::contains).findFirst().orElse(null);
    }

    /** Whether the port can take it, converted or not; what is not known yet is given the benefit of the doubt. */
    public static boolean fits(Representation outgoing, ProcessNodeHandler.PortDefinition port) {
        return outgoing == null || arriving(outgoing, port.acceptedRepresentations()) != null;
    }

    static FlowValue convert(FlowValue value, Set<Representation> accepted) {
        if (value == null) return null;
        Representation target = arriving(value.representation(), accepted);
        return target == null || target == value.representation() ? value : encode(decode(value), target);
    }

    static FlowValue encode(byte[] bytes, Representation target) {
        return switch (target) {
            case BINARY -> FlowValue.binary(bytes);
            case HEX -> FlowValue.hex(HexFormat.of().withUpperCase().formatHex(bytes).getBytes(StandardCharsets.US_ASCII));
            case BASE64 -> FlowValue.base64(Base64.getEncoder().encode(bytes));
            case BASE64URL -> FlowValue.base64Url(Base64.getUrlEncoder().withoutPadding().encode(bytes));
            default -> throw new AssertionError(target);
        };
    }

    /** The bytes that the value stands for: those that hexadecimal or Base64 write, or the value itself. */
    public static byte[] decode(FlowValue value) {
        return switch (value.representation()) {
            case HEX -> Encoded.hex(value.render().replaceAll("\\s", ""));
            case BASE64 -> Encoded.base64(value.render().replaceAll("\\s", ""));
            case BASE64URL -> Encoded.base64Url(value.render().replaceAll("\\s", ""));
            default -> value.bytes();
        };
    }
}
