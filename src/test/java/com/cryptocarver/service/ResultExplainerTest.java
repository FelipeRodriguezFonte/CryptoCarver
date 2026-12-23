package com.cryptocarver.service;

import com.cryptocarver.crypto.CheckDigitCalculator;
import com.cryptocarver.crypto.HashOperations;
import com.cryptocarver.crypto.KeyOperations;
import com.cryptocarver.crypto.MACOperations;
import com.cryptocarver.crypto.PaymentOperations;
import com.cryptocarver.crypto.PinBlockFormat;
import com.cryptocarver.crypto.SignatureOperations;
import com.cryptocarver.crypto.SymmetricCipher;
import com.cryptocarver.model.OperationResult;
import com.cryptocarver.service.ResultExplainer.Explanation;
import com.cryptocarver.service.ResultExplainer.NotExplainable;
import com.cryptocarver.service.ResultExplainer.Row;
import com.cryptocarver.service.ResultExplainer.Step;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Security;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every explanation has to arrive at what the operation itself gave, for any data. */
class ResultExplainerTest {
    private static final HexFormat HEX = HexFormat.of().withUpperCase();
    private static final int[] LENGTHS = {1, 7, 8, 15, 16, 17, 32, 55, 56, 63, 64, 65, 111, 112, 128, 200};
    private final Random random = new Random(5);

    @BeforeAll
    static void provider() {
        if (Security.getProvider("BC") == null) Security.addProvider(new BouncyCastleProvider());
    }

    @Test
    void everyHashIsExplainedWhateverTheSizeOfTheMessage() throws Exception {
        for (String algorithm : HashOperations.SUPPORTED_ALGORITHMS) {
            for (int length : LENGTHS) {
                byte[] message = bytes(length);
                byte[] digest = HashOperations.calculateHash(message, algorithm);
                Explanation told = explain(OperationResult.forOperation("Hashing: " + algorithm).input(message).output(digest)
                        .detail("Algorithm", algorithm).build(), Map.of());
                assertEquals(HEX.formatHex(digest), value(told, "hash.result", "hash"), algorithm + " " + length);
                assertFalse(told.secret());
            }
        }
    }

    /** The published example of SHA-256 for "abc" (FIPS 180-4), with its initial value. */
    @Test
    void theBlocksOfSha256StartFromThePublishedValue() throws Exception {
        byte[] message = "abc".getBytes(StandardCharsets.US_ASCII);
        Explanation told = explain(OperationResult.forOperation("Hashing: SHA-256").input(message)
                .output(HashOperations.calculateHash(message, "SHA-256")).detail("Algorithm", "SHA-256").build(), Map.of());
        assertEquals("6A09E667BB67AE853C6EF372A54FF53A510E527F9B05688C1F83D9AB5BE0CD19", value(told, "hash.blocks", "start"));
        assertEquals("BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD", value(told, "hash.blocks", "afterBlock"));
        assertTrue(value(told, "hash.padding", "lastBlock").startsWith("61626380") && value(told, "hash.padding", "lastBlock").endsWith("18"));
    }

    @Test
    void everyBlockCipherModeIsExplainedInBothDirections() throws Exception {
        Map<String, Integer> keys = Map.of("DES", 8, "3DES (Triple DES)", 24, "AES-128", 16, "AES-192", 24, "AES-256", 32);
        for (Map.Entry<String, Integer> entry : keys.entrySet()) {
            String algorithm = entry.getKey();
            boolean aes = algorithm.startsWith("AES");
            for (String mode : List.of("ECB", "CBC", "CTR", "CFB", "OFB", "GCM")) {
                if (mode.equals("GCM") && !aes) continue;
                boolean fills = mode.equals("ECB") || mode.equals("CBC");
                for (String padding : fills ? List.of("PKCS5Padding", "PKCS7Padding", "ISO10126Padding", "ISO7816-4Padding") : List.of("NoPadding")) {
                    for (int length : LENGTHS) {
                        byte[] key = bytes(entry.getValue());
                        byte[] iv = mode.equals("ECB") ? null : bytes(mode.equals("GCM") ? 12 : aes ? 16 : 8);
                        byte[] aad = mode.equals("GCM") && length % 2 == 0 ? bytes(length) : null;
                        byte[] plain = bytes(length);
                        byte[] secret = SymmetricCipher.encrypt(plain, key, algorithm, mode, padding, iv, aad);
                        Map<String, String> fields = Map.of("symmetricKeyField", HEX.formatHex(key),
                                "ivField", iv == null ? "" : HEX.formatHex(iv), "aadField", aad == null ? "" : HEX.formatHex(aad));
                        String what = algorithm + " " + mode + " " + padding + " " + length;
                        Explanation there = explain(cipher("Symmetric Encrypt", algorithm, mode, padding, plain, secret), fields, what);
                        Explanation back = explain(cipher("Symmetric Decrypt", algorithm, mode, padding, secret, plain), fields, what);
                        assertTrue(there.secret() && back.secret());
                        assertEquals(start(plain), start(value(back, "result", "result")), what);
                        // The tag of GCM is shown apart, in its own field.
                        byte[] shown = Arrays.copyOf(secret, mode.equals("GCM") ? length : secret.length);
                        assertEquals(start(shown), start(value(there, "result", "result")), what);
                    }
                }
            }
        }
    }

    @Test
    void theTagOfGcmMayComeInItsOwnField() throws Exception {
        byte[] key = bytes(16);
        byte[] iv = bytes(12);
        byte[] plain = bytes(40);
        byte[] sealed = SymmetricCipher.encrypt(plain, key, "AES-128", "GCM", "NoPadding", iv, "cabecera".getBytes(StandardCharsets.US_ASCII));
        String tag = HEX.formatHex(sealed, 40, 56);
        OperationResult result = cipher("Symmetric Decrypt", "AES-128", "GCM", "NoPadding", Arrays.copyOf(sealed, 40), plain);
        Explanation told = explain(result, Map.of("symmetricKeyField", HEX.formatHex(key), "ivField", HEX.formatHex(iv),
                "aadField", "cabecera", "gcmTagField", tag));
        assertEquals(tag, value(told, "cipher.gcm.tag", "tag"));
    }

    @Test
    void ecbShowsTheRepetitionOnlyWhenThereIsOne() throws Exception {
        byte[] key = bytes(16);
        for (boolean same : new boolean[] {true, false}) {
            byte[] plain = same ? new byte[48] : bytes(48);
            byte[] secret = SymmetricCipher.encrypt(plain, key, "AES-128", "ECB", "PKCS7Padding", null);
            Explanation told = explain(cipher("Symmetric Encrypt", "AES-128", "ECB", "PKCS7Padding", plain, secret),
                    Map.of("symmetricKeyField", HEX.formatHex(key)));
            assertEquals(same, told.steps().stream().anyMatch(step -> step.id().equals("cipher.ecb.repeated")));
        }
    }

    @Test
    void everyHmacAndCmacIsExplained() throws Exception {
        for (String algorithm : List.of("HMAC-SHA1", "HMAC-SHA256", "HMAC-SHA384", "HMAC-SHA512", "CMAC-AES", "CMAC-3DES")) {
            assertTrue(List.of(MACOperations.SUPPORTED_ALGORITHMS).contains(algorithm), algorithm);
            int[] sizes = algorithm.startsWith("HMAC") ? new int[] {16, 64, 128, 150} : algorithm.endsWith("AES") ? new int[] {16, 24, 32} : new int[] {16, 24};
            for (int size : sizes) {
                for (int length : LENGTHS) {
                    byte[] key = bytes(size);
                    byte[] data = bytes(length);
                    byte[] mac = MACOperations.generate(data, key, algorithm);
                    for (byte[] shown : List.of(mac, Arrays.copyOf(mac, 4))) {
                        Explanation told = explain(OperationResult.forOperation("MAC Generated").input(data).output(shown)
                                        .detail("Algorithm", algorithm).detail("Key Source", "Manual Input").build(),
                                Map.of("authMacKeyField", HEX.formatHex(key)), algorithm + " " + size + " " + length);
                        assertEquals(shown.length < mac.length, told.steps().get(told.steps().size() - 1).id().equals("mac.truncated"));
                    }
                }
            }
        }
    }

    @Test
    void rsaAndEcdsaSignaturesAreExplainedWithEitherKey() throws Exception {
        KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA", "BC");
        rsa.initialize(2048);
        KeyPair rsaPair = rsa.generateKeyPair();
        for (String algorithm : List.of("RSA-SHA1-PKCS1", "RSA-SHA256-PKCS1", "RSA-SHA384-PKCS1", "RSA-SHA512-PKCS1")) signature(rsaPair, algorithm);
        for (String curve : List.of("secp256r1", "secp384r1", "secp521r1", "secp256k1")) {
            KeyPairGenerator ec = KeyPairGenerator.getInstance("EC", "BC");
            ec.initialize(new ECGenParameterSpec(curve));
            KeyPair pair = ec.generateKeyPair();
            for (String algorithm : List.of("ECDSA-SHA256", "ECDSA-SHA384", "ECDSA-SHA512")) signature(pair, algorithm);
        }
    }

    private void signature(KeyPair pair, String algorithm) throws Exception {
        byte[] data = bytes(33);
        byte[] signature = SignatureOperations.sign(data, pair.getPrivate(), algorithm);
        Explanation signed = explain(OperationResult.forOperation("Data Signed").input(data).output(signature)
                .detail("Algorithm", algorithm).build(), Map.of("signaturePrivateKeyArea", pem("PRIVATE KEY", pair.getPrivate())), algorithm);
        assertEquals("sign.valid", last(signed));
        assertTrue(signed.secret());
        Map<String, String> open = Map.of("signaturePublicKeyArea", pem("PUBLIC KEY", pair.getPublic()));
        for (boolean valid : new boolean[] {true, false}) {
            byte[] seen = data.clone();
            if (!valid) seen[0] ^= 1;
            Explanation verified = explain(OperationResult.forOperation("Signature Verified").input(seen).output(signature)
                    .detail("Algorithm", algorithm).detail("Result", valid ? "VALID" : "INVALID").build(), open, algorithm);
            assertEquals(valid ? "sign.valid" : "sign.invalid", last(verified));
            assertFalse(verified.secret());
        }
    }

    @Test
    void keyCheckValuesAreThoseOfTheReport() throws Exception {
        for (int size : new int[] {8, 16, 24, 32}) {
            byte[] key = bytes(size);
            String report = "";
            if (size < 32) report += "KCV (VISA): " + HEX.formatHex(KeyOperations.calculateKCV_VISA(key)) + "\n";
            if (size > 8) report += "KCV (AES): " + HEX.formatHex(KeyOperations.calculateKCV_AES(key));
            Explanation told = explain(OperationResult.forOperation("Validate Symmetric Key").input(key)
                    .output(report.getBytes(StandardCharsets.UTF_8)).build(), Map.of());
            assertEquals(size == 16 || size == 24 ? 3 : 2, told.steps().size());
        }
    }

    @Test
    void everyKindOfCvvIsExplained() throws Exception {
        for (int round = 0; round < 300; round++) {
            String a = HEX.formatHex(bytes(8));
            String b = HEX.formatHex(bytes(8));
            String pan = number(13 + round % 7);
            for (String type : List.of("CVV (Magnetic Stripe)", "CVV2 (Card Printed)", "iCVV (Chip)")) {
                String service = type.startsWith("iCVV") ? "999" : type.startsWith("CVV2") ? "000" : "201";
                String cvv = PaymentOperations.generateCVV(a, b, pan, "2812", service);
                Explanation told = explain(OperationResult.forOperation("Generate CVV").output(cvv.getBytes(StandardCharsets.UTF_8))
                                .detail("Type", type).detail("Expiry", "2812").detail("Service Code", "201").build(),
                        Map.of("cvkAField", a, "cvkBField", b, "panFieldCvv", pan), type + " " + pan);
                assertEquals(cvv, value(told, "cvv.digits", "cvv"));
            }
        }
    }

    @Test
    void thePinBlocksOfEightBytesAreExplainedBothWays() throws Exception {
        int explained = 0;
        for (PinBlockFormat format : PinBlockFormat.values()) {
            for (int length = 4; length <= 12; length++) {
                String pin = number(length);
                String pan = number(16);
                OperationResult probe = OperationResult.forOperation("Encode PIN Block").output(new byte[8]).detail("Format", format.displayName()).build();
                if (!ResultExplainer.supports(probe)) continue;
                String block;
                try {
                    block = PaymentOperations.encodePinBlock(pin, pan, format.displayName());
                } catch (Exception notForThisLength) {
                    continue;
                }
                explained++;
                byte[] bytes = HEX.parseHex(block);
                explain(OperationResult.forOperation("Encode PIN Block").output(bytes).detail("Format", format.displayName()).build(),
                        Map.of("pinField", pin, "panFieldEncode", pan), format + " " + pin);
                explain(OperationResult.forOperation("Decode PIN Block").input(bytes).output(pin.getBytes(StandardCharsets.UTF_8))
                        .detail("Format", format.displayName()).build(), Map.of("panFieldDecode", pan), format + " " + pin);
            }
        }
        assertTrue(explained >= 36, "explained " + explained);
    }

    @Test
    void luhnIsExplainedWhenCalculatingAndWhenChecking() throws Exception {
        String luhn = "Luhn (Mod 10)";
        for (int length = 1; length < 20; length++) {
            String digits = number(length);
            int check = CheckDigitCalculator.calculateCheckDigit(digits, luhn);
            explain(OperationResult.forOperation("Check Digits").input(ascii(digits)).output(ascii(digits + check)).detail("Algorithm", luhn)
                    .detail("Mode", "Calculate").detail("Check Digit", String.valueOf(check)).build(), Map.of());
            for (int last = 0; last < 10; last++) {
                Explanation told = explain(OperationResult.forOperation("Check Digits").input(ascii(digits + last)).output(ascii("x"))
                        .detail("Algorithm", luhn).detail("Mode", "Validate").detail("Result", last == check ? "VALID" : "INVALID").build(), Map.of());
                assertEquals(last == check ? "luhn.valid" : "luhn.invalid", last(told));
            }
        }
    }

    @Test
    void theLettersOfBase64AreThoseOfTheResult() throws Exception {
        for (int length = 1; length <= 9; length++) {
            byte[] data = bytes(length);
            for (String format : List.of("Base64", "Base64URL")) {
                Explanation told = explain(OperationResult.forOperation("Manual Conversion").input(data).output(data)
                        .detail("Input Format", "Hexadecimal").detail("Output Format", format).build(), Map.of());
                String expected = (format.equals("Base64") ? Base64.getEncoder() : Base64.getUrlEncoder().withoutPadding()).encodeToString(data);
                StringBuilder letters = new StringBuilder();
                for (Step step : told.steps()) {
                    if (!step.id().equals("conversion.base64")) continue;
                    for (Row row : step.rows()) for (String group : row.value().split("   ")) letters.append(group.charAt(group.length() - 1));
                }
                assertEquals(expected.replace("=", ""), letters.toString());
            }
        }
    }

    /** Somebody changes the key after encrypting: telling the steps with the new one would be false. */
    @Test
    void nothingIsToldWhenTheFieldsNoLongerBelongToTheResult() throws Exception {
        byte[] key = bytes(16);
        byte[] plain = bytes(20);
        byte[] secret = SymmetricCipher.encrypt(plain, key, "AES-128", "ECB", "PKCS7Padding", null);
        OperationResult result = cipher("Symmetric Encrypt", "AES-128", "ECB", "PKCS7Padding", plain, secret);
        assertEquals("explain.reason.key", reason(result, Map.of()));
        for (String other : List.of(HEX.formatHex(bytes(16)), HEX.formatHex(bytes(5)), "no es hexadecimal")) {
            assertEquals("explain.reason.changed", reason(result, Map.of("symmetricKeyField", other)));
        }
        byte[] mac = MACOperations.generate(plain, key, "CMAC-AES");
        assertEquals("explain.reason.key", reason(OperationResult.forOperation("MAC Generated").input(plain).output(mac)
                .detail("Algorithm", "CMAC-AES").detail("Key Source", "Simulated HSM").build(), Map.of("authMacKeyField", HEX.formatHex(key))));
        assertEquals("explain.reason.none", reason(OperationResult.forOperation("Otra cosa").output(plain).build(), Map.of()));
    }

    // ---- Helpers -----------------------------------------------------------------------------

    private static String reason(OperationResult result, Map<String, String> fields) {
        return assertThrows(NotExplainable.class, () -> ResultExplainer.explain(result, fields::get)).getMessage();
    }

    private static Explanation explain(OperationResult result, Map<String, String> fields) throws Exception {
        return explain(result, fields, result.getOperation());
    }

    /** Explains it, and checks that every sentence exists in both languages with its values in place. */
    private static Explanation explain(OperationResult result, Map<String, String> fields, String what) throws Exception {
        assertTrue(ResultExplainer.supports(result), what);
        Explanation told;
        try {
            told = ResultExplainer.explain(result, fields::get);
        } catch (NotExplainable reason) {
            throw new AssertionError(what + ": " + reason.getMessage(), reason);
        }
        TreeSet<String> missing = new TreeSet<>();
        for (Step step : told.steps()) {
            for (String key : List.of("explain." + step.id(), "explain." + step.id() + ".text")) text(key, step.arguments().toArray(), missing);
            for (Row row : step.rows()) if (row.label().key() != null) text(row.label().key(), row.label().arguments().toArray(), missing);
        }
        assertEquals(new TreeSet<>(), missing);
        return told;
    }

    private static void text(String key, Object[] arguments, TreeSet<String> missing) {
        String text = I18nService.getInstance().text(key, arguments);
        if (text.equals(key) || text.matches(".*\\{\\d}.*")) missing.add(key);
    }

    private static OperationResult cipher(String operation, String algorithm, String mode, String padding, byte[] input, byte[] output) {
        return OperationResult.forOperation(operation).input(input).output(output).detail("Algorithm", algorithm)
                .detail("Mode", mode).detail("Padding", padding).build();
    }

    private static String last(Explanation told) {
        return told.steps().get(told.steps().size() - 1).id();
    }

    /** The last value with that label in that step, without spaces. */
    private static String value(Explanation told, String step, String label) {
        String found = null;
        for (Step one : told.steps()) {
            if (!one.id().equals(step)) continue;
            for (Row row : one.rows()) if (("explain.row." + label).equals(row.label().key())) found = row.value();
        }
        assertTrue(found != null, step + " has no " + label);
        return found.replaceAll("\\s", "");
    }

    private static String start(byte[] bytes) {
        return start(HEX.formatHex(bytes));
    }

    private static String start(String hex) {
        return hex.replaceAll("….*", "").substring(0, Math.min(hex.replaceAll("….*", "").length(), 64));
    }

    private static String pem(String type, Key key) {
        return "-----BEGIN " + type + "-----\n" + Base64.getMimeEncoder().encodeToString(key.getEncoded()) + "\n-----END " + type + "-----\n";
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    private byte[] bytes(int length) {
        byte[] bytes = new byte[length];
        random.nextBytes(bytes);
        return bytes;
    }

    private String number(int length) {
        StringBuilder digits = new StringBuilder();
        for (int index = 0; index < length; index++) digits.append(random.nextInt(10));
        return digits.toString();
    }
}
