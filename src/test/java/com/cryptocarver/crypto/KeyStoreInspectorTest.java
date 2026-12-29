package com.cryptocarver.crypto;

import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.pkcs.PKCS12PfxPduBuilder;
import org.bouncycastle.pkcs.PKCS12SafeBagBuilder;
import org.bouncycastle.pkcs.jcajce.JcePKCS12MacCalculatorBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.crypto.spec.SecretKeySpec;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeyStoreInspectorTest {
    private static final char[] PASSWORD = "test-password".toCharArray();
    private static KeyPair pair;
    private static X509Certificate certificate;

    @TempDir Path directory;

    @BeforeAll
    static void material() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        pair = generator.generateKeyPair();
        var config = new CertificateGenerator.CertificateConfig();
        config.commonName = "Lab";
        certificate = CertificateGenerator.generateSelfSignedCertificate(pair, config);
    }

    private static KeyStore empty(String type) throws Exception {
        String name = "UBER".equals(type) ? "BouncyCastle" : type;
        KeyStore store = List.of("BKS", "BCFKS", "UBER").contains(type)
                ? KeyStore.getInstance(name, new BouncyCastleProvider()) : KeyStore.getInstance(name);
        store.load(null, PASSWORD);
        return store;
    }

    private Path written(KeyStore store) throws Exception {
        // The name says nothing of the type: it has to come from the content.
        Path file = Files.createTempFile(directory, "store", ".bin");
        try (var output = Files.newOutputStream(file)) { store.store(output, PASSWORD); }
        return file;
    }

    private static Map<String, KeyStoreInspector.Entry> byAlias(KeyStoreInspector.Report report) {
        return report.entries().stream().collect(Collectors.toMap(KeyStoreInspector.Entry::alias, Function.identity()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PKCS12", "JKS", "JCEKS", "BKS", "BCFKS", "UBER"})
    void readsEveryTypeWhateverIsChosen(String type) throws Exception {
        KeyStore store = empty(type);
        store.setKeyEntry("server", pair.getPrivate(), PASSWORD, new Certificate[] {certificate});
        store.setCertificateEntry("authority", certificate);
        boolean secrets = !"JKS".equals(type);
        if (secrets) store.setKeyEntry("aes", new SecretKeySpec(new byte[32], "AES"), PASSWORD, null);
        Path file = written(store);

        for (String chosen : List.of("Auto", type, "JKS")) {
            KeyStoreInspector.Report report = KeyStoreInspector.inspect(file, PASSWORD, chosen, true);
            var entries = byAlias(report);
            assertEquals(type, report.type());
            assertTrue(report.verified());
            assertEquals(secrets ? 3 : 2, entries.size());
            assertEquals("Private key", entries.get("server").kind());
            assertEquals("RSA (2048 bits)", entries.get("server").algorithm());
            assertTrue(entries.get("server").subject().contains("CN=Lab"));
            assertFalse(entries.get("server").validity().isEmpty());
            assertEquals("Trusted certificate", entries.get("authority").kind());
            String publicKey = java.util.HexFormat.of().withUpperCase().formatHex(pair.getPublic().getEncoded());
            assertEquals(publicKey, entries.get("server").publicKey());
            assertEquals(publicKey, entries.get("authority").publicKey());
            if (!secrets) continue;
            assertEquals("Secret key", entries.get("aes").kind());
            assertEquals("AES (256 bits)", entries.get("aes").algorithm());
            assertEquals("00".repeat(32), entries.get("aes").keyMaterial());
        }
        assertTrue(KeyStoreInspector.inspect(file, PASSWORD, "Auto").entries().stream()
                .allMatch(entry -> entry.keyMaterial().equals(KeyStoreInspector.NOT_REQUESTED)));
    }

    @ParameterizedTest
    @CsvSource({"PKCS12,PKCS12", "JKS,JKS", "JCEKS,JCEKS", "BKS,BKS/UBER", "BCFKS,BCFKS", "UBER,UBER/BKS"})
    void aWrongPasswordIsToldFromAFileThatIsNoKeystore(String type, String named) throws Exception {
        KeyStore store = empty(type);
        store.setKeyEntry("server", pair.getPrivate(), PASSWORD, new Certificate[] {certificate});
        Path file = written(store);
        var error = assertThrows(IllegalArgumentException.class, () -> KeyStoreInspector.inspect(file, "other".toCharArray(), "Auto"));
        // A UBER is encrypted from the byte that tells it from a BKS: 5 of its 256 values are also those of a BKS, which then goes first.
        List<String> names = "UBER".equals(type) ? List.of(named, "BKS/UBER") : List.of(named);
        assertTrue(names.stream().map(name -> "The file is a " + name + " keystore, but it does not open with that password.")
                .anyMatch(error.getMessage()::equals), error.getMessage());
    }

    @Test
    void whatIsNoKeystoreSaysSo() throws Exception {
        Path text = Files.writeString(directory.resolve("notes.txt"), "Nothing to see here, move along");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> KeyStoreInspector.inspect(text, PASSWORD, "Auto"))
                .getMessage().startsWith("This file is not a keystore that can be read."));
        Path pem = Files.writeString(directory.resolve("key.pem"), "-----BEGIN CERTIFICATE-----\n");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> KeyStoreInspector.inspect(pem, PASSWORD, "Auto"))
                .getMessage().startsWith("This is a PEM file"));
    }

    @Test
    void aKeyWithItsOwnPasswordDoesNotHideTheRest() throws Exception {
        KeyStore store = empty("JCEKS");
        char[] own = "own-password".toCharArray();
        store.setKeyEntry("apart", new SecretKeySpec(new byte[16], "AES"), own, null);
        store.setKeyEntry("shared", new SecretKeySpec(new byte[24], "DESede"), PASSWORD, null);
        Path file = written(store);

        var entries = byAlias(KeyStoreInspector.inspect(file, PASSWORD, "Auto", true));
        assertTrue(entries.get("apart").locked());
        assertEquals(KeyStoreInspector.NOT_EXPOSED, entries.get("apart").algorithm());
        assertEquals("DESede (192 bits)", entries.get("shared").algorithm());

        entries = byAlias(KeyStoreInspector.inspect(file, PASSWORD, own, "Auto", true));
        assertEquals("AES (128 bits)", entries.get("apart").algorithm());
        assertEquals("00".repeat(24), entries.get("shared").keyMaterial());
    }

    @Test
    void aTruststoreOpensWithoutItsPasswordAndSaysItWasNotChecked() throws Exception {
        KeyStore store = empty("JKS");
        store.setCertificateEntry("authority", certificate);
        KeyStoreInspector.Report report = KeyStoreInspector.inspect(written(store), new char[0], "Auto");
        assertFalse(report.verified());
        assertEquals(1, report.entries().size());
    }

    @Test
    void anEncryptedStoreWithoutItsPasswordIsNotShownAsEmpty() throws Exception {
        KeyStore store = empty("PKCS12");
        store.setCertificateEntry("authority", certificate);
        Path file = written(store);
        assertThrows(IllegalArgumentException.class, () -> KeyStoreInspector.inspect(file, new char[0], "Auto"));
    }

    @Test
    void listsTheCertificatesOfAPkcs12WithoutTheTrustMarkOfJava() throws Exception {
        var pfx = new PKCS12PfxPduBuilder()
                .addData(new PKCS12SafeBagBuilder(new X509CertificateHolder(certificate.getEncoded())).build())
                .build(new JcePKCS12MacCalculatorBuilder(), PASSWORD);
        Path file = Files.write(directory.resolve("openssl.p12"), pfx.getEncoded());
        List<KeyStoreInspector.Entry> entries = KeyStoreInspector.inspect(file, PASSWORD, "Auto").entries();
        assertEquals(1, entries.size());
        assertEquals("Certificate", entries.get(0).kind());
        assertEquals("RSA (2048 bits)", entries.get(0).algorithm());
        assertFalse(entries.get(0).publicKey().isEmpty());
    }
}
