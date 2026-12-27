package com.cryptocarver.crypto;

import java.security.interfaces.RSAKey;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Small, deterministic X.509 linter intended for laboratory diagnostics. */
public final class CertificateLinter {
    /** What it says of the dates, for a report that tells them apart. */
    static final List<String> OUT_OF_DATE = List.of("Certificate has expired.", "Certificate is not valid yet.");
    static final Finding NOTHING_ELSE = new Finding("INFO", "No baseline lint findings.");

    private CertificateLinter() { }

    public record Finding(String severity, String message) { }

    public static List<Finding> lint(X509Certificate certificate) {
        List<Finding> findings = new ArrayList<>();
        Date now = Date.from(Instant.now());
        boolean server = isForServers(certificate);
        if (certificate.getNotAfter().before(now)) findings.add(new Finding("ERROR", OUT_OF_DATE.get(0)));
        else if (certificate.getNotBefore().after(now)) findings.add(new Finding("ERROR", OUT_OF_DATE.get(1)));
        else if (server && certificate.getNotAfter().getTime() - certificate.getNotBefore().getTime() > 825L * 24 * 60 * 60 * 1000) {
            findings.add(new Finding("WARN", "Validity exceeds 825 days; review the intended certificate profile."));
        }
        String signature = certificate.getSigAlgName().toUpperCase();
        if (signature.contains("MD5") || signature.contains("SHA1")) findings.add(new Finding("ERROR", "Legacy signature algorithm: " + certificate.getSigAlgName()));
        if (certificate.getPublicKey() instanceof RSAKey rsa && rsa.getModulus().bitLength() < 2048) {
            findings.add(new Finding("ERROR", "RSA public key is below 2048 bits."));
        }
        if (certificate.getKeyUsage() == null) findings.add(new Finding("WARN", "KeyUsage extension is absent."));
        if (server) try {
            if (certificate.getSubjectAlternativeNames() == null || certificate.getSubjectAlternativeNames().isEmpty()) {
                findings.add(new Finding("WARN", "Subject Alternative Name extension is absent."));
            }
        } catch (Exception e) {
            findings.add(new Finding("WARN", "Could not parse Subject Alternative Names."));
        }
        if (findings.isEmpty()) findings.add(NOTHING_ELSE);
        return List.copyOf(findings);
    }

    /** The name of the host and the longest validity only matter in what a server shows, not in an authority or a signer. */
    private static boolean isForServers(X509Certificate certificate) {
        if (certificate.getBasicConstraints() >= 0) return false;
        try {
            List<String> uses = certificate.getExtendedKeyUsage();
            return uses == null || uses.contains("1.3.6.1.5.5.7.3.1") || uses.contains("2.5.29.37.0");
        } catch (java.security.cert.CertificateParsingException unreadable) {
            return true;
        }
    }
}
