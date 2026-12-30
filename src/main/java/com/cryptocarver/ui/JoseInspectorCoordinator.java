package com.cryptocarver.ui;

import com.cryptocarver.service.ErrorWords;

import com.nimbusds.jose.util.Base64URL;
import javafx.scene.control.TextArea;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Owns JOSE token inspection and what it says of each part. */
final class JoseInspectorCoordinator {
    private final Map<TextArea, Boolean> privateReports = new java.util.WeakHashMap<>();

    private static String privacyWarning() {
        return com.cryptocarver.service.I18nService.getInstance().text("module.jose.jwkPrivateHidden");
    }

    public String reportText(TextArea report) {
        if (report == null) return "";
        if (Boolean.TRUE.equals(privateReports.get(report)) && !com.cryptocarver.model.AppSettings.isFullLab()) {
            report.setText(privacyWarning());
        }
        return report.getText();
    }

    public void inspectToken(String token, TextArea report) {
        boolean privateMaterial = PrivateKeyMaterialDetector.containsPrivateMaterial(token, 0);
        privateReports.put(report, privateMaterial);
        if (privateMaterial && !com.cryptocarver.model.AppSettings.isFullLab()) {
            report.setText(privacyWarning());
            return;
        }
        StringBuilder text = new StringBuilder();
        inspectTokenRecursive(token, text, 0);
        report.setText(text.toString());
    }

    /** A token inside another one; an address in a claim also has dots and is not one. */
    private static boolean isToken(String payload) {
        if (payload == null) return false;
        if (payload.startsWith("ey")) return payload.split("\\.").length >= 3;
        if (!payload.startsWith("{")) return false;
        try {
            Map<String, Object> members = com.nimbusds.jose.util.JSONObjectUtils.parse(payload);
            return java.util.stream.Stream.of("ciphertext", "signature", "signatures").anyMatch(members::containsKey);
        } catch (java.text.ParseException notJson) {
            return false;
        }
    }

    private void inspectTokenRecursive(String token, StringBuilder report, int depth) {
        if (token == null || token.trim().isEmpty())
            return;

        String indent = "  ".repeat(depth);
        String prefix = depth > 0 ? indent + "↳ " : "";
        String[] parts = token.trim().split("\\.", -1);

        try {
            if (token.trim().startsWith("{")) {
                inspectJsonSerialization(token.trim(), report, depth, prefix);
            } else if (parts.length == 3) {
                // JWS
                addText(report, prefix + "[JWS Detected]\n");
                addSection(report, "HEADER", parts[0], true, depth);
                String payload = addSection(report, "PAYLOAD", parts[1], true, depth);
                addSection(report, "SIGNATURE", parts[2], false, depth);

                // Recursion check on Payload
                if (isToken(payload)) {
                    addText(report, "\n" + indent + "=== NESTED TOKEN IN PAYLOAD ===\n");
                    inspectTokenRecursive(payload, report, depth + 1);
                }

            } else if (parts.length == 5) {
                // JWE
                addText(report, prefix + "[JWE Detected]\n");
                String header = addSection(report, "HEADER", parts[0], true, depth);
                addSection(report, "ENCRYPTED KEY", parts[1], false, depth);
                addSection(report, "IV", parts[2], false, depth);
                addSection(report, "CIPHERTEXT", parts[3], false, depth);
                addSection(report, "TAG", parts[4], false, depth);

                // Hint for Nested JWE
                if (header != null && (header.contains("\"cty\":\"JWT\"") || header.contains("\"cty\": \"JWT\""))) {
                    addText(report, "\n" + indent
                            + " > NOTE: Header indicates 'cty':'JWT'. This JWE contains a Nested Token (likely Signed).\n");
                    addText(report, indent
                            + " > Decrypt this token in the 'JWE' tab, then inspect the result to see the inner token.\n");
                }
            } else {
                addText(report, prefix + "Unknown/Raw Data: " + token + "\n\n");
            }
        } catch (Exception e) {
            addText(report, prefix + ErrorWords.localize("Error: " + e.getMessage()) + "\n");
        }
    }

    private String addSection(StringBuilder report, String title, String part, boolean isJson, int depth) {

        String indent = "  ".repeat(depth);
        addText(report, indent + "=== " + title + " ===\n");
        addText(report, indent + "Raw: " + part + "\n");

        String decodedContent = null;
        try {
            if (part.isEmpty()) {
                addText(report, indent + "(Empty)\n\n");
                return null;
            }
            Base64URL b64 = new Base64URL(part);
            String decoded = b64.decodeToString();
            decodedContent = decoded;

            if (isJson) {
                try {
                    if (title.contains("HEADER")) {
                        decoded = prettyJson(decoded);
                    } else if (title.equals("PAYLOAD")) {
                        try {
                            decoded = com.nimbusds.jwt.JWTClaimsSet.parse(decoded).toString();
                        } catch (Exception e) {
                            // Plain text or token string
                        }
                    }
                } catch (Exception e) {
                    /* ignore */ }
            } else {
                byte[] bytes = b64.decode();
                decoded = "Hex: " + bytesToHex(bytes) + " (" + bytes.length + " bytes)";
            }
            // Indent decoded outpu
            decoded = decoded.replace("\n", "\n" + indent);
            addText(report, indent + decoded + "\n\n");

        } catch (Exception e) {
            addText(report, indent + ErrorWords.localize("Could not decode: " + e.getMessage()) + "\n\n");
        }
        return decodedContent;
    }

    /** Breaks down JWS or JWE JSON serialization (RFC 7515 §7.2, RFC 7516 §7.2). */
    private void inspectJsonSerialization(String json, StringBuilder report, int depth, String prefix) throws Exception {
        Map<String, Object> members = com.nimbusds.jose.util.JSONObjectUtils.parse(json);
        String indent = "  ".repeat(depth);
        if (members.containsKey("ciphertext")) {
            boolean general = members.containsKey("recipients");
            addText(report, prefix + "[JWE JSON Detected — " + (general ? "General" : "Flattened") + "]\n");
            addOptionalSection(report, "PROTECTED HEADER", members.get("protected"), true, depth);
            if (members.get("unprotected") != null) addJsonMember(report, "SHARED UNPROTECTED HEADER", members.get("unprotected"), depth);
            addOptionalSection(report, "AAD", members.get("aad"), true, depth);
            List<Map<String, Object>> recipients = new ArrayList<>();
            if (general) {
                for (Map<String, Object> recipient : com.nimbusds.jose.util.JSONObjectUtils.getJSONObjectArray(members, "recipients")) {
                    recipients.add(recipient);
                }
            } else {
                recipients.add(members);
            }
            for (int i = 0; i < recipients.size(); i++) {
                String label = general ? "RECIPIENT " + (i + 1) + " " : "";
                if (recipients.get(i).get("header") != null) addJsonMember(report, label + "HEADER", recipients.get(i).get("header"), depth);
                addOptionalSection(report, label + "ENCRYPTED KEY", recipients.get(i).get("encrypted_key"), false, depth);
            }
            addOptionalSection(report, "IV", members.get("iv"), false, depth);
            addOptionalSection(report, "CIPHERTEXT", members.get("ciphertext"), false, depth);
            addOptionalSection(report, "TAG", members.get("tag"), false, depth);
        } else if (members.containsKey("signatures") || members.containsKey("signature")) {
            boolean general = members.containsKey("signatures");
            addText(report, prefix + "[JWS JSON Detected — " + (general ? "General" : "Flattened") + "]\n");
            if (members.get("payload") == null) {
                addText(report, indent + "=== PAYLOAD ===\n" + indent + "(Detached — not included)\n\n");
            } else {
                addSection(report, "PAYLOAD", String.valueOf(members.get("payload")), true, depth);
            }
            List<Map<String, Object>> signatures = new ArrayList<>();
            if (general) {
                for (Map<String, Object> signature : com.nimbusds.jose.util.JSONObjectUtils.getJSONObjectArray(members, "signatures")) {
                    signatures.add(signature);
                }
            } else {
                signatures.add(members);
            }
            for (int i = 0; i < signatures.size(); i++) {
                String label = general ? "SIGNATURE " + (i + 1) + " " : "";
                addOptionalSection(report, label + "PROTECTED HEADER", signatures.get(i).get("protected"), true, depth);
                if (signatures.get(i).get("header") != null) addJsonMember(report, label + "UNPROTECTED HEADER", signatures.get(i).get("header"), depth);
                addOptionalSection(report, label + "SIGNATURE", signatures.get(i).get("signature"), false, depth);
            }
        } else {
            addText(report, prefix + com.cryptocarver.service.UiText.localize("JSON without JWS/JWE members (no 'ciphertext', 'signature' or 'signatures').") + "\n\n");
        }
    }

    private void addOptionalSection(StringBuilder report, String title, Object value, boolean isJson, int depth) {
        if (value != null) addSection(report, title, String.valueOf(value), isJson, depth);
    }

    private void addJsonMember(StringBuilder report, String title, Object value, int depth) {
        String indent = "  ".repeat(depth);
        addText(report, indent + "=== " + title + " ===\n");
        addText(report, indent + prettyJson(new com.google.gson.Gson().toJson(value)).replace("\n", "\n" + indent) + "\n\n");
    }

    private static String prettyJson(String json) {
        try {
            return new com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
                    .toJson(com.google.gson.JsonParser.parseString(json));
        } catch (Exception notJson) {
            return json;
        }
    }

    private static void addText(StringBuilder report, String text) { report.append(text); }

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02X", b));
        }
        return sb.toString();
    }

}
