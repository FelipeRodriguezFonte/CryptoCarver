package com.cryptocarver.ui;

import com.cryptocarver.crypto.AsymmetricKeyOperations;
import com.cryptocarver.crypto.CMSOperations;
import com.cryptocarver.crypto.COSEOperations;
import com.cryptocarver.crypto.CertificateAuthorityOperations;
import com.cryptocarver.crypto.CertificateGenerator;
import com.cryptocarver.crypto.EMVOperations;
import com.cryptocarver.crypto.JOSEService;
import com.cryptocarver.crypto.MdocOperations;
import com.cryptocarver.crypto.OpenPgpOperations;
import com.cryptocarver.crypto.PadesOperations;
import com.cryptocarver.crypto.PaymentOperations;
import com.cryptocarver.crypto.RevocationOperations;
import com.cryptocarver.crypto.RsaKeyWrapOperations;
import com.cryptocarver.crypto.SdJwtOperations;
import com.cryptocarver.crypto.StatusListOperations;
import com.cryptocarver.crypto.TR31Operations;
import com.cryptocarver.crypto.TR34Operations;
import com.cryptocarver.crypto.Ts12ScaOperations;
import com.cryptocarver.crypto.WssEncryptionOperations;
import com.cryptocarver.crypto.WssSecurityOperations;
import com.cryptocarver.crypto.WssUsernameTokenOperations;
import com.cryptocarver.crypto.XMLSignatureOperations;
import com.cryptocarver.crypto.icsf.keywrap.IcsfKeyWrapService;
import com.cryptocarver.crypto.icsf.keywrap.KeyWrapScheme;
import com.cryptocarver.crypto.iso8583.Iso8583Operations;
import com.cryptocarver.model.CryptoEnvelope;
import com.cryptocarver.model.CryptoEnvelopeCodec;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.nimbusds.jose.JWSAlgorithm;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * What the examples of the pages need and cannot be written down beforehand: keys, certificates
 * that have not expired, messages signed or encrypted with them and files on disk. Everything is
 * made for this run of the program, the first time an example asks for it, so there are no private
 * keys in the program and the example of one page works with the example of the next.
 */
final class ExampleMaterial {
    static final String PASSWORD = "laboratory";
    static final String USER = "ada";
    private static final String ALIAS = "lab";
    private static final String TDES_KEY = "0123456789ABCDEFFEDCBA9876543210";
    private static final String OTHER_TDES_KEY = "1C587F1C13924FEF1C587F1C13924FEF";
    private static final String PAN = "4761739001010010";
    private static final String AUDIENCE = "https://verifier.lab.invalid";
    private static final String NONCE = "n-0S6_WzA2Mj";
    private static final String TEXT = "CryptoCarver example\nline 2\nline 3\n";
    private static final byte[] MESSAGE = "CryptoCarver example".getBytes(StandardCharsets.UTF_8);
    private static final String XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <order id="A-1001"><item>Lab key</item><amount currency="EUR">12.50</amount></order>
            """;
    private static final String SOAP = """
            <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:lab="https://lab.invalid/orders">
              <soapenv:Header/>
              <soapenv:Body><lab:Order><lab:Id>A-1001</lab:Id></lab:Order></soapenv:Body>
            </soapenv:Envelope>
            """;
    /** Good only for a while, so they are made again each time. */
    private static final List<String> FRESH = List.of("soap.username");

    private record Identity(KeyPair keys, X509Certificate certificate) { }

    private final Map<String, Object> made = new ConcurrentHashMap<>();
    private Path folder;

    /** The text that stands for {@code name}. Slow the first time: it is not for the JavaFX thread. */
    String text(String name) throws Exception {
        if (name.startsWith("out:")) return output(name.substring("out:".length())).toString();
        return FRESH.contains(name) ? make(name) : once("text:" + name, () -> make(name));
    }

    private String make(String name) throws Exception {
        return switch (name) {
            case "ca.cert" -> pem(ca().certificate());
            case "ca.key" -> AsymmetricKeyOperations.exportPrivateKeyPEM(ca().keys().getPrivate());
            case "cert" -> pem(rsa().certificate());
            case "cert.base64" -> Base64.getEncoder().encodeToString(rsa().certificate().getEncoded());
            case "cert.serial" -> rsa().certificate().getSerialNumber().toString(16).toUpperCase();
            case "chain" -> pem(rsa().certificate()) + "\n" + pem(ca().certificate());
            case "key" -> AsymmetricKeyOperations.exportPrivateKeyPEM(rsa().keys().getPrivate());
            case "public" -> AsymmetricKeyOperations.exportPublicKeyPEM(rsa().keys().getPublic());
            case "peer.cert" -> pem(peer().certificate());
            case "peer.key" -> AsymmetricKeyOperations.exportPrivateKeyPEM(peer().keys().getPrivate());
            case "ec.cert" -> pem(ec().certificate());
            case "ec.key" -> AsymmetricKeyOperations.exportPrivateKeyPEM(ec().keys().getPrivate());
            case "ec.public" -> AsymmetricKeyOperations.exportPublicKeyPEM(ec().keys().getPublic());
            case "holder.key" -> AsymmetricKeyOperations.exportPrivateKeyPEM(holder().getPrivate());
            case "holder.public" -> AsymmetricKeyOperations.exportPublicKeyPEM(holder().getPublic());
            case "csr" -> CertificateGenerator.generateCSR(rsa().keys(), subject("lab.example.org"));
            case "crl" -> RevocationOperations.exportToPem(
                    RevocationOperations.generateEmptyCrl(ca().certificate(), ca().keys().getPrivate()));
            case "file.text" -> write("example.txt", TEXT.getBytes(StandardCharsets.UTF_8));
            case "file.xml" -> write("example.xml", XML.getBytes(StandardCharsets.UTF_8));
            case "file.pdf" -> write("example.pdf", pdf());
            case "file.cert" -> write("example.pem", pem(rsa().certificate()).getBytes(StandardCharsets.US_ASCII));
            case "file.p12" -> write("example.p12", CertificateGenerator.exportCertificatePKCS12(
                    rsa().certificate(), rsa().keys().getPrivate(), PASSWORD, ALIAS));
            case "xml.signed" -> XMLSignatureOperations.signXAdES(XML, text("file.p12"), PASSWORD, 0, "XAdES-BASELINE-B", null);
            case "pdf.signed" -> Base64.getEncoder().encodeToString(
                    PadesOperations.signBaselineB(pdf(), Path.of(text("file.p12")).toFile(), PASSWORD.toCharArray()));
            case "cms" -> Base64.getEncoder().encodeToString(CMSOperations.generateSignedData(
                    TEXT.getBytes(StandardCharsets.UTF_8), rsa().certificate(), rsa().keys().getPrivate(), Map.of(), false));
            case "soap" -> SOAP;
            case "soap.signed" -> WssSecurityOperations.signSoapBody(SOAP, keyStore(), ALIAS, PASSWORD.toCharArray());
            case "soap.encrypted" -> WssEncryptionOperations.encryptSoapBody(SOAP, rsa().certificate(),
                    WssEncryptionOperations.DataEncryptionAlgorithm.AES_256_GCM,
                    WssEncryptionOperations.KeyTransportAlgorithm.RSA_OAEP_SHA256).xml();
            case "soap.username" -> WssUsernameTokenOperations.addUsernameToken(SOAP, USER, PASSWORD.toCharArray(),
                    WssUsernameTokenOperations.PasswordType.PASSWORD_DIGEST);
            case "jwt" -> JOSEService.signJws("{\"iss\":\"https://issuer.lab.invalid\",\"sub\":\"ada\",\"scope\":\"read\"}",
                    "ES256", text("ec.key"));
            case "jwe" -> JOSEService.encryptJwe("{\"message\":\"CryptoCarver example\"}", "RSA-OAEP-256", "A256GCM", text("public"));
            case "jwks" -> "{\n  \"keys\": [" + new com.nimbusds.jose.jwk.ECKey.Builder(com.nimbusds.jose.jwk.Curve.P_256,
                    (java.security.interfaces.ECPublicKey) ec().keys().getPublic()).keyID("lab-1")
                    .keyUse(com.nimbusds.jose.jwk.KeyUse.SIGNATURE).algorithm(JWSAlgorithm.ES256).build().toJSONString() + "]\n}";
            case "cose.sign1" -> hex(COSEOperations.sign1(MESSAGE, ec().keys().getPrivate(), ec().keys().getPublic(), COSEOperations.SignAlgorithm.ES256));
            case "cose.mac0" -> hex(COSEOperations.mac0(MESSAGE, sequence(32), COSEOperations.MacAlgorithm.HS256));
            case "cose.encrypt0" -> hex(COSEOperations.encrypt0(MESSAGE, sequence(16), COSEOperations.EncryptAlgorithm.A128GCM));
            case "emv.arqc" -> EMVOperations.generateARQC(TDES_KEY, EMVOperations.buildARQCData("000000001000", "000000000000",
                    "0724", "0000000000", "0978", "260115", "00", "12345678"), 1);
            case "oid4vp.request" -> JOSEService.signJws("""
                    {"client_id":"x509_san_dns:verifier.lab.invalid","response_type":"vp_token",\
                    "response_mode":"direct_post.jwt","response_uri":"https://verifier.lab.invalid/response",\
                    "nonce":"n-0S6_WzA2Mj","state":"af0ifjsldkj",\
                    "dcql_query":{"credentials":[{"id":"pid","format":"dc+sd-jwt",\
                    "meta":{"vct_values":["urn:eudi:pid:1"]},"claims":[{"path":["given_name"]}]}]}}""",
                    "ES256", text("ec.key"));
            case "sdjwt" -> sdJwt().serialized();
            case "sdjwt.presentation" -> SdJwtOperations.present(sdJwt(),
                    sdJwt().disclosures().stream().map(SdJwtOperations.Disclosure::digest).toList(),
                    new SdJwtOperations.KeyBinding(AUDIENCE, NONCE, JWSAlgorithm.ES256,
                            JOSEService.createSigner(JWSAlgorithm.ES256, text("holder.key"))));
            case "sca.entry" -> Ts12ScaOperations.encodeTransactionData(Ts12ScaOperations.TransactionType.PAYMENT, List.of("sca"),
                    "{\"amount\":\"123.45\",\"currency\":\"EUR\",\"payee\":\"Example Shop\"}", "sha-256");
            case "sca.presentation" -> scaPresentation();
            case "mdoc" -> mdoc();
            case "status.token" -> StatusListOperations.issueStatusListToken(new int[]{0, 0, 1, 0, 2, 0, 0, 0}, 2,
                    "https://issuer.lab.invalid/statuslists/1", Instant.now(), Instant.now().plus(365, ChronoUnit.DAYS), 3600,
                    JWSAlgorithm.ES256, JOSEService.createSigner(JWSAlgorithm.ES256, text("ec.key")));
            case "trusted.list" -> resource("trusted-list.xml").replace("${ca.cert.base64}",
                    Base64.getEncoder().encodeToString(ca().certificate().getEncoded()));
            case "trusted.entities" -> resource("trusted-entity-list.json");
            case "pgp.public" -> openPgp().publicKeyArmored();
            case "pgp.secret" -> openPgp().secretKeyArmored();
            case "envelope" -> envelope();
            case "rsa.wrapped" -> Base64.getEncoder().encodeToString(wrapped().getWrapped());
            case "tr31.block" -> TR31Operations.wrapKey(TDES_KEY, OTHER_TDES_KEY, "P0", 'B', 'T', 'E', 'E');
            case "tr34.data" -> Base64.getEncoder().encodeToString(TR34Operations.distributeKey(hex(OTHER_TDES_KEY),
                    rsa().certificate(), rsa().keys().getPrivate(), peer().certificate(), "LAB-01"));
            case "icsf.token" -> IcsfKeyWrapService.export(new IcsfKeyWrapService.ExportRequest(OTHER_TDES_KEY, TDES_KEY,
                    "EXPORTER", null, KeyWrapScheme.Variant.CV, KeyWrapScheme.Mode.ECB, false, true, null)).outputs().get("token");
            case "iso8583" -> hex(Iso8583Operations.build("0200", Map.of(2, PAN, 3, "000000", 4, "000000001000",
                    11, "123456", 41, "TERMID01"), Iso8583Operations.Profile.iso1987()));
            case "pvv" -> PaymentOperations.generatePVV("1234", PAN, TDES_KEY, "1", 4);
            default -> throw new IllegalArgumentException("Unknown example material: " + name);
        };
    }

    // ------------------------------------------------------------ keys and certificates

    private Identity ca() throws Exception {
        return once("ca", () -> {
            KeyPair keys = AsymmetricKeyOperations.generateRSAKeyPair(2048);
            return new Identity(keys, CertificateGenerator.generateRootCA(keys, subject("CryptoCarver Lab CA"), 1));
        });
    }

    private Identity rsa() throws Exception {
        return once("rsa", () -> issued(AsymmetricKeyOperations.generateRSAKeyPair(2048), "lab.example.org", "SHA256withRSA"));
    }

    private Identity peer() throws Exception {
        return once("peer", () -> issued(AsymmetricKeyOperations.generateRSAKeyPair(2048), "peer.example.org", "SHA256withRSA"));
    }

    private Identity ec() throws Exception {
        return once("ec", () -> issued(AsymmetricKeyOperations.generateECDSAFpKeyPair("secp256r1"), "issuer.lab.invalid", "SHA256withECDSA"));
    }

    private KeyPair holder() throws Exception {
        return once("holder", () -> AsymmetricKeyOperations.generateECDSAFpKeyPair("secp256r1"));
    }

    private Identity issued(KeyPair keys, String name, String requestAlgorithm) throws Exception {
        CertificateGenerator.CertificateConfig config = subject(name);
        config.signatureAlgorithm = requestAlgorithm;
        X509Certificate certificate = CertificateAuthorityOperations.issueFromCsr(
                CertificateGenerator.parseCSR(CertificateGenerator.generateCSR(keys, config)),
                ca().certificate(), ca().keys().getPrivate(), 365, "SHA256withRSA");
        return new Identity(keys, certificate);
    }

    private static CertificateGenerator.CertificateConfig subject(String name) {
        CertificateGenerator.CertificateConfig config = new CertificateGenerator.CertificateConfig();
        config.commonName = name;
        config.organization = "CryptoCarver Lab";
        config.organizationalUnit = "Examples";
        return config;
    }

    private KeyStore keyStore() throws Exception {
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (var input = Files.newInputStream(Path.of(text("file.p12")))) {
            store.load(input, PASSWORD.toCharArray());
        }
        return store;
    }

    private OpenPgpOperations.KeyPairMaterial openPgp() throws Exception {
        return once("pgp", () -> OpenPgpOperations.generateRsaKeyPair("Ada <ada@example.org>", PASSWORD.toCharArray()));
    }

    private static String pem(X509Certificate certificate) throws Exception {
        return CertificateGenerator.exportCertificatePEM(certificate);
    }

    // ------------------------------------------------------------ messages

    private SdJwtOperations.IssuedSdJwt sdJwt() throws Exception {
        return once("sdjwt", () -> SdJwtOperations.issueVerifiableCredential(
                "{\"given_name\":\"Ada\",\"family_name\":\"Example\",\"birthdate\":\"1990-01-01\"}", "urn:eudi:pid:1",
                "https://issuer.lab.invalid", null, null, List.of("given_name", "family_name", "birthdate"), 0,
                SdJwtOperations.HashAlgorithm.SHA_256, JWSAlgorithm.ES256,
                JOSEService.createSigner(JWSAlgorithm.ES256, text("ec.key"))));
    }

    /** What a wallet returns when its owner approves the payment of {@code sca.entry} with a PIN on that device. */
    private String scaPresentation() throws Exception {
        JsonObject approval = new JsonObject();
        approval.addProperty("jti", UUID.randomUUID().toString());
        approval.addProperty("response_mode", "direct_post.jwt");
        JsonArray factors = new JsonArray();
        factors.add("pin_6_or_more_digits");
        factors.add("face_device");
        approval.add("amr", factors);
        JsonArray hashes = new JsonArray();
        hashes.add(Ts12ScaOperations.hashTransactionData(text("sca.entry"), "sha-256"));
        approval.add("transaction_data_hashes", hashes);
        approval.addProperty("transaction_data_hashes_alg", "sha-256");
        return SdJwtOperations.present(sdJwt(), List.of(), new SdJwtOperations.KeyBinding(AUDIENCE, NONCE, JWSAlgorithm.ES256,
                JOSEService.createSigner(JWSAlgorithm.ES256, text("holder.key")), Instant.now(), approval));
    }

    private String mdoc() throws Exception {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        return hex(MdocOperations.issue("org.iso.18013.5.1.mDL",
                "{\"org.iso.18013.5.1\":{\"family_name\":\"Example\",\"given_name\":\"Ada\",\"issuing_country\":\"ES\"}}", "SHA-256",
                new MdocOperations.ValidityInfo(now, now, now.plus(365, ChronoUnit.DAYS), null),
                ec().keys().getPrivate(), ec().certificate(), holder().getPublic()));
    }

    private RsaKeyWrapOperations.WrapResult wrapped() throws Exception {
        return once("wrapped", () -> RsaKeyWrapOperations.wrap(hex(OTHER_TDES_KEY), rsa().keys().getPublic(), rsa().certificate(),
                RsaKeyWrapOperations.WrapProfile.RAW_OAEP));
    }

    private String envelope() throws Exception {
        return CryptoEnvelopeCodec.serializeCompact(CryptoEnvelope.forAlgorithm(wrapped().getAlgorithm())
                .ciphertext(wrapped().getWrapped()).kcv(wrapped().getKcvHex()).kid("LAB-01")
                .extension("profile", RsaKeyWrapOperations.WrapProfile.RAW_OAEP.name()).build());
    }

    private static byte[] pdf() throws IOException {
        try (var document = new org.apache.pdfbox.pdmodel.PDDocument(); var output = new ByteArrayOutputStream()) {
            document.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            document.save(output);
            return output.toByteArray();
        }
    }

    // ------------------------------------------------------------ files

    private String write(String name, byte[] content) throws IOException {
        Path file = folder().resolve(name);
        Files.write(file, content);
        return file.toString();
    }

    /** A name that is still free, so that using an example twice does not ask whether to replace a file. */
    private Path output(String name) throws IOException {
        int dot = name.indexOf('.');
        Path file = folder().resolve(name);
        for (int copy = 2; Files.exists(file); copy++) {
            file = folder().resolve(name.substring(0, dot) + "-" + copy + name.substring(dot));
        }
        return file;
    }

    private synchronized Path folder() throws IOException {
        if (folder == null || !Files.isDirectory(folder)) {
            folder = Files.createTempDirectory("cryptocarver-example-");
            Path created = folder;
            Runtime.getRuntime().addShutdownHook(new Thread(() -> deleteFolder(created), "example-files-cleanup"));
        }
        return folder;
    }

    private static void deleteFolder(Path folder) {
        try (Stream<Path> files = Files.walk(folder)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        } catch (IOException | UncheckedIOException ignored) {
            // The system empties its temporary folder anyway.
        }
    }

    static String resource(String name) throws IOException {
        try (var input = ExampleMaterial.class.getResourceAsStream("/examples/" + name)) {
            if (input == null) throw new IOException("Missing example: " + name);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** 00 01 02…, the key that the other examples have written. */
    private static byte[] sequence(int length) {
        byte[] key = new byte[length];
        for (int at = 0; at < length; at++) key[at] = (byte) at;
        return key;
    }

    private static String hex(byte[] value) {
        return HexFormat.of().withUpperCase().formatHex(value);
    }

    private static byte[] hex(String value) {
        return HexFormat.of().parseHex(value);
    }

    /** Not {@code computeIfAbsent}: making one thing needs others of the same map. */
    @SuppressWarnings("unchecked")
    private synchronized <T> T once(String name, Callable<T> maker) throws Exception {
        Object known = made.get(name);
        if (known == null) made.put(name, known = maker.call());
        return (T) known;
    }
}
