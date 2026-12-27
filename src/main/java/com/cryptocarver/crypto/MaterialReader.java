package com.cryptocarver.crypto;

import com.cryptocarver.util.DataConverter;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetKeyPair;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import org.bouncycastle.asn1.ASN1OctetString;
import org.bouncycastle.asn1.ASN1Primitive;
import org.bouncycastle.asn1.ASN1Sequence;
import org.bouncycastle.asn1.cms.ContentInfo;
import org.bouncycastle.asn1.edec.EdECObjectIdentifiers;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.asn1.pkcs.Pfx;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.asn1.pkcs.RSAPrivateKey;
import org.bouncycastle.asn1.pkcs.RSAPublicKey;
import org.bouncycastle.asn1.sec.ECPrivateKey;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.asn1.x9.X9ObjectIdentifiers;
import org.bouncycastle.asn1.DERNull;
import org.bouncycastle.asn1.DEROctetString;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.crypto.util.OpenSSHPrivateKeyUtil;
import org.bouncycastle.crypto.util.OpenSSHPublicKeyUtil;
import org.bouncycastle.crypto.util.PrivateKeyInfoFactory;
import org.bouncycastle.crypto.util.SubjectPublicKeyInfoFactory;
import org.bouncycastle.openssl.PEMEncryptedKeyPair;
import org.bouncycastle.openssl.PEMKeyPair;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.jcajce.JceOpenSSLPKCS8DecryptorProviderBuilder;
import org.bouncycastle.openssl.jcajce.JcePEMDecryptorProviderBuilder;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;
import org.bouncycastle.pkcs.PKCS8EncryptedPrivateKeyInfo;

import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the keys, certificates and requests that a text or a file holds, whatever way they are written: PEM, DER,
 * Base64 or hexadecimal of a DER, JWK or OpenSSH.
 */
public final class MaterialReader {
    /** One that could not be read among others that could, with what to do about it. */
    public record Unread(String name, String reason) { }

    static final String ENCRYPTED = "The private key is encrypted. Enter its password.";
    static final String WRONG_PASSWORD = "The private key does not open with that password.";
    private static final String UNKNOWN = "No key, certificate or request can be read here. PEM, DER, Base64, hexadecimal, JWK and OpenSSH are read.";
    private static final String KEYSTORE = "This is a keystore. Open it in KeyStore Inspector.";

    private static final Pattern BLOCK = Pattern.compile("(?s)-----BEGIN ([^-\\r\\n]+)-----(.*?)-----END \\1-----");
    private static final Pattern SSH = Pattern.compile("(?m)(?:^|\\s)((?:ssh-(?:rsa|dss|ed25519)|ecdsa-sha2-nistp\\d+)\\s+[A-Za-z0-9+/]+=*)");

    private MaterialReader() { }

    private static PublicKey publicKey(SubjectPublicKeyInfo key) throws IOException {
        PublicKey read = BouncyCastleProvider.getPublicKey(key);
        if (read == null) throw new IOException("Unknown key algorithm");
        return read;
    }

    private static PrivateKey privateKey(PrivateKeyInfo key) throws IOException {
        PrivateKey read = BouncyCastleProvider.getPrivateKey(key);
        if (read == null) throw new IOException("Unknown key algorithm");
        return read;
    }

    /** What goes in the box for a file: its text, or the Base64 of its bytes. */
    public static String asText(byte[] file) {
        String text = new String(file, StandardCharsets.UTF_8);
        boolean readable = text.chars().noneMatch(letter -> letter == 0xFFFD || letter < 32 && letter != '\n' && letter != '\r' && letter != '\t');
        return readable ? text.replace("\uFEFF", "").strip() : Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(file);
    }

    /**
     * @param password of the private keys that are encrypted; empty when there is none
     * @return certificates, public, private and secret keys, requests, and an {@link Unread} for what could not be read among them
     */
    public static List<Object> read(String input, char[] password) throws Exception {
        String text = input == null ? "" : input.strip();
        if (text.isEmpty()) throw new IllegalArgumentException("Paste a key or a certificate, or open its file, first");
        char[] secret = password == null ? new char[0] : password;
        if (text.contains("-----BEGIN ")) return blocks(text, secret);
        if (text.startsWith("{")) return jwks(text);
        List<Object> found = new ArrayList<>();
        for (Matcher key = SSH.matcher(text); key.find(); ) {
            try {
                var parameters = OpenSSHPublicKeyUtil.parsePublicKey(Base64.getDecoder().decode(key.group(1).split("\\s+")[1]));
                found.add(publicKey(SubjectPublicKeyInfoFactory.createSubjectPublicKeyInfo(parameters)));
            } catch (IOException | RuntimeException malformed) {
                found.add(new Unread(key.group(1).split("\\s+")[0], "It is damaged or incomplete."));
            }
        }
        return found.isEmpty() ? der(decoded(text), secret) : orItsReason(found);
    }

    private static byte[] decoded(String text) {
        String joined = text.replaceAll("\\s", "");
        try {
            if (joined.matches("(?:[0-9A-Fa-f]{2})+")) return DataConverter.hexToBytes(joined);
            return joined.matches(".*[-_].*") ? Base64.getUrlDecoder().decode(joined) : Base64.getDecoder().decode(joined);
        } catch (IllegalArgumentException neither) {
            throw new IllegalArgumentException(UNKNOWN, neither);
        }
    }

    // ---- PEM ---------------------------------------------------------------------------------

    private static List<Object> blocks(String text, char[] password) {
        List<Object> found = new ArrayList<>();
        int end = 0;
        for (Matcher block = BLOCK.matcher(text); block.find(); end = block.end()) {
            String name = block.group(1);
            // It goes before a key that says its curve by itself.
            if (name.equals("EC PARAMETERS")) continue;
            try {
                found.addAll(block(name, block.group(), block.group(2), password));
            } catch (IllegalArgumentException told) {
                found.add(new Unread(name, UNKNOWN.equals(told.getMessage()) ? "It is damaged or incomplete." : told.getMessage()));
            } catch (Exception malformed) {
                found.add(new Unread(name, "It is damaged or incomplete."));
            }
        }
        if (text.indexOf("-----BEGIN ", end) >= 0) found.add(new Unread("PEM", "It has no end: its last line is missing."));
        return orItsReason(found);
    }

    /** With nothing else to show, the reason is the answer. */
    private static List<Object> orItsReason(List<Object> found) {
        if (found.isEmpty()) throw new IllegalArgumentException(UNKNOWN);
        if (found.size() == 1 && found.get(0) instanceof Unread only) throw new IllegalArgumentException(only.reason());
        return found;
    }

    private static List<Object> block(String name, String whole, String body, char[] password) throws Exception {
        if (name.equals("OPENSSH PRIVATE KEY")) return List.of(openSsh(Base64.getMimeDecoder().decode(body)));
        Object read;
        try (PEMParser parser = new PEMParser(new StringReader(whole))) {
            read = parser.readObject();
        } catch (IOException | RuntimeException unlikeItsName) {
            // "RSA PRIVATE KEY" is often written over a PKCS#8: what counts is what it holds.
            if (body.contains(":")) throw unlikeItsName;
            return der(Base64.getMimeDecoder().decode(body), password);
        }
        if (read instanceof X509CertificateHolder certificate) return List.of(certificate(certificate.getEncoded()));
        if (read instanceof SubjectPublicKeyInfo key) return List.of(publicKey(key));
        if (read instanceof PrivateKeyInfo key) return List.of(privateKey(key));
        if (read instanceof PEMKeyPair pair) return List.of(privateKey(pair.getPrivateKeyInfo()));
        if (read instanceof PKCS10CertificationRequest request) return List.of(request);
        if (read instanceof ContentInfo content) return signedData(content);
        if (read instanceof PKCS8EncryptedPrivateKeyInfo key) return List.of(opened(key, password));
        if (read instanceof PEMEncryptedKeyPair pair) {
            if (password.length == 0) throw new IllegalArgumentException(ENCRYPTED);
            try {
                return List.of(privateKey(pair.decryptKeyPair(new JcePEMDecryptorProviderBuilder().setProvider(KeyStoreInspector.BC)
                        .build(password)).getPrivateKeyInfo()));
            } catch (IOException | RuntimeException notThatOne) {
                throw new IllegalArgumentException(WRONG_PASSWORD, notThatOne);
            }
        }
        throw new IllegalArgumentException("It is neither a key, a certificate nor a request.");
    }

    private static Object openSsh(byte[] blob) throws IOException {
        // "openssh-key-v1", and then the name of the cipher, which is "none" when it has no password.
        int name = 15;
        if (blob.length < name + 8) throw new IOException("Truncated OpenSSH key");
        if (!new String(blob, name, 8, StandardCharsets.US_ASCII).endsWith("none")) {
            throw new IllegalArgumentException("Encrypted OpenSSH private keys are not read. Remove its password with ssh-keygen -p first.");
        }
        return privateKey(PrivateKeyInfoFactory.createPrivateKeyInfo(OpenSSHPrivateKeyUtil.parsePrivateKeyBlob(blob)));
    }

    private static Object opened(PKCS8EncryptedPrivateKeyInfo key, char[] password) {
        if (password.length == 0) throw new IllegalArgumentException(ENCRYPTED);
        try {
            return privateKey(key.decryptPrivateKeyInfo(new JceOpenSSLPKCS8DecryptorProviderBuilder().setProvider(KeyStoreInspector.BC).build(password)));
        } catch (Exception notThatOne) {
            throw new IllegalArgumentException(WRONG_PASSWORD, notThatOne);
        }
    }

    /** The certificates of a PKCS#7, such as a .p7b. */
    private static List<Object> signedData(ContentInfo content) throws Exception {
        List<Object> found = new ArrayList<>();
        for (X509CertificateHolder certificate : new CMSSignedData(content).getCertificates().getMatches(null)) found.add(certificate(certificate.getEncoded()));
        if (found.isEmpty()) throw new IllegalArgumentException("This PKCS#7 holds no certificates.");
        return found;
    }

    private static X509Certificate certificate(byte[] encoded) throws Exception {
        return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(encoded));
    }

    // ---- DER ---------------------------------------------------------------------------------

    private interface Attempt { List<Object> read() throws Exception; }

    private static List<Object> der(byte[] data, char[] password) {
        if (data.length > 4 && (data[0] == (byte) 0xFE && data[1] == (byte) 0xED || data[0] == (byte) 0xCE && data[1] == (byte) 0xCE)) {
            throw new IllegalArgumentException(KEYSTORE);
        }
        ASN1Sequence outer;
        try {
            outer = ASN1Sequence.getInstance(ASN1Primitive.fromByteArray(data));
        } catch (IOException | RuntimeException notDer) {
            throw new IllegalArgumentException(UNKNOWN, notDer);
        }
        // The encrypted one goes apart: that its password is wrong has to be said.
        for (Attempt attempt : List.<Attempt>of(
                () -> List.of(certificate(new X509CertificateHolder(data).getEncoded())),
                () -> List.of(new PKCS10CertificationRequest(data)),
                () -> List.of(publicKey(SubjectPublicKeyInfo.getInstance(outer))),
                () -> List.of(privateKey(PrivateKeyInfo.getInstance(outer))),
                () -> List.of(privateKey(new PrivateKeyInfo(rsa(), RSAPrivateKey.getInstance(outer)))),
                () -> List.of(publicKey(new SubjectPublicKeyInfo(rsa(), RSAPublicKey.getInstance(outer)))),
                () -> List.of(sec1(ECPrivateKey.getInstance(outer))),
                () -> PKCSObjectIdentifiers.signedData.equals(outer.getObjectAt(0)) ? signedData(ContentInfo.getInstance(outer)) : null)) {
            try {
                List<Object> found = attempt.read();
                if (found != null) return found;
            } catch (Exception another) {
                // It is not that one.
            }
        }
        if (outer.size() == 2 && outer.getObjectAt(0) instanceof ASN1Sequence && outer.getObjectAt(1) instanceof ASN1OctetString) {
            try {
                return List.of(opened(new PKCS8EncryptedPrivateKeyInfo(data), password));
            } catch (IOException another) {
                throw new IllegalArgumentException(UNKNOWN, another);
            }
        }
        boolean keystore = false;
        try {
            keystore = Pfx.getInstance(outer) != null;
        } catch (RuntimeException another) {
            // Nor that.
        }
        throw new IllegalArgumentException(keystore ? KEYSTORE : UNKNOWN);
    }

    private static AlgorithmIdentifier rsa() { return new AlgorithmIdentifier(PKCSObjectIdentifiers.rsaEncryption, DERNull.INSTANCE); }

    private static Object sec1(ECPrivateKey key) throws IOException {
        if (key.getParametersObject() == null) throw new IOException("The key does not say its curve");
        return privateKey(new PrivateKeyInfo(new AlgorithmIdentifier(X9ObjectIdentifiers.id_ecPublicKey, key.getParametersObject()), key));
    }

    // ---- JWK ---------------------------------------------------------------------------------

    private static List<Object> jwks(String json) {
        List<JWK> keys;
        try {
            keys = json.matches("(?s).*\"keys\"\\s*:\\s*\\[.*") ? JWKSet.parse(json).getKeys() : List.of(JWK.parse(json));
        } catch (java.text.ParseException malformed) {
            // Its message can quote the key.
            throw new IllegalArgumentException("This JSON is not a JWK that can be read.");
        }
        List<Object> found = new ArrayList<>();
        for (JWK key : keys) {
            try {
                found.add(key(key));
            } catch (Exception malformed) {
                found.add(new Unread(key.getKeyID() == null ? "JWK" : key.getKeyID(), "It is damaged or incomplete."));
            }
        }
        return orItsReason(found);
    }

    private static Object key(JWK key) throws Exception {
        if (key instanceof com.nimbusds.jose.jwk.RSAKey rsa) return rsa.isPrivate() ? rsa.toPrivateKey() : rsa.toPublicKey();
        if (key instanceof com.nimbusds.jose.jwk.ECKey ec) return ec.isPrivate() ? ec.toPrivateKey() : ec.toPublicKey();
        if (key instanceof OctetSequenceKey secret) {
            return new SecretKeySpec(secret.toByteArray(), secret.getAlgorithm() == null ? "oct" : secret.getAlgorithm().getName());
        }
        OctetKeyPair pair = (OctetKeyPair) key;
        AlgorithmIdentifier curve = new AlgorithmIdentifier(switch (pair.getCurve().getName()) {
            case "Ed25519" -> EdECObjectIdentifiers.id_Ed25519;
            case "Ed448" -> EdECObjectIdentifiers.id_Ed448;
            case "X25519" -> EdECObjectIdentifiers.id_X25519;
            case "X448" -> EdECObjectIdentifiers.id_X448;
            default -> throw new IOException("Unknown curve");
        });
        return pair.isPrivate() ? privateKey(new PrivateKeyInfo(curve, new DEROctetString(pair.getDecodedD())))
                : publicKey(new SubjectPublicKeyInfo(curve, pair.getDecodedX()));
    }
}
