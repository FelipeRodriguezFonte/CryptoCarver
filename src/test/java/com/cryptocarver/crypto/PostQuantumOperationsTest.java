package com.cryptocarver.crypto;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;

import static org.junit.jupiter.api.Assertions.*;

class PostQuantumOperationsTest {

    @Test
    void dilithiumSignsAndVerifies() throws Exception {
        KeyPair keyPair = PostQuantumOperations.generateKeyPair("Dilithium2");
        KeyPair reloaded = new KeyPair(
                PostQuantumOperations.importPublicKey("Dilithium2", keyPair.getPublic().getEncoded()),
                PostQuantumOperations.importPrivateKey("Dilithium2", keyPair.getPrivate().getEncoded()));
        byte[] message = "CryptoCarver PQC test".getBytes(StandardCharsets.UTF_8);

        byte[] signature = PostQuantumOperations.sign(reloaded.getPrivate(), message, "Dilithium2");

        assertTrue(PostQuantumOperations.verify(reloaded.getPublic(), message, signature, "Dilithium2"));
        assertFalse(PostQuantumOperations.verify(reloaded.getPublic(), "altered".getBytes(StandardCharsets.UTF_8), signature, "Dilithium2"));
    }

    @Test
    void kyberEncapsulatesAndDecapsulatesTheSameSecret() throws Exception {
        KeyPair keyPair = PostQuantumOperations.generateKeyPair("Kyber512");

        PostQuantumOperations.KEMResult result = PostQuantumOperations.encapsulate(keyPair.getPublic(), "ML-KEM-512");
        byte[] recovered = PostQuantumOperations.decapsulate(keyPair.getPrivate(), result.encapsulation(), "ML-KEM-512");

        assertArrayEquals(result.sharedSecret(), recovered);
    }

    @Test
    void recognizesNistAndBouncyCastleAliasesButRejectsDifferentParameterSets() {
        assertTrue(PostQuantumOperations.areAlgorithmsCompatible("Kyber512", "ML-KEM-512"));
        assertTrue(PostQuantumOperations.areAlgorithmsCompatible("Dilithium3", "ML-DSA-65"));
        assertFalse(PostQuantumOperations.areAlgorithmsCompatible("ML-KEM-512", "ML-KEM-768"));
        assertFalse(PostQuantumOperations.areAlgorithmsCompatible("ML-DSA-44", "ML-DSA-65"));
    }

    /** The key says "SPHINCS+" or "SPHINCS+-SHA2-128F", never the name in the standard. */
    @Test
    void slhDsaKeysAreCompatibleWithTheirOwnNameAndSign() throws Exception {
        String algorithm = "SLH-DSA-SHA2-128f";
        KeyPair keyPair = PostQuantumOperations.generateKeyPair(algorithm);
        byte[] message = "CryptoCarver PQC test".getBytes(StandardCharsets.UTF_8);

        assertTrue(PostQuantumOperations.areAlgorithmsCompatible(algorithm, keyPair.getPrivate().getAlgorithm()), keyPair.getPrivate().getAlgorithm());
        assertTrue(PostQuantumOperations.areAlgorithmsCompatible(algorithm, keyPair.getPublic().getAlgorithm()), keyPair.getPublic().getAlgorithm());
        byte[] signature = PostQuantumOperations.sign(keyPair.getPrivate(), message, algorithm);
        assertEquals(17088, signature.length);
        assertTrue(PostQuantumOperations.verify(keyPair.getPublic(), message, signature, algorithm));
        assertFalse(PostQuantumOperations.verify(keyPair.getPublic(), "altered".getBytes(StandardCharsets.UTF_8), signature, algorithm));
        assertThrows(IllegalArgumentException.class,
                () -> PostQuantumOperations.sign(keyPair.getPrivate(), message, "SLH-DSA-SHA2-256f"));
    }

    @Test
    void slhDsaNamesOfTheProviderMatchOnlyTheirOwnParameterSet() {
        assertTrue(PostQuantumOperations.areAlgorithmsCompatible("SLH-DSA-SHA2-128s", "SPHINCS+-SHA2-128S"));
        assertTrue(PostQuantumOperations.areAlgorithmsCompatible("SLH-DSA-SHA2-128s", "SPHINCS+"));
        assertTrue(PostQuantumOperations.areAlgorithmsCompatible("SLH-DSA-SHA2-128s", "SPHINCSPlus"));
        assertFalse(PostQuantumOperations.areAlgorithmsCompatible("SLH-DSA-SHA2-128s", "SPHINCS+-SHA2-256F"));
        assertFalse(PostQuantumOperations.areAlgorithmsCompatible("SLH-DSA-SHA2-128s", "DILITHIUM2"));
        assertFalse(PostQuantumOperations.areAlgorithmsCompatible("ML-DSA-44", "SPHINCS+"));
    }

    @Test
    void rejectsNonPQCKey() throws Exception {
        java.security.KeyPairGenerator kpg = java.security.KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        java.security.KeyPair kp = kpg.generateKeyPair();

        Exception ex = assertThrows(IllegalArgumentException.class, () -> {
            PostQuantumOperations.sign(kp.getPrivate(), "Test".getBytes(), "ML-DSA-44");
        });
        assertTrue(ex.getMessage().contains("Unknown or unsupported PQC algorithm in key"));
    }
}
