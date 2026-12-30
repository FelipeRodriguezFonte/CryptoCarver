package com.cryptocarver.model.process.handlers;

import com.cryptocarver.crypto.SymmetricCipher;

import java.util.Set;

public enum SymmetricCipherSpec {
    AES_GCM(
        "AES/GCM/NoPadding", "AES", "GCM", "NoPadding",
        12, true, Set.of(16, 24, 32), "Modern AEAD",
        "Nonce: 12 bytes / 96 bits\nAAD: optional input port\nAuthenticated encryption: yes", true
    ),
    AES_CCM(
        "AES/CCM/NoPadding", "AES", "CCM", "NoPadding",
        12, true, Set.of(16, 24, 32), "Modern AEAD",
        "Nonce: 12 bytes / 96 bits\nAAD: optional input port\nAuthenticated encryption: yes\nTag: 16 bytes, appended to the ciphertext", true
    ),
    AES_CBC(
        "AES/CBC/PKCS7Padding", "AES", "CBC", "PKCS7Padding",
        16, false, Set.of(16, 24, 32), "AES block modes",
        "IV: 16 bytes / AES block size\nAAD: not supported\nAuthenticated encryption: no", true
    ),
    AES_CTR(
        "AES/CTR/NoPadding", "AES", "CTR", "NoPadding",
        16, false, Set.of(16, 24, 32), "AES block modes",
        "IV: 16 bytes / AES block size\nAAD: not supported\nAuthenticated encryption: no", true
    ),
    AES_CFB(
        "AES/CFB/NoPadding", "AES", "CFB", "NoPadding",
        16, false, Set.of(16, 24, 32), "AES block modes",
        "IV: 16 bytes / AES block size\nAAD: not supported\nAuthenticated encryption: no", false
    ),
    AES_OFB(
        "AES/OFB/NoPadding", "AES", "OFB", "NoPadding",
        16, false, Set.of(16, 24, 32), "AES block modes",
        "IV: 16 bytes / AES block size\nAAD: not supported\nAuthenticated encryption: no", false
    ),
    AES_ECB(
        "AES/ECB/PKCS7Padding", "AES", "ECB", "PKCS7Padding",
        0, false, Set.of(16, 24, 32), "Laboratory / insecure",
        "IV: not used\nAAD: not supported\nAuthenticated encryption: no\nWARNING: ECB mode is insecure for general use.", false
    ),
    CHACHA20_POLY1305(
        "ChaCha20-Poly1305", "ChaCha20-Poly1305", "POLY1305", "NoPadding",
        12, true, Set.of(32), "Modern AEAD",
        "Nonce: 12 bytes / 96 bits\nAAD: optional input port\nAuthenticated encryption: yes\nKey: 32 bytes / 256 bits", true
    ),
    TDES_CBC(
        "3DES/CBC/PKCS7Padding", "3DES", "CBC", "PKCS7Padding",
        8, false, Set.of(16, 24), "Legacy / laboratory",
        "Key: 16 bytes (expanded as K1/K2/K1) or 24 bytes\nIV: 8 bytes / DES block size\nAAD: not supported\nAuthenticated encryption: no\nWARNING: 3DES is legacy; prefer AES-GCM or ChaCha20-Poly1305.", true
    ),
    TDES_CBC_NO_PADDING(
        "3DES/CBC/NoPadding", "3DES", "CBC", "NoPadding",
        8, false, Set.of(16, 24), "Legacy / laboratory",
        "Key: 16 bytes (expanded as K1/K2/K1) or 24 bytes\nIV: 8 bytes / DES block size\nPadding: none (payload must be a multiple of 8 bytes)\nAAD: not supported\nAuthenticated encryption: no\nWARNING: 3DES is legacy; prefer AES-GCM or ChaCha20-Poly1305.", true
    ),
    AES_CBC_NO_PADDING(
        "AES/CBC/NoPadding", "AES", "CBC", "NoPadding",
        16, false, Set.of(16, 24, 32), "AES block modes",
        "IV: 16 bytes / AES block size\nAAD: not supported\nAuthenticated encryption: no\nPadding: none (payload must be a multiple of 16 bytes)", false
    ),
    AES_ECB_NO_PADDING(
        "AES/ECB/NoPadding", "AES", "ECB", "NoPadding",
        0, false, Set.of(16, 24, 32), "Laboratory / insecure",
        "IV: not used\nAAD: not supported\nAuthenticated encryption: no\nPadding: none (payload must be a multiple of 16 bytes)\nWARNING: ECB mode is insecure for general use.", false
    ),
    TDES_ECB(
        "3DES/ECB/PKCS7Padding", "3DES", "ECB", "PKCS7Padding",
        0, false, Set.of(16, 24), "Legacy / laboratory",
        "Key: 16 bytes (expanded as K1/K2/K1) or 24 bytes\nIV: not used\nAAD: not supported\nAuthenticated encryption: no\nWARNING: ECB mode is insecure for general use.\nWARNING: 3DES is legacy; prefer AES-GCM or ChaCha20-Poly1305.", false
    ),
    TDES_ECB_NO_PADDING(
        "3DES/ECB/NoPadding", "3DES", "ECB", "NoPadding",
        0, false, Set.of(16, 24), "Legacy / laboratory",
        "Key: 16 bytes (expanded as K1/K2/K1) or 24 bytes\nIV: not used\nAAD: not supported\nAuthenticated encryption: no\nPadding: none (payload must be a multiple of 8 bytes)\nWARNING: ECB mode is insecure for general use.\nWARNING: 3DES is legacy; prefer AES-GCM or ChaCha20-Poly1305.", false
    ),
    DES_CBC(
        "DES/CBC/PKCS7Padding", "DES", "CBC", "PKCS7Padding",
        8, false, Set.of(8), "Legacy / laboratory",
        "Key: 8 bytes\nIV: 8 bytes / DES block size\nAAD: not supported\nAuthenticated encryption: no\nWARNING: single DES is broken; use it only to check old systems.", false
    ),
    DES_CBC_NO_PADDING(
        "DES/CBC/NoPadding", "DES", "CBC", "NoPadding",
        8, false, Set.of(8), "Legacy / laboratory",
        "Key: 8 bytes\nIV: 8 bytes / DES block size\nAAD: not supported\nAuthenticated encryption: no\nPadding: none (payload must be a multiple of 8 bytes)\nWARNING: single DES is broken; use it only to check old systems.", false
    ),
    DES_ECB(
        "DES/ECB/PKCS7Padding", "DES", "ECB", "PKCS7Padding",
        0, false, Set.of(8), "Legacy / laboratory",
        "Key: 8 bytes\nIV: not used\nAAD: not supported\nAuthenticated encryption: no\nWARNING: ECB mode is insecure for general use.\nWARNING: single DES is broken; use it only to check old systems.", false
    ),
    DES_ECB_NO_PADDING(
        "DES/ECB/NoPadding", "DES", "ECB", "NoPadding",
        0, false, Set.of(8), "Legacy / laboratory",
        "Key: 8 bytes\nIV: not used\nAAD: not supported\nAuthenticated encryption: no\nPadding: none (payload must be a multiple of 8 bytes)\nWARNING: ECB mode is insecure for general use.\nWARNING: single DES is broken; use it only to check old systems.", false
    ),
    XCHACHA20_POLY1305(
        "XChaCha20-Poly1305", "XChaCha20-Poly1305", "POLY1305", "NoPadding",
        24, false, Set.of(32), "Modern AEAD",
        "Nonce: 24 bytes / 192 bits\nAAD: not supported\nAuthenticated encryption: yes\nKey: 32 bytes / 256 bits", false
    ),
    CHACHA20(
        "ChaCha20", "ChaCha20", "STREAM", "NoPadding",
        12, false, Set.of(32), "Stream ciphers",
        "Key: 32 bytes / 256 bits\nNonce: 12 bytes / 96 bits\nAAD: not supported\nAuthenticated encryption: no", false
    ),
    SALSA20(
        "Salsa20", "Salsa20", "STREAM", "NoPadding",
        8, false, Set.of(32), "Stream ciphers",
        "Key: 32 bytes / 256 bits\nNonce: 8 bytes / 64 bits\nAAD: not supported\nAuthenticated encryption: no", false
    );

    public final String algorithm;
    public final String cipherType;
    public final String mode;
    public final String padding;
    public final int ivLength;
    public final boolean aead;
    public final Set<Integer> acceptedKeySizes;
    public final String category;
    public final String helpText;
    /** Whether an envelope of another of these ciphers can be opened with it: the envelope says which one it is. */
    public final boolean opensOtherEnvelopes;

    SymmetricCipherSpec(String algorithm, String cipherType, String mode, String padding, int ivLength, boolean aead, Set<Integer> acceptedKeySizes, String category, String helpText, boolean opensOtherEnvelopes) {
        this.algorithm = algorithm;
        this.cipherType = cipherType;
        this.mode = mode;
        this.padding = padding;
        this.ivLength = ivLength;
        this.aead = aead;
        this.acceptedKeySizes = acceptedKeySizes;
        this.category = category;
        this.helpText = helpText;
        this.opensOtherEnvelopes = opensOtherEnvelopes;
    }

    /** The stream ciphers and XChaCha20-Poly1305 have methods of their own in {@link SymmetricCipher}. */
    byte[] encrypt(byte[] data, byte[] key, byte[] iv, byte[] aad) throws Exception {
        return switch (this) {
            case CHACHA20 -> SymmetricCipher.encryptChaCha20(data, key, iv);
            case SALSA20 -> SymmetricCipher.encryptSalsa20(data, key, iv);
            case XCHACHA20_POLY1305 -> SymmetricCipher.encryptXChaCha20Poly1305(data, key, iv);
            default -> SymmetricCipher.encrypt(data, key, cipherType, mode, padding, iv, aad);
        };
    }

    byte[] decrypt(byte[] data, byte[] key, byte[] iv, byte[] aad) throws Exception {
        return switch (this) {
            case CHACHA20 -> SymmetricCipher.decryptChaCha20(data, key, iv);
            case SALSA20 -> SymmetricCipher.decryptSalsa20(data, key, iv);
            case XCHACHA20_POLY1305 -> SymmetricCipher.decryptXChaCha20Poly1305(data, key, iv);
            default -> SymmetricCipher.decrypt(data, key, cipherType, mode, padding, iv, aad);
        };
    }

    /** Also takes the JCA spellings: "DESede" for 3DES and "PKCS5Padding" for PKCS#7, which name the same cipher. */
    public static SymmetricCipherSpec fromAlgorithm(String algorithm) {
        String name = algorithm.replaceFirst("^DESede/", "3DES/").replaceFirst("PKCS5Padding$", "PKCS7Padding");
        for (SymmetricCipherSpec spec : values()) {
            if (spec.algorithm.equals(name)) return spec;
        }
        throw new IllegalArgumentException("Unsupported encryption algorithm: " + algorithm);
    }
}
