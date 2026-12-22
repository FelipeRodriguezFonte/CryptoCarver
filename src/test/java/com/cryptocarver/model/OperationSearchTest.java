package com.cryptocarver.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** What people type in the palette (⌘K) and in the side panel, in Spanish and in English. */
class OperationSearchTest {

    @ParameterizedTest
    @CsvSource({
        "firma, nav_op_auth_sig", "firmar, nav_op_auth_sig", "clave, nav_op_keys_gen",
        "certificado, nav_op_cert_gen", "cifrado, nav_op_sym_ciphers", "simetrico, nav_op_sym_ciphers",
        "simétrico, nav_op_sym_ciphers", "aes gcm, nav_op_sym_ciphers", "aes-256, nav_op_sym_ciphers",
        "aes256, nav_op_sym_ciphers", "sha-256, nav_op_gen_hash", "sha256, nav_op_gen_hash",
        "huella, nav_op_gen_hash", "aleatorio, nav_op_gen_random", "convertir, nav_op_gen_manual",
        "historial, nav_op_hist_recent", "hmac-sha256, nav_auth_hmac", "generar certificado, nav_op_cert_gen",
        "sello de tiempo, nav_op_xml_tsa", "hashing, nav_op_gen_hash"
    })
    void queryFindsItsOperationFirst(String query, String expected) {
        List<CommandItem> results = CommandSearchEngine.search(palette(), query);
        assertFalse(results.isEmpty(), "Nothing found for " + query);
        assertEquals(expected, results.get(0).getId(), query);
    }

    @ParameterizedTest
    @ValueSource(strings = {"claves", "certificados", "firmas", "p12", "pfx", "ed25519", "argon2", "scrypt",
        "base64url", "arqc", "arpc", "pvv", "offset", "cadena de confianza", "digital signature"})
    void queryFindsSomething(String query) {
        assertFalse(CommandSearchEngine.search(palette(), query).isEmpty(), query);
        assertFalse(OperationRegistry.getInstance().search(query).isEmpty(), query);
    }

    @Test
    void unrelatedWordsStillFindNothing() {
        assertTrue(CommandSearchEngine.search(palette(), "xyzzy").isEmpty());
        assertTrue(CommandSearchEngine.search(palette(), "aes xyzzy").isEmpty());
        assertTrue(OperationRegistry.getInstance().search("xyzzy").isEmpty());
    }

    @Test
    void everyOperationHasSearchTerms() {
        List<String> missing = OperationRegistry.getInstance().getAll().stream()
                .map(OperationDescriptor::getId)
                .filter(id -> OperationSearchTerms.forOperation(id).isEmpty())
                .toList();
        assertEquals(List.of(), missing, "Add Spanish search terms for new operations");
    }

    private static List<CommandItem> palette() {
        PaletteCommandCatalog.Actions actions = (PaletteCommandCatalog.Actions) Proxy.newProxyInstance(
                OperationSearchTest.class.getClassLoader(), new Class<?>[] {PaletteCommandCatalog.Actions.class},
                (proxy, method, args) -> method.getReturnType() == boolean.class ? false : null);
        return PaletteCommandCatalog.build(actions);
    }
}
