package com.cryptocarver.service;

import com.cryptocarver.crypto.CryptoEnvelopeInspector;
import com.cryptocarver.crypto.EmvTlv;
import com.cryptocarver.crypto.icsf.IcsfTokenParser;
import com.cryptocarver.crypto.icsf.ParseResult;
import com.cryptocarver.crypto.iso8583.Iso8583Operations;
import com.cryptocarver.model.MaterialDetectionResult;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.upokecenter.cbor.CBORObject;
import com.upokecenter.cbor.CBORType;
import org.bouncycastle.asn1.ASN1Encodable;
import org.bouncycastle.asn1.ASN1Integer;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.ASN1Primitive;
import org.bouncycastle.asn1.ASN1Sequence;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;

import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.cert.CertificateFactory;
import java.security.cert.X509CRL;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Says what a pasted text or a dropped file is, and which operations can take it.
 *
 * <p>It only reads: nothing is decrypted, verified or executed, and nothing leaves the process. A
 * format is named only when its structure holds; what could be several things keeps the general
 * suggestions, so that a wrong guess never hides the way out.</p>
 */
public final class InputRecognizer {
    /** Beyond this a file is handled by its path and never loaded into a field. */
    public static final int MAX_CONTENT_BYTES = 1024 * 1024;

    private static final String HEX = "Hexadecimal";
    private static final String BASE64 = "Base64";
    private static final String TEXT = "Text (UTF-8)";
    private static final Pattern PEM_BLOCK = Pattern.compile("-----BEGIN ([A-Z0-9 #-]+?)-----[\\s\\S]*?-----END \\1-----");
    private static final Pattern COMPACT_TOKEN = Pattern.compile("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]*\\.[A-Za-z0-9_-]*");
    private static final Pattern COMPACT_JWE = Pattern.compile("[A-Za-z0-9_-]+(\\.[A-Za-z0-9_-]*){4}");
    private static final Pattern TRACK_2 = Pattern.compile(";?\\d{12,19}[=Dd]\\d{7,}[Ff]?\\??");
    private static final Pattern ATALLA = Pattern.compile("[0-9A-Z]{8},[0-9A-Fa-f]{16,},[0-9A-Fa-f]{8,}");
    private static final Pattern LMK_CRYPTOGRAM = Pattern.compile("[UXTY][0-9A-Fa-f]{32}|[TY][0-9A-Fa-f]{48}");

    /** A sentence to translate: a message key and what goes in it. A date is written the reader's way. */
    public record Words(String key, List<Object> arguments) {
        static Words of(String key, Object... arguments) { return new Words(key, List.of(arguments)); }
        /** Content of the material itself, which has no translation. */
        static Words literal(String text) { return new Words(null, List.of(text)); }
    }

    /**
     * One way on: the operation, the field that takes the value and the selectors that must agree with it.
     * The field and the selectors are named by their fx:id.
     */
    public record Suggestion(String action, String operation, String field, String value, Map<String, String> choices) { }

    public record Recognition(String kind, List<Words> facts, List<Suggestion> suggestions) { }

    private InputRecognizer() { }

    /** What the text is; null when there is none. */
    public static Recognition recognize(String text) {
        if (text == null || text.isBlank()) return null;
        String value = text.strip();
        Matcher pem = PEM_BLOCK.matcher(value);
        if (pem.find()) return pem(value, pem);
        if (value.startsWith("<")) return xml(value, null);
        if (value.startsWith("{") || value.startsWith("[")) {
            Recognition json = json(value);
            if (json != null) return json;
        }
        Recognition token = token(value);
        if (token != null) return token;
        Recognition payments = paymentText(value);
        if (payments != null) return payments;
        String compact = value.replaceAll("^0[xX]", "").replaceAll("[\\s:]", "");
        if (compact.length() % 2 == 0 && compact.matches("[0-9A-Fa-f]+")) {
            return bytes(HexFormat.of().parseHex(compact), HEX, compact.toUpperCase(Locale.ROOT));
        }
        byte[] decoded = base64(value);
        if (decoded != null) return bytes(decoded, BASE64, value.replaceAll("\\s", ""));
        return new Recognition("text", List.of(size(value.getBytes(StandardCharsets.UTF_8).length)), general(value, TEXT, false));
    }

    /**
     * What a file is. {@code content} is the whole file, or null when it is larger than
     * {@link #MAX_CONTENT_BYTES}; {@code head} is how it starts.
     */
    public static Recognition recognize(Path file, byte[] head, byte[] content) {
        String path = file.toString();
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (startsWith(head, '%', 'P', 'D', 'F')) {
            return new Recognition("pdf", List.of(), List.of(
                    go("pades", "PAdES PDF Signatures", "padesInputPathField", path),
                    go("fileCipher", "File Cipher (Streaming)", "fileCipherSourceField", path)));
        }
        if (startsWith(head, 'P', 'K', 3, 4) && (name.matches(".*\\.(asics|scs|asice|sce)")
                || new String(head, StandardCharsets.ISO_8859_1).contains("application/vnd.etsi.asic"))) {
            return new Recognition("asic", List.of(), List.of(
                    go("asic", "ASiC-S Containers", "asicInputPathField", path)));
        }
        if (startsWith(head, 0xFE, 0xED, 0xFE, 0xED) || startsWith(head, 0xCE, 0xCE, 0xCE, 0xCE)
                || name.matches(".*\\.(p12|pfx|jks|jceks|keystore)") || isPkcs12(content)) {
            return new Recognition("keystore", List.of(), List.of(
                    go("keystore", "KeyStore Inspector", "keyStorePathField", path)));
        }
        if (content != null && content.length > 0) {
            String text = readable(content);
            if (text != null) {
                if (text.strip().startsWith("<")) return xml(text.strip(), path);
                Recognition inside = recognize(text);
                if (inside != null) return inside;
            } else {
                Recognition structure = structure(content);
                if (structure != null) return structure;
            }
        }
        List<Suggestion> suggestions = new ArrayList<>();
        suggestions.add(go("fileCipher", "File Cipher (Streaming)", "fileCipherSourceField", path));
        suggestions.add(go("fileConvert", "File Conversion", "fileInputPathField", path));
        if (content != null && content.length > 0) {
            suggestions.addAll(general(HexFormat.of().withUpperCase().formatHex(content), HEX, false));
        }
        return new Recognition("file", List.of(), suggestions);
    }

    // ---- PEM ---------------------------------------------------------------------------------

    private static Recognition pem(String whole, Matcher block) {
        String label = block.group(1);
        String first = block.group();
        int certificates = 0;
        for (Matcher every = PEM_BLOCK.matcher(whole); every.find(); ) {
            if (every.group(1).endsWith("CERTIFICATE")) certificates++;
        }
        if (certificates > 1 && label.endsWith("CERTIFICATE")) {
            List<Suggestion> suggestions = new ArrayList<>();
            suggestions.add(go("chain", "Certificate Chain", "chainInputArea", whole));
            suggestions.addAll(certificateSuggestions(first));
            return new Recognition("certificates", List.of(Words.of("start.fact.certificates", String.valueOf(certificates))),
                    suggestions);
        }
        if (label.startsWith("PGP ")) return openPgp(label, whole);
        if (label.endsWith("CERTIFICATE")) {
            byte[] der = pemBody(first);
            Recognition read = der == null ? null : certificate(der, first);
            return read != null ? read : new Recognition("certificate", List.of(), certificateSuggestions(first));
        }
        if (label.contains("CERTIFICATE REQUEST")) return request(pemBody(first), first);
        if (label.endsWith("CRL")) return revocationList(pemBody(first), first);
        if (label.equals("PKCS7") || label.equals("CMS")) return cms(first, "Base64 (PEM)");
        if (label.endsWith("PRIVATE KEY")) return privateKey(first, label.startsWith("ENCRYPTED") || first.contains("ENCRYPTED"));
        if (label.endsWith("PUBLIC KEY")) return publicKey(first);
        return new Recognition("pem", List.of(Words.literal(label)), List.of(asn1(first, "Base64 (PEM)"),
                go("workbench", "Key & Certificate Format Workbench", "workbenchInputArea", first)));
    }

    private static Recognition openPgp(String label, String value) {
        String field = label.contains("PUBLIC") ? "openPgpPublicKeyArea"
                : label.contains("PRIVATE") || label.contains("SECRET") ? "openPgpSecretKeyArea"
                : label.contains("SIGNATURE") ? "openPgpSignatureArea" : "openPgpInputArea";
        return new Recognition("openPgp", List.of(Words.literal(label)),
                List.of(go("openPgp", "OpenPGP (GPG Compatible)", field, value)));
    }

    private static Recognition certificate(byte[] der, String pem) {
        try {
            X509Certificate certificate = (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream(der));
            List<Words> facts = new ArrayList<>();
            facts.add(Words.literal(commonName(certificate.getSubjectX500Principal().getName())));
            addKey(facts, CryptoMaterialDetector.detect(toPem("CERTIFICATE", der)));
            LocalDate end = certificate.getNotAfter().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            facts.add(Words.of(certificate.getNotAfter().toInstant().isBefore(Instant.now())
                    ? "start.fact.expired" : "start.fact.validUntil", end));
            return new Recognition("certificate", facts, certificateSuggestions(pem));
        } catch (Exception notACertificate) {
            return null;
        }
    }

    private static List<Suggestion> certificateSuggestions(String pem) {
        return List.of(
                go("readCertificate", "Parse Certificate", "certInputArea", pem),
                go("validateCertificate", "Validate Certificate", "valCertInput", pem),
                go("compareCertificate", "Compare Certificates", "certCompareLeftArea", pem),
                go("eidas", "eIDAS Certificate Profiles", "eidasCertArea", pem),
                asn1(pem, "Base64 (PEM)"));
    }

    private static Recognition request(byte[] der, String pem) {
        List<Words> facts = new ArrayList<>();
        try {
            facts.add(Words.literal(commonName(new PKCS10CertificationRequest(der).getSubject().toString())));
        } catch (Exception unreadable) {
            // The kind is known from its label; the operation will say what is wrong inside.
        }
        return new Recognition("request", facts, List.of(
                go("issue", "Issue Certificate from CSR", "certIssueCsrArea", pem), asn1(pem, "Base64 (PEM)")));
    }

    private static Recognition revocationList(byte[] der, String pem) {
        List<Words> facts = new ArrayList<>();
        try {
            X509CRL list = (X509CRL) CertificateFactory.getInstance("X.509").generateCRL(new ByteArrayInputStream(der));
            facts.add(Words.literal(commonName(list.getIssuerX500Principal().getName())));
            int revoked = list.getRevokedCertificates() == null ? 0 : list.getRevokedCertificates().size();
            facts.add(Words.of("start.fact.revoked", String.valueOf(revoked)));
        } catch (Exception unreadable) {
            // As above.
        }
        return new Recognition("crl", facts, List.of(asn1(pem, "Base64 (PEM)"),
                go("crl", "CRL Management", "crlExistingCrlArea", pem),
                go("chainCrl", "Certificate Chain", "chainCrlInputArea", pem)));
    }

    private static Recognition publicKey(String pem) {
        MaterialDetectionResult key = CryptoMaterialDetector.detect(pem);
        List<Words> facts = new ArrayList<>();
        addKey(facts, key);
        List<Suggestion> suggestions = new ArrayList<>();
        suggestions.add(go("inspectKey", "Key Material Inspector", "keyMaterialInputArea", pem));
        suggestions.add(go("verifySignature", "Digital Signatures", "signaturePublicKeyArea", pem));
        if ("RSA".equals(key.getAlgorithm())) {
            suggestions.add(go("encryptWithKey", "Asymmetric Ciphers", "publicKeyArea", pem));
        }
        suggestions.add(go("toJwk", "JWK (Keys)", "jwkInputArea", pem));
        suggestions.add(go("comparePublic", "Compare Public / Private Key", "keyComparePublicArea", pem));
        return new Recognition("publicKey", facts, suggestions);
    }

    private static Recognition privateKey(String pem, boolean encrypted) {
        if (encrypted) {
            return new Recognition("encryptedKey", List.of(), List.of(
                    go("workbench", "Key & Certificate Format Workbench", "workbenchInputArea", pem)));
        }
        MaterialDetectionResult key = CryptoMaterialDetector.detect(pem);
        List<Words> facts = new ArrayList<>();
        addKey(facts, key);
        List<Suggestion> suggestions = new ArrayList<>();
        suggestions.add(go("inspectKey", "Key Material Inspector", "keyMaterialInputArea", pem));
        suggestions.add(go("sign", "Digital Signatures", "signaturePrivateKeyArea", pem));
        if ("RSA".equals(key.getAlgorithm())) {
            suggestions.add(go("decryptWithKey", "Asymmetric Ciphers", "privateKeyArea", pem));
        }
        suggestions.add(go("comparePrivate", "Compare Public / Private Key", "keyComparePrivateArea", pem));
        suggestions.add(go("workbench", "Key & Certificate Format Workbench", "workbenchInputArea", pem));
        return new Recognition("privateKey", facts, suggestions);
    }

    private static void addKey(List<Words> facts, MaterialDetectionResult key) {
        String algorithm = key.getAlgorithm();
        if (algorithm == null || algorithm.equals("Asymmetric") || algorithm.equals("X.509")) return;
        facts.add(key.getKeySizeBits() == null ? Words.literal(algorithm)
                : Words.of("start.fact.key", algorithm, String.valueOf(key.getKeySizeBits())));
    }

    // ---- Text formats ------------------------------------------------------------------------

    private static Recognition xml(String value, String path) {
        String start = value.substring(0, Math.min(value.length(), 4096));
        boolean signed = value.contains("http://www.w3.org/2000/09/xmldsig#") && value.contains("SignatureValue");
        if (start.contains("TrustServiceStatusList")) {
            return new Recognition("trustedList", List.of(), List.of(
                    go("trustedList", "Trusted List", "trustedListXmlArea", value),
                    go("inspectXml", "Inspect Signed XML", "xmlInspectInputArea", value)));
        }
        if (start.matches("(?s).*<([A-Za-z0-9_-]+:)?Envelope\\b.*") && start.contains("/soap")) {
            List<Suggestion> suggestions = new ArrayList<>();
            if (value.contains("UsernameToken")) {
                suggestions.add(go("verifyUsername", "Verify UsernameToken (WSS)", "wssUsernameVerifyInputArea", value));
            }
            if (signed) suggestions.add(go("verifySoap", "Verify SOAP (WSS)", "wssVerifyInputArea", value));
            if (value.contains("EncryptedData")) {
                suggestions.add(go("decryptSoap", "Decrypt SOAP Body (WSS)", "wssDecryptInputArea", value));
            }
            suggestions.add(go("signSoap", "Sign SOAP (WSS)", "wssSignInputArea", value));
            suggestions.add(go("encryptSoap", "Encrypt SOAP Body (WSS)", "wssEncryptInputArea", value));
            return new Recognition("soap", List.of(), suggestions);
        }
        if (signed) {
            return new Recognition("signedXml", List.of(), List.of(
                    go("inspectXml", "Inspect Signed XML", "xmlInspectInputArea", value),
                    go("verifyXml", "Verify XML (XAdES)", "xmlVerifyInputArea", value)));
        }
        List<Suggestion> suggestions = new ArrayList<>();
        if (path != null) suggestions.add(go("signXml", "Sign XML (XAdES)", "xmlSignInputPathField", path));
        suggestions.addAll(general(value, TEXT, false));
        return new Recognition("xml", List.of(size(value.getBytes(StandardCharsets.UTF_8).length)), suggestions);
    }

    private static Recognition json(String value) {
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(value);
        } catch (RuntimeException notJson) {
            return null;
        }
        if (parsed.isJsonObject()) {
            JsonObject object = parsed.getAsJsonObject();
            if (object.has("kty")) {
                List<Words> facts = new ArrayList<>();
                facts.add(Words.literal(string(object, "kty") + (object.has("crv") ? " " + string(object, "crv") : "")));
                if (object.has("d") || object.has("k")) facts.add(Words.of("start.fact.secret"));
                return new Recognition("jwk", facts, List.of(go("jwk", "JWK (Keys)", "jwkInputArea", value)));
            }
            if (object.has("keys") && object.get("keys").isJsonArray()) {
                return new Recognition("jwks", List.of(Words.of("start.fact.keys",
                        String.valueOf(object.getAsJsonArray("keys").size()))),
                        List.of(go("jwks", "JWK (Keys)", "jwksSecretArea", value)));
            }
            if (object.has("LoTE") || object.has("ListOfTrustedEntities")) {
                return new Recognition("trustedEntities", List.of(), List.of(
                        go("trustedEntities", "Trusted Entity List JSON", "trustedEntityListJsonArea", value)));
            }
            Recognition envelope = envelope(value);
            if (envelope != null) return envelope;
        }
        List<Suggestion> suggestions = new ArrayList<>();
        if (parsed.isJsonObject()) suggestions.add(go("signJwt", "JWT (Signed)", "jwtPayloadArea", value));
        suggestions.addAll(general(value, TEXT, false));
        return new Recognition("json", List.of(size(value.getBytes(StandardCharsets.UTF_8).length)), suggestions);
    }

    private static Recognition envelope(String value) {
        try {
            CryptoEnvelopeInspector.inspect(value);
        } catch (RuntimeException anotherDocument) {
            return null;
        }
        return new Recognition("envelope", List.of(), List.of(
                go("envelope", "Crypto Envelope Inspector", "envelopeInputArea", value)));
    }

    private static Recognition token(String text) {
        String value = text.regionMatches(true, 0, "Bearer ", 0, 7) ? text.substring(7).strip() : text;
        if (value.contains("~")) {
            JsonObject header = header(value.substring(0, value.indexOf('~')));
            if (header == null) return null;
            return new Recognition("sdJwt", tokenFacts(header, null), List.of(
                    go("inspectSdJwt", "SD-JWT VC", "sdJwtInspectInputArea", value),
                    go("verifySdJwt", "SD-JWT VC", "sdJwtVerifyInputArea", value),
                    go("presentSdJwt", "SD-JWT VC", "sdJwtPresentInputArea", value)));
        }
        if (COMPACT_JWE.matcher(value).matches()) {
            JsonObject header = header(value);
            if (header == null || !header.has("enc")) return envelope(value);
            return new Recognition("jwe", List.of(Words.literal(string(header, "alg")), Words.literal(string(header, "enc"))),
                    List.of(go("inspectToken", "Token Inspector", "inspectorInputArea", value),
                            go("decryptJwe", "JWE (Encrypted)", "jweInputArea", value)));
        }
        if (!COMPACT_TOKEN.matcher(value).matches()) return envelope(value);
        JsonObject header = header(value);
        if (header == null) return envelope(value);
        String type = string(header, "typ").toLowerCase(Locale.ROOT);
        List<Suggestion> suggestions = new ArrayList<>();
        if (type.startsWith("statuslist")) {
            suggestions.add(go("statusList", "Status List", "statusListTokenArea", value));
        } else if (type.startsWith("oauth-authz-req")) {
            suggestions.add(go("openId4Vp", "SCA / OpenID4VP", "oid4vpRequestArea", value));
        }
        suggestions.add(go("inspectToken", "Token Inspector", "inspectorInputArea", value));
        suggestions.add(go("validateJwt", "JWT (Signed)", "jwtValidateTokenArea", value));
        String[] parts = value.split("\\.", -1);
        return new Recognition("jwt", tokenFacts(header, object(parts[1])), suggestions);
    }

    private static List<Words> tokenFacts(JsonObject header, JsonObject claims) {
        List<Words> facts = new ArrayList<>();
        facts.add(Words.literal(string(header, "alg")));
        if (claims == null) return facts;
        if (claims.has("iss")) facts.add(Words.literal(string(claims, "iss")));
        try {
            if (claims.has("exp")) {
                Instant end = Instant.ofEpochSecond(claims.get("exp").getAsLong());
                facts.add(Words.of(end.isBefore(Instant.now()) ? "start.fact.expired" : "start.fact.validUntil",
                        end.atZone(ZoneId.systemDefault()).toLocalDate()));
            }
        } catch (RuntimeException unusualExpiry) {
            // The token is still a token; its inspector explains the claim.
        }
        return facts;
    }

    private static JsonObject header(String token) {
        JsonObject header = object(token.split("\\.", 2)[0]);
        return header != null && header.has("alg") ? header : null;
    }

    private static JsonObject object(String base64Url) {
        try {
            JsonElement parsed = JsonParser.parseString(
                    new String(Base64.getUrlDecoder().decode(base64Url), StandardCharsets.UTF_8));
            return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
        } catch (RuntimeException unreadable) {
            return null;
        }
    }

    private static Recognition paymentText(String text) {
        String value = text.replaceAll("\\s", "");
        String block = value.matches("[RS][A-E0-9]\\d{4}.*") ? value.substring(1) : value;
        if (block.length() >= 16 && block.matches("[A-E]\\d{4}[A-Z0-9]{2}[A-Z][A-Z]\\S+") && lengthMatches(block)) {
            return new Recognition("tr31", List.of(Words.of("start.fact.version", block.substring(0, 1)),
                    Words.of("start.fact.usage", block.substring(5, 7))), List.of(
                    go("tr31", "TR-31 Key Blocks", "tr31KeyBlockField", block)));
        }
        // A space may be part of a Thales block; a line break only comes from pasting it wrapped.
        String thales = text.replaceAll("[\\r\\n\\t]", "");
        if (thales.length() > 17 && thales.matches("S[01]\\d{4}[ -~]+") && lengthMatches(thales.substring(1))) {
            return new Recognition("thalesBlock", List.of(Words.of("start.fact.usage", thales.substring(6, 8))), List.of(
                    go("thalesBlock", "Thales Key Block", "keyBlockInputArea", thales)));
        }
        if (ATALLA.matcher(value).matches()) {
            return new Recognition("atallaBlock", List.of(Words.literal(value.substring(0, 8))), List.of(
                    go("atallaBlock", "Atalla Key Block (AKB)", "atallaBlockArea", value)));
        }
        if (LMK_CRYPTOGRAM.matcher(value).matches()) {
            return new Recognition("lmkCryptogram", List.of(Words.of("start.fact.scheme", value.substring(0, 1))), List.of(
                    go("lmk", "Thales Variant LMK", "thalesCryptogramField", value)));
        }
        if (TRACK_2.matcher(value).matches()) {
            return new Recognition("track2", List.of(), List.of(
                    go("track2", "Track 2 Decoding", "track2InputField", value.replaceAll("[;?]", ""))));
        }
        String digits = text.replaceAll("[ -]", "");
        if (digits.matches("\\d{13,19}") && luhn(digits)) {
            List<Suggestion> suggestions = new ArrayList<>();
            suggestions.add(go("checkDigit", "Check Digits", "checkDigitInput", digits));
            suggestions.add(go("cvv", "CVV Operations", "panFieldCvv", digits));
            suggestions.add(go("pinBlock", "Clear PIN Blocks", "panFieldEncode", digits));
            // One in ten keys written with digits alone passes the same check.
            if (digits.length() == 16) suggestions.addAll(general(digits, HEX, true));
            return new Recognition("pan", List.of(Words.of("start.fact.digits", String.valueOf(digits.length()))), suggestions);
        }
        Recognition message = iso8583Text(value);
        if (message == null || value.length() % 2 != 0 || !value.matches("[0-9A-Fa-f]+")) return message;
        List<Suggestion> suggestions = new ArrayList<>(message.suggestions());
        suggestions.addAll(general(value, HEX, false));
        return new Recognition(message.kind(), message.facts(), suggestions);
    }

    private static boolean lengthMatches(String block) {
        return Integer.parseInt(block.substring(1, 5)) == block.length();
    }

    private static boolean luhn(String digits) {
        int sum = 0;
        for (int index = 0; index < digits.length(); index++) {
            int digit = digits.charAt(digits.length() - 1 - index) - '0';
            if (index % 2 == 1) digit = digit > 4 ? digit * 2 - 9 : digit * 2;
            sum += digit;
        }
        return sum % 10 == 0;
    }

    private static Recognition iso8583Text(String message) {
        if (!message.matches("[01][1-8]\\d{2}[0-9A-Fa-f]{16}[ -~]*")) return null;
        String type = message.substring(0, 4);
        return iso8583(type, message, "Hexadecimal ASCII",
                () -> Iso8583Operations.parseAsciiHex(message, profile(type)));
    }

    private static Recognition iso8583Binary(byte[] data, String hex) {
        if (data.length < 12) return null;
        String type = new String(data, 0, 4, StandardCharsets.ISO_8859_1);
        if (!type.matches("[01][1-8]\\d{2}")) return null;
        return iso8583(type, hex, "Binary", () -> Iso8583Operations.parseBinary(data, profile(type)));
    }

    private static Iso8583Operations.Profile profile(String type) {
        return type.startsWith("0") ? Iso8583Operations.Profile.iso1987() : Iso8583Operations.Profile.iso1993();
    }

    private static Recognition iso8583(String type, String value, String bitmap, Supplier<Iso8583Operations.Message> parser) {
        try {
            Iso8583Operations.Message message = parser.get();
            if (message.fields().isEmpty() || message.warnings().stream().anyMatch(warning -> warning.contains("trailing"))) return null;
        } catch (RuntimeException anotherContent) {
            return null;
        }
        return new Recognition("iso8583", List.of(Words.of("start.fact.message", type)), List.of(
                go("iso8583", "ISO 8583 Message Inspector", "iso8583MessageArea", value,
                        Map.of("iso8583ProfileCombo", type.startsWith("0") ? "ISO 8583:1987" : "ISO 8583:1993",
                                "iso8583BitmapEncodingCombo", bitmap))));
    }

    // ---- Bytes -------------------------------------------------------------------------------

    private static Recognition bytes(byte[] data, String format, String value) {
        Recognition structure = structure(data);
        if (structure != null) {
            List<Suggestion> suggestions = new ArrayList<>(structure.suggestions());
            suggestions.addAll(general(value, format, false));
            return new Recognition(structure.kind(), structure.facts(), suggestions);
        }
        String text = data.length >= 4 ? readable(data) : null;
        List<Words> facts = new ArrayList<>();
        facts.add(size(data.length));
        if (text == null && isKeySize(data.length) && format.equals(HEX)) facts.add(Words.of("start.fact.keySize"));
        if (text != null) facts.add(Words.of("start.fact.readable"));
        boolean key = text == null && isKeySize(data.length) && format.equals(HEX);
        return new Recognition(format.equals(HEX) ? "hex" : "base64", facts, general(value, format, key));
    }

    private static boolean isKeySize(int bytes) {
        return bytes == 8 || bytes == 16 || bytes == 24 || bytes == 32;
    }

    /** A structure that explains every byte; null when none does. */
    private static Recognition structure(byte[] data) {
        String hex = HexFormat.of().withUpperCase().formatHex(data);
        if (data.length == 10 && hex.startsWith("FFFF")) {
            return new Recognition("ksn", List.of(size(10)), List.of(go("dukpt", "DUKPT TDES / AES", "dukptKsnField", hex)));
        }
        Recognition der = der(data, hex);
        if (der != null) return der;
        if (isIcsfToken(data)) {
            return new Recognition("icsf", List.of(size(data.length)), List.of(
                    go("icsf", "ICSF / CCA Key Token Analyzer", "icsfTokenInputArea", hex)));
        }
        List<String> tags = emvTags(hex);
        if (tags != null) {
            return new Recognition("emv", List.of(Words.of("start.fact.tags", String.valueOf(tags.size())),
                    Words.literal(String.join(" ", tags.subList(0, Math.min(6, tags.size()))))), List.of(
                    go("emv", "EMV TLV Inspector", "emvTlvInputArea", hex)));
        }
        Recognition cbor = cbor(data, hex);
        if (cbor != null) return cbor;
        Recognition message = iso8583Binary(data, hex);
        if (message != null) return message;
        String text = readable(data);
        return text == null ? null : iso8583Text(text);
    }

    private static Recognition der(byte[] data, String hex) {
        if (data.length < 8 || data[0] != 0x30) return null;
        ASN1Sequence sequence;
        try {
            // fromByteArray refuses anything after the structure.
            sequence = ASN1Sequence.getInstance(ASN1Primitive.fromByteArray(data));
        } catch (Exception notDer) {
            return null;
        }
        Recognition certificate = certificate(data, toPem("CERTIFICATE", data));
        if (certificate != null) return certificate;
        ASN1Encodable first = sequence.size() == 0 ? null : sequence.getObjectAt(0);
        if (first instanceof ASN1ObjectIdentifier type && type.getId().startsWith("1.2.840.113549.1.7.")) {
            return cms(toPem("CMS", data), "Base64 (PEM)");
        }
        if (first instanceof ASN1Sequence && sequence.size() == 3) {
            try {
                if (!new PKCS10CertificationRequest(data).getSubject().equals(new X500Name(""))) {
                    return request(data, toPem("CERTIFICATE REQUEST", data));
                }
            } catch (Exception anotherStructure) {
                // Not a request.
            }
            try {
                CertificateFactory.getInstance("X.509").generateCRL(new ByteArrayInputStream(data));
                return revocationList(data, toPem("X509 CRL", data));
            } catch (Exception anotherStructure) {
                // Not a revocation list.
            }
        }
        if (first instanceof ASN1Sequence && sequence.size() == 2) {
            try {
                SubjectPublicKeyInfo.getInstance(sequence).getAlgorithm().getAlgorithm();
                return publicKey(toPem("PUBLIC KEY", data));
            } catch (RuntimeException anotherStructure) {
                // Not a public key.
            }
        }
        if (first instanceof ASN1Integer && sequence.size() >= 3 && sequence.getObjectAt(1) instanceof ASN1Sequence) {
            try {
                PrivateKeyInfo.getInstance(sequence).getPrivateKeyAlgorithm().getAlgorithm();
                return privateKey(toPem("PRIVATE KEY", data), false);
            } catch (RuntimeException anotherStructure) {
                // Not a private key.
            }
        }
        return new Recognition("asn1", List.of(size(data.length)), List.of(asn1(hex, HEX)));
    }

    private static Recognition cms(String value, String format) {
        return new Recognition("cms", List.of(), List.of(
                go("cms", "CMS Inspector", "cmsInputArea", value), asn1(value, format)));
    }

    private static boolean isPkcs12(byte[] content) {
        if (content == null || content.length < 32 || content[0] != 0x30) return false;
        try {
            ASN1Sequence store = ASN1Sequence.getInstance(ASN1Primitive.fromByteArray(content));
            return store.size() >= 2 && store.getObjectAt(0) instanceof ASN1Integer version && version.hasValue(3)
                    && store.getObjectAt(1) instanceof ASN1Sequence safe
                    && safe.getObjectAt(0) instanceof ASN1ObjectIdentifier;
        } catch (Exception anotherFile) {
            return false;
        }
    }

    private static boolean isIcsfToken(byte[] data) {
        if (data.length < 64) return false;
        int first = data[0] & 0xFF;
        if (first != 0x01 && first != 0x02 && first != 0x1E && first != 0x1F) return false;
        // The parser explains whatever it is given; here the size has to be the token's own.
        boolean declaresLength = first >= 0x1E || data[4] == 0x05;
        int length = declaresLength ? (data[2] & 0xFF) << 8 | data[3] & 0xFF : 64;
        if (length != data.length || !declaresLength && data[4] != 0x00 && data[4] != 0x01 && data[4] != 0x04) return false;
        try {
            ParseResult result = IcsfTokenParser.parse(data);
            return result.isOk() && result.tokenFamily() != null;
        } catch (RuntimeException notAToken) {
            return false;
        }
    }

    /** The tags, when most of them are EMV's own; any bytes can look like some TLV. */
    private static List<String> emvTags(String hex) {
        if (hex.length() < 6) return null;
        try {
            List<EmvTlv.Item> items = new ArrayList<>();
            flatten(EmvTlv.parse(hex), items);
            long unknown = items.stream().filter(item -> item.name().startsWith("Unknown")).count();
            if (unknown * 2 > items.size() || items.get(0).name().startsWith("Unknown")) return null;
            return items.stream().map(EmvTlv.Item::tag).toList();
        } catch (RuntimeException notTlv) {
            return null;
        }
    }

    private static void flatten(List<EmvTlv.Item> items, List<EmvTlv.Item> all) {
        for (EmvTlv.Item item : items) {
            all.add(item);
            flatten(item.children(), all);
        }
    }

    private static Recognition cbor(byte[] data, String hex) {
        CBORObject value;
        try {
            value = CBORObject.DecodeFromBytes(data);
        } catch (RuntimeException notCbor) {
            return null;
        }
        String message = value.HasMostOuterTag(18) ? "Sign1" : value.HasMostOuterTag(17) ? "Mac0"
                : value.HasMostOuterTag(16) ? "Encrypt0" : null;
        Suggestion inspect = go("cbor", "CBOR Inspector", "cborInputArea", hex);
        if (message != null && value.getType() == CBORType.Array) {
            String operation = "COSE_" + message;
            String field = switch (message) { case "Sign1" -> "verify1MessageArea"; case "Mac0" -> "verifyMac0MessageArea"; default -> "decrypt0MessageArea"; };
            return new Recognition("cose", List.of(Words.literal("COSE_" + message)),
                    List.of(go("cose" + message, operation, field, hex), inspect));
        }
        // Short values and bare numbers are CBOR by chance.
        boolean container = value.getType() == CBORType.Map || value.getType() == CBORType.Array;
        if (!container || value.size() == 0 || data.length < 12) return null;
        List<Suggestion> suggestions = new ArrayList<>();
        suggestions.add(inspect);
        if (value.getType() == CBORType.Map && (value.ContainsKey("issuerAuth") || value.ContainsKey("documents")
                || value.ContainsKey("nameSpaces"))) {
            suggestions.add(0, go("mdoc", "mdoc / mDL", "mdocVerifyInputArea", hex));
            return new Recognition("mdoc", List.of(size(data.length)), suggestions);
        }
        return new Recognition("cbor", List.of(size(data.length)), suggestions);
    }

    // ---- What always applies -----------------------------------------------------------------

    private static List<Suggestion> general(String value, String format, boolean key) {
        List<Suggestion> suggestions = new ArrayList<>();
        if (key) {
            suggestions.add(go("checkKey", "Validation & KCV", "keyInputField", value));
            suggestions.add(go("useKey", "Symmetric Ciphers", "symmetricKeyField", value));
        }
        suggestions.add(go("convert", "Manual Conversion", "manualInputArea", value, Map.of("manualInputFormatCombo", format)));
        suggestions.add(go("hash", "Hashing", "hashInputArea", value, Map.of("inputFormatCombo", format)));
        if (!key) {
            suggestions.add(go("cipher", "Symmetric Ciphers", "cipherInputArea", value, Map.of("inputFormatCombo", format)));
        }
        return suggestions;
    }

    private static Suggestion asn1(String value, String format) {
        return go("asn1", "Decode ASN.1", "asn1InputArea", value, Map.of("asn1InputFormatCombo", format));
    }

    private static Suggestion go(String action, String operation, String field, String value) {
        return go(action, operation, field, value, Map.of());
    }

    private static Suggestion go(String action, String operation, String field, String value, Map<String, String> choices) {
        return new Suggestion(action, operation, field, value, new LinkedHashMap<>(choices));
    }

    // ---- Small readers -----------------------------------------------------------------------

    private static Words size(int bytes) {
        return bytes == 1 ? Words.of("bytes.info.one") : Words.of("bytes.info.many", String.valueOf(bytes));
    }

    private static String string(JsonObject object, String name) {
        JsonElement value = object.get(name);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    private static String commonName(String name) {
        try {
            var names = new X500Name(name).getRDNs(BCStyle.CN);
            if (names.length > 0) return names[0].getFirst().getValue().toString();
        } catch (RuntimeException unusualName) {
            // Shown as it came.
        }
        return name;
    }

    private static byte[] pemBody(String pem) {
        try {
            String body = pem.replaceAll("-----[^-]+-----", "").replaceAll("(?m)^[A-Za-z-]+:.*$", "");
            return Base64.getMimeDecoder().decode(body);
        } catch (RuntimeException unreadable) {
            return null;
        }
    }

    private static String toPem(String label, byte[] der) {
        return "-----BEGIN " + label + "-----\n"
                + Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(der) + "\n-----END " + label + "-----\n";
    }

    /** Standard or URL alphabet; a plain word is not Base64 just because it could be. */
    private static byte[] base64(String value) {
        String compact = value.replaceAll("\\s", "");
        boolean padded = compact.endsWith("=");
        if (compact.length() < 8 || value.contains(" ") || !compact.matches("[A-Za-z0-9+/]+={0,2}")
                || compact.length() % 4 != 0) return null;
        if (!padded && !(compact.matches(".*[0-9+/].*") && compact.matches(".*[a-z].*") && compact.matches(".*[A-Z].*"))) return null;
        try {
            return Base64.getDecoder().decode(compact);
        } catch (IllegalArgumentException notBase64) {
            return null;
        }
    }

    /** The text of the bytes, when they are text a person could have typed. */
    private static String readable(byte[] data) {
        try {
            String text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(data)).toString();
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            return text.chars().allMatch(character -> character >= ' ' && character != 0x7F
                    || character == '\n' || character == '\r' || character == '\t') ? text : null;
        } catch (CharacterCodingException binary) {
            return null;
        }
    }

    private static boolean startsWith(byte[] data, int... signature) {
        if (data == null || data.length < signature.length) return false;
        for (int index = 0; index < signature.length; index++) {
            if ((data[index] & 0xFF) != signature[index]) return false;
        }
        return true;
    }
}
