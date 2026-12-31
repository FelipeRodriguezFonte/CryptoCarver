package com.cryptocarver.model.process;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** How an output block writes what reaches it: always from the bytes, never from the letters of another encoding. */
public final class OutputFormat {
    public static final String KEY = "outputFormat";
    /** As it arrives, which is what the outputs did before they had a format. */
    public static final String AUTO = "AUTO";
    public static final List<String> OPTIONS = List.of(AUTO, Representation.HEX.name(), Representation.BASE64.name(),
            Representation.BASE64URL.name(), Representation.TEXT_UTF8.name());

    private OutputFormat() { }

    public static NodeParameter parameter() {
        return new NodeParameter(KEY, "module.process.param.outputFormat", ParameterKind.COMBO, OPTIONS, AUTO);
    }

    public static void validate(ProcessDefinition.Node node) {
        if (!OPTIONS.contains(of(node))) throw new IllegalArgumentException("Unknown output format: " + of(node));
    }

    /** What comes out of the block when {@code incoming} is what reaches it. */
    public static Representation representation(ProcessDefinition.Node node, Representation incoming) {
        return isAuto(node) ? incoming : Representation.valueOf(of(node));
    }

    public static FlowValue apply(ProcessDefinition.Node node, FlowValue value) {
        if (isAuto(node) || value.representation() == Representation.valueOf(of(node))) return value;
        byte[] bytes = FlowConversion.decode(value);
        Representation target = Representation.valueOf(of(node));
        return target == Representation.TEXT_UTF8 ? FlowValue.text(text(bytes), StandardCharsets.UTF_8)
                : FlowConversion.encode(bytes, target);
    }

    private static boolean isAuto(ProcessDefinition.Node node) { return AUTO.equals(of(node)); }

    private static String of(ProcessDefinition.Node node) {
        String format = node.configuration == null ? null : node.configuration.get(KEY);
        return format == null || format.isBlank() ? AUTO : format;
    }

    /** Bytes that are not text would be written as question marks, and the value would be lost without a word. */
    private static String text(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException notText) {
            throw new IllegalArgumentException("The value is not UTF-8 text: choose Hex or Base64 as the output format", notText);
        }
    }
}
