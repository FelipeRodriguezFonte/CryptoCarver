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
    private static final String TEXT = "Message for every listed option.";
    /** 32 bytes, so that the options without padding take it too. */
    private static final byte[] MESSAGE = TEXT.getBytes(StandardCharsets.UTF_8);
    /** One byte less, for the MACs that fill the last block with zeros. */
    private static final String UNEVEN = TEXT.substring(1);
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
            String algorithm = choice.get("algorithm");
            byte[] key = macKey(algorithm).getBytes(StandardCharsets.UTF_8);
            mac.configuration.put("key", encodeKey(macKey(algorithm), choice.get("keyFormat")));
            byte[] nonce = "a nonce of 12".substring(0, 12).getBytes(StandardCharsets.UTF_8);
            if (algorithm.equals("AES-GMAC")) mac.configuration.put("nonce", "BASE64".equals(choice.get("keyFormat"))
                    ? Base64.getEncoder().encodeToString(nonce) : HexFormat.of().formatHex(nonce));

            assertArrayEquals(expectedMac(algorithm, key, nonce),
                    run(List.of(text("in", UNEVEN), mac), "in>mac.payload").get("mac").bytes());
        }));
    }

    /** What each name stands for, written with the JCA. The plain CBC-MACs return the first half of the last block. */
    private static byte[] expectedMac(String algorithm, byte[] key, byte[] nonce) throws Exception {
        byte[] first = Arrays.copyOf(key, 8), second = Arrays.copyOfRange(key, 8, 16);
        return switch (algorithm) {
            case "AES-GMAC" -> jcaMac("AES-GMAC", key, nonce);
            case "AES-CMAC" -> jcaMac("AESCMAC", key, null);
            case "3DES-CMAC" -> jcaMac("DESEDECMAC", key, null);
            case "CBC-MAC-AES" -> Arrays.copyOf(lastBlock("AES", key), 8);
            case "CBC-MAC-3DES", "Retail-MAC-3DES" -> Arrays.copyOf(lastBlock("DESede", key), 4);
            case "CBC-MAC-DES", "Retail-MAC-DES", "ISO-9797-1-ALG1", "ANSI-X9.9" -> Arrays.copyOf(lastBlock("DES", key), 4);
            case "ANSI-X9.19", "AS2805.4.1" -> des(Cipher.ENCRYPT_MODE, first,
                    des(Cipher.DECRYPT_MODE, second, lastBlock("DES", first)));
            case "ISO-9797-1-ALG2" -> des(Cipher.ENCRYPT_MODE, second, lastBlock("DES", first));
            case "ISO-9797-1-ALG4" -> macDes(first, second);
            case "ISO-9797-1-ALG6" -> xor(macDes(first, second), macDes(masked(first, 0xFF), masked(second, 0xFF)));
            default -> jcaMac(algorithm, key, null);
        };
    }

    private static byte[] jcaMac(String algorithm, byte[] key, byte[] nonce) throws Exception {
        Mac mac = Mac.getInstance(algorithm, BC);
        SecretKeySpec secret = new SecretKeySpec(key, "MAC");
        if (nonce == null) mac.init(secret);
        else mac.init(secret, new IvParameterSpec(nonce));
        return mac.doFinal(UNEVEN.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] filled() { return Arrays.copyOf(UNEVEN.getBytes(StandardCharsets.UTF_8), 32); }

    private static byte[] lastBlock(String cipher, byte[] key) throws Exception {
        Cipher cbc = Cipher.getInstance(cipher + "/CBC/NoPadding", BC);
        cbc.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, cipher), new IvParameterSpec(new byte[cbc.getBlockSize()]));
        byte[] encrypted = cbc.doFinal(filled());
        return Arrays.copyOfRange(encrypted, encrypted.length - cbc.getBlockSize(), encrypted.length);
    }

    private static byte[] des(int direction, byte[] key, byte[] block) throws Exception {
        Cipher cipher = Cipher.getInstance("DES/ECB/NoPadding", BC);
        cipher.init(direction, new SecretKeySpec(key, "DES"));
        return cipher.doFinal(block);
    }

    /** ISO/IEC 9797-1 algorithm 4: one more encryption after the first block, with K' changed by F0F0..., and one at the end. */
    private static byte[] macDes(byte[] key, byte[] other) throws Exception {
        byte[] data = filled();
        byte[] state = des(Cipher.ENCRYPT_MODE, masked(other, 0xF0), des(Cipher.ENCRYPT_MODE, key, Arrays.copyOf(data, 8)));
        for (int at = 8; at < data.length; at += 8) {
            state = des(Cipher.ENCRYPT_MODE, key, xor(state, Arrays.copyOfRange(data, at, at + 8)));
        }
        return des(Cipher.ENCRYPT_MODE, other, state);
    }

    private static byte[] masked(byte[] key, int mask) {
        byte[] all = new byte[key.length];
        Arrays.fill(all, (byte) mask);
        return xor(key, all);
    }

    private static byte[] xor(byte[] one, byte[] other) {
        byte[] result = one.clone();
        for (int i = 0; i < result.length; i++) result[i] ^= other[i];
        return result;
    }

    private static String macKey(String algorithm) {
        return switch (algorithm) {
            case "CBC-MAC-DES", "Retail-MAC-DES", "ISO-9797-1-ALG1", "ANSI-X9.9" -> KEY.substring(0, 8);
            case "ANSI-X9.19", "AS2805.4.1", "ISO-9797-1-ALG2", "ISO-9797-1-ALG4", "ISO-9797-1-ALG6" -> KEY.substring(0, 16);
            case "3DES-CMAC", "CBC-MAC-3DES", "Retail-MAC-3DES" -> KEY.substring(0, 24);
            default -> KEY;
        };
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
        return algorithm.startsWith("DES/") ? KEY.substring(0, 8) : algorithm.contains("DES") ? KEY.substring(0, 24) : KEY;
    }

    private static int ivLength(String algorithm) {
        if (algorithm.contains("/ECB/")) return 0;
        if (algorithm.contains("DES") || algorithm.equals("Salsa20")) return 8;
        if (algorithm.startsWith("XChaCha20")) return 24;
        return algorithm.matches("AES/(CBC|CTR|CFB|OFB)/.*") ? 16 : 12;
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
        if (nonce == null) return new byte[0];
        return "BASE64".equals(keyFormat) ? Base64.getDecoder().decode(nonce) : HexFormat.of().parseHex(nonce);
    }

    private static byte[] openWithJca(String algorithm, byte[] ciphertext, byte[] iv) throws Exception {
        byte[] key = cipherKey(algorithm).getBytes(StandardCharsets.UTF_8);
        if (algorithm.startsWith("XChaCha20")) {
            // The JCA has none: it is ChaCha20-Poly1305 with the key that HChaCha20 derives.
            key = hChaCha20(key, iv);
            iv = java.nio.ByteBuffer.allocate(12).putInt(0).put(iv, 16, 8).array();
            algorithm = "ChaCha20-Poly1305";
        }
        Cipher cipher = Cipher.getInstance(algorithm, BC);
        SecretKeySpec secret = new SecretKeySpec(key, algorithm.split("/")[0]);
        boolean tagged = algorithm.contains("GCM") || algorithm.contains("CCM");
        if (iv.length == 0) cipher.init(Cipher.DECRYPT_MODE, secret);
        else cipher.init(Cipher.DECRYPT_MODE, secret, tagged ? new GCMParameterSpec(128, iv) : new IvParameterSpec(iv));
        return cipher.doFinal(ciphertext);
    }

    /** draft-irtf-cfrg-xchacha, 2.2: a ChaCha20 block without the final addition, of which the first and last rows stay. */
    private static byte[] hChaCha20(byte[] key, byte[] nonce) {
        java.nio.ByteBuffer input = java.nio.ByteBuffer.allocate(64).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                .put("expand 32-byte k".getBytes(StandardCharsets.US_ASCII)).put(key).put(nonce, 0, 16).flip();
        int[] x = new int[16];
        for (int i = 0; i < 16; i++) x[i] = input.getInt();
        int[][] rounds = {{0, 4, 8, 12}, {1, 5, 9, 13}, {2, 6, 10, 14}, {3, 7, 11, 15},
                {0, 5, 10, 15}, {1, 6, 11, 12}, {2, 7, 8, 13}, {3, 4, 9, 14}};
        for (int pair = 0; pair < 10; pair++) {
            for (int[] q : rounds) {
                int a = q[0], b = q[1], c = q[2], d = q[3];
                x[a] += x[b]; x[d] = Integer.rotateLeft(x[d] ^ x[a], 16);
                x[c] += x[d]; x[b] = Integer.rotateLeft(x[b] ^ x[c], 12);
                x[a] += x[b]; x[d] = Integer.rotateLeft(x[d] ^ x[a], 8);
                x[c] += x[d]; x[b] = Integer.rotateLeft(x[b] ^ x[c], 7);
            }
        }
        java.nio.ByteBuffer derived = java.nio.ByteBuffer.allocate(32).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        for (int i : new int[] {0, 1, 2, 3, 12, 13, 14, 15}) derived.putInt(x[i]);
        return derived.array();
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
        config.signatureAlgorithm = algorithm.equals("SHA1withRSA") || algorithm.endsWith("MGF1") ? "SHA256withRSA" : algorithm;
        return CertificateGenerator.generateSelfSignedCertificate(keyPair(algorithm), config);
    }

    private static KeyPair keyPair(String algorithm) throws Exception {
        String family = algorithm.substring(algorithm.indexOf("with") < 0 ? 0 : algorithm.indexOf("with") + 4).replace("andMGF1", "");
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
