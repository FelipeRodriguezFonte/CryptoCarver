package com.cryptocarver.ui;

import com.cryptocarver.crypto.MACOperations;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthenticationControllerMacUiTest {

    @Test
    void profilesExplainModernAndLegacyMacRequirements() {
        var hmac = AuthenticationController.macUiProfile("HMAC-SHA256");
        assertEquals(32, hmac.outputBytes());
        assertTrue(hmac.warning().isBlank());
        assertFalse(hmac.nonceRequired());

        var gmac = AuthenticationController.macUiProfile("GMAC-AES");
        assertEquals(16, gmac.outputBytes());
        assertTrue(gmac.nonceRequired());
        assertTrue(gmac.warning().contains("unique"));

        var poly1305 = AuthenticationController.macUiProfile("Poly1305");
        assertTrue(poly1305.warning().contains("Never reuse"));

        var retail = AuthenticationController.macUiProfile("ANSI-X9.19");
        assertEquals(8, retail.outputBytes());
        assertEquals(4, retail.defaultTruncation());
        assertTrue(retail.warning().contains("payment-specific"));
    }

    /** The page offers to truncate up to the size it declares, so that size has to be the one of the MAC. */
    @Test
    void theDeclaredSizeIsTheOneOfTheMac() throws Exception {
        for (String algorithm : MACOperations.SUPPORTED_ALGORITHMS) {
            String expectedKey = MACOperations.getExpectedKeySize(algorithm);
            byte[] key = new byte[expectedKey.startsWith("8 ") ? 8 : 16];
            for (int i = 0; i < key.length; i++) key[i] = (byte) (i * 2 + 1);
            int size = MACOperations.generate(new byte[24], key, algorithm).length;

            var profile = AuthenticationController.macUiProfile(algorithm);
            assertEquals(size, profile.outputBytes(), algorithm);
            assertTrue(profile.info().contains(size + "-byte"), algorithm + ": " + profile.info());
            assertTrue(profile.defaultTruncation() <= size, algorithm);
        }
    }

    @Test
    void aesAndDesCmacExposeTheirNativeTagSizes() {
        assertEquals(16, AuthenticationController.macUiProfile("CMAC-AES").outputBytes());
        assertEquals(8, AuthenticationController.macUiProfile("CMAC-3DES").outputBytes());
    }
}
