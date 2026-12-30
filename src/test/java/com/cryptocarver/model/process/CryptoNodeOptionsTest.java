package com.cryptocarver.model.process;

import com.cryptocarver.crypto.AsymmetricKeyOperations;
import com.cryptocarver.crypto.CertificateGenerator;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyStore;
import java.security.Provider;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

/**
 * Every value the crypto nodes list in their drop-downs validates, runs and does what its name says.
 * The combinations come from the catalog, so a value added there is tested without touching this class,
 * and the results are compared with the JCA algorithm of the same name instead of the application's own code.
 */
class CryptoNodeOptionsTest {
    private static final Provider BC = new BouncyCastleProvider();
    private static final String TEXT = "Message for every listed option";
    private static final byte[] MESSAGE = TEXT.getBytes(StandardCharsets.UTF_8);
    private static final String KEY = "0123456789abcdefFEDCBA9876543210";
    private static final String PASSWORD = "changeit";
    private static final Map<String, KeyPair> KEY_PAIRS = new ConcurrentHashMap<>();

    @TempDir
    static Path folder;

    @TestFactory
    Stream<DynamicTest> everyListedCipherOptionEncrypts() {
        return combinations("ENCRYPT").map(choice -> dynamicTest(choice.toString(), () -> {
            ProcessDefinition.Node encrypt = cipherNode("ENCRYPT", choice);
            byte[] sealed = run(List.of(text("in", TEXT), encrypt), "in>encrypt.payload").get("encrypt").bytes();

            byte[] iv = decodeNonce(encrypt.configuration.get("nonce"), choice.get("keyFormat"));
            byte[] ciphertext = "ENVELOPE".equals(choice.get("outputFormat"))
                    ? Arrays.copyOfRange(sealed, 7 + iv.length, sealed.length) : sealed;
            assertArrayEquals(MESSAGE, openWithJca(choice.get("algorithm"), ciphertext, iv));
        }));
    }

    @TestFactory
    Stream<DynamicTest> everyListedCipherOptionDecrypts() {
        return combinations("DECRYPT").map(choice -> dynamicTest(choice.toString(), () -> {
            ProcessDefinition.Node encrypt = cipherNode("ENCRYPT", choice);
            ProcessDefinition.Node decrypt = cipherNode("DECRYPT", choice);
            if ("RAW".equals(choice.get("outputFormat"))) {
                byte[] iv = new byte[ivLength(choice.get("algorithm"))];
                Arrays.fill(iv, (byte) 0x5A);
                String nonce = "BASE64".equals(choice.get("keyFormat"))
                        ? Base64.getEncoder().encodeToString(iv) : HexFormat.of().formatHex(iv);
                encrypt.configuration.put("nonce", nonce);
                decrypt.configuration.put("nonce", nonce);
            }
            assertArrayEquals(MESSAGE, run(List.of(text("in", TEXT), encrypt, decrypt),
                    "in>encrypt.payload", "encrypt>decrypt.payload").get("decrypt").bytes());
        }));
    }

    @TestFactory
    Stream<DynamicTest> everyListedMacOptionGenerates() {
        return combinations("MAC").map(choice -> dynamicTest(choice.toString(), () -> {
            ProcessDefinition.Node mac = node("mac", "MAC", choice);
            mac.configuration.put("key", encodeKey(KEY, choice.get("keyFormat")));

            Mac expected = Mac.getInstance(choice.get("algorithm").replace("AES-CMAC", "AESCMAC"), BC);
            expected.init(new SecretKeySpec(KEY.getBytes(StandardCharsets.UTF_8), "MAC"));
            assertArrayEquals(expected.doFinal(MESSAGE),
                    run(List.of(text("in", TEXT), mac), "in>mac.payload").get("mac").bytes());
        }));
    }

    @TestFactory
    Stream<DynamicTest> everyListedSignatureOptionSigns() {
        return combinations("SIGN").map(choice -> dynamicTest(choice.toString(), () -> {
            String algorithm = choice.get("algorithm");
            byte[] signature = run(List.of(text("in", TEXT), signNode(choice)), "in>sign.payload").get("sign").bytes();

            Signature verifier = Signature.getInstance(algorithm, BC);
            verifier.initVerify(keyPair(algorithm).getPublic());
            verifier.update(MESSAGE);
            assertTrue(verifier.verify(signature));
        }));
    }

    @TestFactory
    Stream<DynamicTest> everyListedVerificationOptionVerifies() {
        return combinations("VERIFY").map(choice -> dynamicTest(choice.toString(), () -> {
            ProcessDefinition.Node sign = signNode(Map.of("algorithm", choice.get("algorithm"), "keystoreType", "PKCS12"));
            ProcessDefinition.Node verify = node("verify", "VERIFY", choice);
            verify.configuration.put("materialPath", publicMaterial(choice.get("algorithm"), choice.get("materialType")));
            ProcessDefinition.Node altered = node("altered", "VERIFY", verify.configuration);

            Map<String, FlowValue> result = run(List.of(text("in", TEXT), text("other", TEXT + "."), sign, verify, altered),
                    "in>sign.payload", "in>verify.payload", "sign>verify.signature",
                    "other>altered.payload", "sign>altered.signature");
            assertEquals("VALID", result.get("verify").render());
            assertEquals("INVALID", result.get("altered").render());
        }));
    }

    /** Names the drop-downs do not list but that processes saved by earlier versions, or the presets, carry. */
    @Test
    void theOtherNamesOfAnOptionGiveTheSameResult() throws Exception {
        for (String[] names : new String[][] {{"DESede/CBC/PKCS7Padding", "3DES/CBC/PKCS7Padding"},
                {"3DES/CBC/PKCS7Padding", "DESede/CBC/PKCS7Padding"}, {"DESede/CBC/PKCS7Padding", "DESede/CBC/PKCS5Padding"}}) {
            ProcessDefinition.Node encrypt = cipherNode("ENCRYPT",
                    Map.of("algorithm", names[0], "keyFormat", "HEX", "outputFormat", "ENVELOPE"));
            ProcessDefinition.Node decrypt = cipherNode("DECRYPT",
                    Map.of("algorithm", names[1], "keyFormat", "HEX", "outputFormat", "ENVELOPE"));
            assertArrayEquals(MESSAGE, run(List.of(text("in", TEXT), encrypt, decrypt),
                    "in>encrypt.payload", "encrypt>decrypt.payload").get("decrypt").bytes(), Arrays.toString(names));
        }
        for (String[] names : new String[][] {{"HmacSHA1", "HMAC-SHA1"}, {"HmacMD5", "HMAC-MD5"},
                {"HmacSHA256", "HMAC-SHA256"}, {"AES-CMAC", "CMAC-AES"}}) {
            assertArrayEquals(mac(names[0]), mac(names[1]), Arrays.toString(names));
        }
        ProcessDefinition.Node verify = node("verify", "VERIFY", Map.of("algorithm", "SHA256withRSA", "materialType", "PEM"));
        verify.configuration.put("materialPath", publicMaterial("SHA256withRSA", "PUBLIC_KEY"));
        ProcessDefinition.Node sign = signNode(Map.of("algorithm", "SHA256withRSA", "keystoreType", "PKCS12"));
        assertEquals("VALID", run(List.of(text("in", TEXT), sign, verify),
                "in>sign.payload", "in>verify.payload", "sign>verify.signature").get("verify").render());
    }

    private static byte[] mac(String algorithm) throws Exception {
        ProcessDefinition.Node mac = node("mac", "MAC", Map.of("algorithm", algorithm, "keyFormat", "HEX",
                "key", encodeKey(KEY, "HEX")));
        return run(List.of(text("in", TEXT), mac), "in>mac.payload").get("mac").bytes();
    }

    // --- Process ---

    /** Every combination of the values that the drop-downs of a node list. */
    private static Stream<Map<String, String>> combinations(String type) {
        List<Map<String, String>> result = List.of(Map.of());
        for (NodeParameter parameter : NodeCatalog.getDescriptor(type).orElseThrow().parameters()) {
            if (parameter.kind() != ParameterKind.COMBO) continue;
            List<Map<String, String>> extended = new ArrayList<>();
            for (Map<String, String> base : result) {
                for (String option : parameter.options()) {
                    Map<String, String> choice = new LinkedHashMap<>(base);
                    choice.put(parameter.key(), option);
                    extended.add(choice);
                }
            }
            result = extended;
        }
        return result.stream();
    }

    /** Checks the process as the dry run does and executes it. A link reads {@code from>to.port}. */
    private static Map<String, FlowValue> run(List<ProcessDefinition.Node> nodes, String... links) throws Exception {
        ProcessDefinition process = new ProcessDefinition();
        process.nodes.addAll(nodes);
        for (String link : links) {
            String[] parts = link.split("[>.]");
            process.connections.add(new ProcessDefinition.Connection(parts[0], parts[1], parts[2]));
        }
        DryRunSummary summary = ProcessValidator.dryRun(process);
        assertEquals(nodes.size(), summary.readyCount(), () -> ProcessValidator.validateSteps(process).toString());
        return ProcessEngine.execute(process, new ExecutionContext(FileWritePolicy.ALLOW_OVERWRITE, null));
    }

    private static ProcessDefinition.Node node(String id, String type, Map<String, String> configuration) {
        ProcessDefinition.Node node = new ProcessDefinition.Node(id, type, type, 0, 0);
        node.configuration.putAll(NodeCatalog.defaultConfiguration(type));
        node.configuration.putAll(configuration);
        return node;
    }

    private static ProcessDefinition.Node text(String id, String value) {
        return node(id, "CONSOLE_INPUT", Map.of("value", value));
    }

    // --- Keys, nonces and files ---

    private static ProcessDefinition.Node cipherNode(String type, Map<String, String> choice) {
        ProcessDefinition.Node node = node(type.toLowerCase(java.util.Locale.ROOT), type, choice);
        node.configuration.put("key", encodeKey(cipherKey(choice.get("algorithm")), choice.get("keyFormat")));
        return node;
    }

    private static String cipherKey(String algorithm) {
        return algorithm.contains("DES") ? KEY.substring(0, 24) : KEY;
    }

    private static int ivLength(String algorithm) {
        if (algorithm.contains("DES")) return 8;
        return algorithm.contains("CBC") || algorithm.contains("CTR") ? 16 : 12;
    }

    private static String encodeKey(String key, String format) {
        byte[] bytes = key.getBytes(StandardCharsets.UTF_8);
        return switch (format) {
            case "HEX" -> HexFormat.of().formatHex(bytes);
            case "BASE64" -> Base64.getEncoder().encodeToString(bytes);
            case "UTF-8" -> key;
            default -> throw new AssertionError("Say here how a key is written as " + format);
        };
    }

    private static byte[] decodeNonce(String nonce, String keyFormat) {
        return "BASE64".equals(keyFormat) ? Base64.getDecoder().decode(nonce) : HexFormat.of().parseHex(nonce);
    }

    private static byte[] openWithJca(String algorithm, byte[] ciphertext, byte[] iv) throws Exception {
        Cipher cipher = Cipher.getInstance(algorithm, BC);
        boolean tagged = algorithm.contains("GCM") || algorithm.contains("CCM");
        cipher.init(Cipher.DECRYPT_MODE,
                new SecretKeySpec(cipherKey(algorithm).getBytes(StandardCharsets.UTF_8), algorithm.split("/")[0]),
                tagged ? new GCMParameterSpec(128, iv) : new IvParameterSpec(iv));
        return cipher.doFinal(ciphertext);
    }

    private static ProcessDefinition.Node signNode(Map<String, String> choice) throws Exception {
        String algorithm = choice.get("algorithm");
        String storeType = choice.get("keystoreType");
        Path file = folder.resolve(algorithm + "." + storeType);
        KeyStore store = "BCFKS".equals(storeType) ? KeyStore.getInstance(storeType, BC) : KeyStore.getInstance(storeType);
        store.load(null, null);
        store.setKeyEntry("signer", keyPair(algorithm).getPrivate(), PASSWORD.toCharArray(),
                new Certificate[] {certificate(algorithm)});
        try (OutputStream out = Files.newOutputStream(file)) {
            store.store(out, PASSWORD.toCharArray());
        }
        ProcessDefinition.Node sign = node("sign", "SIGN", choice);
        sign.configuration.putAll(Map.of("keystorePath", file.toString(), "alias", "signer",
                "keystorePassword", PASSWORD, "keyPassword", PASSWORD));
        return sign;
    }

    private static String publicMaterial(String algorithm, String type) throws Exception {
        String pem = switch (type) {
            case "CERTIFICATE" -> CertificateGenerator.exportCertificatePEM(certificate(algorithm));
            case "PUBLIC_KEY" -> AsymmetricKeyOperations.exportPublicKeyPEM(keyPair(algorithm).getPublic());
            default -> throw new AssertionError("Say here which file goes with " + type);
        };
        return Files.writeString(folder.resolve(algorithm + "-" + type + ".pem"), pem).toString();
    }

    private static X509Certificate certificate(String algorithm) throws Exception {
        CertificateGenerator.CertificateConfig config = new CertificateGenerator.CertificateConfig();
        config.signatureAlgorithm = algorithm.equals("SHA1withRSA") ? "SHA256withRSA" : algorithm;
        return CertificateGenerator.generateSelfSignedCertificate(keyPair(algorithm), config);
    }

    private static KeyPair keyPair(String algorithm) throws Exception {
        String family = algorithm.substring(algorithm.indexOf("with") < 0 ? 0 : algorithm.indexOf("with") + 4);
        KeyPair known = KEY_PAIRS.get(family);
        if (known != null) return known;
        KeyPair pair = switch (family) {
            case "RSA" -> AsymmetricKeyOperations.generateRSAKeyPair(2048);
            case "ECDSA" -> AsymmetricKeyOperations.generateECDSAFpKeyPair("secp256r1");
            case "Ed25519" -> AsymmetricKeyOperations.generateEd25519KeyPair();
            default -> throw new AssertionError("Say here which key signs with " + algorithm);
        };
        KEY_PAIRS.put(family, pair);
        return pair;
    }
}
