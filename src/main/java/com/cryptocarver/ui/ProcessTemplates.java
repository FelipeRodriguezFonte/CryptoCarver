package com.cryptocarver.ui;

import com.cryptocarver.model.process.ProcessDefinition;
import com.cryptocarver.service.UiText;

import java.util.List;

/**
 * Processes ready to run, one for each common task. They bring test data and make their own keys, so none has to be
 * filled in first; only the one that reads a file needs to know which.
 */
final class ProcessTemplates {
    private static final String TEXT = "Hello, CryptoForge";
    /** A test card number that passes the Luhn check. */
    private static final String TEST_PAN = "4111111111111111";

    private final ProcessDefinition process = new ProcessDefinition();

    private ProcessTemplates(String name) { process.name = UiText.localize(name); }

    static ProcessDefinition sha256() {
        return new ProcessTemplates("SHA-256 text digest")
                .block("input", "CONSOLE_INPUT", "Console input", 60, 160, "value", TEXT)
                .block("hash", "HASH", "SHA-256", 290, 160, "algorithm", "SHA-256")
                .block("output", "CONSOLE_OUTPUT", "Console output", 520, 160)
                .connect("input", "hash.input").connect("hash", "output.input").process;
    }

    static ProcessDefinition fileDigest() {
        return new ProcessTemplates("File digest")
                .block("file", "FILE_INPUT", "File input", 60, 160, "readMode", "BINARY")
                .block("hash", "HASH", "SHA-256", 290, 160, "algorithm", "SHA-256")
                .block("output", "CONSOLE_OUTPUT", "File digest", 520, 160, "outputFormat", "HEX")
                .connect("file", "hash.input").connect("hash", "output.input").process;
    }

    static ProcessDefinition base64() {
        return new ProcessTemplates("Base64 text encode")
                .block("input", "CONSOLE_INPUT", "Console input", 60, 160, "value", TEXT)
                .block("encode", "BASE64_ENCODE", "Base64 Encode", 290, 160)
                .block("output", "CONSOLE_OUTPUT", "Console output", 520, 160)
                .connect("input", "encode.input").connect("encode", "output.input").process;
    }

    static ProcessDefinition aesGcm() {
        return new ProcessTemplates("AES-GCM encrypt and decrypt")
                .block("input", "CONSOLE_INPUT", "Plaintext", 40, 140, "value", TEXT)
                .block("key", "AES_KEY_GENERATE", "Generate AES key", 220, 300, "keySize", "256", "keyAlgorithm", "AES")
                .block("iv", "RANDOM_BYTES", "Random 12-byte IV", 220, 40, "length", "12")
                .block("encrypt", "ENCRYPT", "Encrypt AES-GCM", 410, 140, "algorithm", "AES/GCM/NoPadding",
                        "keyFormat", "HEX", "generateNonce", "false", "outputFormat", "RAW")
                .block("decrypt", "DECRYPT", "Decrypt AES-GCM", 620, 140, "algorithm", "AES/GCM/NoPadding",
                        "keyFormat", "HEX", "generateNonce", "false", "outputFormat", "RAW")
                .block("decode", "UTF8_DECODE", "Decode UTF-8", 820, 140)
                .block("output", "CONSOLE_OUTPUT", "Recovered text", 1000, 140)
                .connect("input", "encrypt.payload")
                .connect("key", "encrypt.key", "decrypt.key")
                .connect("iv", "encrypt.iv", "decrypt.iv")
                .connect("encrypt", "decrypt.payload")
                .connect("decrypt", "decode.input").connect("decode", "output.input").process;
    }

    static ProcessDefinition aesCmac() {
        return new ProcessTemplates("AES-CMAC")
                .block("input", "CONSOLE_INPUT", "Message", 60, 140, "value", TEXT)
                .block("key", "AES_KEY_GENERATE", "Generate AES key", 260, 280, "keySize", "256", "keyAlgorithm", "AES")
                .block("mac", "MAC", "CMAC-AES", 420, 140, "algorithm", "CMAC-AES", "keyFormat", "HEX")
                .block("output", "CONSOLE_OUTPUT", "CMAC output", 640, 140)
                .connect("input", "mac.payload").connect("key", "mac.key").connect("mac", "output.input").process;
    }

    static ProcessDefinition signAndVerify() {
        return new ProcessTemplates("Sign and verify")
                .block("message", "CONSOLE_INPUT", "Message", 40, 40, "value", TEXT)
                .block("keys", "KEYPAIR_GENERATE", "RSA key pair", 40, 300, "algorithm", "RSA", "keySize", "2048")
                .block("sign", "SIGN", "Sign", 270, 160, "algorithm", "SHA256withRSA", "keystoreType", "PKCS12")
                .block("verify", "VERIFY", "Verify", 640, 140, "algorithm", "SHA256withRSA", "materialType", "CERTIFICATE")
                .block("signature", "CONSOLE_OUTPUT", "Signature", 640, 320, "outputFormat", "BASE64")
                .block("result", "CONSOLE_OUTPUT", "Check result", 870, 165)
                .connect("message", "sign.payload", "verify.payload")
                .connect("keys", "sign.key", "verify.key")
                .connect("sign", "verify.signature", "signature.input")
                .connect("verify", "result.input").process;
    }

    static ProcessDefinition tr31() {
        return new ProcessTemplates("TR-31 key block")
                .block("kbpk", "AES_KEY_GENERATE", "Protection key (KBPK)", 40, 80, "keySize", "256", "keyAlgorithm", "AES")
                .block("key", "AES_KEY_GENERATE", "Key to protect", 40, 260, "keySize", "128", "keyAlgorithm", "AES")
                .block("wrap", "TR31_WRAP", "Wrap in TR-31", 270, 160, "usage", "D0", "version", "D", "algorithm", "A",
                        "mode", "B", "exportability", "N")
                .block("unwrap", "TR31_UNWRAP", "Unwrap TR-31", 500, 40)
                .block("header", "TR31_PARSE_HEADER", "Read the header", 500, 190)
                .block("block", "CONSOLE_OUTPUT", "Key block", 500, 310)
                .block("recovered", "CONSOLE_OUTPUT", "Recovered key", 730, 57)
                .block("fields", "CONSOLE_OUTPUT", "Header fields", 730, 190)
                .connect("kbpk", "wrap.kbpk", "unwrap.kbpk")
                .connect("key", "wrap.key")
                .connect("wrap", "unwrap.keyBlock", "header.keyBlock", "block.input")
                .connect("unwrap", "recovered.input").connect("header", "fields.input").process;
    }

    static ProcessDefinition pinBlock() {
        return new ProcessTemplates("PIN block")
                .block("pin", "CONSOLE_INPUT", "PIN", 40, 60, "value", "1234")
                .block("pan", "CONSOLE_INPUT", "PAN", 40, 240, "value", TEST_PAN)
                .block("encode", "PIN_BLOCK_ENCODE", "Encode PIN block", 270, 80, "format", "Format 0 (ISO-0)",
                        "padding", "DEFAULT")
                .block("decode", "PIN_BLOCK_DECODE", "Decode PIN block", 500, 160, "format", "Format 0 (ISO-0)")
                .block("block", "CONSOLE_OUTPUT", "PIN block", 500, 40)
                .block("recovered", "CONSOLE_OUTPUT", "Recovered PIN", 730, 177)
                .connect("pin", "encode.pin")
                .connect("pan", "encode.pan", "decode.pan")
                .connect("encode", "block.input", "decode.pinBlock")
                .connect("decode", "recovered.input").process;
    }

    static ProcessDefinition cvv() {
        String[] card = {"expiry", "3012", "serviceCode", "101"};
        return new ProcessTemplates("Card CVV")
                .block("cvkA", "RANDOM_BYTES", "CVK A", 40, 200, "length", "8")
                .block("cvkB", "RANDOM_BYTES", "CVK B", 40, 300, "length", "8")
                .block("pan", "CONSOLE_INPUT", "PAN", 40, 400, "value", TEST_PAN)
                .block("generate", "CVV_GENERATE", "Generate CVV", 270, 20, card)
                .block("verify", "CVV_VERIFY", "Verify CVV", 500, 240, card)
                .block("cvv", "CONSOLE_OUTPUT", "CVV", 500, 60)
                .block("result", "CONSOLE_OUTPUT", "Check result", 730, 289)
                .connect("cvkA", "generate.cvkA", "verify.cvkA")
                .connect("cvkB", "generate.cvkB", "verify.cvkB")
                .connect("pan", "generate.pan", "verify.pan")
                .connect("generate", "cvv.input", "verify.inputCvv")
                .connect("verify", "result.input").process;
    }

    static List<ProcessDefinition> all() {
        return List.of(sha256(), fileDigest(), base64(), aesGcm(), aesCmac(), signAndVerify(), tr31(), pinBlock(), cvv());
    }

    private ProcessTemplates block(String id, String type, String label, double x, double y, String... settings) {
        ProcessDefinition.Node node = new ProcessDefinition.Node(id, type, UiText.localize(label), x, y);
        for (int i = 0; i < settings.length; i += 2) node.configuration.put(settings[i], settings[i + 1]);
        process.nodes.add(node);
        return this;
    }

    /** From a block to the inputs that take what comes out of it, each written «block.input». */
    private ProcessTemplates connect(String from, String... inputs) {
        for (String input : inputs) {
            int dot = input.indexOf('.');
            process.connections.add(new ProcessDefinition.Connection(from, input.substring(0, dot), input.substring(dot + 1)));
        }
        return this;
    }
}
