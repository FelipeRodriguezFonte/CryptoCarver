package com.cryptocarver.service;

import com.cryptocarver.crypto.icsf.IcsfSamples;
import com.cryptocarver.crypto.iso8583.Iso8583Operations;
import com.cryptocarver.model.CryptoEnvelope;
import com.cryptocarver.model.CryptoEnvelopeCodec;
import com.upokecenter.cbor.CBORObject;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509v2CRLBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequestBuilder;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

/** One sample of each thing the start page recognises, made on the spot. */
public final class RecognizerSamples {
    public final Map<String, String> texts = new LinkedHashMap<>();
    /** Name of the file and its content. */
    public final Map<String, Map.Entry<String, byte[]>> files = new LinkedHashMap<>();
    public final X509Certificate certificate;
    public final byte[] revocationList;
    public final byte[] request;
    public final byte[] cms;
    public final KeyPair rsa;

    public RecognizerSamples() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        rsa = generator.generateKeyPair();
        X500Name name = new X500Name("CN=Laboratorio,O=Pruebas");
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA").build(rsa.getPrivate());
        Instant now = Instant.now();
        certificate = new JcaX509CertificateConverter().getCertificate(new JcaX509v3CertificateBuilder(name, BigInteger.TEN,
                Date.from(now.minus(1, ChronoUnit.DAYS)), Date.from(now.plus(400, ChronoUnit.DAYS)), name, rsa.getPublic())
                .build(signer));
        X509v2CRLBuilder crl = new X509v2CRLBuilder(name, Date.from(now));
        crl.addCRLEntry(BigInteger.TWO, Date.from(now), 1);
        revocationList = crl.build(signer).getEncoded();
        request = new JcaPKCS10CertificationRequestBuilder(name, rsa.getPublic()).build(signer).getEncoded();
        CMSSignedDataGenerator signed = new CMSSignedDataGenerator();
        signed.addSignerInfoGenerator(new JcaSignerInfoGeneratorBuilder(new JcaDigestCalculatorProviderBuilder().build())
                .build(signer, new JcaX509CertificateHolder(certificate)));
        cms = signed.generate(new CMSProcessableByteArray(utf8("hola")), true).getEncoded();
        texts();
        files();
    }

    private void texts() throws Exception {
        String one = pem("CERTIFICATE", certificate.getEncoded());
        String claims = "{\"iss\":\"emisor\",\"exp\":4102444800}";
        texts.put("certificate", "subject=CN=Laboratorio\n" + one);
        texts.put("certificates", one + one);
        texts.put("request", pem("CERTIFICATE REQUEST", request));
        texts.put("crl", pem("X509 CRL", revocationList));
        texts.put("cms", pem("PKCS7", cms));
        texts.put("publicKey", pem("PUBLIC KEY", rsa.getPublic().getEncoded()));
        texts.put("privateKey", pem("PRIVATE KEY", rsa.getPrivate().getEncoded()));
        texts.put("encryptedKey", pem("ENCRYPTED PRIVATE KEY", new byte[48]));
        texts.put("openPgp", "-----BEGIN PGP MESSAGE-----\n\nhQEMA0\n-----END PGP MESSAGE-----");
        texts.put("pem", pem("DH PARAMETERS", new byte[] {0x30, 3, 2, 1, 1}));
        texts.put("jwt", "Bearer " + token("{\"alg\":\"ES256\",\"typ\":\"JWT\"}", claims));
        texts.put("jwt status list", token("{\"alg\":\"ES256\",\"typ\":\"statuslist+jwt\"}", claims));
        texts.put("jwt presentation request", token("{\"alg\":\"ES256\",\"typ\":\"oauth-authz-req+jwt\"}", claims));
        texts.put("jwe", url("{\"alg\":\"dir\",\"enc\":\"A256GCM\"}") + "..AAAA.BBBB.CCCC");
        texts.put("sdJwt", token("{\"alg\":\"ES256\",\"typ\":\"dc+sd-jwt\"}", claims) + "~WyJzYWwiLCJhIiwxXQ~");
        texts.put("jwk", "{\"kty\":\"oct\",\"k\":\"AAAA\"}");
        texts.put("jwks", "{\"keys\":[{\"kty\":\"oct\",\"k\":\"AAAA\"}]}");
        CryptoEnvelope envelope = CryptoEnvelope.forAlgorithm("RSA-OAEP-256").kid("kek-1").ciphertext(new byte[5]).build();
        texts.put("envelope", CryptoEnvelopeCodec.serializeJson(envelope));
        texts.put("envelope compact", CryptoEnvelopeCodec.serializeCompact(envelope));
        texts.put("json", "{\"importe\":12}");
        texts.put("trustedEntities", "{\"LoTE\":{}}");
        texts.put("trustedList", "<?xml version=\"1.0\"?><TrustServiceStatusList xmlns=\"http://uri.etsi.org/02231/v2#\"/>");
        String signature = "<ds:Signature xmlns:ds=\"http://www.w3.org/2000/09/xmldsig#\"><ds:SignatureValue>AA==</ds:SignatureValue></ds:Signature>";
        texts.put("signedXml", "<pedido>" + signature + "</pedido>");
        texts.put("soap", "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\"><s:Header><UsernameToken/>" + signature
                + "</s:Header><s:Body><EncryptedData/></s:Body></s:Envelope>");
        texts.put("xml", "<pedido><importe>12</importe></pedido>");
        texts.put("tr31", "B0096P0TE00E0000" + "A".repeat(80));
        texts.put("thalesBlock", "S10096B0AN00E0002" + "A".repeat(80));
        texts.put("atallaBlock", "1PUNE000,23AE722410BC25C24BB6AD0C900A16F085927D34A8C06EB0,DA3BB9004654010D");
        texts.put("lmkCryptogram", "U" + "0123456789ABCDEF".repeat(2));
        texts.put("track2", ";4111111111111111=30121010000012300000?");
        texts.put("pan", "4111 1111 1111 1111");
        Iso8583Operations.Profile profile = Iso8583Operations.Profile.iso1987();
        byte[] message = Iso8583Operations.build("0200", Map.of(3, "000000", 11, "123456", 41, "TERMID01"), profile);
        texts.put("iso8583", hex(message));
        texts.put("iso8583 in text", new String(message, 0, 4, StandardCharsets.US_ASCII)
                + hex(java.util.Arrays.copyOfRange(message, 4, 12)) + new String(message, 12, message.length - 12, StandardCharsets.US_ASCII));
        texts.put("emv", "9F2608 1122334455667788 9F2701 80 9F3602 0001 9505 0000000000");
        texts.put("ksn", "FFFF9876543210E00001");
        texts.put("icsf", hex(IcsfSamples.aesFixed()));
        texts.put("asn1", "300A020101040548656C6C6F");
        CBORObject cose = CBORObject.NewArray().Add(new byte[] {(byte) 0xA0}).Add(CBORObject.NewMap()).Add(new byte[8]).Add(new byte[8]);
        texts.put("cose signature", hex(CBORObject.FromObjectAndTag(cose, 18).EncodeToBytes()));
        texts.put("cose mac", hex(CBORObject.FromObjectAndTag(cose, 17).EncodeToBytes()));
        texts.put("cose encryption", hex(CBORObject.FromObjectAndTag(CBORObject.NewArray().Add(new byte[] {(byte) 0xA0})
                .Add(CBORObject.NewMap()).Add(new byte[8]), 16).EncodeToBytes()));
        texts.put("cbor", hex(CBORObject.NewMap().Add("nombre", "Ana").Add("edad", 30).EncodeToBytes()));
        texts.put("mdoc", hex(CBORObject.NewMap().Add("nameSpaces", CBORObject.NewMap()).Add("issuerAuth", cose).EncodeToBytes()));
        texts.put("hex", "00 11 22 33 44 55 66 77 88 99 AA BB CC DD EE FF");
        texts.put("base64", "3q2+78r+ur4AESIzRFVmdw==");
        texts.put("text", "Hola, mundo");
    }

    private void files() throws Exception {
        files.put("pdf", Map.entry("contrato.pdf", utf8("%PDF-1.7\n")));
        files.put("asic", Map.entry("firmado.asics", new byte[] {'P', 'K', 3, 4, 0, 0}));
        KeyStore store = KeyStore.getInstance("PKCS12");
        store.load(null, null);
        store.setKeyEntry("lab", rsa.getPrivate(), "test".toCharArray(), new Certificate[] {certificate});
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        store.store(out, "test".toCharArray());
        files.put("keystore", Map.entry("sin-extension", out.toByteArray()));
        files.put("certificate", Map.entry("laboratorio.cer", certificate.getEncoded()));
        files.put("xml", Map.entry("pedido.xml", utf8("<pedido/>")));
        files.put("file", Map.entry("datos.bin", new byte[] {0, 1, 2, 3, (byte) 0xFF, 5, 6}));
    }

    public static String pem(String label, byte[] der) {
        return "-----BEGIN " + label + "-----\n" + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(der)
                + "\n-----END " + label + "-----\n";
    }

    public static String hex(byte[] bytes) {
        return HexFormat.of().withUpperCase().formatHex(bytes);
    }

    private static String token(String header, String claims) {
        return url(header) + "." + url(claims) + ".c2lnbmF0dXJl";
    }

    private static String url(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(utf8(text));
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
