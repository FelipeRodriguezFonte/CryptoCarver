package com.cryptocarver.crypto.hsm;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The page diagnoses first, and the provider of the diagnostic keeps the module initialized. */
@Tag("integration")
class Pkcs11InventoryAfterDiagnosticSoftHsmIntegrationTest {
    @Test
    void inventoriesTheModuleThatTheDiagnosticLeftInitialized() {
        String module = System.getenv("SOFTHSM2_MODULE");
        Assumptions.assumeTrue(module != null && !module.isBlank(),
                "SoftHSM is optional; set SOFTHSM2_MODULE to run this integration check");

        Pkcs11DiagnosticResult diagnosed = new Pkcs11LibraryDiagnosticService().diagnose(Path.of(module));
        assertTrue(diagnosed.isSuccessful(), () -> "Unexpected diagnostic status: " + diagnosed.status());

        for (int time = 0; time < 2; time++) {
            Pkcs11InventoryResult result = new Pkcs11LibraryInventoryService().inventory(diagnosed);
            assertTrue(result.isSuccessful(), () -> "Unexpected inventory status: " + result.status());
            assertFalse(result.slots().isEmpty());
        }
    }
}
