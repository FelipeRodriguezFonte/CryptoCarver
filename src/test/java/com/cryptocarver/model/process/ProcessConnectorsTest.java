package com.cryptocarver.model.process;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The inputs that each block shows with each of its options are the ones it uses, and take what it reads. */
class ProcessConnectorsTest {
    /** What these need is a file or a value without an input of its own. */
    private static final Set<String> NEEDS_MORE = Set.of("CMS_SIGN", "CMS_VERIFY", "CMS_ENVELOPE", "CMS_DEVELOPE",
            "CADES_BES_SIGN", "XMLDSIG_SIGN", "XMLDSIG_VERIFY", "PADES_SIGN", "PADES_VERIFY", "CERT_VALIDATE",
            "OPENPGP_ENCRYPT", "OPENPGP_DECRYPT", "OPENPGP_SIGN", "SDJWT_ISSUE_VC", "SDJWT_PRESENT", "MDOC_ISSUE", "VISA_HCE_LUK",
            "MC_DS_SUMMARY", "FILE_INPUT", "FILE_OUTPUT", "WSS_ENCRYPT_BODY", "WSS_DECRYPT_BODY", "WSS_SIGN_BODY",
            "WSS_VERIFY_SIGNATURE", "WSS_USERNAME_TOKEN_ADD", "WSS_USERNAME_TOKEN_VERIFY", "CRYPTO", "ADVANCED_CRYPTO");

    /** The inspector saves an empty text for what is not filled in, and the connection has to be enough. */
    @Test
    void aConnectedInputNeedsNothingTyped() {
        List<String> refused = new ArrayList<>();
        ResourceBundle names = ResourceBundle.getBundle("i18n.messages");
        for (NodeDescriptor descriptor : NodeCatalog.descriptors()) {
            for (Map<String, String> choice : choices(descriptor)) {
                ProcessDefinition.Node node = new ProcessDefinition.Node("n", descriptor.type(), descriptor.type(), 0, 0);
                descriptor.parameters().stream().filter(parameter -> !parameter.sensitive())
                        .forEach(parameter -> node.configuration.put(parameter.key(), parameter.defaultValue()));
                node.configuration.putAll(choice);
                ProcessNodeHandler handler = ProcessEngine.getHandlerFor(node.type);
                Set<String> seen = new HashSet<>();
                for (ProcessNodeHandler.PortDefinition port : handler.inputPorts(node)) {
                    assertTrue(seen.add(port.name()), node.type + " repeats " + port.name());
                    assertTrue(names.containsKey("module.process.port." + port.name()), node.type + " has no name for " + port.name());
                    node.configuration.put(port.name() + "FromFlow", "true");
                }
                if (NEEDS_MORE.contains(node.type)) continue;
                try {
                    handler.validateConfiguration(node);
                } catch (IllegalArgumentException e) {
                    // These options go with another one: a filler with its PIN block format, an alphabet with its letters.
                    if (choice.containsKey("padding") && node.type.startsWith("PIN_BLOCK_") || "CUSTOM".equals(choice.get("alphabet"))) continue;
                    refused.add(node.type + " " + choice + ": " + e.getMessage());
                }
            }
        }
        assertEquals("", String.join("\n", refused));
    }

    /** The defaults, and each option of each list on its own. */
    private static List<Map<String, String>> choices(NodeDescriptor descriptor) {
        List<Map<String, String>> choices = new ArrayList<>(List.of(Map.of()));
        for (NodeParameter parameter : descriptor.parameters()) {
            if (parameter.kind() == ParameterKind.COMBO) parameter.options().forEach(option -> choices.add(Map.of(parameter.key(), option)));
            if (parameter.kind() == ParameterKind.CHECKBOX) List.of("true", "false").forEach(option -> choices.add(Map.of(parameter.key(), option)));
        }
        return choices;
    }

    @Test
    void onlyTheInputsThatTheOptionUsesAreShown() {
        assertEquals(List.of("sk", "arqc", "arc"), ports("EMV_ARPC", "method", "1"));
        assertEquals(List.of("sk", "arqc", "csu"), ports("EMV_ARPC", "method", "2"));
        assertEquals(List.of("smUdk", "smAc"), ports("EMV_SM_SESSION_KEY", "smScheme", "MASTERCARD"));
        assertEquals(List.of("smUdk", "atc"), ports("EMV_SM_SESSION_KEY", "smScheme", "VISA"));
        assertEquals(List.of("sk", "pin"), ports("EMV_SM_PIN", "smScheme", "MASTERCARD"));
        assertEquals(List.of("sk", "pin", "smUdkEnc"), ports("EMV_SM_PIN", "smScheme", "VISA"));
        for (com.cryptocarver.crypto.PinBlockFormat format : com.cryptocarver.crypto.PinBlockFormat.values()) {
            assertEquals(format.usesPan(), ports("PIN_BLOCK_ENCODE", "format", format.displayName()).contains("pan"), format.name());
            assertEquals(format.usesPan(), ports("PIN_BLOCK_DECODE", "format", format.displayName()).contains("pan"), format.name());
        }
        assertEquals(List.of("a"), ports("MODULAR_ARITHMETIC", "operation", "ADDITIVE_INVERSE"));
        assertEquals(List.of("a"), ports("MODULAR_ARITHMETIC", "operation", "MULTIPLICATIVE_INVERSE"));
        assertEquals(List.of("a", "b"), ports("MODULAR_ARITHMETIC", "operation", "GCD"));
    }

    @Test
    void anIcsfTokenTypedInTheInspectorIsReadLikeAConnectedOne() throws Exception {
        String typed = run(node("ICSF_TOKEN_PARSE", "token", "0000000005000000"), Map.of()).render();
        String connected = run(node("ICSF_TOKEN_PARSE"), Map.of("token", FlowValue.hex("0000000005000000".getBytes(StandardCharsets.US_ASCII)))).render();
        assertEquals(connected.lines().count(), typed.lines().count());
        assertTrue(!typed.isBlank());
    }

    /** 0F0F and FF00 are two bytes each, however they are written. */
    @Test
    void xorWorksOnBytesAndNotOnTheLettersThatWriteThem() throws Exception {
        byte[] a = {0x0F, 0x0F};
        byte[] b = {(byte) 0xFF, 0x00};
        byte[] expected = {(byte) 0xF0, 0x0F};
        List<Representation> forms = List.of(Representation.BINARY, Representation.HEX, Representation.BASE64, Representation.BASE64URL);
        for (Representation first : forms) {
            for (Representation second : forms) {
                FlowValue result = run(node("XOR"), Map.of("a", FlowConversion.encode(a, first), "b", FlowConversion.encode(b, second)));
                assertEquals(Representation.BINARY, result.representation());
                assertArrayEquals(expected, result.bytes(), first + " " + second);
            }
        }
        assertArrayEquals(new byte[] {3}, run(node("XOR"), Map.of("a", text("A"), "b", text("B"))).bytes());
    }

    @Test
    void joiningCuttingAndPaddingWorkOnBytesToo() throws Exception {
        byte[] data = {0x0F, (byte) 0xA0, 0x31};
        for (Representation form : List.of(Representation.BINARY, Representation.HEX, Representation.BASE64, Representation.BASE64URL)) {
            FlowValue value = FlowConversion.encode(data, form);
            assertArrayEquals(new byte[] {0x0F, (byte) 0xA0, 0x31, 0x42}, run(node("CONCAT"), Map.of("a", value, "b", text("B"))).bytes(), form.name());
            assertArrayEquals(new byte[] {(byte) 0xA0}, run(node("SLICE", "offset", "1", "length", "1"), Map.of("input", value)).bytes(), form.name());
            byte[] padded = run(node("PAD", "paddingType", "PKCS7", "blockSize", "8"), Map.of("input", value)).bytes();
            assertArrayEquals(new byte[] {0x0F, (byte) 0xA0, 0x31, 5, 5, 5, 5, 5}, padded, form.name());
            assertArrayEquals(data, run(node("UNPAD", "paddingType", "PKCS7"), Map.of("input", FlowConversion.encode(padded, form))).bytes(), form.name());
        }
        assertArrayEquals("0F".getBytes(StandardCharsets.US_ASCII),
                run(node("SLICE", "offset", "0", "length", "2"), Map.of("input", text("0FA0"))).bytes());
    }

    @Test
    void theComparisonIsOfBytesAndStillTakesAValueTypedAsItIsWritten() throws Exception {
        byte[] data = {(byte) 0xCA, (byte) 0xFE};
        List<Representation> forms = List.of(Representation.BINARY, Representation.HEX, Representation.BASE64, Representation.BASE64URL);
        for (Representation first : forms) {
            for (Representation second : forms) {
                FlowValue actual = FlowConversion.encode(data, first);
                assertEquals(actual, run(node("ASSERT_EQUALS"), Map.of("actual", actual, "expected", FlowConversion.encode(data, second))));
                FlowValue other = FlowConversion.encode(new byte[] {(byte) 0xCA, (byte) 0xFF}, second);
                assertThrows(IllegalStateException.class, () -> run(node("ASSERT_EQUALS"), Map.of("actual", actual, "expected", other)), first + " " + second);
            }
        }
        FlowValue hex = FlowConversion.encode(data, Representation.HEX);
        run(node("ASSERT_EQUALS"), Map.of("actual", hex, "expected", text("CAFE")));
        run(node("ASSERT_EQUALS"), Map.of("actual", text("CAFE"), "expected", hex));
        assertThrows(IllegalStateException.class, () -> run(node("ASSERT_EQUALS"), Map.of("actual", hex, "expected", text("CAFF"))));
        // The same letters in two writings are not the same bytes.
        assertThrows(IllegalStateException.class, () -> run(node("ASSERT_EQUALS"),
                Map.of("actual", hex, "expected", FlowValue.base64("CAFE".getBytes(StandardCharsets.US_ASCII)))));
    }

    @Test
    void anInputThatTheOptionTakesAwayIsExplained() {
        ProcessDefinition definition = new ProcessDefinition();
        definition.nodes.add(node("CONSOLE_INPUT", "value", "3030"));
        definition.nodes.add(node("EMV_ARPC", "method", "2"));
        definition.connections.add(new ProcessDefinition.Connection("CONSOLE_INPUT", "EMV_ARPC", "arc"));
        assertTrue(ProcessValidator.validateSteps(definition).stream().anyMatch(result ->
                "Its input 'arc' is not used with the options chosen. Remove the connection.".equals(result.message())));
    }

    private static List<String> ports(String type, String option, String value) {
        ProcessDefinition.Node node = node(type, option, value);
        return ProcessEngine.getHandlerFor(type).inputPorts(node).stream().map(ProcessNodeHandler.PortDefinition::name).collect(Collectors.toList());
    }

    /** What is not text among the bytes of a key was lost when it was read as text. */
    @Test
    void aGeneratedKeySignsAndEncryptsInJose() throws Exception {
        byte[] secret = new byte[32];
        for (int i = 0; i < secret.length; i++) secret[i] = (byte) (0xF0 + i);
        for (String[] pair : new String[][] {{"JWS_SIGN", "JWS_VERIFY", "key"}, {"JWE_ENCRYPT", "JWE_DECRYPT", "cek"}}) {
            String token = run(node(pair[0], "algorithm", "HS256", "keyAlgorithm", "dir", "contentAlgorithm", "A256GCM"),
                    Map.of("payload", text("hello"), pair[2], FlowValue.binary(secret))).render();
            assertEquals("hello", run(node(pair[1], "algorithm", "HS256"),
                    Map.of("message", text(token), pair[2], FlowValue.binary(secret))).render());
            if (pair[0].startsWith("JWS")) {
                javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
                mac.init(new javax.crypto.spec.SecretKeySpec(secret, "HmacSHA256"));
                String signed = token.substring(0, token.lastIndexOf('.'));
                assertEquals(java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(signed.getBytes(StandardCharsets.US_ASCII))),
                        token.substring(token.lastIndexOf('.') + 1));
            } else {
                com.nimbusds.jose.JWEObject jwe = com.nimbusds.jose.JWEObject.parse(token);
                jwe.decrypt(new com.nimbusds.jose.crypto.DirectDecrypter(secret));
                assertEquals("hello", jwe.getPayload().toString());
            }
        }
        FlowValue ec = pair("EC");
        FlowValue rsa = pair("RSA");
        for (String[] choice : new String[][] {{"ES256", "EC"}, {"RS256", "RSA"}, {"PS256", "RSA"}}) {
            FlowValue key = "EC".equals(choice[1]) ? ec : rsa;
            String token = run(node("JWS_SIGN", "algorithm", choice[0]), Map.of("payload", text("hello"), "key", key)).render();
            assertEquals("hello", run(node("JWS_VERIFY", "algorithm", choice[0]), Map.of("message", text(token), "key", key)).render());
            String detached = run(node("JWS_DETACHED_SIGN", "algorithm", choice[0]), Map.of("payload", text("hello"), "key", key)).render();
            assertEquals("hello", run(node("JWS_DETACHED_VERIFY", "algorithm", choice[0]),
                    Map.of("message", text(detached), "payload", text("hello"), "key", key)).render());
            if (!choice[0].startsWith("RS")) {
                FlowValue cose = run(node("COSE_SIGN1", "algorithm", choice[0], "publicKey", ""), Map.of("payload", text("hello"), "privateKey", key));
                assertArrayEquals("hello".getBytes(StandardCharsets.UTF_8),
                        run(node("COSE_VERIFY1", "algorithm", choice[0]), Map.of("message", cose, "publicKey", key)).bytes());
            }
        }
        String jwe = run(node("JWE_ENCRYPT", "keyAlgorithm", "RSA-OAEP-256", "contentAlgorithm", "A256GCM"), Map.of("payload", text("hello"), "cek", rsa)).render();
        assertEquals("hello", run(node("JWE_DECRYPT"), Map.of("message", text(jwe), "cek", rsa)).render());
    }

    @Test
    void aGeneratedPostQuantumPairGivesItsPublicHalf() throws Exception {
        for (String algorithm : List.of("ML-DSA-44", "ML-DSA-65", "ML-DSA-87", "SLH-DSA-SHA2-128f")) {
            FlowValue pair = run(node("PQC_KEYPAIR_GENERATE", "algorithm", algorithm), Map.of());
            FlowValue signature = run(node("PQC_SIGN", "algorithm", algorithm), Map.of("payload", text("hello"), "privateKey", pair));
            assertEquals("hello", new String(run(node("PQC_VERIFY", "algorithm", algorithm),
                    Map.of("payload", text("hello"), "signature", signature, "publicKey", pair)).bytes(), StandardCharsets.UTF_8), algorithm);
        }
        for (String algorithm : List.of("ML-KEM-512", "ML-KEM-768", "ML-KEM-1024")) {
            FlowValue pair = run(node("PQC_KEYPAIR_GENERATE", "algorithm", algorithm), Map.of());
            FlowValue encapsulation = run(node("PQC_KEM_ENCAPSULATE", "algorithm", algorithm), Map.of("publicKey", pair));
            assertEquals(32, run(node("PQC_KEM_DECAPSULATE", "algorithm", algorithm),
                    Map.of("encapsulation", encapsulation, "privateKey", pair)).bytes().length, algorithm);
        }
    }

    @Test
    void theConnectedHeaderGoesBeforeTheOneInTheInspector() throws Exception {
        String key = "0123456789ABCDEFFEDCBA9876543210";
        FlowValue mfk = FlowValue.hex("0123456789ABCDEFFEDCBA98765432100011223344556677".getBytes(StandardCharsets.US_ASCII));
        FlowValue clear = FlowValue.hex(key.getBytes(StandardCharsets.US_ASCII));
        String block = run(node("ATALLA_AKB_WRAP", "header", "1PUNE000"),
                Map.of("mfk", mfk, "key", clear, "header", text("1KDNE000"))).render();
        assertTrue(block.startsWith("1KDNE000"), block);
        assertEquals(run(node("ATALLA_AKB_PARSE_HEADER", "header", "1KDNE000"), Map.of()).render(),
                run(node("ATALLA_AKB_PARSE_HEADER", "header", "1PUNE000"), Map.of("header", text("1KDNE000"))).render());
    }

    @Test
    void aCheckValueReachesTheLookupAndAParityIsText() {
        assertEquals(Representation.TEXT_UTF8, ProcessEngine.getHandlerFor("PARITY_CHECK").outputRepresentation(node("PARITY_CHECK"), Map.of()));
        for (String[] pair : new String[][] {{"THALES_LMK_LOOKUP", "checkValue"}, {"EMV_ODA_STATIC_DATA", "records"}}) {
            assertTrue(FlowConversion.fits(Representation.HEX, port(node(pair[0]), pair[1])), pair[0]);
            assertTrue(FlowConversion.fits(Representation.TEXT_UTF8, port(node(pair[0]), pair[1])), pair[0]);
        }
        assertTrue(FlowConversion.fits(Representation.HEX, port(node("ISO8583_PARSE", "bitmapEncoding", "BINARY"), "message")));
        assertTrue(!FlowConversion.fits(Representation.HEX, port(node("ISO8583_PARSE", "bitmapEncoding", "HEX_ASCII"), "message")));
        assertTrue(FlowConversion.fits(Representation.HEX, port(node("HSM_HOST_PARSE_COMMAND", "tcpPrefix", "true"), "frame")));
        assertEquals(Representation.BINARY, FlowConversion.arriving(Representation.HEX, port(node("ASN1_DECODE"), "input").acceptedRepresentations()));
    }

    /** MDOC_VERIFY and others had one input, and files saved then do not name it. */
    @Test
    void aConnectionSavedWithoutPortStillFindsTheOnlyRequiredInput() {
        ProcessDefinition definition = new ProcessDefinition();
        definition.nodes.add(node("CONSOLE_INPUT", "value", "x"));
        definition.nodes.add(node("STATUS_LIST_RESOLVE", "algorithm", "ES256", "issuerPublicKey", "typed"));
        definition.connections.add(new ProcessDefinition.Connection("CONSOLE_INPUT", "STATUS_LIST_RESOLVE", null));
        ProcessEngine.validate(definition);
        assertEquals("statusListToken", definition.connections.get(0).targetPort);
    }

    @Test
    void aHolderKeyWithNothingToBindIsNotIgnored() {
        ProcessDefinition.Node present = node("SDJWT_PRESENT", "audience", "", "nonce", "", "holderKeyFromFlow", "true");
        assertThrows(IllegalArgumentException.class, () -> ProcessEngine.getHandlerFor("SDJWT_PRESENT").validateConfiguration(present));
        present.configuration.remove("holderKeyFromFlow");
        ProcessEngine.getHandlerFor("SDJWT_PRESENT").validateConfiguration(present);
    }

    /** A dynamic CVV takes the counter in hexadecimal, typed or connected. */
    @Test
    void aHexadecimalCounterReachesTheDynamicCvv() throws Exception {
        Map<String, FlowValue> inputs = Map.of("cvkA", FlowValue.hex("0123456789ABCDEF".getBytes(StandardCharsets.US_ASCII)),
                "cvkB", FlowValue.hex("FEDCBA9876543210".getBytes(StandardCharsets.US_ASCII)), "pan", text("4111111111111111"),
                "expiry", text("2912"), "serviceCode", text("201"), "panSeq", text("00"), "atc", text("00A1"));
        assertTrue(run(node("DCVV_GENERATE"), inputs).render().matches("\\d{3}"));
    }

    private static FlowValue pair(String algorithm) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance(algorithm);
        if ("EC".equals(algorithm)) generator.initialize(new ECGenParameterSpec("secp256r1"));
        else generator.initialize(2048);
        return FlowValue.binary(generator.generateKeyPair().getPrivate().getEncoded());
    }

    private static FlowValue run(ProcessDefinition.Node node, Map<String, FlowValue> inputs) throws Exception {
        return ProcessEngine.getHandlerFor(node.type).execute(node, inputs, null);
    }

    private static ProcessNodeHandler.PortDefinition port(ProcessDefinition.Node node, String name) {
        return ProcessEngine.getHandlerFor(node.type).inputPorts(node).stream().filter(port -> port.name().equals(name)).findFirst().orElseThrow();
    }

    private static FlowValue text(String value) { return FlowValue.text(value, StandardCharsets.UTF_8); }

    private static ProcessDefinition.Node node(String type, String... entries) {
        ProcessDefinition.Node node = new ProcessDefinition.Node(type, type, type, 0, 0);
        for (int i = 0; i < entries.length; i += 2) node.configuration.put(entries[i], entries[i + 1]);
        return node;
    }
}
