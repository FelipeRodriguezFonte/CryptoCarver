package com.cryptocarver.model.process;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OutputFormatTest {
    private static final byte[] BYTES = {(byte) 0xFB, (byte) 0xEF, (byte) 0xFF, 0x01};

    private static ProcessDefinition.Node output(String type, String format) {
        ProcessDefinition.Node node = new ProcessDefinition.Node("out", type, "Out", 0, 0);
        if (format != null) node.configuration.put(OutputFormat.KEY, format);
        return node;
    }

    private static String written(String format, FlowValue value) {
        return OutputFormat.apply(output("CONSOLE_OUTPUT", format), value).render();
    }

    @Test void everyFormatIsWrittenFromTheBytesHoweverTheyArrive() {
        for (FlowValue arrives : List.of(FlowValue.binary(BYTES),
                FlowValue.hex("fbefff01".getBytes(StandardCharsets.US_ASCII)),
                FlowValue.base64("++//AQ==".getBytes(StandardCharsets.US_ASCII)),
                FlowValue.base64Url("--__AQ".getBytes(StandardCharsets.US_ASCII)))) {
            if (arrives.representation() != Representation.HEX) assertEquals("FBEFFF01", written("HEX", arrives));
            assertEquals("++//AQ==", written("BASE64", arrives), arrives.representation().name());
            assertEquals("--__AQ", written("BASE64URL", arrives), arrives.representation().name());
        }
    }

    @Test void automaticAndNoFormatLeaveTheValueAsItArrives() {
        FlowValue value = FlowValue.binary(BYTES);
        assertSame(value, OutputFormat.apply(output("CONSOLE_OUTPUT", null), value));
        assertSame(value, OutputFormat.apply(output("CONSOLE_OUTPUT", "AUTO"), value));
    }

    @Test void textIsReadAndWhatIsNotTextIsRefused() {
        assertEquals("ñ", written("TEXT_UTF8", FlowValue.base64("w7E=".getBytes(StandardCharsets.US_ASCII))));
        assertThrows(IllegalArgumentException.class, () -> written("TEXT_UTF8", FlowValue.binary(BYTES)));
    }

    @Test void aDigestComesOutInBase64FromAWholeProcess(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("digest.txt");
        ProcessDefinition process = new ProcessDefinition();
        ProcessDefinition.Node input = new ProcessDefinition.Node("in", "CONSOLE_INPUT", "In", 0, 0);
        input.configuration.put("value", "abc");
        ProcessDefinition.Node console = output("CONSOLE_OUTPUT", "BASE64");
        ProcessDefinition.Node saved = new ProcessDefinition.Node("file", "FILE_OUTPUT", "File", 0, 0);
        saved.configuration.put(OutputFormat.KEY, "BASE64");
        saved.configuration.put("path", file.toString());
        process.nodes.addAll(List.of(input, new ProcessDefinition.Node("hash", "HASH", "SHA-256", 0, 0), console, saved));
        process.connections.add(new ProcessDefinition.Connection("in", "hash"));
        process.connections.add(new ProcessDefinition.Connection("hash", "out"));
        process.connections.add(new ProcessDefinition.Connection("hash", "file"));

        assertEquals(Representation.BASE64, ProcessEngine.validate(process).get("out"));
        String digest = "ungWv48Bz+pBQUDeXa4iI7ADYaOWF3qctBD/YfIAFa0=";
        assertEquals(digest, ProcessEngine.execute(process).get("out").render());
        assertEquals(digest, Files.readString(file));
    }

    @Test void anUnknownFormatStopsTheProcessBeforeItRuns() {
        ProcessDefinition.Node node = output("FILE_OUTPUT", "BASE32");
        assertThrows(IllegalArgumentException.class, () -> ProcessEngine.getHandlerFor(node.type).validateConfiguration(node));
    }

    @Test void theFlowIsKnownWhileTheProcessIsHalfDrawn() {
        ProcessDefinition process = new ProcessDefinition();
        ProcessDefinition.Node encode = new ProcessDefinition.Node("encode", "BASE64_ENCODE", "Encode", 0, 0);
        ProcessDefinition.Node console = output("CONSOLE_OUTPUT", null);
        process.nodes.addAll(List.of(encode, console, new ProcessDefinition.Node("loose", "HASH", "Loose", 0, 0)));
        process.connections.add(new ProcessDefinition.Connection("encode", "out"));
        assertThrows(IllegalArgumentException.class, () -> ProcessEngine.validate(process));
        FlowRepresentations flow = new FlowRepresentations(process);
        assertEquals(Representation.BASE64, flow.inputs(console).get("input"));
        assertEquals(Representation.BASE64, flow.output(console));
    }
}
