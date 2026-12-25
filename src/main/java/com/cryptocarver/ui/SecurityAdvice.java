package com.cryptocarver.ui;

import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.service.I18nService;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The one warning a result deserves because of what it was made with, or none. */
record SecurityAdvice(String key, String subject) {
    /** The detail that says that a JWK declares another use; it is already a sentence. */
    static final String JWK_METADATA = "JWK metadata";
    /** Without integrity, and repeating the IV gives away the content. */
    private static final Set<String> STREAM_MODES = Set.of("CTR", "CFB", "OFB");
    private static final Set<String> STREAM_CIPHERS = Set.of("CHACHA20", "SALSA20");
    private static final Set<String> AEAD_MODES = Set.of("GCM", "CCM");
    private static final Set<String> BROKEN_HASHES = Set.of("MD2", "MD4", "MD5", "SHA1", "SHA-1");

    static SecurityAdvice of(String operation, List<OperationDetail> details) {
        if (operation == null || details == null) return null;
        String declared = value(details, JWK_METADATA);
        if (!declared.isEmpty()) return new SecurityAdvice(null, declared);
        String algorithm = value(details, "Algorithm");
        String name = algorithm.toUpperCase(Locale.ROOT);
        if (operation.startsWith("Hashing")) {
            return BROKEN_HASHES.contains(name) ? new SecurityAdvice("advice.brokenHash", algorithm) : null;
        }
        if (!operation.startsWith("Symmetric Encrypt")) return null;
        String mode = value(details, "Mode").toUpperCase(Locale.ROOT);
        if (mode.equals("ECB")) return new SecurityAdvice("advice.ecb", mode);
        if (mode.equals("CBC")) return new SecurityAdvice("advice.cbc", mode);
        if (STREAM_MODES.contains(mode)) return new SecurityAdvice("advice.stream", mode);
        if (STREAM_CIPHERS.contains(name)) return new SecurityAdvice("advice.stream", algorithm);
        if (AEAD_MODES.contains(mode)) return new SecurityAdvice("advice.aead", mode);
        return name.contains("POLY1305") ? new SecurityAdvice("advice.aead", algorithm) : null;
    }

    String text() { return key == null ? subject : I18nService.getInstance().text(key, subject); }

    private static String value(List<OperationDetail> details, String name) {
        return details.stream().filter(detail -> name.equalsIgnoreCase(detail.name()) && detail.value() != null)
                .map(OperationDetail::value).findFirst().orElse("");
    }
}
