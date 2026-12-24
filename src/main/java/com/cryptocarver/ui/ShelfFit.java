package com.cryptocarver.ui;

import com.cryptocarver.model.ClipboardEntry;
import com.cryptocarver.model.ClipboardEntry.Format;
import com.cryptocarver.model.OperationDetail.Classification;
import com.cryptocarver.model.OperationFacts;
import com.cryptocarver.service.FactNames;
import com.cryptocarver.ui.component.ByteReading;
import com.cryptocarver.ui.component.MaterialFieldBadge;
import javafx.scene.control.TextInputControl;

import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Which of the saved values suits a field: what it asks for by its name, and whether it could read it. */
final class ShelfFit {
    enum Role { PRIVATE_KEY, PUBLIC_KEY, CERTIFICATE, KEY_BLOCK, PIN_BLOCK, DATA, IV, TAG, AAD, KSN, PAN, PIN, SIGNATURE, MAC, HASH, KEY, OTHER }

    /** The first that matches: "PIN block" is not a PIN, and "Ciphertext and tag together" is not a tag. */
    private static final Map<Role, Pattern> BY_NAME = new LinkedHashMap<>();

    static {
        role(Role.PRIVATE_KEY, "private key|secret key");
        role(Role.PUBLIC_KEY, "public key");
        role(Role.CERTIFICATE, "certificate|\\bcert\\b");
        role(Role.KEY_BLOCK, "key block$|\\bakb\\b|tr-?31 block");
        role(Role.PIN_BLOCK, "pin block");
        role(Role.DATA, "ciphertext|plaintext|\\bjw[est]\\b|cose message|xml document");
        role(Role.IV, "\\b(?:iv|nonce)\\b");
        role(Role.TAG, "\\btag\\b");
        role(Role.AAD, "\\baad\\b|associated data|additional data");
        role(Role.KSN, "\\bksn\\b");
        role(Role.PAN, "\\bpan\\b");
        role(Role.PIN, "\\bpin\\b");
        role(Role.SIGNATURE, "signature");
        role(Role.MAC, "\\bmac\\b");
        role(Role.HASH, "\\bhash\\b|digest");
        role(Role.DATA, "\\b(?:input|data|payload|message|content|text)\\b");
    }

    private ShelfFit() { }

    static boolean fits(TextInputControl field, ClipboardEntry entry) {
        Role asked = roleOf(ScreenFacts.nameOf(field), null);
        if (asked == Role.OTHER || asked != roleOf(entry.getLabel(), entry.getValue())) return false;
        Integer bytes = entry.getByteLength();
        if (bytes != null && !MaterialFieldBadge.takes(field, bytes)) return false;
        return FieldFormats.selectorOf(field) != null || readable(field, entry) != null;
    }

    /** The value as the field reads it, which may be the same bytes in hexadecimal; null when it cannot. */
    static String readable(TextInputControl field, ClipboardEntry entry) {
        String value = entry.getValue().strip();
        if (reads(field, value)) return value;
        String hex = hexOf(value, entry.getFormat());
        return hex != null && reads(field, hex) ? hex : null;
    }

    private static boolean reads(TextInputControl field, String value) {
        ByteReading reading = ByteFields.readingOf(field, value);
        return reading == null || reading.state() == ByteReading.State.READY;
    }

    private static String hexOf(String value, Format format) {
        String compact = value.replaceAll("\\s", "");
        try {
            return switch (format) {
                case BASE64 -> HexFormat.of().withUpperCase().formatHex(Base64.getDecoder().decode(compact));
                case BASE64URL -> HexFormat.of().withUpperCase().formatHex(Base64.getUrlDecoder().decode(compact));
                default -> null;
            };
        } catch (IllegalArgumentException notEncoded) {
            return null;
        }
    }

    static Role roleOf(String called, String value) {
        if (value != null && value.contains("-----BEGIN ")) {
            if (value.contains("PRIVATE KEY")) return Role.PRIVATE_KEY;
            if (value.contains("PUBLIC KEY")) return Role.PUBLIC_KEY;
            if (value.contains("BEGIN CERTIFICATE-")) return Role.CERTIFICATE;
        }
        String name = FactNames.clean(called).toLowerCase(Locale.ROOT);
        for (Map.Entry<Role, Pattern> rule : BY_NAME.entrySet()) if (rule.getValue().matcher(name).find()) return rule.getKey();
        return OperationFacts.classificationOf(called, value) == Classification.SECRET ? Role.KEY : Role.OTHER;
    }

    private static void role(Role role, String name) {
        BY_NAME.merge(role, Pattern.compile(name), (before, more) -> Pattern.compile(before.pattern() + "|" + more.pattern()));
    }
}
