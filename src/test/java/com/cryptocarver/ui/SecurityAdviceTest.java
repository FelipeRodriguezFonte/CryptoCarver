package com.cryptocarver.ui;

import com.cryptocarver.model.OperationDetail;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SecurityAdviceTest {
    @Test
    void eachWayOfEncryptingHasItsOwnWarning() {
        assertEquals("advice.ecb", encrypting("AES-256", "ECB"));
        assertEquals("advice.cbc", encrypting("AES-256", "CBC"));
        assertEquals("advice.stream", encrypting("AES-256", "CTR"));
        assertEquals("advice.stream", encrypting("ChaCha20", null));
        assertEquals("advice.aead", encrypting("AES-256", "GCM"));
        assertEquals("advice.aead", encrypting("ChaCha20-Poly1305", null));
    }

    @Test
    void nothingIsSaidWithoutAReason() {
        assertNull(SecurityAdvice.of("Symmetric Decrypt", details("AES-256", "CBC")));
        assertNull(SecurityAdvice.of("Hashing: SHA-256", details("SHA-256", null)));
        assertNull(SecurityAdvice.of("Digital Signature", List.of()));
        assertNull(SecurityAdvice.of(null, null));
        assertEquals("advice.brokenHash", SecurityAdvice.of("Hashing: SHA-1", details("SHA-1", null)).key());
    }

    @Test
    void aJwkDeclaredForAnotherUseIsSaidWithTheResult() {
        assertEquals("JWK metadata mismatch: use=sig.", SecurityAdvice.of("JWE Encryption", List.of(
                OperationDetail.publicDetail("Key Algorithm", "ECDH-ES"),
                OperationDetail.publicDetail(SecurityAdvice.JWK_METADATA, "JWK metadata mismatch: use=sig."))).text());
        assertNull(SecurityAdvice.of("JWE Encryption", List.of(OperationDetail.publicDetail("Key Algorithm", "ECDH-ES"))));
    }

    private static String encrypting(String algorithm, String mode) {
        return SecurityAdvice.of("Symmetric Encrypt", details(algorithm, mode)).key();
    }

    private static List<OperationDetail> details(String algorithm, String mode) {
        OperationDetail first = OperationDetail.publicDetail("Algorithm", algorithm);
        return mode == null ? List.of(first) : List.of(first, OperationDetail.publicDetail("Mode", mode));
    }
}
