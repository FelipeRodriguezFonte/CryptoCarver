package com.cryptocarver.crypto;

import com.cryptocarver.util.DataConverter;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.OctetKeyPair;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.util.Base64URL;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.crypto.util.OpenSSHPrivateKeyUtil;
import org.bouncycastle.crypto.util.OpenSSHPublicKeyUtil;
import org.bouncycastle.crypto.util.PrivateKeyFactory;
import org.bouncycastle.crypto.util.PublicKeyFactory;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.openssl.jcajce.JcaPKCS8Generator;
import org.bouncycastle.openssl.jcajce.JceOpenSSLPKCS8EncryptorBuilder;
import org.bouncycastle.openssl.jcajce.JcePEMEncryptorBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;
import org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequestBuilder;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.interfaces.RSAPublicKey;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaterialReaderTest {
    private static final char[] PASSWORD = "laboratorio".toCharArray();
    private static KeyPair pair;
    private static X509Certificate certificate;

    @BeforeAll
    static void aKeyWithItsCertificate() throws Exception {
        pair = rsa();
        var config = new CertificateGenerator.CertificateConfig();
        config.commonName = "Lab";
        certificate = CertificateGenerator.generateSelfSignedCertificate(pair, config);
    }

    private static KeyPair rsa() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static Object only(String text, char[] password) throws Exception {
        List<Object> found = MaterialReader.read(text, password);
        assertEquals(1, found.size());
        return found.get(0);
    }

    private static void isThePrivateKey(Object read) {
        assertTrue(KeyMaterialInspector.matches(pair.getPublic(), (java.security.PrivateKey) read));
    }

    private static String pem(Object what, org.bouncycastle.openssl.PEMEncryptor encryptor) throws Exception {
        StringWriter text = new StringWriter();
        try (JcaPEMWriter writer = new JcaPEMWriter(text)) {
            if (encryptor == null) writer.writeObject(what);
            else writer.writeObject(what, encryptor);
        }
        return text.toString();
    }

    private static String refusal(String text, char[] password) {
        return assertThrows(IllegalArgumentException.class, () -> MaterialReader.read(text, password)).getMessage();
    }

    @Test
    void aDerIsReadInBase64OrInHexadecimalWithoutHeaders() throws Exception {
        for (byte[] der : List.of(certificate.getEncoded(), pair.getPublic().getEncoded(), pair.getPrivate().getEncoded(),
                PrivateKeyInfo.getInstance(pair.getPrivate().getEncoded()).parsePrivateKey().toASN1Primitive().getEncoded())) {
            Object read = only(MaterialReader.asText(der), null);
            assertEquals(read.getClass(), only(DataConverter.bytesToHex(der), null).getClass());
            assertEquals(read.getClass(), only(Base64.getUrlEncoder().encodeToString(der), null).getClass());
            if (read instanceof X509Certificate) assertEquals(certificate, read);
            else if (read instanceof java.security.PublicKey key) assertArrayEquals(pair.getPublic().getEncoded(), key.getEncoded());
            else isThePrivateKey(read);
        }
    }

    @Test
    void anEncryptedPrivateKeyAsksForItsPasswordAndSaysWhenItIsNotThatOne() throws Exception {
        String pkcs8 = pem(new JcaPKCS8Generator(pair.getPrivate(), new JceOpenSSLPKCS8EncryptorBuilder(JcaPKCS8Generator.AES_256_CBC)
                .setProvider(new BouncyCastleProvider()).setPassword(PASSWORD).build()), null);
        String older = pem(pair.getPrivate(), new JcePEMEncryptorBuilder("AES-256-CBC").setProvider(new BouncyCastleProvider()).build(PASSWORD));
        String der = pkcs8.replaceAll("-----[^-]+-----", "");
        for (String text : List.of(pkcs8, older, der)) {
            isThePrivateKey(only(text, PASSWORD));
            assertEquals(MaterialReader.ENCRYPTED, refusal(text, null));
            assertEquals(MaterialReader.WRONG_PASSWORD, refusal(text, "otra".toCharArray()));
        }
    }

    @Test
    void openSshKeysAreRead() throws Exception {
        byte[] blob = OpenSSHPublicKeyUtil.encodePublicKey(PublicKeyFactory.createKey(pair.getPublic().getEncoded()));
        String line = "ssh-rsa " + Base64.getEncoder().encodeToString(blob) + " lab@example";
        assertArrayEquals(pair.getPublic().getEncoded(), ((java.security.PublicKey) only(line, null)).getEncoded());
        assertEquals(2, MaterialReader.read(line + "\n" + line, null).size());

        var edwards = KeyPairGenerator.getInstance("Ed25519", new BouncyCastleProvider()).generateKeyPair();
        byte[] own = OpenSSHPrivateKeyUtil.encodePrivateKey(PrivateKeyFactory.createKey(edwards.getPrivate().getEncoded()));
        String text = "-----BEGIN OPENSSH PRIVATE KEY-----\n" + Base64.getMimeEncoder().encodeToString(own) + "\n-----END OPENSSH PRIVATE KEY-----";
        String report = KeyMaterialInspector.describe(MaterialReader.read(text, null));
        assertTrue(report.contains("Public key SHA-256: " + KeyMaterialInspector.fingerprint(edwards.getPublic().getEncoded())), report);
    }

    @Test
    void jwksAreReadOneByOne() throws Exception {
        RSAKey rsa = new RSAKey.Builder((RSAPublicKey) pair.getPublic()).privateKey(pair.getPrivate()).keyID("one").build();
        isThePrivateKey(only(rsa.toJSONString(), null));
        assertArrayEquals(pair.getPublic().getEncoded(), ((java.security.PublicKey) only(rsa.toPublicJWK().toJSONString(), null)).getEncoded());

        var edwards = KeyPairGenerator.getInstance("Ed25519", new BouncyCastleProvider()).generateKeyPair().getPublic();
        byte[] x = SubjectPublicKeyInfo.getInstance(edwards.getEncoded()).getPublicKeyData().getBytes();
        String okp = new OctetKeyPair.Builder(Curve.Ed25519, Base64URL.encode(x)).build().toJSONString();
        assertArrayEquals(edwards.getEncoded(), ((java.security.PublicKey) only(okp, null)).getEncoded());

        List<Object> set = MaterialReader.read("{\"keys\":[" + okp + ",{\"kty\":\"oct\",\"k\":\"AAECAwQFBgcICQoLDA0ODw\"}]}", null);
        assertEquals(2, set.size());
        assertTrue(KeyMaterialInspector.describe(set).contains("=== 2. Secret key ==="));
        String secret = "no-se-debe-ver";
        assertFalse(refusal("{\"kty\":\"oct\",\"k\":[\"" + secret + "\"]}", null).contains(secret));
    }

    @Test
    void aRequestSaysWhoAsksAndWhetherItsKeySignedIt() throws Exception {
        var signer = new JcaContentSignerBuilder("SHA256withRSA");
        PKCS10CertificationRequest good = new JcaPKCS10CertificationRequestBuilder(new X500Name("O=Lab,CN=lab.example.test"), pair.getPublic()).build(signer.build(pair.getPrivate()));
        PKCS10CertificationRequest bad = new JcaPKCS10CertificationRequestBuilder(new X500Name("CN=lab.example.test"), pair.getPublic()).build(signer.build(rsa().getPrivate()));
        String report = KeyMaterialInspector.describe(MaterialReader.read(pem(good, null), null));
        assertTrue(report.contains("Status: ✓ Signed with its own key\nSubject: CN=lab.example.test, O=Lab\nSignature algorithm: SHA256withRSA\n"), report);
        assertTrue(KeyMaterialInspector.describe(MaterialReader.read(MaterialReader.asText(bad.getEncoded()), null)).contains("Status: ✗ Its signature"));
    }

    @Test
    void aKeyAmongCertificatesSaysWhoseItIs() throws Exception {
        String own = CertificateGenerator.exportCertificatePEM(certificate);
        String key = AsymmetricKeyOperations.exportPrivateKeyPEM(pair.getPrivate());
        String report = KeyMaterialInspector.describe(MaterialReader.read(key + "\n" + own, null));
        assertTrue(report.contains("Certificate: ✓ It is the key of number 2"), report);
        String another = AsymmetricKeyOperations.exportPrivateKeyPEM(rsa().getPrivate());
        assertTrue(KeyMaterialInspector.describe(MaterialReader.read(another + "\n" + own, null)).contains("Certificate: ✗ It is not the key"));
    }

    @Test
    void whatCannotBeReadDoesNotHideTheRest() throws Exception {
        String own = CertificateGenerator.exportCertificatePEM(certificate).strip();
        List<Object> found = MaterialReader.read(own + "\n-----BEGIN CERTIFICATE-----\nMIIB\n-----END CERTIFICATE-----\n-----BEGIN PUBLIC KEY-----\nMIIB", null);
        assertEquals(3, found.size());
        assertEquals(certificate, found.get(0));
        String report = KeyMaterialInspector.describe(found);
        assertTrue(report.contains("[WARN] It is damaged or incomplete.") && report.contains("[WARN] It has no end"), report);
    }

    @Test
    void saysWhatToDoWithWhatIsNotAKey() throws Exception {
        assertTrue(refusal(" ", null).startsWith("Paste a key"));
        assertTrue(refusal("hola, mundo", null).startsWith("No key, certificate or request"));
        KeyStore store = KeyStore.getInstance("PKCS12");
        store.load(null, null);
        store.setCertificateEntry("lab", certificate);
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        store.store(file, PASSWORD);
        assertTrue(refusal(MaterialReader.asText(file.toByteArray()), null).startsWith("This is a keystore"));
    }

    @Test
    void aTextFileGoesInAsItIs() {
        assertEquals("ssh-rsa AAAA ñ", MaterialReader.asText("\uFEFFssh-rsa AAAA ñ\r\n".getBytes(StandardCharsets.UTF_8)));
    }
}
