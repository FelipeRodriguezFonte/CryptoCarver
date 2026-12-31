package com.cryptocarver.model.process;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.cryptocarver.model.process.Representation.*;
import static org.junit.jupiter.api.Assertions.*;

class FlowConversionTest {
    private static final byte[] BYTES = {0, (byte) 0xFB, (byte) 0xFF, 16};

    private static ProcessDefinition.Node node(String id, String type, String... settings) {
        ProcessDefinition.Node node = new ProcessDefinition.Node(id, type, id, 0, 0);
        node.configuration.putAll(NodeCatalog.defaultConfiguration(type));
        for (int i = 0; i < settings.length; i += 2) node.configuration.put(settings[i], settings[i + 1]);
        return node;
    }

    private static ProcessDefinition process(List<ProcessDefinition.Node> nodes, String... links) {
        ProcessDefinition process = new ProcessDefinition();
        process.name = "test";
        process.nodes.addAll(nodes);
        for (String link : links) {
            String[] part = link.split(" ");
            process.connections.add(new ProcessDefinition.Connection(part[0], part[1], part[2]));
        }
        return process;
    }

    @Test
    void theSameBytesArriveInEveryEncoding() {
        for (Representation from : List.of(BINARY, HEX, BASE64, BASE64URL)) {
            for (Representation to : List.of(BINARY, HEX, BASE64, BASE64URL)) {
                FlowValue arrived = FlowConversion.convert(FlowConversion.encode(BYTES, from), Set.of(to));
                assertEquals(to, arrived.representation());
                assertArrayEquals(BYTES, FlowConversion.decode(arrived), from + " to " + to);
            }
        }
        assertEquals("00FBFF10", FlowConversion.convert(FlowValue.binary(BYTES), Set.of(HEX)).render());
    }

    @Test
    void textAndComponentsAreNeverConverted() {
        for (Representation encoding : List.of(BINARY, HEX, BASE64, BASE64URL)) {
            assertNull(FlowConversion.arriving(TEXT_UTF8, Set.of(encoding)));
            assertNull(FlowConversion.arriving(encoding, Set.of(TEXT_UTF8)));
            assertNull(FlowConversion.arriving(HEX_COMPONENTS, Set.of(encoding)));
            assertNull(FlowConversion.arriving(encoding, Set.of(HEX_COMPONENTS)));
        }
        FlowValue text = FlowValue.text("1234", StandardCharsets.UTF_8);
        assertSame(text, FlowConversion.convert(text, Representation.standardValues()));
    }

    /** The file may hold the very text the decoder expects: its bytes in Hex would decode to the undecoded text. */
    @Test
    void aPortThatReadsTextIsNotConvertedTo() {
        assertNull(FlowConversion.arriving(BINARY, Set.of(HEX, TEXT_UTF8)));
        ProcessDefinition process = process(List.of(node("file", "FILE_INPUT", "path", "x"), node("decode", "HEX_DECODE")),
                "file decode input");
        assertThrows(ProcessNodeException.class, () -> ProcessEngine.validate(process));
    }

    @Test
    void whatThePortReadsIsLeftAsItIs() {
        FlowValue hex = FlowValue.hex("ab".getBytes(StandardCharsets.US_ASCII));
        assertSame(hex, FlowConversion.convert(hex, Representation.standardValues()));
        assertEquals(HEX, FlowConversion.arriving(HEX, Set.of(BINARY, HEX)));
    }

    @Test
    void aGeneratedKeyReachesABlockThatReadsHex() throws Exception {
        ProcessDefinition process = process(List.of(node("key", "AES_KEY_GENERATE"), node("kcv", "KCV", "method", "AES"),
                node("out", "CONSOLE_OUTPUT")), "key kcv key", "kcv out input");
        Map<String, FlowValue> direct = ProcessEngine.execute(process);
        String key = java.util.HexFormat.of().withUpperCase().formatHex(FlowConversion.decode(direct.get("key")));
        ProcessDefinition typed = process(List.of(node("kcv", "KCV", "method", "AES", "key", key), node("out", "CONSOLE_OUTPUT")), "kcv out input");
        assertEquals(ProcessEngine.execute(typed).get("out").render(), direct.get("out").render());
    }

    @Test
    void aValueThatCannotBeReadStopsTheBlockThatReceivesIt() {
        assertThrows(IllegalArgumentException.class,
                () -> FlowConversion.convert(FlowValue.hex("ABC".getBytes(StandardCharsets.US_ASCII)), Set.of(BINARY)));
    }

    @Test
    void theBlockAfterAConversionSeesWhatArrives() {
        ProcessDefinition process = process(List.of(node("text", "CONSOLE_INPUT", "value", "a"), node("hash", "HASH"),
                node("kcv", "KCV", "method", "SHA256")), "text hash payload", "hash kcv key");
        FlowRepresentations flow = new FlowRepresentations(process);
        assertEquals(BINARY, flow.output(process.nodes.get(1)));
        assertEquals(HEX, flow.arriving(process.connections.get(1)));
        assertEquals(Map.of("key", HEX), flow.inputs(process.nodes.get(2)));
        assertDoesNotThrow(() -> ProcessEngine.validate(process));
    }

    private static String best(String from, Representation outgoing, String to, String... occupied) {
        ProcessNodeHandler.PortDefinition port = PortSuggestion.best(node("from", from), outgoing, node("to", to), Set.of(occupied));
        return port == null ? null : port.name();
    }

    @Test
    void everyValueGoesToTheInputWhereItBelongs() {
        assertEquals("payload", best("CONSOLE_INPUT", TEXT_UTF8, "ENCRYPT"));
        assertEquals("key", best("AES_KEY_GENERATE", BINARY, "ENCRYPT"));
        assertEquals("iv", best("RANDOM_BYTES", BINARY, "ENCRYPT"));
        assertEquals("key", best("RANDOM_BYTES", BINARY, "ENCRYPT", "iv"));
        assertEquals("key", best("KDF_HKDF", BINARY, "MAC"));
        assertEquals("input", best("AES_KEY_GENERATE", BINARY, "HASH"));
        assertEquals("salt", best("RANDOM_BYTES", BINARY, "KDF_HKDF"));
        assertEquals("pan", best("CONSOLE_INPUT", TEXT_UTF8, "CVV_GENERATE"));
        assertEquals("cvkA", best("AES_KEY_GENERATE", BINARY, "CVV_GENERATE"));
        assertEquals("pin", best("CONSOLE_INPUT", TEXT_UTF8, "PIN_BLOCK_ENCODE"));
        assertEquals("pan", best("CONSOLE_INPUT", TEXT_UTF8, "PIN_BLOCK_ENCODE", "pin"));
        assertEquals("sk", best("EMV_SESSION_KEY", HEX, "EMV_ARQC_GENERATE"));
        assertEquals("signature", best("PQC_SIGN", BINARY, "PQC_VERIFY"));
    }

    @Test
    void withoutAPlaceForItNothingIsGuessed() {
        assertNull(best("CONSOLE_INPUT", TEXT_UTF8, "ENCRYPT", "payload"));
        assertNull(best("HASH", BINARY, "ENCRYPT", "payload"));
        assertNull(best("HASH", BINARY, "CONSOLE_INPUT"));
        assertNull(best("HASH", BINARY, "TRACK2_PARSE"));
    }
}
