package com.cryptocarver.crypto;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SignatureOperationsKeyCompatibilityTest {

    private static final byte[] MESSAGE = "Documento de laboratorio v1".getBytes(StandardCharsets.UTF_8);

    @Test
    void generatedEcdsaKeyPairIsAcceptedForEcdsaAndSigns() throws Exception {
        KeyPair pair = AsymmetricKeyOperations.generateECDSAFpKeyPair("secp256r1");

        assertTrue(SignatureOperations.isKeyCompatible("ECDSA-SHA256", pair.getPrivate().getAlgorithm()));
        byte[] signature = SignatureOperations.sign(MESSAGE, pair.getPrivate(), "ECDSA-SHA256");
        assertTrue(SignatureOperations.verify(MESSAGE, signature, pair.getPublic(), "ECDSA-SHA256"));
    }

    @Test
    void ecFactoryAndEdDsaNamesAreAccepted() {
        assertTrue(SignatureOperations.isKeyCompatible("ECDSA-SHA384", "EC"));
        assertTrue(SignatureOperations.isKeyCompatible("Ed25519", "Ed25519"));
        assertTrue(SignatureOperations.isKeyCompatible("Ed25519", "EdDSA"));
        assertTrue(SignatureOperations.isKeyCompatible("RSA-SHA256-PSS", "RSA"));
    }

    @Test
    void keysFromAnotherFamilyAreRejected() throws Exception {
        KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        String rsaAlgorithm = rsa.generateKeyPair().getPrivate().getAlgorithm();

        assertFalse(SignatureOperations.isKeyCompatible("ECDSA-SHA256", rsaAlgorithm));
        assertFalse(SignatureOperations.isKeyCompatible("ECDSA-SHA256", "Ed25519"));
        assertFalse(SignatureOperations.isKeyCompatible("RSA-SHA256-PKCS1", "ECDSA"));
        assertFalse(SignatureOperations.isKeyCompatible("Ed25519", "EC"));
        assertFalse(SignatureOperations.isKeyCompatible(null, "EC"));
        assertFalse(SignatureOperations.isKeyCompatible("ECDSA-SHA256", null));
    }
}
