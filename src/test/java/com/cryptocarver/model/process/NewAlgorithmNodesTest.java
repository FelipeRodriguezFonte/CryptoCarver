package com.cryptocarver.model.process;

import com.cryptocarver.crypto.AsymmetricKeyOperations;
import com.cryptocarver.crypto.SignatureOperations;
import com.cryptocarver.model.process.handlers.AdvancedCryptoNodeHandler;
import com.cryptocarver.model.process.handlers.HashNodeHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.util.HexFormat;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** SHAKE, BLAKE2, AES-CCM, secp256k1 and SHA384withRSA as Process Designer nodes. */
class NewAlgorithmNodesTest {
    private static final byte[] ABC = "abc".getBytes(StandardCharsets.US_ASCII);

    @Test
    void hashNodeOffersTheAlgorithmsAndTheShakeLength() throws Exception {
        assertEquals("508c5e8c327c14e2e1a72ba34eeb452f37458b209ed63a294d999b4c86675982", hash("BLAKE2s-256", null));
        assertEquals("5881092dd818bf5cf8a3ddb793fbcba7", hash("SHAKE128", "16"));
        assertEquals(128, hash("SHAKE256", "").length());
        assertThrows(IllegalArgumentException.class, () -> new HashNodeHandler()
                .validateConfiguration(node("HASH", "algorithm", "SHAKE128", "outputLength", "0")));
        // A length left over from SHAKE does not affect the other algorithms.
        new HashNodeHandler().validateConfiguration(node("HASH", "algorithm", "SHA-256", "outputLength", "0"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"RAW", "ENVELOPE"})
    void aesCcmRoundTripsAndDetectsTampering(String format) throws Exception {
        AdvancedCryptoNodeHandler handler = new AdvancedCryptoNodeHandler();
        String[] configuration = {"algorithm", "AES/CCM/NoPadding", "key", "000102030405060708090a0b0c0d0e0f",
                "keyFormat", "HEX", "nonce", "101112131415161718191a1b", "generateNonce", "false", "outputFormat", format};
        ProcessDefinition.Node encrypt = node("ENCRYPT", configuration);
        ProcessDefinition.Node decrypt = node("DECRYPT", configuration);
        handler.validateConfiguration(encrypt);
        handler.validateConfiguration(decrypt);
        byte[] sealed = handler.execute(encrypt, Map.of("payload", FlowValue.binary(ABC)), null).bytes();
        assertArrayEquals(ABC, handler.execute(decrypt, Map.of("payload", FlowValue.binary(sealed)), null).bytes());
        sealed[sealed.length - 1] ^= 1;
        assertThrows(Exception.class, () -> handler.execute(decrypt, Map.of("payload", FlowValue.binary(sealed)), null));
    }

    @Test
    void signNodeUsesTheChosenAlgorithmWithAKeyFromTheFlow() throws Exception {
        KeyPair rsa = AsymmetricKeyOperations.generateRSAKeyPair(2048);
        assertArrayEquals(SignatureOperations.sign(ABC, rsa.getPrivate(), "RSA-SHA384-PKCS1"),
                sign("SHA384withRSA", rsa));
        assertArrayEquals(SignatureOperations.sign(ABC, rsa.getPrivate(), "RSA-SHA256-PKCS1"),
                sign("SHA256withRSA", rsa));
        KeyPair ec = AsymmetricKeyOperations.generateECDSAFpKeyPair("secp256k1");
        assertTrue(SignatureOperations.verify(ABC, sign("SHA256withECDSA", ec), ec.getPublic(), "ECDSA-SHA256"));
    }

    private static byte[] sign(String algorithm, KeyPair pair) throws Exception {
        ProcessDefinition.Node sign = node("SIGN", "algorithm", algorithm, "keyFromFlow", "true");
        return new AdvancedCryptoNodeHandler().execute(sign, Map.of("payload", FlowValue.binary(ABC),
                "key", FlowValue.binary(pair.getPrivate().getEncoded())), null).bytes();
    }

    private static String hash(String algorithm, String length) throws Exception {
        ProcessDefinition.Node node = node("HASH", "algorithm", algorithm);
        if (length != null) node.configuration.put("outputLength", length);
        return HexFormat.of().formatHex(new HashNodeHandler()
                .execute(node, Map.of("input", FlowValue.binary(ABC)), null).bytes());
    }

    private static ProcessDefinition.Node node(String type, String... configuration) {
        ProcessDefinition.Node node = new ProcessDefinition.Node("n", type, type, 0, 0);
        for (int i = 0; i < configuration.length; i += 2) node.configuration.put(configuration[i], configuration[i + 1]);
        return node;
    }
}
