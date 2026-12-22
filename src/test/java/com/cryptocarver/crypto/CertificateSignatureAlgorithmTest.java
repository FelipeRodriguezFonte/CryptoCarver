package com.cryptocarver.crypto;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.security.KeyPair;
import java.security.cert.X509CRL;
import java.security.cert.X509Certificate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Certificate signature algorithms follow the key family, and a first revocation needs no CRL. */
class CertificateSignatureAlgorithmTest {

    @Test
    void offersAlgorithmsOfTheSelectedKeyFamily() {
        assertEquals(List.of("SHA256withRSA", "SHA384withRSA", "SHA512withRSA"),
                CertificateGenerator.signatureAlgorithmsForKeyType("RSA-2048"));
        assertEquals(List.of("SHA256withECDSA", "SHA384withECDSA", "SHA512withECDSA"),
                CertificateGenerator.signatureAlgorithmsForKeyType("ECDSA-P256"));
        List<String> unknownFamily = CertificateGenerator.signatureAlgorithmsForKeyType("Local PEM (Parse Area)");
        assertTrue(unknownFamily.contains("SHA256withRSA"));
        assertTrue(unknownFamily.contains("SHA256withECDSA"));
    }

    @Test
    void matchesAlgorithmAndKeyFamily() {
        assertTrue(CertificateGenerator.isSignatureAlgorithmCompatible("SHA256withRSA", "RSA"));
        assertTrue(CertificateGenerator.isSignatureAlgorithmCompatible("SHA384withECDSA", "EC"));
        assertTrue(CertificateGenerator.isSignatureAlgorithmCompatible("SHA256withECDSA", "ECDSA"));
        assertFalse(CertificateGenerator.isSignatureAlgorithmCompatible("SHA256withRSA", "ECDSA"));
        assertFalse(CertificateGenerator.isSignatureAlgorithmCompatible("SHA256withECDSA", "RSA"));
        assertFalse(CertificateGenerator.isSignatureAlgorithmCompatible(null, "RSA"));
    }

    @Test
    void generatesSelfSignedEcdsaCertificate() throws Exception {
        KeyPair pair = AsymmetricKeyOperations.generateECDSAFpKeyPair("secp256r1");
        CertificateGenerator.CertificateConfig config = new CertificateGenerator.CertificateConfig();
        config.commonName = "ecdsa.lab.cryptocarver.local";
        config.signatureAlgorithm = CertificateGenerator.signatureAlgorithmsForKeyType("ECDSA-P256").get(0);

        X509Certificate certificate = CertificateGenerator.generateSelfSignedCertificate(pair, config);

        assertEquals("SHA256WITHECDSA", certificate.getSigAlgName().toUpperCase());
        certificate.verify(pair.getPublic());
    }

    @Test
    void firstRevocationStartsANewCrl() throws Exception {
        KeyPair caPair = AsymmetricKeyOperations.generateRSAKeyPair(2048);
        CertificateGenerator.CertificateConfig config = new CertificateGenerator.CertificateConfig();
        config.commonName = "CryptoCarver Lab Root CA";
        X509Certificate ca = CertificateGenerator.generateRootCA(caPair, config, 1);
        BigInteger serial = new BigInteger("9C4BA87AB9A084F2", 16);

        X509CRL crl = RevocationOperations.appendRevocation(null, ca, caPair.getPrivate(), serial,
                org.bouncycastle.asn1.x509.CRLReason.keyCompromise, new java.util.Date());

        crl.verify(ca.getPublicKey());
        assertNotNull(crl.getRevokedCertificate(serial));
        assertEquals(1, crl.getRevokedCertificates().size());
    }
}
