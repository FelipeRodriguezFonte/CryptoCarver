package com.cryptocarver.crypto;

import com.cryptocarver.util.DataConverter;
import org.bouncycastle.asn1.pkcs.ContentInfo;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.pkcs.PKCS12PfxPdu;
import org.bouncycastle.pkcs.PKCS12SafeBag;
import org.bouncycastle.pkcs.PKCS12SafeBagFactory;
import org.bouncycastle.pkcs.PKCSException;
import org.bouncycastle.pkcs.jcajce.JcePKCSPBEInputDecryptorProviderBuilder;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyStore;
import java.security.Provider;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.interfaces.DSAKey;
import java.security.interfaces.ECKey;
import java.security.interfaces.RSAKey;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads what a keystore file holds. Key material only leaves it when it is explicitly asked for. */
public final class KeyStoreInspector {
    public static final String AUTO = "Auto";
    /** Every keystore file that Java or Bouncy Castle can read. */
    public static final List<String> TYPES = List.of("PKCS12", "JKS", "JCEKS", "BKS", "BCFKS", "UBER");
    public static final String NOT_EXPOSED = "Not exposed";
    public static final String NOT_REQUESTED = "Not requested";

    static final Provider BC = new BouncyCastleProvider();
    /** Some PKCS#12 secret keys come back named by their identifier. */
    private static final Map<String, String> ALGORITHMS = Map.of(
            "1.2.840.113549.2.7", "HmacSHA1", "1.2.840.113549.2.8", "HmacSHA224", "1.2.840.113549.2.9", "HmacSHA256",
            "1.2.840.113549.2.10", "HmacSHA384", "1.2.840.113549.2.11", "HmacSHA512",
            "1.2.840.113549.1.9.16.3.18", "ChaCha20-Poly1305", "2.16.840.1.101.3.4.1", "AES");

    private KeyStoreInspector() { }

    /**
     * @param validity from and to, empty without an X.509 certificate
     * @param chain    how many certificates come with the entry
     * @param locked   whether the key has a password of its own that was not given
     * @param publicKey the one of the certificate as SubjectPublicKeyInfo in hexadecimal, empty without a certificate
     */
    public record Entry(String alias, String kind, String algorithm, String fingerprint, String subject, String issuer,
                        String validity, int chain, boolean locked, String keyMaterial, String publicKey) { }

    /** @param verified false when it was opened without a password, which leaves its integrity unchecked */
    public record Report(String type, boolean verified, List<Entry> entries) { }

    private record Opened(String type, KeyStore store, boolean verified) { }

    public static Report inspect(Path path, char[] password, String requestedType) throws Exception {
        return inspect(path, password, requestedType, false);
    }

    public static Report inspect(Path path, char[] password, String requestedType, boolean extractInsecurely) throws Exception {
        return inspect(path, password, null, requestedType, extractInsecurely);
    }

    /**
     * Inspects a store and, only when explicitly requested for this laboratory, exposes exportable key encodings.
     *
     * @param keyPassword the one of the keys when it is not that of the store; null or empty when it is
     */
    public static Report inspect(Path path, char[] password, char[] keyPassword, String requestedType, boolean extractInsecurely) throws Exception {
        if (path == null || !Files.isRegularFile(path)) throw new IllegalArgumentException("Keystore file does not exist");
        char[] storeSecret = password == null ? new char[0] : password.clone();
        char[] keySecret = keyPassword == null ? new char[0] : keyPassword.clone();
        try {
            Opened opened = open(path, storeSecret, requestedType);
            List<Entry> entries = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (String alias : Collections.list(opened.store().aliases())) {
                entries.add(entry(opened.store(), alias, storeSecret, keySecret, extractInsecurely));
                Certificate[] chain = chain(opened.store(), alias);
                for (Certificate certificate : chain) seen.add(KeyMaterialInspector.fingerprint(certificate.getEncoded()));
            }
            if ("PKCS12".equals(opened.type())) entries.addAll(unmarkedCertificates(path, storeSecret, seen));
            if (entries.isEmpty() && !opened.verified()) throw new IllegalArgumentException("This keystore needs its password.");
            return new Report(opened.type(), opened.verified(), List.copyOf(entries));
        } finally {
            Arrays.fill(storeSecret, '\0');
            Arrays.fill(keySecret, '\0');
        }
    }

    private static Entry entry(KeyStore store, String alias, char[] storeSecret, char[] keySecret, boolean extract) throws Exception {
        Certificate[] chain = chain(store, alias);
        Certificate certificate = chain.length == 0 ? null : chain[0];
        boolean holdsKey = store.isKeyEntry(alias);
        Key key = null;
        boolean locked = false;
        if (holdsKey) {
            try {
                key = key(store, alias, storeSecret, keySecret);
            } catch (GeneralSecurityException | RuntimeException otherPassword) {
                // One key that does not open is no reason to hide the rest.
                locked = true;
            }
        }
        String kind = !holdsKey ? certificate == null ? "Other entry" : "Trusted certificate"
                : certificate != null || key instanceof java.security.PrivateKey ? "Private key" : "Secret key";
        Key described = certificate != null ? certificate.getPublicKey() : key;
        String material = NOT_REQUESTED;
        if (extract && holdsKey && !locked) {
            byte[] encoded = key == null ? null : key.getEncoded();
            material = encoded == null ? "Not exportable by this KeyStore/provider" : DataConverter.bytesToHex(encoded);
        }
        X509Certificate x509 = certificate instanceof X509Certificate found ? found : null;
        String subject = x509 == null ? "" : x509.getSubjectX500Principal().getName();
        return new Entry(alias, kind, described == null ? NOT_EXPOSED : algorithm(described),
                certificate == null ? NOT_EXPOSED : KeyMaterialInspector.fingerprint(certificate.getEncoded()), subject,
                x509 == null ? "" : x509.getIssuerX500Principal().getName(),
                x509 == null ? "" : day(x509.getNotBefore()) + " to " + day(x509.getNotAfter()), chain.length, locked, material,
                certificate == null ? "" : DataConverter.bytesToHex(certificate.getPublicKey().getEncoded()));
    }

    private static String day(java.util.Date date) { return date.toInstant().atZone(ZoneOffset.UTC).toLocalDate().toString(); }

    private static Certificate[] chain(KeyStore store, String alias) throws GeneralSecurityException {
        Certificate[] chain = store.getCertificateChain(alias);
        if (chain != null && chain.length > 0) return chain;
        Certificate single = store.getCertificate(alias);
        return single == null ? new Certificate[0] : new Certificate[] {single};
    }

    private static Key key(KeyStore store, String alias, char[] storeSecret, char[] keySecret) throws GeneralSecurityException {
        if (keySecret.length > 0) {
            try {
                return store.getKey(alias, keySecret);
            } catch (GeneralSecurityException | RuntimeException notThatOne) {
                // The keys of a store do not have to share their password.
            }
        }
        return store.getKey(alias, storeSecret);
    }

    /** The name of the algorithm and, when it is known, the size of the key. */
    static String algorithm(Key key) {
        String name = ALGORITHMS.getOrDefault(key.getAlgorithm(), key.getAlgorithm());
        int bits = 0;
        if (key instanceof RSAKey rsa) bits = rsa.getModulus().bitLength();
        else if (key instanceof ECKey ec && ec.getParams() != null) bits = ec.getParams().getOrder().bitLength();
        else if (key instanceof DSAKey dsa && dsa.getParams() != null) bits = dsa.getParams().getP().bitLength();
        else if (key instanceof javax.crypto.SecretKey && key.getEncoded() != null) bits = key.getEncoded().length * 8;
        return bits == 0 ? name : name + " (" + bits + " bits)";
    }

    /** Java leaves out the certificates of a PKCS#12 that do not carry its own trust mark, such as those that OpenSSL writes. */
    private static List<Entry> unmarkedCertificates(Path path, char[] password, Set<String> seen) {
        List<Entry> found = new ArrayList<>();
        try {
            var decryptor = new JcePKCSPBEInputDecryptorProviderBuilder().setProvider(BC).build(password);
            for (ContentInfo part : new PKCS12PfxPdu(Files.readAllBytes(path)).getContentInfos()) {
                PKCS12SafeBagFactory bags = PKCSObjectIdentifiers.encryptedData.equals(part.getContentType())
                        ? new PKCS12SafeBagFactory(part, decryptor) : new PKCS12SafeBagFactory(part);
                for (PKCS12SafeBag bag : bags.getSafeBags()) {
                    if (!(bag.getBagValue() instanceof X509CertificateHolder holder)) continue;
                    X509Certificate certificate = new JcaX509CertificateConverter().setProvider(BC).getCertificate(holder);
                    String fingerprint = KeyMaterialInspector.fingerprint(certificate.getEncoded());
                    if (seen.add(fingerprint)) found.add(described(name(bag), "Certificate", certificate, fingerprint));
                }
            }
        } catch (IOException | PKCSException | GeneralSecurityException onlyJavaReadsIt) {
            // The store is open and its entries are listed; these are the ones that Java kept quiet about.
        }
        return found;
    }

    private static String name(PKCS12SafeBag bag) {
        var attributes = bag.getAttributes();
        for (int i = 0; attributes != null && i < attributes.length; i++) {
            var attribute = attributes[i];
            if (PKCS12SafeBag.friendlyNameAttribute.equals(attribute.getAttrType())) return attribute.getAttributeValues()[0].toString();
        }
        return "";
    }

    private static Entry described(String alias, String kind, X509Certificate certificate, String fingerprint) {
        return new Entry(alias, kind, algorithm(certificate.getPublicKey()), fingerprint, certificate.getSubjectX500Principal().getName(),
                certificate.getIssuerX500Principal().getName(), day(certificate.getNotBefore()) + " to " + day(certificate.getNotAfter()),
                1, false, NOT_REQUESTED, DataConverter.bytesToHex(certificate.getPublicKey().getEncoded()));
    }

    // ---- Opening -----------------------------------------------------------------------------

    private static Opened open(Path path, char[] password, String requestedType) throws IOException {
        String wanted = requestedType == null || requestedType.isBlank() ? AUTO : requestedType;
        List<String> recognized = recognize(path);
        List<String> candidates = recognized.contains(wanted) ? List.of(wanted) : !recognized.isEmpty() ? recognized
                : AUTO.equals(wanted) ? TYPES : List.of(wanted);
        Exception last = null;
        // Without a password, a store may still list what it does not encrypt.
        for (char[] secret : password.length == 0 ? new char[][] {password, null} : new char[][] {password}) {
            for (String type : candidates) {
                for (Provider provider : providers(type)) {
                    try {
                        // An empty password is no check for these: they take it as having none.
                        boolean verified = secret != null && !(secret.length == 0 && "BKS".equals(type));
                        return new Opened(type, load(path, type, provider, secret), verified);
                    } catch (Exception e) {
                        last = e;
                    } catch (OutOfMemoryError nonsenseLength) {
                        last = new IOException("Malformed keystore", nonsenseLength);
                    }
                }
            }
        }
        if (recognized.isEmpty()) throw new IllegalArgumentException("This file is not a keystore that can be read. Supported: " + String.join(", ", TYPES) + ".", last);
        throw new IllegalArgumentException("The file is a " + String.join("/", candidates) + " keystore, but it does not open with that password.", last);
    }

    /** Null stands for whatever Java has. */
    private static Provider[] providers(String type) {
        return switch (type) {
            case "JKS", "JCEKS" -> new Provider[] {null};
            // Bouncy Castle reads protections that this version of Java does not.
            case "PKCS12" -> new Provider[] {null, BC};
            default -> new Provider[] {BC};
        };
    }

    private static KeyStore load(Path path, String type, Provider provider, char[] password) throws Exception {
        String name = switch (type) {
            case "UBER" -> "BouncyCastle";
            // The plain one cannot find an alias that was written with capitals.
            case "JKS" -> "CaseExactJKS";
            default -> type;
        };
        KeyStore store = provider == null ? KeyStore.getInstance(name) : KeyStore.getInstance(name, provider);
        try (InputStream input = Files.newInputStream(path)) {
            store.load(input, password);
        }
        return store;
    }

    /** The types that the file can be by how it starts, likeliest first; none when it is no keystore known here. */
    private static List<String> recognize(Path path) throws IOException {
        byte[] start;
        try (InputStream input = Files.newInputStream(path)) {
            start = input.readNBytes(64);
        }
        String text = new String(start, java.nio.charset.StandardCharsets.US_ASCII).stripLeading();
        if (text.startsWith("-----BEGIN")) {
            throw new IllegalArgumentException("This is a PEM file, not a keystore. Open it in Key & Certificate Formats.");
        }
        if (start.length < 12) return List.of();
        ByteBuffer header = ByteBuffer.wrap(start);
        int magic = header.getInt(0);
        if (magic == 0xFEEDFEED) return List.of("JKS");
        if (magic == 0xCECECECE) return List.of("JCEKS");
        if (start[0] == 0x30) {
            // A PKCS#12 opens with its version; a BCFKS, with another sequence.
            int length = start[1] & 0xFF;
            int first = start[2 + (length > 0x80 ? Math.min(length - 0x80, 8) : 0)];
            return first == 0x02 ? List.of("PKCS12") : first == 0x30 ? List.of("BCFKS") : List.of();
        }
        int salt = header.getInt(4);
        if (magic < 0 || magic > 2 || salt < 8 || salt > 64) return List.of();
        // Both start the same; after the salt and the count, a BKS says what its first entry is and a UBER is encrypted.
        try (DataInputStream input = new DataInputStream(Files.newInputStream(path))) {
            input.skipNBytes(8L + salt + 4);
            int entry = input.read();
            return entry >= 0 && entry <= 4 ? List.of("BKS", "UBER") : List.of("UBER", "BKS");
        }
    }
}
