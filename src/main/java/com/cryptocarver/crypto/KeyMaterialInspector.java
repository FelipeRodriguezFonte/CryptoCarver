package com.cryptocarver.crypto;

import com.cryptocarver.util.DataConverter;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.ASN1OctetString;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.asn1.sec.SECNamedCurves;
import org.bouncycastle.asn1.x509.AccessDescription;
import org.bouncycastle.asn1.x509.AuthorityInformationAccess;
import org.bouncycastle.asn1.x509.AuthorityKeyIdentifier;
import org.bouncycastle.asn1.x509.BasicConstraints;
import org.bouncycastle.asn1.x509.CRLDistPoint;
import org.bouncycastle.asn1.x509.DistributionPoint;
import org.bouncycastle.asn1.x509.DistributionPointName;
import org.bouncycastle.asn1.x509.ExtendedKeyUsage;
import org.bouncycastle.asn1.x509.Extension;
import org.bouncycastle.asn1.x509.Extensions;
import org.bouncycastle.asn1.x509.GeneralName;
import org.bouncycastle.asn1.x509.GeneralNames;
import org.bouncycastle.asn1.x509.KeyPurposeId;
import org.bouncycastle.asn1.x509.KeyUsage;
import org.bouncycastle.asn1.x509.SubjectKeyIdentifier;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.asn1.x9.ECNamedCurveTable;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.jcajce.interfaces.EdDSAPrivateKey;
import org.bouncycastle.operator.DefaultAlgorithmNameFinder;
import org.bouncycastle.operator.OperatorCreationException;
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder;
import org.bouncycastle.pkcs.PKCS10CertificationRequest;
import org.bouncycastle.pkcs.PKCSException;
import org.bouncycastle.pkcs.jcajce.JcaPKCS10CertificationRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.naming.InvalidNameException;
import javax.security.auth.x500.X500Principal;
import javax.naming.ldap.LdapName;
import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECKey;
import java.security.interfaces.RSAKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** Human-readable diagnostics for key and certificate material. */
public final class KeyMaterialInspector {
    private static final Logger LOG = LoggerFactory.getLogger(KeyMaterialInspector.class);
    private KeyMaterialInspector() { }

    /** What {@link MaterialReader} found: one thing by itself, a chain, or several things each under its number. */
    public static String describe(List<Object> material) {
        if (material.size() == 1) {
            Object only = material.get(0);
            if (only instanceof X509Certificate certificate) return describeCertificate(certificate);
            if (only instanceof Key key) return describeKey(key);
            StringBuilder report = heading("CERTIFICATE REQUEST");
            describe(report, (PKCS10CertificationRequest) only);
            return report.toString();
        }
        List<X509Certificate> certificates = material.stream().filter(X509Certificate.class::isInstance).map(X509Certificate.class::cast).toList();
        if (certificates.size() == material.size()) return describeCertificates(certificates);
        StringBuilder report = heading("KEYS AND CERTIFICATES");
        line(report, "Found", String.valueOf(material.size()));
        if (certificates.size() > 1) order(report, certificates);
        for (int i = 0; i < material.size(); i++) {
            Object one = material.get(i);
            String name = one instanceof X509Certificate certificate ? shortName(certificate) : one instanceof MaterialReader.Unread unread ? unread.name()
                    : one instanceof PKCS10CertificationRequest ? "Certificate request" : kind((Key) one);
            band(report, i + 1, name);
            if (one instanceof X509Certificate certificate) describe(report, certificate);
            else if (one instanceof PKCS10CertificationRequest request) describe(report, request);
            else if (one instanceof MaterialReader.Unread unread) report.append("[WARN] ").append(unread.reason()).append('\n');
            else {
                if (one instanceof PrivateKey key && !certificates.isEmpty()) owner(report, key, material);
                describe(report, (Key) one);
            }
        }
        return report.toString();
    }

    /** Whether one of the certificates is that of the private key, by its place in the report. */
    private static void owner(StringBuilder report, PrivateKey key, List<Object> material) {
        for (int i = 0; i < material.size(); i++) {
            if (material.get(i) instanceof X509Certificate certificate && matches(certificate.getPublicKey(), key)) {
                line(report, "Certificate", "✓ It is the key of number " + (i + 1));
                return;
            }
        }
        line(report, "Certificate", "✗ It is not the key of any of these certificates");
    }

    private static void band(StringBuilder report, int number, String name) {
        report.append("\n=== ").append(number).append(". ").append(name).append(" ===\n");
    }

    private static void describe(StringBuilder report, PKCS10CertificationRequest request) {
        PublicKey asked = null;
        boolean own;
        try {
            own = request.isSignatureValid(new JcaContentVerifierProviderBuilder().setProvider(KeyStoreInspector.BC).build(request.getSubjectPublicKeyInfo()));
        } catch (OperatorCreationException | PKCSException | RuntimeException unverifiable) {
            own = false;
        }
        line(report, "Status", own ? "✓ Signed with its own key" : "✗ Its signature is not that of its key");
        try {
            // The same way round as in a certificate.
            line(report, "Subject", new X500Principal(request.getSubject().getEncoded()).toString());
        } catch (IOException | IllegalArgumentException unusual) {
            line(report, "Subject", request.getSubject().toString().replaceAll("\\p{Cntrl}", " "));
        }
        line(report, "Signature algorithm", new DefaultAlgorithmNameFinder().getAlgorithmName(request.getSignatureAlgorithm()).replace("WITH", "with"));
        try {
            PublicKey key = new JcaPKCS10CertificationRequest(request).setProvider(KeyStoreInspector.BC).getPublicKey();
            line(report, "Public key", KeyStoreInspector.algorithm(key));
            parameters(report, key);
            asked = key;
        } catch (GeneralSecurityException | RuntimeException unknown) {
            line(report, "Public key", request.getSubjectPublicKeyInfo().getAlgorithm().getAlgorithm().getId());
        }
        extensions(report, request.getRequestedExtensions());
        try {
            byte[] key = request.getSubjectPublicKeyInfo().getEncoded();
            line(report, "Public key SHA-256", fingerprint(key));
            line(report, PIN, pin(key));
            if (asked != null) itself(report, asked);
        } catch (IOException impossible) {
            throw new IllegalArgumentException("Cannot encode certificate", impossible);
        }
    }

    private static String kind(Key key) { return key instanceof PrivateKey ? "Private key" : key instanceof PublicKey ? "Public key" : "Secret key"; }

    public static String describeKey(Key key) {
        if (key == null) throw new IllegalArgumentException("Key cannot be null");
        StringBuilder report = heading("KEY MATERIAL REPORT");
        describe(report, key);
        return report.toString();
    }

    private static void describe(StringBuilder report, Key key) {
        byte[] encoded = key.getEncoded();
        PublicKey shown = key instanceof PublicKey open ? open : key instanceof PrivateKey own ? publicOf(own) : null;
        line(report, "Kind", kind(key));
        line(report, "Algorithm", KeyStoreInspector.algorithm(key));
        parameters(report, key);
        if (encoded != null) {
            if (!(key instanceof PrivateKey || key instanceof PublicKey)) line(report, "Encoded size", encoded.length + " bytes");
            line(report, "SHA-256 fingerprint", fingerprint(encoded));
            if (key instanceof PublicKey) line(report, PIN, pin(encoded));
            if (shown != null && shown != key) line(report, "Public key SHA-256", fingerprint(shown.getEncoded()));
        } else {
            report.append("Fingerprint: unavailable (non-exportable key)\n");
        }
        appendGuidance(report, key);
        if (shown != null && shown.getEncoded() != null) itself(report, shown);
    }

    /** The public key is what a private one has in common with its certificate. */
    private static PublicKey publicOf(PrivateKey key) {
        try {
            return key instanceof EdDSAPrivateKey edwards ? edwards.getPublicKey() : AsymmetricKeyOperations.derivePublicKey(key);
        } catch (Exception notFromThisOne) {
            LOG.debug("The public key cannot be worked out from a private key of {}", key.getAlgorithm());
            return null;
        }
    }

    /** The public key to take elsewhere: whole as a PEM, and the number or the bytes that make it. */
    private static void itself(StringBuilder report, PublicKey key) {
        byte[] encoded = key.getEncoded();
        report.append("\n=== PUBLIC KEY (PEM) ===\n-----BEGIN PUBLIC KEY-----\n")
                .append(Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(encoded)).append("\n-----END PUBLIC KEY-----\n");
        if (key instanceof RSAPublicKey rsa) {
            String modulus = rsa.getModulus().toString(16).toUpperCase(Locale.ROOT);
            line(report, "Modulus (n)", modulus.length() % 2 == 0 ? modulus : "0" + modulus);
        } else {
            line(report, key instanceof ECKey ? "Public point" : "Public key bytes",
                    DataConverter.bytesToHex(SubjectPublicKeyInfo.getInstance(encoded).getPublicKeyData().getBytes()));
        }
    }

    public static String describeCertificate(X509Certificate certificate) {
        if (certificate == null) throw new IllegalArgumentException("Certificate cannot be null");
        return describeCertificates(List.of(certificate));
    }

    /** One certificate, or a chain in the order it was given, each under its number and its name. */
    public static String describeCertificates(List<X509Certificate> certificates) {
        if (certificates == null || certificates.isEmpty()) throw new IllegalArgumentException("Certificate cannot be null");
        if (certificates.size() == 1) {
            StringBuilder report = heading("X.509 CERTIFICATE");
            describe(report, certificates.get(0));
            return report.toString();
        }
        StringBuilder report = heading("CERTIFICATE CHAIN");
        line(report, "Certificates", String.valueOf(certificates.size()));
        order(report, certificates);
        for (int i = 0; i < certificates.size(); i++) {
            band(report, i + 1, shortName(certificates.get(i)));
            describe(report, certificates.get(i));
        }
        return report.toString();
    }

    private static void order(StringBuilder report, List<X509Certificate> certificates) {
        int broken = firstNotSignedByTheNext(certificates);
        line(report, "Order", broken == 0 ? "✓ Each certificate is signed by the next one"
                : "✗ Certificate " + broken + " is not signed by the one that follows it");
    }

    private static void describe(StringBuilder report, X509Certificate certificate) {
        PublicKey key = certificate.getPublicKey();
        line(report, "Status", status(certificate, Instant.now()));
        line(report, "Type", type(certificate));
        line(report, "Subject", certificate.getSubjectX500Principal().toString());
        line(report, "Issuer", certificate.getIssuerX500Principal().toString());
        line(report, "Validity", moment(certificate.getNotBefore()) + " to " + moment(certificate.getNotAfter()));
        line(report, "Serial", certificate.getSerialNumber().toString(16).toUpperCase(Locale.ROOT));
        line(report, "Signature algorithm", certificate.getSigAlgName());
        line(report, "Public key", KeyStoreInspector.algorithm(key));
        parameters(report, key);
        extensions(report, extensionsOf(certificate));
        byte[] whole = encoded(certificate);
        itself(report, key);
        report.append("\n=== FINGERPRINTS ===\n");
        line(report, "Certificate SHA-256", fingerprint(whole));
        line(report, "Certificate SHA-1", DataConverter.bytesToHex(digest("SHA-1", whole)));
        line(report, "Public key SHA-256", fingerprint(key.getEncoded()));
        line(report, PIN, pin(key.getEncoded()));
        report.append("\n=== CERTIFICATE LINT ===\n");
        // The status already says it, above everything else.
        List<CertificateLinter.Finding> findings = CertificateLinter.lint(certificate).stream()
                .filter(finding -> !CertificateLinter.OUT_OF_DATE.contains(finding.message())).toList();
        if (findings.isEmpty()) findings = List.of(CertificateLinter.NOTHING_ELSE);
        for (CertificateLinter.Finding finding : findings) {
            report.append('[').append(finding.severity()).append("] ").append(finding.message()).append('\n');
        }
    }

    static String status(X509Certificate certificate, Instant now) {
        Instant from = certificate.getNotBefore().toInstant();
        Instant until = certificate.getNotAfter().toInstant();
        if (until.isBefore(now)) return "✗ Expired " + span(until, now) + " ago";
        if (from.isAfter(now)) return "✗ Not valid until " + moment(certificate.getNotBefore());
        return "✓ In date, " + span(now, until) + " left";
    }

    private static String span(Instant from, Instant until) {
        long days = Duration.between(from, until).toDays();
        if (days >= 730) return days / 365 + " years";
        if (days >= 60) return days / 30 + " months";
        return days == 0 ? "less than a day" : days == 1 ? "1 day" : days + " days";
    }

    private static String type(X509Certificate certificate) {
        boolean own = certificate.getSubjectX500Principal().equals(certificate.getIssuerX500Principal());
        if (certificate.getBasicConstraints() < 0) return own ? "Self-signed certificate" : "End-entity certificate";
        return own ? "Root CA" : "Intermediate CA";
    }

    /** The number of the first one that the next did not sign; zero when they all go one after another. */
    private static int firstNotSignedByTheNext(List<X509Certificate> chain) {
        for (int i = 0; i + 1 < chain.size(); i++) {
            try {
                chain.get(i).verify(chain.get(i + 1).getPublicKey());
            } catch (Exception notItsIssuer) {
                return i + 1;
            }
        }
        return 0;
    }

    /** What people know it by: its common name, or else all of the subject. */
    private static String shortName(X509Certificate certificate) {
        String whole = certificate.getSubjectX500Principal().getName();
        try {
            for (var part : new LdapName(whole).getRdns()) {
                if ("CN".equalsIgnoreCase(part.getType())) return part.getValue().toString().replaceAll("\\p{Cntrl}", " ");
            }
        } catch (InvalidNameException unusual) {
            // The whole subject names it as well.
        }
        return whole.isBlank() ? certificate.getSerialNumber().toString(16).toUpperCase(Locale.ROOT) : whole;
    }

    private static final String PIN = "Public key pin (SHA-256, Base64)";

    private static final List<String> KEY_USAGES = List.of("Digital signature", "Non-repudiation", "Key encipherment", "Data encipherment",
            "Key agreement", "Certificate signing", "CRL signing", "Encipher only", "Decipher only");

    private static final Map<String, String> EXTENDED_USAGES = Map.of(
            "1.3.6.1.5.5.7.3.1", "TLS server", "1.3.6.1.5.5.7.3.2", "TLS client", "1.3.6.1.5.5.7.3.3", "Code signing",
            "1.3.6.1.5.5.7.3.4", "Email protection", "1.3.6.1.5.5.7.3.8", "Timestamping", "1.3.6.1.5.5.7.3.9", "OCSP signing",
            "2.5.29.37.0", "Any use");

    /** The bits of the usage, in the order of their names. */
    private static final int[] USAGE_BITS = {KeyUsage.digitalSignature, KeyUsage.nonRepudiation, KeyUsage.keyEncipherment, KeyUsage.dataEncipherment,
            KeyUsage.keyAgreement, KeyUsage.keyCertSign, KeyUsage.cRLSign, KeyUsage.encipherOnly, KeyUsage.decipherOnly};

    private static Extensions extensionsOf(X509Certificate certificate) {
        try {
            return new X509CertificateHolder(encoded(certificate)).getExtensions();
        } catch (IOException malformed) {
            return null;
        }
    }

    /** What a certificate says, or what a request asks for. */
    private static void extensions(StringBuilder report, Extensions all) {
        if (all == null) return;
        try {
            BasicConstraints constraints = BasicConstraints.fromExtensions(all);
            if (constraints != null && constraints.isCA()) {
                line(report, "Path length", constraints.getPathLenConstraint() == null ? "No limit" : constraints.getPathLenConstraint().toString());
            }
            KeyUsage usage = KeyUsage.fromExtensions(all);
            if (usage != null) {
                List<String> allowed = new ArrayList<>();
                for (int i = 0; i < USAGE_BITS.length; i++) if (usage.hasUsages(USAGE_BITS[i])) allowed.add(KEY_USAGES.get(i));
                line(report, "Key usage", String.join(", ", allowed));
            }
            ExtendedKeyUsage extended = ExtendedKeyUsage.fromExtensions(all);
            if (extended != null) {
                line(report, "Extended key usage", Arrays.stream(extended.getUsages()).map(KeyPurposeId::getId)
                        .map(use -> EXTENDED_USAGES.getOrDefault(use, use)).collect(Collectors.joining(", ")));
            }
            GeneralNames names = GeneralNames.fromExtensions(all, Extension.subjectAlternativeName);
            if (names != null) {
                line(report, "Alternative names", Arrays.stream(names.getNames()).map(KeyMaterialInspector::name).collect(Collectors.joining(", ")));
            }
            SubjectKeyIdentifier own = SubjectKeyIdentifier.fromExtensions(all);
            if (own != null) line(report, "Subject key identifier", DataConverter.bytesToHex(own.getKeyIdentifier()));
            AuthorityKeyIdentifier issuer = AuthorityKeyIdentifier.fromExtensions(all);
            if (issuer != null && issuer.getKeyIdentifier() != null) {
                line(report, "Authority key identifier", DataConverter.bytesToHex(issuer.getKeyIdentifier()));
            }
            AuthorityInformationAccess access = AuthorityInformationAccess.fromExtensions(all);
            if (access != null) {
                for (AccessDescription where : access.getAccessDescriptions()) {
                    if (AccessDescription.id_ad_ocsp.equals(where.getAccessMethod())) line(report, "OCSP address", name(where.getAccessLocation()));
                    if (AccessDescription.id_ad_caIssuers.equals(where.getAccessMethod())) line(report, "Issuer certificate address", name(where.getAccessLocation()));
                }
            }
            CRLDistPoint lists = CRLDistPoint.fromExtensions(all);
            if (lists != null) {
                for (DistributionPoint point : lists.getDistributionPoints()) {
                    if (point.getDistributionPoint() == null || point.getDistributionPoint().getType() != DistributionPointName.FULL_NAME) continue;
                    for (GeneralName where : GeneralNames.getInstance(point.getDistributionPoint().getName()).getNames()) line(report, "CRL address", name(where));
                }
            }
        } catch (RuntimeException malformed) {
            report.append("[WARN] Some extensions could not be read.\n");
        }
    }

    private static String name(GeneralName name) {
        return switch (name.getTagNo()) {
            case GeneralName.iPAddress -> address(ASN1OctetString.getInstance(name.getName()).getOctets());
            case GeneralName.rfc822Name, GeneralName.dNSName, GeneralName.uniformResourceIdentifier, GeneralName.directoryName ->
                    name.getName().toString().replaceAll("\\p{Cntrl}", " ");
            default -> name.toString().replaceAll("\\p{Cntrl}", " ");
        };
    }

    private static String address(byte[] bytes) {
        try {
            return InetAddress.getByAddress(bytes).getHostAddress();
        } catch (UnknownHostException notAnAddress) {
            return DataConverter.bytesToHex(bytes);
        }
    }

    /** What tells one key of an algorithm from another, besides its size. */
    private static void parameters(StringBuilder report, Key key) {
        if (key instanceof RSAPublicKey rsa) line(report, "Public exponent", rsa.getPublicExponent().toString());
        if (!(key instanceof ECKey) || key.getEncoded() == null) return;
        try {
            var parameters = (key instanceof PrivateKey ? PrivateKeyInfo.getInstance(key.getEncoded()).getPrivateKeyAlgorithm()
                    : SubjectPublicKeyInfo.getInstance(key.getEncoded()).getAlgorithm()).getParameters();
            if (parameters instanceof ASN1ObjectIdentifier curve) {
                String name = SECNamedCurves.getName(curve);
                if (name == null) name = ECNamedCurveTable.getName(curve);
                line(report, "Curve", name == null ? curve.getId() : name);
            }
        } catch (IllegalArgumentException unusual) {
            LOG.debug("The curve of the key has no name that can be read", unusual);
        }
    }

    private static void line(StringBuilder report, String name, String value) {
        if (value != null && !value.isBlank()) report.append(name).append(": ").append(value).append('\n');
    }

    private static String moment(Date date) {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.ROOT).format(date.toInstant().atZone(ZoneOffset.UTC));
    }

    private static String pin(byte[] publicKey) { return Base64.getEncoder().encodeToString(digest("SHA-256", publicKey)); }

    private static byte[] digest(String algorithm, byte[] data) {
        try {
            return MessageDigest.getInstance(algorithm).digest(data);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("This Java has no digest " + algorithm, e);
        }
    }

    public static String fingerprint(byte[] data) { return DataConverter.bytesToHex(digest("SHA-256", data)); }

    /** Verifies a public/private pair by signing a random challenge with the private key. */
    public static boolean matches(PublicKey publicKey, PrivateKey privateKey) {
        if (publicKey == null || privateKey == null) {
            return false;
        }
        String pubAlg = publicKey.getAlgorithm();
        String privAlg = privateKey.getAlgorithm();
        boolean algorithmsMatch = pubAlg.equalsIgnoreCase(privAlg)
            || (isEC(pubAlg) && isEC(privAlg));

        if (!algorithmsMatch) {
            return false;
        }
        try {
            String signatureAlgorithm = signatureAlgorithm(publicKey.getAlgorithm());
            byte[] challenge = new byte[32];
            new java.security.SecureRandom().nextBytes(challenge);
            Signature signer = Signature.getInstance(signatureAlgorithm);
            signer.initSign(privateKey);
            signer.update(challenge);
            byte[] signature = signer.sign();
            Signature verifier = Signature.getInstance(signatureAlgorithm);
            verifier.initVerify(publicKey);
            verifier.update(challenge);
            return verifier.verify(signature);
        } catch (Exception e) {
            LOG.warn("Could not verify key signature", e);
            return false;
        }
    }

    private static String signatureAlgorithm(String keyAlgorithm) {
        return switch (keyAlgorithm.toUpperCase()) {
            case "RSA" -> "SHA256withRSA";
            case "EC", "ECDSA" -> "SHA256withECDSA";
            case "DSA" -> "SHA256withDSA";
            case "ED25519", "EDDSA" -> "Ed25519";
            default -> throw new IllegalArgumentException("No signature comparison is available for " + keyAlgorithm);
        };
    }

    private static byte[] encoded(X509Certificate certificate) {
        try { return certificate.getEncoded(); }
        catch (Exception e) { throw new IllegalArgumentException("Cannot encode certificate", e); }
    }

    private static StringBuilder heading(String title) {
        return new StringBuilder("========================================\n").append(title)
                .append("\n========================================\n");
    }

    private static void appendGuidance(StringBuilder report, Key key) {
        if (key instanceof RSAKey rsa && rsa.getModulus().bitLength() < 2048) {
            report.append("⚠️ RSA key below 2048 bits: unsuitable for new use.\n");
        }
        if ("DSA".equalsIgnoreCase(key.getAlgorithm())) report.append("⚠️ DSA is legacy; prefer Ed25519 or ECDSA for new signatures.\n");
        if (key instanceof PrivateKey) report.append("⚠️ Private material shown for this laboratory only; do not export it in production.\n");
    }

    private static boolean isEC(String alg) {
        return "EC".equalsIgnoreCase(alg) || "ECDSA".equalsIgnoreCase(alg);
    }
}
