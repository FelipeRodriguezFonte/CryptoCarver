package com.cryptocarver.service;

import com.cryptocarver.crypto.HashOperations;
import com.cryptocarver.crypto.KeyOperations;
import com.cryptocarver.crypto.PinBlockFormat;
import com.cryptocarver.crypto.SharedMaterialParser;
import com.cryptocarver.crypto.SymmetricCipher;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.OperationResult;
import com.cryptocarver.model.ResultPresentationPolicy;
import com.cryptocarver.service.InputRecognizer.Words;
import org.bouncycastle.asn1.ASN1Integer;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.ASN1Sequence;
import org.bouncycastle.asn1.DERNull;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.oiw.OIWObjectIdentifiers;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x509.DigestInfo;
import org.bouncycastle.crypto.digests.EncodableDigest;
import org.bouncycastle.crypto.digests.SHA1Digest;
import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.crypto.digests.SHA384Digest;
import org.bouncycastle.crypto.digests.SHA512Digest;
import org.bouncycastle.jce.interfaces.ECPrivateKey;
import org.bouncycastle.jce.interfaces.ECPublicKey;
import org.bouncycastle.jce.spec.ECParameterSpec;
import org.bouncycastle.math.ec.ECAlgorithms;
import org.bouncycastle.math.ec.ECPoint;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.MessageDigest;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Tells step by step how a result came out, with the user's own data.
 *
 * <p>Every step is calculated again here, one by one, and the last one has to give the result that
 * is on screen. When it does not, because a field changed since, nothing is told: an explanation
 * of something else would be worse than none.</p>
 *
 * <p>The data come from the result. Only keys and initialisation vectors, which a result does not
 * carry, are read from the fields of the operation, by fx:id.</p>
 */
public final class ResultExplainer {
    /** {@code label} is a message key or literal content; {@code value} is always literal. */
    public record Row(Words label, String value) { }

    /** The title is the message {@code explain.<id>}, and the text {@code explain.<id>.text}. */
    public record Step(String id, List<Object> arguments, List<Row> rows) { }

    /** {@code secret} when some step shows a key, a PIN or something that comes from them. */
    public record Explanation(List<Step> steps, boolean secret) { }

    /** It cannot be told; the message is a key to translate. */
    public static final class NotExplainable extends Exception {
        private static final long serialVersionUID = 1L;
        NotExplainable(String key) { super(key); }
    }

    private static final int SHOWN_BLOCKS = 3;
    private static final int SHOWN_BYTES = 64;

    private final OperationResult result;
    private final Function<String, String> fields;
    private final List<Step> steps = new ArrayList<>();

    private ResultExplainer(OperationResult result, Function<String, String> fields) {
        this.result = result;
        this.fields = fields;
    }

    public static boolean supports(OperationResult result) {
        if (result == null || result.getOutput() == null) return false;
        String algorithm = detail(result, "Algorithm");
        return switch (family(result.getOperation())) {
            case "Hashing" -> result.getInput() != null && HashOperations.isSupported(algorithm);
            case "Manual Conversion" -> result.getOutput().length > 0;
            case "Symmetric Encrypt", "Symmetric Decrypt" -> !SymmetricCipher.isStreamCipher(algorithm)
                    && List.of("ECB", "CBC", "CTR", "CFB", "OFB", "GCM").contains(detail(result, "Mode"));
            case "MAC Generated" -> algorithm.startsWith("HMAC-") || algorithm.startsWith("CMAC-");
            case "Data Signed", "Signature Verified" -> algorithm.endsWith("-PKCS1") || algorithm.startsWith("ECDSA-");
            case "Validate Symmetric Key" -> true;
            case "Generate CVV" -> !detail(result, "Type").contains("dCVV");
            case "Encode PIN Block", "Decode PIN Block" -> isoPinBlock(detail(result, "Format")) >= 0;
            case "Check Digits" -> algorithm.contains("Luhn");
            default -> false;
        };
    }

    /** {@code fields} gives the text of a field or the choice of a selector, or null. */
    public static Explanation explain(OperationResult result, Function<String, String> fields) throws NotExplainable {
        if (!supports(result)) throw new NotExplainable("explain.reason.none");
        ResultExplainer explainer = new ResultExplainer(result, fields);
        String family = family(result.getOperation());
        try {
            switch (family) {
                case "Hashing" -> explainer.hash();
                case "Manual Conversion" -> explainer.conversion();
                case "Symmetric Encrypt" -> explainer.cipher(true);
                case "Symmetric Decrypt" -> explainer.cipher(false);
                case "MAC Generated" -> explainer.mac();
                case "Data Signed" -> explainer.signature(true);
                case "Signature Verified" -> explainer.signature(false);
                case "Validate Symmetric Key" -> explainer.keyCheckValue();
                case "Generate CVV" -> explainer.cvv();
                case "Encode PIN Block" -> explainer.pinBlock(true);
                case "Decode PIN Block" -> explainer.pinBlock(false);
                default -> explainer.luhn();
            }
        } catch (NotExplainable known) {
            throw known;
        } catch (Exception fieldsDoNotFit) {
            // A key or a vector that cannot even be used is not the one that gave this result.
            throw new NotExplainable("explain.reason.changed");
        }
        boolean open = List.of("Hashing", "Manual Conversion", "Check Digits", "Signature Verified").contains(family);
        return new Explanation(List.copyOf(explainer.steps), !open);
    }

    // ---- Bytes and encodings -----------------------------------------------------------------

    private void conversion() {
        byte[] data = result.getOutput();
        String output = detail(result, "Output Format");
        List<Row> read = new ArrayList<>();
        read.add(row("bytes", hex(data)));
        if (ResultPresentationPolicy.isPrintableUtf8(data)) {
            read.add(row("text", shorten(new String(data, StandardCharsets.UTF_8))));
        }
        add("conversion.bytes", List.of(detail(result, "Input Format"), String.valueOf(data.length)), read);
        List<Row> bits = new ArrayList<>();
        for (int index = 0; index < Math.min(data.length, 6); index++) {
            bits.add(literal(String.format("%02X", data[index]), bits(data[index]) + "  =  " + (data[index] & 0xFF)));
        }
        add("conversion.bits", List.of(), bits);
        if (output.equals("Base64") || output.equals("Base64URL")) base64(data, output);
        else if (output.equals("Hexadecimal")) {
            List<Row> digits = new ArrayList<>();
            for (int index = 0; index < Math.min(data.length, 4); index++) {
                String pair = bits(data[index]);
                digits.add(literal(pair.substring(0, 4) + " " + pair.substring(4), String.format("%02X", data[index])));
            }
            add("conversion.hex", List.of(String.valueOf(data.length), String.valueOf(data.length * 2)), digits);
        }
    }

    private void base64(byte[] data, String format) {
        boolean url = format.equals("Base64URL");
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789" + (url ? "-_" : "+/");
        List<Row> groups = new ArrayList<>();
        int last = (data.length - 1) / 3;
        for (int group = 0; group <= last; group++) {
            if (group >= 2 && group != last) continue;
            byte[] part = Arrays.copyOfRange(data, group * 3, Math.min(data.length, group * 3 + 3));
            StringBuilder all = new StringBuilder();
            for (byte value : part) all.append(bits(value));
            StringBuilder letters = new StringBuilder();
            for (int at = 0; at < all.length(); at += 6) {
                String six = all.substring(at, Math.min(all.length(), at + 6));
                int value = Integer.parseInt((six + "00000").substring(0, 6), 2);
                letters.append(letters.isEmpty() ? "" : "   ").append(six)
                        .append(six.length() < 6 ? "+" + "0".repeat(6 - six.length()) : "").append(" → ").append(value).append(" → ")
                        .append(alphabet.charAt(value));
            }
            groups.add(literal(spaced(part), letters.toString()));
        }
        add("conversion.base64", List.of(), groups);
        int missing = (3 - data.length % 3) % 3;
        String encoded = (url ? Base64.getUrlEncoder().withoutPadding() : Base64.getEncoder()).encodeToString(data);
        add(missing == 0 ? "conversion.base64.whole" : url ? "conversion.base64.url" : "conversion.base64.padding",
                List.of(String.valueOf(data.length % 3), String.valueOf(missing)), List.of(row("result", shorten(encoded))));
    }

    // ---- Hash --------------------------------------------------------------------------------

    private void hash() throws Exception {
        String algorithm = detail(result, "Algorithm");
        byte[] message = result.getInput();
        byte[] digest = result.getOutput();
        add("hash.message", List.of(String.valueOf(message.length), String.valueOf(message.length * 8L)),
                List.of(row("bytes", hex(message))));
        int block = switch (algorithm) {
            case "MD5", "SHA-1", "SHA-224", "SHA-256" -> 64;
            case "SHA-384", "SHA-512" -> 128;
            default -> 0;
        };
        if (block > 0) {
            byte[] padded = padHash(message, block, algorithm.equals("MD5"));
            byte[] end = Arrays.copyOfRange(padded, padded.length - block, padded.length);
            add("hash.padding", List.of(String.valueOf(block), String.valueOf(padded.length / block),
                    String.valueOf(message.length * 8L)), List.of(row("lastBlock", spacedLines(end))));
            List<byte[]> states = states(padded, algorithm, block);
            if (states != null) {
                List<Row> rows = new ArrayList<>();
                rows.add(row("start", hex(states.get(0))));
                for (int index = 1; index < states.size(); index++) {
                    if (index > SHOWN_BLOCKS && index != states.size() - 1) continue;
                    rows.add(row("afterBlock", hex(states.get(index)), String.valueOf(index)));
                }
                require(Arrays.equals(states.get(states.size() - 1), digest));
                add("hash.blocks", List.of(algorithm), rows);
            }
        }
        require(Arrays.equals(digest, HashOperations.calculateHash(message, algorithm, digest.length)));
        add("hash.result", List.of(algorithm, String.valueOf(digest.length), String.valueOf(digest.length * 8)),
                List.of(row("hash", hex(digest))));
        if (message.length == 0) return;
        byte[] changed = message.clone();
        changed[changed.length - 1] ^= 1;
        byte[] other = HashOperations.calculateHash(changed, algorithm, digest.length);
        int different = 0;
        for (int index = 0; index < digest.length; index++) different += Integer.bitCount((digest[index] ^ other[index]) & 0xFF);
        add("hash.avalanche", List.of(String.valueOf(different), String.valueOf(digest.length * 8)),
                List.of(row("changed", hex(changed)), row("hash", hex(other))));
    }

    private static byte[] padHash(byte[] message, int block, boolean littleEndian) {
        int lengthBytes = block / 8;
        int total = ((message.length + 1 + lengthBytes + block - 1) / block) * block;
        byte[] padded = Arrays.copyOf(message, total);
        padded[message.length] = (byte) 0x80;
        long bits = message.length * 8L;
        for (int index = 0; index < 8; index++) {
            padded[littleEndian ? total - 8 + index : total - 1 - index] = (byte) (bits >>> (8 * index));
        }
        return padded;
    }

    /** The chaining value before the first block and after each one; the last is the digest itself. */
    private static List<byte[]> states(byte[] padded, String algorithm, int block) {
        org.bouncycastle.crypto.Digest engine = switch (algorithm) {
            case "SHA-1" -> new SHA1Digest();
            case "SHA-256" -> new SHA256Digest();
            case "SHA-384" -> new SHA384Digest();
            case "SHA-512" -> new SHA512Digest();
            default -> null;
        };
        if (engine == null) return null;
        // The saved state starts with counters; the first word of the standard's initial value marks where H begins.
        String first = switch (algorithm) {
            case "SHA-1" -> "67452301";
            case "SHA-256" -> "6A09E667";
            case "SHA-384" -> "CBBB9D5DC1059ED8";
            default -> "6A09E667F3BCC908";
        };
        int offset = HexFormat.of().withUpperCase().formatHex(((EncodableDigest) engine).getEncodedState()).indexOf(first) / 2;
        List<byte[]> states = new ArrayList<>();
        for (int at = 0; at <= padded.length; at += block) {
            byte[] state = ((EncodableDigest) engine).getEncodedState();
            states.add(Arrays.copyOfRange(state, offset, offset + engine.getDigestSize()));
            if (at < padded.length) engine.update(padded, at, block);
        }
        return states;
    }

    // ---- Symmetric ciphers -------------------------------------------------------------------

    private void cipher(boolean encrypt) throws Exception {
        String algorithm = detail(result, "Algorithm");
        String mode = detail(result, "Mode");
        byte[] key = key("symmetricKeyField");
        byte[] plain = encrypt ? result.getInput() : result.getOutput();
        byte[] secret = encrypt ? result.getOutput() : result.getInput();
        add("cipher.key", List.of(algorithm, String.valueOf(key.length), String.valueOf(key.length * 8)),
                List.of(row("key", hex(key))));
        if (mode.equals("ECB") || mode.equals("CBC")) blocks(encrypt, algorithm, mode, key, plain, secret);
        else if (mode.equals("GCM")) galois(encrypt, algorithm, key, plain, secret);
        else keystream(encrypt, algorithm, mode, key, plain, secret);
    }

    private void blocks(boolean encrypt, String algorithm, String mode, byte[] key, byte[] plain, byte[] secret) throws Exception {
        int size = algorithm.startsWith("AES") ? 16 : 8;
        require(secret.length > 0 && secret.length % size == 0);
        byte[] previous = mode.equals("CBC") ? key("ivField") : new byte[size];
        require(previous.length == size);
        List<Row> rows = new ArrayList<>();
        if (mode.equals("CBC")) rows.add(row("iv", spaced(previous)));
        byte[] padded = new byte[secret.length];
        int count = secret.length / size;
        for (int index = 0; index < count; index++) {
            byte[] c = Arrays.copyOfRange(secret, index * size, (index + 1) * size);
            byte[] inside = SymmetricCipher.decrypt(c, key, algorithm, "ECB", "NoPadding", null);
            byte[] p = xor(inside, previous);
            require(Arrays.equals(c, block(key, algorithm, xor(p, previous))));
            System.arraycopy(p, 0, padded, index * size, size);
            if (index < SHOWN_BLOCKS) {
                String number = String.valueOf(index + 1);
                if (encrypt) {
                    rows.add(row("plainBlock", spaced(p), number));
                    if (mode.equals("CBC")) rows.add(row("xored", spaced(inside), number));
                    rows.add(row("cipherBlock", spaced(c), number));
                } else {
                    rows.add(row("cipherBlock", spaced(c), number));
                    if (mode.equals("CBC")) rows.add(row("decrypted", spaced(inside), number));
                    rows.add(row("plainBlock", spaced(p), number));
                }
            }
            if (mode.equals("CBC")) previous = c;
        }
        require(padded.length >= plain.length && Arrays.equals(plain, Arrays.copyOf(padded, plain.length)));
        byte[] padding = Arrays.copyOfRange(padded, plain.length, padded.length);
        Step fill = padding.length == 0
                ? new Step("cipher.noPadding", List.of(String.valueOf(size)), List.of(row("bytes", hex(plain))))
                : new Step(encrypt ? "cipher.padding" : "cipher.unpadding", List.of(String.valueOf(size), String.valueOf(padding.length),
                        detail(result, "Padding")), List.of(row("message", hex(plain)), row("padding", spaced(padding))));
        if (encrypt) steps.add(fill);
        add("cipher." + mode.toLowerCase(Locale.ROOT) + (encrypt ? "" : ".back"), List.of(String.valueOf(count),
                String.valueOf(Math.min(count, SHOWN_BLOCKS))), rows);
        if (!encrypt) steps.add(fill);
        if (mode.equals("ECB")) repeated(secret, size);
        result(encrypt ? secret : plain);
    }

    /** The weakness of ECB, when these very data show it. */
    private void repeated(byte[] secret, int size) {
        List<String> seen = new ArrayList<>();
        for (int at = 0; at < secret.length; at += size) {
            String block = spaced(Arrays.copyOfRange(secret, at, at + size));
            if (seen.contains(block)) {
                add("cipher.ecb.repeated", List.of(String.valueOf(seen.indexOf(block) + 1), String.valueOf(seen.size() + 1)),
                        List.of(row("repeated", block)));
                return;
            }
            seen.add(block);
        }
    }

    private void keystream(boolean encrypt, String algorithm, String mode, byte[] key, byte[] plain, byte[] secret) throws Exception {
        int size = algorithm.startsWith("AES") ? 16 : 8;
        byte[] iv = key("ivField");
        byte[] register = Arrays.copyOf(iv, size);
        List<Row> rows = new ArrayList<>();
        rows.add(row("iv", spaced(iv)));
        require(plain.length == secret.length);
        int count = (plain.length + size - 1) / size;
        for (int index = 0; index < count; index++) {
            byte[] stream = block(key, algorithm, register);
            byte[] p = Arrays.copyOfRange(plain, index * size, Math.min(plain.length, (index + 1) * size));
            byte[] c = Arrays.copyOfRange(secret, index * size, Math.min(plain.length, (index + 1) * size));
            require(Arrays.equals(c, xor(p, stream)));
            if (index < SHOWN_BLOCKS) stream(rows, encrypt, String.valueOf(index + 1), register, stream, p, c);
            register = switch (mode) {
                case "CTR" -> increment(register, size);
                case "OFB" -> stream;
                default -> Arrays.copyOf(c, size);
            };
        }
        add("cipher." + mode.toLowerCase(Locale.ROOT), List.of(String.valueOf(count), String.valueOf(Math.min(count, SHOWN_BLOCKS))), rows);
        result(encrypt ? secret : plain);
    }

    private static void stream(List<Row> rows, boolean encrypt, String number, byte[] register, byte[] stream, byte[] p, byte[] c) {
        rows.add(row("register", spaced(register), number));
        rows.add(row("keystream", spaced(stream), number));
        rows.add(row(encrypt ? "plainBlock" : "cipherBlock", spaced(encrypt ? p : c), number));
        rows.add(row(encrypt ? "cipherBlock" : "plainBlock", spaced(encrypt ? c : p), number));
    }

    private void galois(boolean encrypt, String algorithm, byte[] key, byte[] plain, byte[] sealed) throws Exception {
        byte[] nonce = key("ivField");
        if (nonce.length != 12) throw new NotExplainable("explain.reason.nonce");
        byte[] secret = Arrays.copyOf(sealed, plain.length);
        byte[] h = block(key, algorithm, new byte[16]);
        byte[] first = Arrays.copyOf(nonce, 16);
        first[15] = 1;
        byte[] counter = first;
        List<Row> rows = new ArrayList<>();
        rows.add(row("nonce", spaced(nonce)));
        int count = (plain.length + 15) / 16;
        for (int index = 0; index < count; index++) {
            counter = increment(counter, 4);
            byte[] stream = block(key, algorithm, counter);
            byte[] p = Arrays.copyOfRange(plain, index * 16, Math.min(plain.length, (index + 1) * 16));
            byte[] c = Arrays.copyOfRange(secret, index * 16, Math.min(plain.length, (index + 1) * 16));
            require(Arrays.equals(c, xor(p, stream)));
            if (index < SHOWN_BLOCKS) stream(rows, encrypt, String.valueOf(index + 1), counter, stream, p, c);
        }
        add("cipher.gcm", List.of(String.valueOf(count), String.valueOf(Math.min(count, SHOWN_BLOCKS))), rows);
        byte[] additional = additionalData();
        byte[] hash = ghash(h, additional, secret);
        byte[] mask = block(key, algorithm, first);
        byte[] tag = xor(hash, mask);
        byte[] given = sealed.length == plain.length + 16 ? Arrays.copyOfRange(sealed, plain.length, sealed.length)
                : hexOrNull(fields.apply("gcmTagField"));
        require(given != null && Arrays.equals(tag, given));
        List<Row> rest = new ArrayList<>();
        rest.add(row("gcmKey", spaced(h)));
        if (additional.length > 0) rest.add(row("aad", hex(additional)));
        rest.add(row("ghash", spaced(hash)));
        rest.add(row("mask", spaced(mask)));
        rest.add(row("tag", spaced(tag)));
        add("cipher.gcm.tag", List.of(), rest);
        result(encrypt ? secret : plain);
    }

    private byte[] additionalData() {
        String text = fields.apply("aadField");
        if (text == null || text.isBlank()) return new byte[0];
        byte[] bytes = hexOrNull(text);
        return bytes != null ? bytes : text.strip().getBytes(StandardCharsets.US_ASCII);
    }

    static byte[] ghash(byte[] h, byte[] additional, byte[] secret) {
        BigInteger key = new BigInteger(1, h);
        BigInteger state = BigInteger.ZERO;
        for (byte[] part : List.of(additional, secret)) {
            for (int at = 0; at < part.length; at += 16) {
                state = multiply(state.xor(new BigInteger(1, Arrays.copyOf(Arrays.copyOfRange(part, at, Math.min(part.length, at + 16)), 16))), key);
            }
        }
        BigInteger lengths = BigInteger.valueOf(additional.length * 8L).shiftLeft(64).or(BigInteger.valueOf(secret.length * 8L));
        return unsigned(multiply(state.xor(lengths), key), 16);
    }

    /** Product in GF(2^128) with the bit order of GCM: the first bit is the most significant. */
    private static BigInteger multiply(BigInteger x, BigInteger y) {
        BigInteger reduction = BigInteger.valueOf(0xE1).shiftLeft(120);
        BigInteger product = BigInteger.ZERO;
        BigInteger shifted = y;
        for (int bit = 127; bit >= 0; bit--) {
            if (x.testBit(bit)) product = product.xor(shifted);
            shifted = shifted.testBit(0) ? shifted.shiftRight(1).xor(reduction) : shifted.shiftRight(1);
        }
        return product;
    }

    // ---- MAC ---------------------------------------------------------------------------------

    private void mac() throws Exception {
        if (!"Manual Input".equals(detail(result, "Key Source"))) throw new NotExplainable("explain.reason.key");
        String algorithm = detail(result, "Algorithm");
        byte[] key = key("authMacKeyField");
        byte[] full = algorithm.startsWith("HMAC-") ? hmac(algorithm.substring(5), key) : cmac(algorithm.equals("CMAC-AES"), key);
        byte[] mac = result.getOutput();
        require(mac.length > 0 && mac.length <= full.length && Arrays.equals(mac, Arrays.copyOf(full, mac.length)));
        if (mac.length < full.length) {
            add("mac.truncated", List.of(String.valueOf(mac.length), String.valueOf(full.length)), List.of(row("mac", hex(mac))));
        }
    }

    private byte[] hmac(String hash, byte[] key) throws Exception {
        MessageDigest digest = MessageDigest.getInstance(hash.replace("SHA", "SHA-"));
        int block = digest.getDigestLength() > 32 ? 128 : 64;
        byte[] base = key.length > block ? digest.digest(key) : key;
        byte[] ready = Arrays.copyOf(base, block);
        add(key.length > block ? "hmac.longKey" : "hmac.key", List.of(String.valueOf(key.length), String.valueOf(block), hash),
                List.of(row("key", hex(key)), row("readyKey", hex(ready))));
        byte[] inner = xor(ready, filled(block, 0x36));
        digest.update(inner);
        byte[] first = digest.digest(result.getInput());
        add("hmac.inner", List.of(hash), List.of(row("ipad", hex(inner)), row("message", hex(result.getInput())), row("innerHash", hex(first))));
        byte[] outer = xor(ready, filled(block, 0x5C));
        digest.update(outer);
        byte[] mac = digest.digest(first);
        add("hmac.outer", List.of(hash), List.of(row("opad", hex(outer)), row("innerHash", hex(first)), row("mac", hex(mac))));
        return mac;
    }

    private byte[] cmac(boolean aes, byte[] key) throws Exception {
        String algorithm = aes ? "AES-" + key.length * 8 : "3DES (Triple DES)";
        int size = aes ? 16 : 8;
        byte[] l = block(key, algorithm, new byte[size]);
        byte[] k1 = doubled(l);
        byte[] k2 = doubled(k1);
        add("cmac.subkeys", List.of(), List.of(row("key", hex(key)), row("cmacL", spaced(l)), row("k1", spaced(k1)), row("k2", spaced(k2))));
        byte[] message = result.getInput();
        int count = Math.max(1, (message.length + size - 1) / size);
        boolean whole = message.length > 0 && message.length % size == 0;
        byte[] end = Arrays.copyOf(Arrays.copyOfRange(message, (count - 1) * size, message.length), size);
        if (!whole) end[message.length - (count - 1) * size] = (byte) 0x80;
        byte[] last = xor(end, whole ? k1 : k2);
        add(whole ? "cmac.whole" : "cmac.padded", List.of(String.valueOf(size)), List.of(row("lastBlock", spaced(end)), row("mixed", spaced(last))));
        byte[] state = new byte[size];
        List<Row> rows = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            byte[] part = index == count - 1 ? last : Arrays.copyOfRange(message, index * size, (index + 1) * size);
            state = block(key, algorithm, xor(state, part));
            if (index < SHOWN_BLOCKS || index == count - 1) rows.add(row("afterBlock", spaced(state), String.valueOf(index + 1)));
        }
        add("cmac.chain", List.of(String.valueOf(count)), rows);
        return state;
    }

    private static byte[] doubled(byte[] block) {
        BigInteger value = new BigInteger(1, block).shiftLeft(1);
        int bits = block.length * 8;
        if (value.testBit(bits)) value = value.clearBit(bits).xor(BigInteger.valueOf(block.length == 16 ? 0x87 : 0x1B));
        return unsigned(value, block.length);
    }

    // ---- Signatures --------------------------------------------------------------------------

    private void signature(boolean signing) throws Exception {
        String algorithm = detail(result, "Algorithm");
        String hash = algorithm.replaceAll(".*SHA(\\d+).*", "SHA-$1");
        byte[] digest = MessageDigest.getInstance(hash).digest(result.getInput());
        add("sign.hash", List.of(hash), List.of(row("message", hex(result.getInput())), row("hash", hex(digest))));
        String field = signing ? "signaturePrivateKeyArea" : "signaturePublicKeyArea";
        String pem = fields.apply(field);
        if (pem == null || pem.isBlank()) throw new NotExplainable("explain.reason.key");
        Key key = signing ? SharedMaterialParser.parsePrivateKeyPem(pem.strip()) : SharedMaterialParser.parsePublicKeyPem(pem.strip());
        boolean valid = algorithm.startsWith("RSA") ? rsa(key, hash, digest) : ecdsa(key, digest);
        require(valid == (signing || "VALID".equals(detail(result, "Result"))));
        add(valid ? "sign.valid" : "sign.invalid", List.of(), List.of());
    }

    private boolean rsa(Key key, String hash, byte[] digest) throws Exception {
        BigInteger modulus;
        BigInteger exponent;
        if (key instanceof RSAPrivateCrtKey pair) {
            modulus = pair.getModulus();
            exponent = pair.getPublicExponent();
        } else if (key instanceof RSAPublicKey open) {
            modulus = open.getModulus();
            exponent = open.getPublicExponent();
        } else {
            throw new NotExplainable("explain.reason.key");
        }
        int size = (modulus.bitLength() + 7) / 8;
        ASN1ObjectIdentifier name = switch (hash) {
            case "SHA-1" -> OIWObjectIdentifiers.idSHA1;
            case "SHA-256" -> NISTObjectIdentifiers.id_sha256;
            case "SHA-384" -> NISTObjectIdentifiers.id_sha384;
            default -> NISTObjectIdentifiers.id_sha512;
        };
        byte[] info = new DigestInfo(new AlgorithmIdentifier(name, DERNull.INSTANCE), digest).getEncoded("DER");
        byte[] expected = filled(size, 0xFF);
        expected[0] = 0;
        expected[1] = 1;
        expected[size - info.length - 1] = 0;
        System.arraycopy(info, 0, expected, size - info.length, info.length);
        add("rsa.block", List.of(hash, String.valueOf(size), String.valueOf(size - info.length - 3)),
                List.of(row("digestInfo", hex(info)), row("prepared", ends(expected))));
        byte[] signature = result.getOutput();
        byte[] opened = unsigned(new BigInteger(1, signature).modPow(exponent, modulus), size);
        add("rsa.power", List.of(String.valueOf(modulus.bitLength()), exponent.toString()),
                List.of(row("signature", ends(signature)), row("opened", ends(opened)), row("prepared", ends(expected))));
        return Arrays.equals(expected, opened);
    }

    private boolean ecdsa(Key key, byte[] digest) throws Exception {
        ECParameterSpec curve;
        ECPoint open;
        if (key instanceof ECPrivateKey secret) {
            curve = secret.getParameters();
            open = curve.getG().multiply(secret.getD());
        } else if (key instanceof ECPublicKey shared) {
            curve = shared.getParameters();
            open = shared.getQ();
        } else {
            throw new NotExplainable("explain.reason.key");
        }
        BigInteger n = curve.getN();
        ASN1Sequence parts = ASN1Sequence.getInstance(result.getOutput());
        BigInteger r = ASN1Integer.getInstance(parts.getObjectAt(0)).getPositiveValue();
        BigInteger s = ASN1Integer.getInstance(parts.getObjectAt(1)).getPositiveValue();
        int size = (n.bitLength() + 7) / 8;
        add("ecdsa.parts", List.of(String.valueOf(n.bitLength())), List.of(row("r", number(r, size)), row("s", number(s, size))));
        BigInteger z = new BigInteger(1, digest);
        if (digest.length * 8 > n.bitLength()) z = z.shiftRight(digest.length * 8 - n.bitLength());
        if (s.signum() == 0 || s.compareTo(n) >= 0 || r.signum() == 0 || r.compareTo(n) >= 0) return false;
        BigInteger inverse = s.modInverse(n);
        BigInteger u1 = z.multiply(inverse).mod(n);
        BigInteger u2 = r.multiply(inverse).mod(n);
        ECPoint point = ECAlgorithms.sumOfTwoMultiplies(curve.getG(), u1, open, u2).normalize();
        BigInteger x = point.isInfinity() ? BigInteger.ZERO : point.getAffineXCoord().toBigInteger().mod(n);
        add("ecdsa.check", List.of(), List.of(row("u1", number(u1, size)), row("u2", number(u2, size)),
                row("pointX", number(x, size)), row("r", number(r, size))));
        return x.equals(r);
    }

    // ---- Keys and payments -------------------------------------------------------------------

    private void keyCheckValue() throws Exception {
        byte[] key = result.getInput();
        String report = new String(result.getOutput(), StandardCharsets.UTF_8).replace(" ", "").toUpperCase(Locale.ROOT);
        add("kcv.key", List.of(String.valueOf(key.length), String.valueOf(key.length * 8)), List.of(row("key", hex(key))));
        if (key.length == 8 || key.length == 16 || key.length == 24) {
            byte[] odd = key.clone();
            KeyOperations.applyOddParity(odd);
            byte[] block = block(odd, key.length == 8 ? "DES" : "3DES (Triple DES)", new byte[8]);
            require(report.contains(HexFormat.of().withUpperCase().formatHex(block, 0, 2)));
            add("kcv.des", List.of(key.length == 8 ? "DES" : "3DES"), List.of(row("zeros", spaced(new byte[8])),
                    row("encrypted", spaced(block)), row("kcv", spaced(Arrays.copyOf(block, 3)))));
        }
        if (key.length == 16 || key.length == 24 || key.length == 32) {
            byte[] block = block(key, "AES-" + key.length * 8, new byte[16]);
            require(report.contains(HexFormat.of().withUpperCase().formatHex(block, 0, 2)));
            add("kcv.aes", List.of(), List.of(row("zeros", spaced(new byte[16])), row("encrypted", spaced(block)),
                    row("kcv", spaced(Arrays.copyOf(block, 3)))));
        }
    }

    private void cvv() throws Exception {
        String type = detail(result, "Type");
        byte[] a = key("cvkAField");
        byte[] b = key("cvkBField");
        String pan = digits("panFieldCvv");
        String expiry = detail(result, "Expiry");
        String service = type.contains("iCVV") ? "999" : type.contains("CVV2") ? "000" : detail(result, "Service Code");
        String data = pan + expiry + service;
        require(data.length() <= 32);
        String all = data + "0".repeat(32 - data.length());
        byte[] one = HexFormat.of().parseHex(all.substring(0, 16));
        byte[] two = HexFormat.of().parseHex(all.substring(16));
        add("cvv.data", List.of(service), List.of(row("pan", pan), row("expiry", expiry), row("service", service),
                row("firstHalf", spaced(one)), row("secondHalf", spaced(two))));
        byte[] first = block(a, "DES", one);
        byte[] mixed = xor(first, two);
        add("cvv.des", List.of(), List.of(row("encrypted", spaced(first)), row("mixed", spaced(mixed))));
        byte[] both = Arrays.copyOf(a, 16);
        System.arraycopy(b, 0, both, 8, 8);
        byte[] last = block(both, "3DES (Triple DES)", mixed);
        add("cvv.tdes", List.of(), List.of(row("encrypted", spaced(last))));
        String hex = HexFormat.of().withUpperCase().formatHex(last);
        String numbers = hex.replaceAll("[A-F]", "");
        StringBuilder letters = new StringBuilder();
        for (char letter : hex.replaceAll("[0-9]", "").toCharArray()) letters.append(letter - 'A');
        String cvv = (numbers + letters).substring(0, 3);
        require(cvv.equals(new String(result.getOutput(), StandardCharsets.UTF_8)));
        add("cvv.digits", List.of(), List.of(row("digits", numbers), row("letters", letters.toString()), row("cvv", cvv)));
    }

    private void pinBlock(boolean encode) throws Exception {
        int format = isoPinBlock(detail(result, "Format"));
        byte[] block = encode ? result.getOutput() : result.getInput();
        boolean withPan = format == 0 || format == 3;
        byte[] account = new byte[8];
        String pan = "";
        if (withPan) {
            pan = digits(encode ? "panFieldEncode" : "panFieldDecode");
            account = HexFormat.of().parseHex("0000" + pan.substring(pan.length() - 13, pan.length() - 1));
        }
        String clear = HexFormat.of().withUpperCase().formatHex(xor(block, account));
        int length = Character.digit(clear.charAt(1), 16);
        require(clear.charAt(0) - '0' == format && length >= 4 && length <= 12);
        String pin = clear.substring(2, 2 + length);
        require(pin.matches("\\d+") && pin.equals(encode ? String.valueOf(fields.apply("pinField")).strip()
                : new String(result.getOutput(), StandardCharsets.UTF_8)));
        Step control = new Step("pin.field", List.of(String.valueOf(format), String.valueOf(length), String.valueOf(14 - length)),
                List.of(row("pin", pin), row("pinPart", grouped(clear))));
        Step mix = !withPan ? null : new Step(encode ? "pin.pan" : "pin.pan.back", List.of(), List.of(row("pan", pan),
                row("panPart", spaced(account)), row(encode ? "pinPart" : "pinBlock", encode ? grouped(clear) : spaced(block)),
                row(encode ? "pinBlock" : "pinPart", encode ? spaced(block) : grouped(clear))));
        if (encode) steps.add(control);
        if (mix != null) steps.add(mix);
        if (!encode) steps.add(control);
        if (!withPan) add("pin.noPan", List.of(String.valueOf(format)), List.of(row("pinBlock", spaced(block))));
    }

    /** The number of an ISO 9564 format of eight bytes, or -1. */
    private static int isoPinBlock(String name) {
        try {
            return switch (PinBlockFormat.fromName(name)) {
                case ISO0, ANSI, VISA1, ECI1 -> 0;
                case ISO1, ECI4 -> 1;
                case ISO2 -> 2;
                case ISO3 -> 3;
                default -> -1;
            };
        } catch (RuntimeException unknown) {
            return -1;
        }
    }

    private void luhn() throws NotExplainable {
        String all = new String(result.getInput(), StandardCharsets.UTF_8).replaceAll("\\D", "");
        boolean validate = "Validate".equals(detail(result, "Mode"));
        require(all.length() > (validate ? 1 : 0));
        String data = validate ? all.substring(0, all.length() - 1) : all;
        StringBuilder original = new StringBuilder();
        StringBuilder doubled = new StringBuilder();
        StringBuilder reduced = new StringBuilder();
        int sum = 0;
        for (int index = 0; index < data.length(); index++) {
            int digit = data.charAt(index) - '0';
            boolean twice = (data.length() - index) % 2 == 1;
            int value = twice ? digit * 2 : digit;
            int small = value > 9 ? value - 9 : value;
            sum += small;
            original.append(String.format("%3d", digit));
            doubled.append(String.format("%3d", value));
            reduced.append(String.format("%3d", small));
        }
        int check = (10 - sum % 10) % 10;
        add("luhn.double", List.of(), List.of(row("number", original.toString()), row("doubled", doubled.toString()),
                row("reduced", reduced.toString())));
        add("luhn.sum", List.of(String.valueOf(sum), String.valueOf(sum % 10)), List.of(row("checkDigit", String.valueOf(check))));
        if (validate) {
            boolean valid = all.charAt(all.length() - 1) - '0' == check;
            require(valid == "VALID".equals(detail(result, "Result")));
            add(valid ? "luhn.valid" : "luhn.invalid", List.of(all.substring(all.length() - 1)), List.of());
        } else {
            require(String.valueOf(check).equals(detail(result, "Check Digit")));
        }
    }

    // ---- Small helpers -----------------------------------------------------------------------

    private void add(String id, List<Object> arguments, List<Row> rows) {
        steps.add(new Step(id, arguments, List.copyOf(rows)));
    }

    private void result(byte[] bytes) {
        List<Row> rows = new ArrayList<>();
        rows.add(row("result", hex(bytes)));
        if (ResultPresentationPolicy.isPrintableUtf8(bytes) && bytes.length > 0) {
            rows.add(row("text", shorten(new String(bytes, StandardCharsets.UTF_8))));
        }
        add("result", List.of(String.valueOf(bytes.length)), rows);
    }

    private static void require(boolean same) throws NotExplainable {
        if (!same) throw new NotExplainable("explain.reason.changed");
    }

    private byte[] key(String field) throws NotExplainable {
        String text = fields.apply(field);
        if (text == null || text.isBlank()) throw new NotExplainable("explain.reason.key");
        byte[] bytes = hexOrNull(text);
        require(bytes != null);
        return bytes;
    }

    private String digits(String field) throws NotExplainable {
        String text = fields.apply(field);
        String digits = text == null ? "" : text.replaceAll("\\s", "");
        require(digits.matches("\\d{13,19}"));
        return digits;
    }

    private static byte[] hexOrNull(String text) {
        String compact = text == null ? "" : text.replaceAll("[\\s:]", "");
        return compact.length() % 2 == 0 && compact.matches("[0-9A-Fa-f]+") ? HexFormat.of().parseHex(compact) : null;
    }

    private static byte[] block(byte[] key, String algorithm, byte[] input) throws Exception {
        return SymmetricCipher.encrypt(input, key, algorithm, "ECB", "NoPadding", null);
    }

    /** As long as the shorter of the two. */
    private static byte[] xor(byte[] one, byte[] other) {
        byte[] mixed = new byte[Math.min(one.length, other.length)];
        for (int index = 0; index < mixed.length; index++) mixed[index] = (byte) (one[index] ^ other[index]);
        return mixed;
    }

    /** Adds one to the last {@code width} bytes. */
    private static byte[] increment(byte[] counter, int width) {
        byte[] next = counter.clone();
        for (int index = next.length - 1; index >= next.length - width; index--) {
            if (++next[index] != 0) break;
        }
        return next;
    }

    private static byte[] filled(int size, int value) {
        byte[] bytes = new byte[size];
        Arrays.fill(bytes, (byte) value);
        return bytes;
    }

    private static byte[] unsigned(BigInteger value, int size) {
        byte[] bytes = value.toByteArray();
        byte[] fixed = new byte[size];
        int copied = Math.min(size, bytes.length);
        System.arraycopy(bytes, bytes.length - copied, fixed, size - copied, copied);
        return fixed;
    }

    private static String number(BigInteger value, int size) {
        return hex(unsigned(value, size));
    }

    private static Row row(String label, String value, Object... arguments) {
        return new Row(Words.of("explain.row." + label, arguments), value);
    }

    private static Row literal(String label, String value) {
        return new Row(Words.literal(label), value);
    }

    private static String bits(byte value) {
        return String.format("%8s", Integer.toBinaryString(value & 0xFF)).replace(' ', '0');
    }

    private static String spaced(byte[] bytes) {
        return HexFormat.ofDelimiter(" ").withUpperCase().formatHex(bytes);
    }

    private static String spacedLines(byte[] bytes) {
        StringBuilder lines = new StringBuilder();
        for (int at = 0; at < bytes.length; at += 16) {
            lines.append(at == 0 ? "" : "\n").append(spaced(Arrays.copyOfRange(bytes, at, Math.min(bytes.length, at + 16))));
        }
        return lines.toString();
    }

    private static String grouped(String hex) {
        return hex.replaceAll("(..)(?=.)", "$1 ");
    }

    /** Whole while it is short; otherwise how it starts, and how long it is. */
    private static String hex(byte[] bytes) {
        if (bytes.length <= 16) return spaced(bytes);
        String all = HexFormat.of().withUpperCase().formatHex(bytes, 0, Math.min(bytes.length, SHOWN_BYTES)).replaceAll("(.{8})(?=.)", "$1 ");
        return bytes.length <= SHOWN_BYTES ? all : all + " … (" + bytes.length + " bytes)";
    }

    /** What matters of an RSA block is at both ends. */
    private static String ends(byte[] bytes) {
        if (bytes.length <= SHOWN_BYTES) return hex(bytes);
        return spaced(Arrays.copyOf(bytes, 16)) + " … " + HexFormat.of().withUpperCase()
                .formatHex(bytes, bytes.length - 56, bytes.length).replaceAll("(.{8})(?=.)", "$1 ");
    }

    private static String shorten(String text) {
        return text.length() <= 160 ? text : text.substring(0, 160) + "…";
    }

    private static String family(String operation) {
        return operation.startsWith("Hashing: ") ? "Hashing" : operation;
    }

    private static String detail(OperationResult result, String name) {
        for (OperationDetail detail : result.getDetails()) {
            if (detail.name().equals(name) && detail.value() != null) return detail.value();
        }
        return "";
    }
}
