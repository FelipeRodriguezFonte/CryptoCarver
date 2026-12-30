package com.cryptocarver.ui;

import com.cryptocarver.crypto.AsymmetricKeyOperations;
import com.cryptocarver.util.DataConverter;
import java.security.KeyPair;

/** Pure encoding and report construction for generated pairs. */
final class AsymmetricKeyGenerationLogic {
    private AsymmetricKeyGenerationLogic() { }
    record Material(String publicPem, String privatePem, String publicReport, String privateReport) { }

    static Material material(KeyPair pair, String algorithm, String parameter) throws Exception {
        String publicPem = AsymmetricKeyOperations.exportPublicKeyPEM(pair.getPublic());
        String privatePem = AsymmetricKeyOperations.exportPrivateKeyPEM(pair.getPrivate());
        String publicInfo;
        String privateInfo;
        switch (algorithm) {
            case "RSA" -> {
                publicInfo = AsymmetricKeyOperations.getRSAPublicKeyInfo(pair.getPublic());
                privateInfo = AsymmetricKeyOperations.getRSAPrivateKeyInfo(pair.getPrivate());
            }
            case "DSA" -> {
                publicInfo = AsymmetricKeyOperations.getDSAKeyInfo(pair.getPublic());
                privateInfo = AsymmetricKeyOperations.getDSAKeyInfo(pair.getPrivate());
            }
            case "ECDSA" -> {
                publicInfo = "Curve: " + parameter + "\n\n" + AsymmetricKeyOperations.getECKeyInfo(pair.getPublic());
                privateInfo = "Curve: " + parameter + "\n\n" + AsymmetricKeyOperations.getECKeyInfo(pair.getPrivate());
            }
            // Its key is a string of bytes, which the PEM already has whole.
            case "Ed25519" -> publicInfo = privateInfo = "";
            default -> throw new IllegalArgumentException("Unsupported generation algorithm");
        }
        String about = "Algorithm: " + algorithm + " (" + parameter + ")\nSHA-256 fingerprint: "
                + fingerprint(pair.getPublic()) + "\n";
        return new Material(publicPem, privatePem, report("PUBLIC KEY (PEM)", publicPem, about + publicInfo),
                report("PRIVATE KEY (PEM)", privatePem, about + privateInfo));
    }

    /** The digest of the whole public key as it travels, which is what other tools show of it. */
    static String fingerprint(java.security.PublicKey key) throws java.security.NoSuchAlgorithmException {
        return DataConverter.bytesToHex(java.security.MessageDigest.getInstance("SHA-256").digest(key.getEncoded()));
    }

    /** The PEM first, which is what one comes for, and the numbers it holds behind it. */
    private static String report(String name, String pem, String numbers) {
        return "=== " + name + " ===\n" + pem.strip() + "\n\n" + numbers.strip();
    }

    static String renderGeneratedKeyPair(String publicKeyPem, String privateKeyPem) {
        return "=== PUBLIC KEY ===\n\n" + publicKeyPem
                + "\n\n=== PRIVATE KEY ===\n\n" + privateKeyPem;
    }
}
