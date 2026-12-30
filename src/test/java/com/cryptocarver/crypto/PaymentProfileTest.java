package com.cryptocarver.crypto;

import com.cryptocarver.model.payments.PaymentProfile;
import com.cryptocarver.model.payments.PaymentProfileManager;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

public class PaymentProfileTest {

    @Test
    public void testAllPaymentProfiles() {
        List<PaymentProfile> profiles = PaymentProfileManager.getAllProfiles();
        assertFalse(profiles.isEmpty(), "Profiles should not be empty");

        for (PaymentProfile profile : profiles) {
            VerificationResult result = PaymentProfileVerifier.verify(profile);
            assertTrue(result.isSuccess(), "Profile " + profile.getId() + " failed: " + result.getMessage());
        }
    }

    /** Two of them were called tr31_pos_2: only the first could be found. */
    @Test
    public void everyProfileHasItsOwnIdAndName() {
        List<PaymentProfile> profiles = PaymentProfileManager.getAllProfiles();
        assertEquals(profiles.size(), profiles.stream().map(PaymentProfile::getId).distinct().count());
        assertEquals(profiles.size(), profiles.stream().map(PaymentProfile::getName).distinct().count());
    }

    /** The length takes one digit of the block: with 13 it said D and the block was another one. */
    @Test
    public void anIsoPinBlockOnlyTakesTheLengthsOfTheStandard() throws Exception {
        String pan = "4512345678901234";
        for (String format : List.of("ISO-0", "ISO-1", "ISO-2", "ISO-3", "ANSI X9.8", "VISA-1", "ECI-1", "ECI-4")) {
            for (String pin : List.of("123", "1234567890123")) {
                Exception refused = assertThrows(IllegalArgumentException.class, () -> PaymentOperations.encodePinBlock(pin, pan, format), format);
                assertTrue(refused.getMessage().startsWith("PIN length must be between 4 and 12"), refused.getMessage());
            }
            for (String pin : List.of("1234", "123456789012")) {
                assertEquals(pin, PaymentOperations.decodePinBlock(PaymentOperations.encodePinBlock(pin, pan, format), pan, format), format);
            }
        }
        assertEquals("PAN must be at least 13 digits",
                assertThrows(IllegalArgumentException.class, () -> PaymentOperations.encodePinBlock("1234", "", "ISO-0")).getMessage());
        assertEquals("1234", PaymentOperations.decodePinBlock(PaymentOperations.encodePinBlock("1234", "", "ISO-1"), "", "ISO-1"));
    }

    @Test
    public void testStrictBuilderValidation() {
        // Test missing TR31 arguments
        assertThrows(IllegalArgumentException.class, () -> {
            new PaymentProfile.Builder("id", "name", "1.0", PaymentProfile.ProfileType.TR31).build();
        });

        // Test missing PIN format
        assertThrows(IllegalArgumentException.class, () -> {
            new PaymentProfile.Builder("id", "name", "1.0", PaymentProfile.ProfileType.PIN)
                .addInput("pin", "1234")
                .build();
        });

        // Test missing EMV
        assertThrows(IllegalArgumentException.class, () -> {
            new PaymentProfile.Builder("id", "name", "1.0", PaymentProfile.ProfileType.EMV).build();
        });

        // Test DUKPT TDES missing bdk/ksn
        assertThrows(IllegalArgumentException.class, () -> {
            new PaymentProfile.Builder("id", "name", "1.0", PaymentProfile.ProfileType.DUKPT_TDES).build();
        });

        // Test DUKPT AES missing scheme
        assertThrows(IllegalArgumentException.class, () -> {
            new PaymentProfile.Builder("id", "name", "1.0", PaymentProfile.ProfileType.DUKPT_AES)
                .addInput("bdk", "123")
                .addInput("ksn", "123")
                .build();
        });
    }

    @Test
    public void testImmutability() {
        PaymentProfile profile = new PaymentProfile.Builder("id", "name", "1.0", PaymentProfile.ProfileType.PIN)
            .addParameter("format", "ISO 0")
            .addInput("pin", "1234")
            .addOutput("pinBlock", "1234")
            .build();

        assertThrows(UnsupportedOperationException.class, () -> profile.getParameters().put("new", "val"));
        assertThrows(UnsupportedOperationException.class, () -> profile.getInputs().put("new", "val"));
        assertThrows(UnsupportedOperationException.class, () -> profile.getOutputs().put("new", "val"));
    }
}
