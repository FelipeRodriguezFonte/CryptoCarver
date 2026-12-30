package com.cryptocarver.ui;

import com.cryptocarver.service.ErrorWords;

import com.nimbusds.jose.util.Base64URL;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Owns JOSE token inspection and its presentation in the inspector flow. */
final class JoseInspectorCoordinator {
    private final Map<TextFlow, Boolean> privateReports = new java.util.WeakHashMap<>();

    private static String privacyWarning() {
        return com.cryptocarver.service.I18nService.getInstance().text("module.jose.jwkPrivateHidden");
    }

    public String reportText(TextFlow flow) {
        if (flow == null) return "";
        if (Boolean.TRUE.equals(privateReports.get(flow)) && !com.cryptocarver.model.AppSettings.isFullLab()) {
            flow.getChildren().setAll(new Text(privacyWarning()));
            return privacyWarning();
        }
        return flow.getChildren().stream().filter(Text.class::isInstance).map(Text.class::cast)
                .map(Text::getText).collect(java.util.stream.Collectors.joining());
    }


    public void inspectToken(String token, TextFlow outputFlow) {
        boolean privateMaterial = PrivateKeyMaterialDetector.containsPrivateMaterial(token, 0);
        privateReports.put(outputFlow, privateMaterial);
        if (privateMaterial && !com.cryptocarver.model.AppSettings.isFullLab()) {
            outputFlow.getChildren().setAll(new Text(privacyWarning()));
            return;
        }
        outputFlow.getChildren().clear();
        inspectTokenRecursive(token, outputFlow, 0);
    }

    private void inspectTokenRecursive(String token, TextFlow outputFlow, int depth) {
        if (token == null || token.trim().isEmpty())
            return;

        String indent = "  ".repeat(depth);
        String prefix = depth > 0 ? indent + "↳ " : "";
        String[] parts = token.trim().split("\\.", -1);

        try {
            if (token.trim().startsWith("{")) {
                inspectJsonSerialization(token.trim(), outputFlow, depth, prefix);
            } else if (parts.length == 3) {
                // JWS
                addText(outputFlow, prefix + "[JWS Detected]\n", "title", true);
                addSection(outputFlow, "HEADER", parts[0], "header", true, depth);
                String payload = addSection(outputFlow, "PAYLOAD", parts[1], "payload", true, depth);
                addSection(outputFlow, "SIGNATURE", parts[2], "output", false, depth);

                // Recursion check on Payload
                if (payload != null && (payload.startsWith("ey") || payload.startsWith("{"))) {
                    // Check if it looks like a token
                    if (payload.split("\\.").length >= 3) {
                        addText(outputFlow, "\n" + indent + "=== NESTED TOKEN IN PAYLOAD ===\n", "title", true);
                        inspectTokenRecursive(payload, outputFlow, depth + 1);
                    }
                }

            } else if (parts.length == 5) {
                // JWE
                addText(outputFlow, prefix + "[JWE Detected]\n", "title", true);
                String header = addSection(outputFlow, "HEADER", parts[0], "header", true, depth);
                addSection(outputFlow, "ENCRYPTED KEY", parts[1], "key", false, depth);
                addSection(outputFlow, "IV", parts[2], "iv", false, depth);
                addSection(outputFlow, "CIPHERTEXT", parts[3], "output", false, depth);
                addSection(outputFlow, "TAG", parts[4], "tag", false, depth);

                // Hint for Nested JWE
                if (header != null && (header.contains("\"cty\":\"JWT\"") || header.contains("\"cty\": \"JWT\""))) {
                    addText(outputFlow, "\n" + indent
                            + " > NOTE: Header indicates 'cty':'JWT'. This JWE contains a Nested Token (likely Signed).\n",
                            "title", true);
                    addText(outputFlow, indent
                            + " > Decrypt this token in the 'JWE' tab, then inspect the result to see the inner token.\n",
                            "title", false);
                }
            } else {
                addText(outputFlow, prefix + "Unknown/Raw Data: " + token + "\n\n", "plain");
            }
        } catch (Exception e) {
            addText(outputFlow, prefix + ErrorWords.localize("Error: " + e.getMessage()) + "\n", "error");
        }
    }

    private String addSection(TextFlow flow, String title, String part, String tone, boolean isJson, int depth) {

        String indent = "  ".repeat(depth);
        addText(flow, indent + "=== " + title + " ===\n", tone, true);
        addText(flow, indent + "Raw: " + part + "\n", "muted");

        String decodedContent = null;
        try {
            if (part.isEmpty()) {
                addText(flow, indent + "(Empty)\n\n", "plain");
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
            addText(flow, indent + decoded + "\n\n", "plain");

        } catch (Exception e) {
            addText(flow, indent + ErrorWords.localize("Could not decode: " + e.getMessage()) + "\n\n", "error");
        }
        return decodedContent;
    }

    /** Breaks down JWS or JWE JSON serialization (RFC 7515 §7.2, RFC 7516 §7.2). */
    private void inspectJsonSerialization(String json, TextFlow flow, int depth, String prefix) throws Exception {
        Map<String, Object> members = com.nimbusds.jose.util.JSONObjectUtils.parse(json);
        String indent = "  ".repeat(depth);
        if (members.containsKey("ciphertext")) {
            boolean general = members.containsKey("recipients");
            addText(flow, prefix + "[JWE JSON Detected — " + (general ? "General" : "Flattened") + "]\n", "title", true);
            addOptionalSection(flow, "PROTECTED HEADER", members.get("protected"), "header", true, depth);
            if (members.get("unprotected") != null) addJsonMember(flow, "SHARED UNPROTECTED HEADER", members.get("unprotected"), depth);
            addOptionalSection(flow, "AAD", members.get("aad"), "payload", true, depth);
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
                if (recipients.get(i).get("header") != null) addJsonMember(flow, label + "HEADER", recipients.get(i).get("header"), depth);
                addOptionalSection(flow, label + "ENCRYPTED KEY", recipients.get(i).get("encrypted_key"), "key", false, depth);
            }
            addOptionalSection(flow, "IV", members.get("iv"), "iv", false, depth);
            addOptionalSection(flow, "CIPHERTEXT", members.get("ciphertext"), "output", false, depth);
            addOptionalSection(flow, "TAG", members.get("tag"), "tag", false, depth);
        } else if (members.containsKey("signatures") || members.containsKey("signature")) {
            boolean general = members.containsKey("signatures");
            addText(flow, prefix + "[JWS JSON Detected — " + (general ? "General" : "Flattened") + "]\n", "title", true);
            if (members.get("payload") == null) {
                addText(flow, indent + "=== PAYLOAD ===\n" + indent + "(Detached — not included)\n\n", "payload", true);
            } else {
                addSection(flow, "PAYLOAD", String.valueOf(members.get("payload")), "payload", true, depth);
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
                addOptionalSection(flow, label + "PROTECTED HEADER", signatures.get(i).get("protected"), "header", true, depth);
                if (signatures.get(i).get("header") != null) addJsonMember(flow, label + "UNPROTECTED HEADER", signatures.get(i).get("header"), depth);
                addOptionalSection(flow, label + "SIGNATURE", signatures.get(i).get("signature"), "output", false, depth);
            }
        } else {
            addText(flow, prefix + com.cryptocarver.service.UiText.localize("JSON without JWS/JWE members (no 'ciphertext', 'signature' or 'signatures').") + "\n\n", "plain");
        }
    }

    private void addOptionalSection(TextFlow flow, String title, Object value, String tone, boolean isJson, int depth) {
        if (value != null) addSection(flow, title, String.valueOf(value), tone, isJson, depth);
    }

    private void addJsonMember(TextFlow flow, String title, Object value, int depth) {
        String indent = "  ".repeat(depth);
        addText(flow, indent + "=== " + title + " ===\n", "header", true);
        addText(flow, indent + prettyJson(new com.google.gson.Gson().toJson(value)).replace("\n", "\n" + indent) + "\n\n", "plain");
    }

    private static String prettyJson(String json) {
        try {
            return new com.google.gson.GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
                    .toJson(com.google.gson.JsonParser.parseString(json));
        } catch (Exception notJson) {
            return json;
        }
    }

    private void addText(TextFlow flow, String text, String tone) {
        addText(flow, text, tone, false);
    }

    private void addText(TextFlow flow, String text, String tone, boolean bold) {
        Text t = new Text(text);
        // The colours are those of the theme, the same a key, an IV or a result have in its own field.
        t.getStyleClass().add("tone-" + tone);
        t.setFont(Font.font("Monospaced", bold ? FontWeight.BOLD : FontWeight.NORMAL, 13));
        t.getStyleClass().add("text");
        flow.getChildren().add(t);
    }

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02X", b));
        }
        return sb.toString();
    }

}
