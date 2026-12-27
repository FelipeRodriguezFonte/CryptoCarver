package com.cryptocarver.crypto;

import org.junit.jupiter.api.Test;

import java.security.KeyPairGenerator;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeyMaterialInspectorTest {
    @Test
    void describesRsaKeyWithFingerprintAndStrengthGuidance() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(1024);
        var key = generator.generateKeyPair().getPublic();
        String report = KeyMaterialInspector.describeKey(key);
        assertTrue(report.contains("Algorithm: RSA (1024 bits)"));
        assertTrue(report.contains("SHA-256 fingerprint:"));
        assertTrue(report.contains("below 2048 bits"));
    }

    @Test
    void cryptographicallyMatchesRsaKeyPairs() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var first = generator.generateKeyPair();
        var second = generator.generateKeyPair();
        assertTrue(KeyMaterialInspector.matches(first.getPublic(), first.getPrivate()));
        org.junit.jupiter.api.Assertions.assertFalse(KeyMaterialInspector.matches(first.getPublic(), second.getPrivate()));
    }

    private static java.security.KeyPair pair(String algorithm, int size) throws Exception {
        var generator = KeyPairGenerator.getInstance(algorithm);
        generator.initialize(size);
        return generator.generateKeyPair();
    }

    private static X509Certificate named(String name) throws Exception {
        var config = new CertificateGenerator.CertificateConfig();
        config.commonName = name;
        return CertificateGenerator.generateSelfSignedCertificate(pair("RSA", 2048), config);
    }

    @Test
    void saysWhatACertificateIsInWordsAndNotInBits() throws Exception {
        var config = new CertificateGenerator.CertificateConfig();
        config.commonName = "Lab Root";
        var root = CertificateGenerator.generateRootCA(pair("RSA", 2048), config, 0);
        String report = KeyMaterialInspector.describeCertificate(root);
        assertTrue(report.contains("Status: ✓ In date, "), report);
        assertTrue(report.contains("Type: Root CA\n"), report);
        assertTrue(report.contains("Public key: RSA (2048 bits)\nPublic exponent: 65537\n"), report);
        assertTrue(report.contains("Certificate signing, CRL signing"), report);
        assertTrue(report.contains("Path length: 0\n"), report);
        assertTrue(report.contains("Public key SHA-256: " + KeyMaterialInspector.fingerprint(root.getPublicKey().getEncoded())), report);
        assertFalse(report.contains("true, false"), report);
    }

    @Test
    void theStatusTellsHowLongAgoItExpiredOrHowLongIsLeft() throws Exception {
        X509Certificate certificate = named("Lab");
        Instant from = certificate.getNotBefore().toInstant();
        Instant until = certificate.getNotAfter().toInstant();
        assertEquals("✗ Expired 5 years ago", KeyMaterialInspector.status(certificate, until.plus(Duration.ofDays(5 * 366))));
        assertEquals("✗ Expired 1 day ago", KeyMaterialInspector.status(certificate, until.plus(Duration.ofHours(30))));
        assertEquals("✓ In date, 3 months left", KeyMaterialInspector.status(certificate, until.minus(Duration.ofDays(95))));
        assertEquals("✓ In date, less than a day left", KeyMaterialInspector.status(certificate, until.minus(Duration.ofHours(3))));
        assertTrue(KeyMaterialInspector.status(certificate, from.minus(Duration.ofDays(1))).startsWith("✗ Not valid until "));
    }

    @Test
    void everyCertificateOfAPemIsReadAndAChainOutOfOrderIsTold() throws Exception {
        X509Certificate one = named("One");
        X509Certificate two = named("Two");
        String pem = "subject=One\n" + CertificateGenerator.exportCertificatePEM(one) + "\nsubject=Two\n" + CertificateGenerator.exportCertificatePEM(two);
        var read = MaterialReader.read(pem, null);
        assertEquals(List.of(one, two), read);
        String report = KeyMaterialInspector.describe(read);
        assertTrue(report.contains("=== 1. One ===") && report.contains("=== 2. Two ==="), report);
        assertTrue(report.contains("Order: ✗ Certificate 1 is not signed by the one that follows it"), report);
        assertTrue(KeyMaterialInspector.describeCertificates(List.of(one, one)).contains("Order: ✓ Each certificate is signed by the next one"));
        assertThrows(IllegalArgumentException.class, () -> MaterialReader.read("-----BEGIN CERTIFICATE-----\nMIIB", null));
    }

    @Test
    void namesTheCurveOfBothKeysOfAPair() throws Exception {
        var pair = pair("EC", 256);
        for (java.security.Key key : List.of(pair.getPublic(), pair.getPrivate())) {
            String report = KeyMaterialInspector.describeKey(key);
            assertTrue(report.contains("Algorithm: EC (256 bits)\nCurve: secp256r1\n"), report);
        }
    }

    @Test
    void thePublicKeyIsThereToBeCopiedWhateverItComesFrom() throws Exception {
        var pair = pair("RSA", 2048);
        var config = new CertificateGenerator.CertificateConfig();
        config.commonName = "Lab";
        String pem = "\n=== PUBLIC KEY (PEM) ===\n" + AsymmetricKeyOperations.exportPublicKeyPEM(pair.getPublic()) + "Modulus (n): "
                + ((java.security.interfaces.RSAPublicKey) pair.getPublic()).getModulus().toString(16).toUpperCase(java.util.Locale.ROOT) + "\n";
        for (String report : List.of(KeyMaterialInspector.describeKey(pair.getPublic()), KeyMaterialInspector.describeKey(pair.getPrivate()),
                KeyMaterialInspector.describeCertificate(CertificateGenerator.generateSelfSignedCertificate(pair, config)))) {
            assertTrue(report.contains(pem), report);
            assertFalse(report.contains("PRIVATE KEY-----"), report);
        }
        assertTrue(KeyMaterialInspector.describeKey(pair("EC", 256).getPrivate()).contains("\nPublic point: 04"));
    }
}
