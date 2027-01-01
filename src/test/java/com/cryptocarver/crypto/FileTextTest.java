package com.cryptocarver.crypto;

import com.cryptocarver.crypto.FileText.Form;
import com.cryptocarver.crypto.FileText.Problem;
import com.cryptocarver.utils.DataConverter;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v2CRLBuilder;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequestBuilder;
import org.bouncycastle.pkcs.jcajce.JcaPKCS8EncryptedPrivateKeyInfoBuilder;
import org.bouncycastle.pkcs.jcajce.JcePKCSPBEOutputEncryptorBuilder;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What goes in a field is the file, whatever the form it is written in. */
class FileTextTest {
    private static final Map<String, byte[]> DER = new LinkedHashMap<>();
    private static byte[] keystore;

    @BeforeAll
    static void material() throws Exception {
        KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
        rsa.initialize(2048);
        KeyPair pair = rsa.generateKeyPair();
        KeyPairGenerator ec = KeyPairGenerator.getInstance("EC");
        ec.initialize(256);
        KeyPair curve = ec.generateKeyPair();
        X500Name name = new X500Name("CN=Laboratory");
        Date from = Date.from(Instant.parse("2026-01-01T00:00:00Z")), to = Date.from(Instant.parse("2036-01-01T00:00:00Z"));
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA").build(pair.getPrivate());
        X509Certificate certificate = new JcaX509CertificateConverter().getCertificate(
                new JcaX509v3CertificateBuilder(name, BigInteger.TEN, from, to, name, pair.getPublic()).build(signer));
        CMSSignedDataGenerator cms = new CMSSignedDataGenerator();
        cms.addCertificate(new org.bouncycastle.cert.X509CertificateHolder(certificate.getEncoded()));

        DER.put("CERTIFICATE", certificate.getEncoded());
        DER.put("CERTIFICATE REQUEST", new JcaPKCS10CertificationRequestBuilder(name, pair.getPublic()).build(signer).getEncoded());
        DER.put("X509 CRL", new JcaX509v2CRLBuilder(certificate, from).build(signer).getEncoded());
        DER.put("PUBLIC KEY", pair.getPublic().getEncoded());
        DER.put("PRIVATE KEY", pair.getPrivate().getEncoded());
        DER.put("RSA PRIVATE KEY", PrivateKeyInfo.getInstance(pair.getPrivate().getEncoded()).parsePrivateKey().toASN1Primitive().getEncoded());
        DER.put("EC PRIVATE KEY", PrivateKeyInfo.getInstance(curve.getPrivate().getEncoded()).parsePrivateKey().toASN1Primitive().getEncoded());
        DER.put("ENCRYPTED PRIVATE KEY", new JcaPKCS8EncryptedPrivateKeyInfoBuilder(pair.getPrivate()).build(
                new JcePKCSPBEOutputEncryptorBuilder(PKCSObjectIdentifiers.pbeWithSHAAnd3_KeyTripleDES_CBC)
                        .setProvider(new org.bouncycastle.jce.provider.BouncyCastleProvider()).build("laboratory".toCharArray())).getEncoded());
        DER.put("PKCS7", cms.generate(new CMSProcessableByteArray(new byte[] {1, 2, 3}), true).getEncoded());

        KeyStore store = KeyStore.getInstance("PKCS12");
        store.load(null, null);
        store.setKeyEntry("lab", pair.getPrivate(), "laboratory".toCharArray(), new X509Certificate[] {certificate});
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        store.store(out, "laboratory".toCharArray());
        keystore = out.toByteArray();
    }

    @Test
    void aBinaryOneGetsTheLinesOfItsPemAndNoOtherByteChanges() throws Exception {
        for (Map.Entry<String, byte[]> one : DER.entrySet()) {
            String pem = FileText.of(one.getValue(), Form.MATERIAL);
            assertTrue(pem.startsWith("-----BEGIN " + one.getKey() + "-----\n"), one.getKey() + ": " + pem.lines().findFirst());
            assertTrue(pem.endsWith("\n-----END " + one.getKey() + "-----"), one.getKey());
            assertArrayEquals(one.getValue(), inside(pem), one.getKey());
            String alone = Base64.getEncoder().encodeToString(one.getValue());
            assertEquals(pem, FileText.of(alone.getBytes(StandardCharsets.US_ASCII), Form.MATERIAL), "Base64 by itself");
            assertEquals(pem, FileText.of(pem.replace("\n", "\r\n").concat("\r\n").getBytes(StandardCharsets.US_ASCII), Form.MATERIAL), "Its PEM");
        }
    }

    @Test
    void theOperationsReadWhatIsWritten() throws Exception {
        assertEquals("CN=Laboratory", CertificateGenerator.parseCertificate(FileText.of(DER.get("CERTIFICATE"), Form.MATERIAL)).getSubjectX500Principal().getName());
        assertArrayEquals(DER.get("PRIVATE KEY"), AsymmetricKeyOperations.importPrivateKeyPEMAuto(FileText.of(DER.get("PRIVATE KEY"), Form.MATERIAL)).getEncoded());
        assertArrayEquals(DER.get("X509 CRL"), RevocationOperations.parseCrl(FileText.of(DER.get("X509 CRL"), Form.MATERIAL)).getEncoded());
    }

    @Test
    void aChainAndAJwkStayAsTheyAre() throws Exception {
        String one = FileText.of(DER.get("CERTIFICATE"), Form.MATERIAL);
        for (String text : new String[] {one + "\n" + one, "{\"kty\":\"oct\",\"k\":\"AAAA\"}", "a shared secret"}) {
            assertEquals(text, FileText.of((text + "\n").getBytes(StandardCharsets.UTF_8), Form.MATERIAL));
        }
    }

    @Test
    void whatIsNotMaterialSaysSo() {
        assertProblem(Problem.KEYSTORE, keystore, Form.MATERIAL);
        assertProblem(Problem.KEYSTORE, new byte[] {(byte) 0xFE, (byte) 0xED, (byte) 0xFE, (byte) 0xED, 0, 0}, Form.MATERIAL);
        assertProblem(Problem.NOT_MATERIAL, new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}, Form.MATERIAL);
        assertProblem(Problem.NOT_MATERIAL, new byte[] {0x30, 0x03, 0x02, 0x01, 0x05}, Form.MATERIAL);
        assertProblem(Problem.EMPTY, new byte[0], Form.TEXT);
    }

    /** A signature is of bytes: a text that would not be those bytes again is not written. */
    @Test
    void whatIsSignedIsExactOrNotAtAll() throws Exception {
        String text = "  línea 1\n\tlínea 2\n\n";
        assertEquals(text, FileText.of(text.getBytes(StandardCharsets.UTF_8), Form.EXACT_TEXT));
        assertEquals(text, FileText.of(text.getBytes(StandardCharsets.UTF_8), Form.CMS_OR_EXACT_TEXT));
        assertProblem(Problem.NOT_EXACT, "one\r\ntwo".getBytes(StandardCharsets.UTF_8), Form.EXACT_TEXT);
        assertProblem(Problem.NOT_EXACT, "\uFEFFone".getBytes(StandardCharsets.UTF_8), Form.CMS_OR_EXACT_TEXT);
        assertProblem(Problem.NOT_TEXT, "línea".getBytes(StandardCharsets.ISO_8859_1), Form.EXACT_TEXT);
        assertProblem(Problem.NOT_TEXT, new byte[] {0, 1, 2}, Form.EXACT_TEXT);
        assertProblem(Problem.NOT_TEXT, DER.get("CERTIFICATE"), Form.CMS_OR_EXACT_TEXT);
    }

    @Test
    void aCmsIsTheOneThatIsVerified() throws Exception {
        byte[] cms = DER.get("PKCS7");
        String pem = FileText.of(cms, Form.CMS_OR_EXACT_TEXT);
        assertArrayEquals(cms, inside(pem));
        assertEquals(pem, FileText.of(pem.replace("PKCS7", "CMS").getBytes(StandardCharsets.US_ASCII), Form.CMS_OR_EXACT_TEXT));
        String certificate = FileText.of(DER.get("CERTIFICATE"), Form.MATERIAL) + "\n";
        assertEquals(certificate, FileText.of(certificate.getBytes(StandardCharsets.US_ASCII), Form.CMS_OR_EXACT_TEXT), "It can be signed too");
    }

    @Test
    void binaryDataIsWrittenInHexadecimalOrBase64() throws Exception {
        byte[] cbor = DataConverter.hexToBytes("A26161016162820203");
        assertEquals("A26161016162820203", FileText.of(cbor, Form.HEX).toUpperCase(java.util.Locale.ROOT));
        assertEquals("a2 61 61 01", FileText.of("a2 61 61 01\n".getBytes(StandardCharsets.US_ASCII), Form.HEX));
        assertArrayEquals(DER.get("CERTIFICATE"), DataConverter.hexToBytes(FileText.of(DER.get("CERTIFICATE"), Form.HEX)));
        assertEquals("ogFhYQ==", FileText.of("ogFhYQ==\n".getBytes(StandardCharsets.US_ASCII), Form.BASE64));
        assertArrayEquals(new byte[] {(byte) 200, 0, 1}, Base64.getDecoder().decode(FileText.of(new byte[] {(byte) 200, 0, 1}, Form.BASE64)));
    }

    private static byte[] inside(String pem) {
        return Base64.getMimeDecoder().decode(pem.replaceAll("-----[A-Z0-9 ]+-----", ""));
    }

    private static void assertProblem(Problem problem, byte[] file, Form form) {
        assertEquals(problem, assertThrows(FileText.Unsuitable.class, () -> FileText.of(file, form)).problem());
    }
}
