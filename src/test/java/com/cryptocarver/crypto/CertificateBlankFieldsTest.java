package com.cryptocarver.crypto;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CertificateBlankFieldsTest {

    @Test
    void blankFieldsAreLeftOutOfTheCertificate() throws Exception {
        CertificateGenerator.CertificateConfig config = new CertificateGenerator.CertificateConfig();
        config.commonName = "demo.local";
        config.organization = "";
        config.organizationalUnit = "  ";
        config.locality = "";
        config.state = null;
        config.country = "";
        config.email = "";

        assertEquals("CN=demo.local", CertificateGenerator.buildDistinguishedName(config));
        assertEquals("CN=demo.local", CertificateGenerator.generateSelfSignedCertificate(
                AsymmetricKeyOperations.generateRSAKeyPair(2048), config).getSubjectX500Principal().getName());
    }

    @Test
    void filledFieldsKeepTheirOrder() {
        CertificateGenerator.CertificateConfig config = new CertificateGenerator.CertificateConfig();
        config.commonName = "demo.local";
        config.organization = "Lab";
        config.organizationalUnit = "";
        config.locality = "";
        config.state = "";
        config.country = "ES";
        assertEquals("CN=demo.local, O=Lab, C=ES", CertificateGenerator.buildDistinguishedName(config));
    }
}
