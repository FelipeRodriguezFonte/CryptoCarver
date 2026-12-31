package com.cryptocarver.model.process.handlers;

import com.cryptocarver.crypto.AsymmetricKeyOperations;
import com.cryptocarver.crypto.MACOperations;
import com.cryptocarver.crypto.SignatureOperations;
import com.cryptocarver.model.process.NodeCatalog;
import com.cryptocarver.model.process.ExecutionContext;
import com.cryptocarver.model.process.FlowValue;
import com.cryptocarver.model.process.ProcessDefinition;
import com.cryptocarver.model.process.ProcessNodeHandler;
import com.cryptocarver.model.process.Representation;
import java.util.HexFormat;

import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.cert.CertificateFactory;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class AdvancedCryptoNodeHandler implements ProcessNodeHandler {

    private static final byte[] MAGIC = "CFGE".getBytes(StandardCharsets.US_ASCII);
    private static final byte VERSION = 1;
    /** The two MACs that {@link MACOperations} keeps apart: one takes a nonce and the other a key for a single message. */
    private static final String GMAC = "GMAC-AES", POLY1305 = "Poly1305";
    private static final byte ALGO_AES_GCM = 1;
    private static final byte ALGO_AES_CBC = 2;
    private static final byte ALGO_AES_CTR = 3;
    private static final byte ALGO_TDES_CBC = 4;
    private static final byte ALGO_CHACHA20_POLY1305 = 5;
    private static final byte ALGO_TDES_CBC_NO_PADDING = 6;
    private static final byte ALGO_AES_CCM = 7;
    private static final byte ALGO_AES_CFB = 8;
    private static final byte ALGO_AES_OFB = 9;
    private static final byte ALGO_AES_ECB = 10;
    private static final byte ALGO_AES_CBC_NO_PADDING = 11;
    private static final byte ALGO_AES_ECB_NO_PADDING = 12;
    private static final byte ALGO_TDES_ECB = 13;
    private static final byte ALGO_TDES_ECB_NO_PADDING = 14;
    private static final byte ALGO_DES_CBC = 15;
    private static final byte ALGO_DES_CBC_NO_PADDING = 16;
    private static final byte ALGO_DES_ECB = 17;
    private static final byte ALGO_DES_ECB_NO_PADDING = 18;
    private static final byte ALGO_XCHACHA20_POLY1305 = 19;
    private static final byte ALGO_CHACHA20 = 20;
    private static final byte ALGO_SALSA20 = 21;

    @Override
    public void validateConfiguration(ProcessDefinition.Node node) throws IllegalArgumentException {
        switch (node.type != null ? node.type.toUpperCase() : "") {
            case "ENCRYPT":
            case "DECRYPT":
            case "MAC":
            case "CRYPTO":
            case "ADVANCED_CRYPTO":
                String macAlgorithm = null;
                if ("MAC".equalsIgnoreCase(node.type)) {
                    macAlgorithm = normalizeMacAlgorithm(node.configuration.getOrDefault("algorithm", "HmacSHA256"));
                    validateMacAlgorithm(macAlgorithm);
                    if (GMAC.equals(macAlgorithm) && !Boolean.parseBoolean(node.configuration.getOrDefault("ivFromFlow", "false"))) {
                        macNonce(node, Map.of());
                    }
                }
                if (!"MAC".equalsIgnoreCase(node.type)) {
                    SymmetricCipherSpec spec = SymmetricCipherSpec.fromAlgorithm(node.configuration.getOrDefault("algorithm", "AES/GCM/NoPadding"));
                    if (spec.ivLength > 0) {
                        boolean needsIv = true;
                        if ("DECRYPT".equalsIgnoreCase(node.type) && "ENVELOPE".equals(node.configuration.getOrDefault("outputFormat", "RAW"))) {
                            needsIv = false;
                        }
                        if (needsIv) {
                            validateConfiguredIv(node, spec);
                        }
                    }
                }

                if (!Boolean.parseBoolean(node.configuration.getOrDefault("keyFromFlow", "false"))
                        && !NodeCatalog.isSupplied(node, "key")
                        && !NodeCatalog.isSupplied(node, "manualKey")) {
                    String rawKey = node.configuration.get("key");
                    if (rawKey == null) rawKey = node.configuration.get("manualKey");
                    if (rawKey != null && rawKey.contains("[METADATA_ONLY]")) {
                        // Metadata-only keys represent restricted secrets in static validation profile
                    } else {
                        byte[] key = getKeyFromConfig(node);
                        try {
                            if ("MAC".equalsIgnoreCase(node.type)) {
                                validateMacKey(key, macAlgorithm);
                            } else {
                                SymmetricCipherSpec spec = SymmetricCipherSpec.fromAlgorithm(node.configuration.getOrDefault("algorithm", "AES/GCM/NoPadding"));
                                if (key.length > 0 && !spec.acceptedKeySizes.contains(key.length)) {
                                    throw new IllegalArgumentException(spec.algorithm + " requires a key size of " + spec.acceptedKeySizes + " bytes. Actual: " + key.length);
                                }
                            }
                        } finally {
                            clearArray(key);
                        }
                    }
                }
                break;
            case "SIGN":
                String keystorePath = node.configuration.get("keystorePath");
                String keystoreType = node.configuration.getOrDefault("keystoreType", "PKCS12");
                String alias = node.configuration.get("alias");
                String keystorePass = node.configuration.get("keystorePassword");
                String keyPass = node.configuration.get("keyPassword");

                if (Boolean.parseBoolean(node.configuration.getOrDefault("keyFromFlow", "false"))) break;
                if (keystorePath == null || alias == null || keystorePass == null || keyPass == null) {
                    throw new IllegalArgumentException("Incomplete SIGN configuration. Ensure keystore path, alias, and passwords are set.");
                }

                try (InputStream is = new FileInputStream(keystorePath)) {
                    KeyStore ks = KeyStore.getInstance(keystoreType);
                    ks.load(is, keystorePass.toCharArray());
                    PrivateKey privateKey = (PrivateKey) ks.getKey(alias, keyPass.toCharArray());
                    if (privateKey == null) {
                        throw new IllegalArgumentException("Private key not found for alias: " + alias);
                    }
                } catch (IllegalArgumentException e) {
                    throw e;
                } catch (Exception e) {
                    throw new IllegalArgumentException("Failed to validate SIGN configuration: " + e.getMessage(), e);
                }
                break;
            case "VERIFY":
                if (Boolean.parseBoolean(node.configuration.getOrDefault("keyFromFlow", "false"))) break;
                String materialPath = node.configuration.get("materialPath");
                String materialType = node.configuration.getOrDefault("materialType", "CERTIFICATE");
                if (materialPath == null) {
                    throw new IllegalArgumentException("Public material path is required for VERIFY.");
                }
                try {
                    readPublicKey(materialPath, materialType);
                } catch (IllegalArgumentException e) {
                    throw e;
                } catch (Exception e) {
                    throw new IllegalArgumentException("Failed to validate VERIFY configuration: " + e.getMessage(), e);
                }
                break;
        }
    }

    @Override
    public Set<String> supportedTypes() {
        return Set.of("ENCRYPT", "DECRYPT", "MAC", "SIGN", "VERIFY", "CRYPTO", "ADVANCED_CRYPTO");
    }

    @Override
    public List<com.cryptocarver.model.process.NodeDescriptor> descriptors() {
        List<String> cipherAlgos = List.of("AES/GCM/NoPadding", "AES/CCM/NoPadding", "AES/CBC/PKCS7Padding", "AES/CBC/NoPadding",
                "AES/CTR/NoPadding", "AES/CFB/NoPadding", "AES/OFB/NoPadding", "AES/ECB/PKCS7Padding", "AES/ECB/NoPadding",
                "ChaCha20-Poly1305", "XChaCha20-Poly1305", "ChaCha20", "Salsa20",
                "DESede/CBC/PKCS7Padding", "DESede/CBC/NoPadding", "DESede/ECB/PKCS7Padding", "DESede/ECB/NoPadding",
                "DES/CBC/PKCS7Padding", "DES/CBC/NoPadding", "DES/ECB/PKCS7Padding", "DES/ECB/NoPadding");
        List<String> keyFormats = List.of("HEX", "BASE64", "UTF-8");
        List<String> outputFormats = List.of("RAW", "ENVELOPE");
        List<String> macAlgos = List.of("HmacSHA256", "HmacSHA384", "HmacSHA512", "HmacSHA1", "HmacMD5",
                "AES-CMAC", "3DES-CMAC", "AES-GMAC", "Poly1305", "CBC-MAC-AES", "CBC-MAC-3DES", "CBC-MAC-DES",
                "ISO-9797-1-ALG1", "ISO-9797-1-ALG2", "ISO-9797-1-ALG4", "ISO-9797-1-ALG6",
                "ANSI-X9.9", "ANSI-X9.19", "AS2805.4.1", "Retail-MAC-DES", "Retail-MAC-3DES");
        List<String> signAlgos = List.of("SHA256withRSA", "SHA384withRSA", "SHA512withRSA", "SHA1withRSA",
                "SHA256withRSAandMGF1", "SHA384withRSAandMGF1", "SHA512withRSAandMGF1",
                "SHA256withECDSA", "SHA384withECDSA", "SHA512withECDSA", "Ed25519");
        List<String> ksTypes = List.of("PKCS12", "JKS", "BCFKS");
        List<String> matTypes = List.of("CERTIFICATE", "PUBLIC_KEY");

        List<com.cryptocarver.model.process.NodeParameter> encryptParams = List.of(
            new com.cryptocarver.model.process.NodeParameter("algorithm", "module.process.param.algorithm", com.cryptocarver.model.process.ParameterKind.COMBO, cipherAlgos, "AES/GCM/NoPadding"),
            new com.cryptocarver.model.process.NodeParameter("keyFormat", "module.process.param.keyFormat", com.cryptocarver.model.process.ParameterKind.COMBO, keyFormats, "HEX"),
            new com.cryptocarver.model.process.NodeParameter("key", "module.process.param.manualKey", com.cryptocarver.model.process.ParameterKind.PASSWORD, List.of(), "", true, null, null),
            new com.cryptocarver.model.process.NodeParameter("nonce", "module.process.param.nonce", com.cryptocarver.model.process.ParameterKind.HEX, ""),
            new com.cryptocarver.model.process.NodeParameter("generateNonce", "module.process.param.generateNonce", com.cryptocarver.model.process.ParameterKind.CHECKBOX, "true"),
            new com.cryptocarver.model.process.NodeParameter("outputFormat", "module.process.param.outputFormat", com.cryptocarver.model.process.ParameterKind.COMBO, outputFormats, "RAW")
        );

        List<com.cryptocarver.model.process.NodeParameter> decryptParams = List.of(
            new com.cryptocarver.model.process.NodeParameter("algorithm", "module.process.param.algorithm", com.cryptocarver.model.process.ParameterKind.COMBO, cipherAlgos, "AES/GCM/NoPadding"),
            new com.cryptocarver.model.process.NodeParameter("keyFormat", "module.process.param.keyFormat", com.cryptocarver.model.process.ParameterKind.COMBO, keyFormats, "HEX"),
            new com.cryptocarver.model.process.NodeParameter("key", "module.process.param.manualKey", com.cryptocarver.model.process.ParameterKind.PASSWORD, List.of(), "", true, null, null),
            new com.cryptocarver.model.process.NodeParameter("nonce", "module.process.param.nonce", com.cryptocarver.model.process.ParameterKind.HEX, ""),
            new com.cryptocarver.model.process.NodeParameter("outputFormat", "module.process.param.cipherInputFormat", com.cryptocarver.model.process.ParameterKind.COMBO, outputFormats, "RAW")
        );

        List<com.cryptocarver.model.process.NodeParameter> macParams = List.of(
            new com.cryptocarver.model.process.NodeParameter("algorithm", "module.process.param.algorithm", com.cryptocarver.model.process.ParameterKind.COMBO, macAlgos, "HmacSHA256"),
            new com.cryptocarver.model.process.NodeParameter("keyFormat", "module.process.param.keyFormat", com.cryptocarver.model.process.ParameterKind.COMBO, keyFormats, "HEX"),
            new com.cryptocarver.model.process.NodeParameter("key", "module.process.param.manualKey", com.cryptocarver.model.process.ParameterKind.PASSWORD, List.of(), "", true, null, null),
            new com.cryptocarver.model.process.NodeParameter("nonce", "module.process.param.nonce", com.cryptocarver.model.process.ParameterKind.HEX, "", "algorithm=AES-GMAC")
        );

        List<com.cryptocarver.model.process.NodeParameter> signParams = List.of(
            new com.cryptocarver.model.process.NodeParameter("algorithm", "module.process.param.algorithm", com.cryptocarver.model.process.ParameterKind.COMBO, signAlgos, "SHA256withRSA"),
            new com.cryptocarver.model.process.NodeParameter("keystorePath", "module.process.param.keystorePath", com.cryptocarver.model.process.ParameterKind.FILE_OPEN, ""),
            new com.cryptocarver.model.process.NodeParameter("keystoreType", "module.process.param.keystoreType", com.cryptocarver.model.process.ParameterKind.COMBO, ksTypes, "PKCS12"),
            new com.cryptocarver.model.process.NodeParameter("alias", "module.process.param.alias", com.cryptocarver.model.process.ParameterKind.TEXT, ""),
            new com.cryptocarver.model.process.NodeParameter("keystorePassword", "module.process.param.keystorePassword", com.cryptocarver.model.process.ParameterKind.PASSWORD, List.of(), "", true, null, null),
            new com.cryptocarver.model.process.NodeParameter("keyPassword", "module.process.param.keyPassword", com.cryptocarver.model.process.ParameterKind.PASSWORD, List.of(), "", true, null, null)
        );

        List<com.cryptocarver.model.process.NodeParameter> verifyParams = List.of(
            new com.cryptocarver.model.process.NodeParameter("algorithm", "module.process.param.algorithm", com.cryptocarver.model.process.ParameterKind.COMBO, signAlgos, "SHA256withRSA"),
            new com.cryptocarver.model.process.NodeParameter("materialPath", "module.process.param.materialPath", com.cryptocarver.model.process.ParameterKind.FILE_OPEN, ""),
            new com.cryptocarver.model.process.NodeParameter("materialType", "module.process.param.materialType", com.cryptocarver.model.process.ParameterKind.COMBO, matTypes, "CERTIFICATE")
        );

        return List.of(
            new com.cryptocarver.model.process.NodeDescriptor("ENCRYPT", "Crypto", "module.process.type.encrypt", "module.process.desc.encrypt", "🔒", encryptParams),
            new com.cryptocarver.model.process.NodeDescriptor("DECRYPT", "Crypto", "module.process.type.decrypt", "module.process.desc.decrypt", "🔓", decryptParams),
            new com.cryptocarver.model.process.NodeDescriptor("MAC", "Crypto", "module.process.type.mac", "module.process.desc.mac", "🏷", macParams),
            new com.cryptocarver.model.process.NodeDescriptor("SIGN", "Crypto", "module.process.type.sign", "module.process.desc.sign", "✍", signParams),
            new com.cryptocarver.model.process.NodeDescriptor("VERIFY", "Crypto", "module.process.type.verify", "module.process.desc.verify", "🔍", verifyParams),
            new com.cryptocarver.model.process.NodeDescriptor("CRYPTO", "Crypto", "module.process.type.encrypt", "module.process.desc.encrypt", "🔒", encryptParams),
            new com.cryptocarver.model.process.NodeDescriptor("ADVANCED_CRYPTO", "Crypto", "module.process.type.encrypt", "module.process.desc.encrypt", "🔒", encryptParams)
        );
    }

    @Override
    public List<PortDefinition> inputPorts(ProcessDefinition.Node node) {
        switch (node.type) {
            case "VERIFY":
                return List.of(
                    new PortDefinition("payload", Representation.standardValues(), true),
                    new PortDefinition("signature", Set.of(Representation.BINARY), true),
                    new PortDefinition("key", Set.of(Representation.BINARY), false)
                );
            case "DECRYPT":
                return getCryptoPorts(node, Set.of(Representation.BINARY));
            case "ENCRYPT":
            case "MAC":
            case "SIGN":
                return getCryptoPorts(node, Representation.standardValues());
            default:
                return List.of(new PortDefinition("payload", Representation.standardValues(), true));
        }
    }

    private List<PortDefinition> getCryptoPorts(ProcessDefinition.Node node, Set<Representation> payloadReps) {
        List<PortDefinition> ports = new java.util.ArrayList<>();
        ports.add(new PortDefinition("payload", payloadReps, true));
        ports.add(new PortDefinition("key", Set.of(Representation.BINARY), false));

        if ("ENCRYPT".equals(node.type) || "DECRYPT".equals(node.type)) {
            String algorithm = node.configuration.getOrDefault("algorithm", "AES/GCM/NoPadding");
            SymmetricCipherSpec spec = null;
            try {
                spec = SymmetricCipherSpec.fromAlgorithm(algorithm);
            } catch (IllegalArgumentException unknown) {
                // An opened file may name any algorithm: the block is drawn with every port, and validation refuses it.
            }
            if (spec == null || spec.ivLength > 0) {
                ports.add(new PortDefinition("iv", Set.of(Representation.BINARY), false));
            }
            if (spec == null || spec.aead) {
                ports.add(new PortDefinition("aad", Representation.standardValues(), false));
            }
        }

        if ("MAC".equals(node.type) && GMAC.equals(normalizeMacAlgorithm(node.configuration.get("algorithm")))) {
            ports.add(new PortDefinition("iv", Set.of(Representation.BINARY), false));
        }

        return ports;
    }

    @Override
    public Representation outputRepresentation(ProcessDefinition.Node node, Map<String, Representation> inputs) {
        if ("VERIFY".equals(node.type)) {
            return Representation.TEXT_UTF8;
        }
        return Representation.BINARY;
    }

    @Override
    public FlowValue execute(ProcessDefinition.Node node, Map<String, FlowValue> inputs, ExecutionContext context) throws Exception {
        FlowValue payload = inputs.getOrDefault("payload", FlowValue.binary(new byte[0]));

        switch (node.type) {
            case "ENCRYPT":
                return handleEncrypt(node, payload.bytes(), keyFrom(node, inputs), inputs);
            case "DECRYPT":
                return handleDecrypt(node, payload.bytes(), keyFrom(node, inputs), inputs);
            case "MAC":
                return handleMac(node, payload.bytes(), keyFrom(node, inputs), inputs);
            case "SIGN":
                return handleSign(node, payload.bytes(), inputs.get("key"));
            case "VERIFY":
                FlowValue signature = inputs.getOrDefault("signature", FlowValue.binary(new byte[0]));
                return handleVerify(node, payload.bytes(), signature.bytes(), inputs.get("key"));
            default:
                throw new IllegalArgumentException("Unknown operation: " + node.type);
        }
    }

    private FlowValue handleEncrypt(ProcessDefinition.Node node, byte[] payload, byte[] key, Map<String, FlowValue> inputs) throws Exception {
        String algorithm = node.configuration.getOrDefault("algorithm", "AES/GCM/NoPadding");
        SymmetricCipherSpec spec = SymmetricCipherSpec.fromAlgorithm(algorithm);

        try {
            byte[] iv = spec.ivLength > 0 ? getOrGenerateIv(node, spec.ivLength, inputs) : new byte[0];
            byte[] aad = (spec.aead && inputs.containsKey("aad")) ? inputs.get("aad").bytes() : null;
            byte[] ciphertext = spec.encrypt(payload, key, iv, aad);

            if (!"ENVELOPE".equals(node.configuration.getOrDefault("outputFormat", "RAW"))) {
                return FlowValue.binary(ciphertext);
            }

            // Optional lab envelope: IVs/nonces are public and embedded to make a chained decrypt self-describing.
            ByteBuffer buffer = ByteBuffer.allocate(4 + 1 + 1 + 1 + iv.length + ciphertext.length);
            buffer.put(MAGIC);
            buffer.put(VERSION);
            buffer.put(algorithmId(spec.algorithm));
            buffer.put((byte) iv.length);
            buffer.put(iv);
            buffer.put(ciphertext);

            return FlowValue.binary(buffer.array());
        } finally {
            clearArray(key);
        }
    }

    private FlowValue handleDecrypt(ProcessDefinition.Node node, byte[] ciphertextOrEnvelope, byte[] key, Map<String, FlowValue> inputs) throws Exception {
        String configuredAlgorithm = node.configuration.getOrDefault("algorithm", "AES/GCM/NoPadding");
        SymmetricCipherSpec configuredSpec = SymmetricCipherSpec.fromAlgorithm(configuredAlgorithm);

        if (!isEnvelope(ciphertextOrEnvelope)) {
            byte[] iv = getConfiguredIv(node, configuredSpec.ivLength, inputs);
            byte[] aad = inputs.containsKey("aad") ? inputs.get("aad").bytes() : null;
            try {
                return FlowValue.binary(configuredSpec.decrypt(ciphertextOrEnvelope, key, iv, aad));
            } finally {
                clearArray(key);
                if (inputs.get("iv") == null && iv.length > 0) clearArray(iv);
            }
        }

        ByteBuffer buffer = ByteBuffer.wrap(ciphertextOrEnvelope);
        byte[] magic = new byte[4];
        buffer.get(magic);
        if (!java.util.Arrays.equals(magic, MAGIC)) {
            throw new IllegalArgumentException("Invalid envelope: bad magic");
        }

        byte version = buffer.get();
        if (version != VERSION) {
            throw new IllegalArgumentException("Unsupported envelope version: " + version);
        }

        String algorithm = algorithmFromId(buffer.get());
        SymmetricCipherSpec spec = SymmetricCipherSpec.fromAlgorithm(algorithm);
        if (spec != configuredSpec && !(configuredSpec.opensOtherEnvelopes && spec.opensOtherEnvelopes)) {
            throw new IllegalArgumentException("Unsupported envelope algorithm for DECRYPT: " + configuredAlgorithm
                    + ". The envelope holds " + algorithm);
        }

        int ivLength = buffer.get() & 0xFF;
        if (ivLength != spec.ivLength) {
            throw new IllegalArgumentException(String.format("Invalid envelope: IV length %d does not match %d", ivLength, spec.ivLength));
        }
        int minimumCiphertextLength = spec.aead ? 16 : 1;
        if (buffer.remaining() < ivLength + minimumCiphertextLength) {
            throw new IllegalArgumentException("Invalid envelope: corrupt data");
        }

        byte[] iv = new byte[ivLength];
        if (ivLength > 0) buffer.get(iv);

        byte[] ciphertext = new byte[buffer.remaining()];
        buffer.get(ciphertext);

        byte[] aad = inputs.containsKey("aad") ? inputs.get("aad").bytes() : null;
        try {
            return FlowValue.binary(spec.decrypt(ciphertext, key, iv, aad));
        } finally {
            clearArray(key);
            clearArray(iv);
        }
    }

    private FlowValue handleMac(ProcessDefinition.Node node, byte[] payload, byte[] key, Map<String, FlowValue> inputs) throws Exception {
        String algorithm = normalizeMacAlgorithm(node.configuration.getOrDefault("algorithm", "HmacSHA256"));
        try {
            validateMacAlgorithm(algorithm);
            validateMacKey(key, algorithm);
            return FlowValue.binary(switch (algorithm) {
                case GMAC -> MACOperations.generateGmac(payload, key, macNonce(node, inputs));
                case POLY1305 -> MACOperations.generatePoly1305(payload, key);
                default -> MACOperations.generate(payload, key, algorithm);
            });
        } finally {
            clearArray(key);
        }
    }

    /** Never made up here: whoever checks the MAC needs the same one, and the output does not carry it. */
    private byte[] macNonce(ProcessDefinition.Node node, Map<String, FlowValue> inputs) {
        FlowValue flowNonce = inputs.get("iv");
        String configured = node.configuration.get("nonce");
        if (flowNonce == null && (configured == null || configured.isBlank())) {
            throw new IllegalArgumentException("AES-GMAC requires a nonce that is unique for each message.");
        }
        byte[] nonce = flowNonce != null ? flowNonce.bytes() : decodeConfiguredIv(node, configured);
        if (nonce.length != 12) throw new IllegalArgumentException("AES-GMAC requires a 12-byte nonce. Actual: " + nonce.length);
        return nonce;
    }

    private static String normalizeMacAlgorithm(String algorithm) {
        if (algorithm == null) return "HMAC-SHA256";
        return switch (algorithm.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "HMACMD5", "HMAC-MD5" -> "HMAC-MD5";
            case "HMACSHA1", "HMAC-SHA1" -> "HMAC-SHA1";
            case "HMACSHA256", "HMAC-SHA256" -> "HMAC-SHA256";
            case "HMACSHA384", "HMAC-SHA384" -> "HMAC-SHA384";
            case "HMACSHA512", "HMAC-SHA512" -> "HMAC-SHA512";
            case "AES-CMAC", "CMAC-AES" -> "CMAC-AES";
            case "3DES-CMAC", "DESEDE-CMAC", "CMAC-3DES" -> "CMAC-3DES";
            case "AES-GMAC", "GMAC-AES" -> GMAC;
            default -> algorithm;
        };
    }

    private static void validateMacAlgorithm(String algorithm) {
        if (!Set.of("HMAC-MD5", GMAC, POLY1305).contains(algorithm)
                && !List.of(MACOperations.SUPPORTED_ALGORITHMS).contains(algorithm)) {
            throw new IllegalArgumentException("Unsupported MAC algorithm: " + algorithm);
        }
    }

    private static void validateMacKey(byte[] key, String algorithm) {
        if (key == null) throw new IllegalArgumentException("MAC key is required");
        if (algorithm.startsWith("HMAC-") && key.length == 0) {
            throw new IllegalArgumentException("HMAC key must not be empty");
        }
        if ("CMAC-AES".equals(algorithm) && key.length != 16 && key.length != 24 && key.length != 32) {
            throw new IllegalArgumentException("CMAC-AES requires a 16, 24, or 32-byte AES key. Actual: " + key.length);
        }
        if ("CMAC-3DES".equals(algorithm) && key.length != 16 && key.length != 24) {
            throw new IllegalArgumentException("CMAC-3DES requires a 16 or 24-byte 3DES key. Actual: " + key.length);
        }
        if (POLY1305.equals(algorithm)) {
            if (key.length != 32) throw new IllegalArgumentException("Poly1305 requires a 32-byte one-time key. Actual: " + key.length);
            return;
        }
        if (algorithm.matches("ISO-9797-1-ALG[246]") && key.length != 16) {
            throw new IllegalArgumentException(algorithm + " requires a 16-byte key (two DES keys). Actual: " + key.length);
        }
        MACOperations.validateKeySize(key, algorithm);
    }

    /** The {@link SignatureOperations} name of an algorithm the SIGN and VERIFY nodes list by its JCA name. */
    private static String signatureOperation(String algorithm) {
        return switch (algorithm) {
            case "SHA1withRSA" -> "RSA-SHA1-PKCS1";
            case "SHA256withRSA" -> "RSA-SHA256-PKCS1";
            case "SHA384withRSA" -> "RSA-SHA384-PKCS1";
            case "SHA512withRSA" -> "RSA-SHA512-PKCS1";
            case "SHA256withRSAandMGF1" -> "RSA-SHA256-PSS";
            case "SHA384withRSAandMGF1" -> "RSA-SHA384-PSS";
            case "SHA512withRSAandMGF1" -> "RSA-SHA512-PSS";
            case "SHA256withECDSA" -> "ECDSA-SHA256";
            case "SHA384withECDSA" -> "ECDSA-SHA384";
            case "SHA512withECDSA" -> "ECDSA-SHA512";
            default -> algorithm;
        };
    }

    private FlowValue handleSign(ProcessDefinition.Node node, byte[] payload, FlowValue generatedKey) throws Exception {
        String algo = node.configuration.getOrDefault("algorithm", "SHA256withRSA");
        if (generatedKey != null) {
            String operation = signatureOperation(algo);
            PrivateKey privateKey = java.security.KeyFactory
                    .getInstance(SignatureOperations.getExpectedKeyType(operation), "BC")
                    .generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(generatedKey.bytes()));
            return FlowValue.binary(SignatureOperations.sign(payload, privateKey, operation));
        }
        String keystorePath = node.configuration.get("keystorePath");
        String keystoreType = node.configuration.getOrDefault("keystoreType", "PKCS12");
        String alias = node.configuration.get("alias");
        String keystorePass = node.configuration.get("keystorePassword");
        String keyPass = node.configuration.get("keyPassword");

        if (keystorePath == null || alias == null || keystorePass == null || keyPass == null) {
            throw new IllegalArgumentException("Incomplete SIGN configuration. Ensure keystore path, alias, and passwords are set.");
        }

        KeyStore ks = KeyStore.getInstance(keystoreType);
        try (InputStream is = new FileInputStream(keystorePath)) {
            ks.load(is, keystorePass.toCharArray());
        }

        PrivateKey privateKey = (PrivateKey) ks.getKey(alias, keyPass.toCharArray());
        if (privateKey == null) {
            throw new IllegalArgumentException("Private key not found for alias: " + alias);
        }

        String internalAlgo = signatureOperation(algo);

        byte[] signature = SignatureOperations.sign(payload, privateKey, internalAlgo);
        return FlowValue.binary(signature);
    }

    private FlowValue handleVerify(ProcessDefinition.Node node, byte[] payload, byte[] signature, FlowValue flowKey) throws Exception {
        String algo = node.configuration.getOrDefault("algorithm", "SHA256withRSA");
        String materialType = node.configuration.getOrDefault("materialType", "CERTIFICATE");
        String materialPath = node.configuration.get("materialPath");

        if (flowKey == null && materialPath == null) {
            throw new IllegalArgumentException("Public material path is required for VERIFY.");
        }

        String internalAlgo = signatureOperation(algo);
        PublicKey publicKey = flowKey == null ? readPublicKey(materialPath, materialType)
                : publicKeyOf(flowKey.bytes(), SignatureOperations.getExpectedKeyType(internalAlgo));

        try {
            boolean isValid = SignatureOperations.verify(payload, signature, publicKey, internalAlgo);
            return FlowValue.text(isValid ? "VALID" : "INVALID", StandardCharsets.UTF_8);
        } catch (Exception e) {
            // "Una firma inválida es un resultado criptográfico válido: devolver INVALID, no lanzar excepción."
            return FlowValue.text("INVALID", StandardCharsets.UTF_8);
        }
    }

    /** A public key, or the public half of the pair that the key generators give as PKCS#8. */
    private static PublicKey publicKeyOf(byte[] encoded, String keyType) throws Exception {
        java.security.KeyFactory factory = java.security.KeyFactory.getInstance(keyType, "BC");
        try {
            return factory.generatePublic(new java.security.spec.X509EncodedKeySpec(encoded));
        } catch (java.security.spec.InvalidKeySpecException notPublic) {
            try {
                return AsymmetricKeyOperations.derivePublicKey(
                        factory.generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(encoded)));
            } catch (java.security.spec.InvalidKeySpecException notPrivate) {
                throw new IllegalArgumentException("The connected key does not match the signature algorithm", notPrivate);
            }
        }
    }

    /** Reads the key that VERIFY uses. Processes saved by earlier versions call "PEM" what is now "PUBLIC_KEY". */
    private static PublicKey readPublicKey(String path, String materialType) throws Exception {
        return switch (materialType) {
            case "CERTIFICATE" -> {
                try (InputStream is = new FileInputStream(path)) {
                    yield CertificateFactory.getInstance("X.509").generateCertificate(is).getPublicKey();
                }
            }
            case "PUBLIC_KEY", "PEM" -> AsymmetricKeyOperations.importPublicKeyPEMAuto(Files.readString(Paths.get(path)));
            default -> throw new IllegalArgumentException("Unsupported material type: " + materialType);
        };
    }

    private byte[] getKeyFromConfig(ProcessDefinition.Node node) {
        String format = node.configuration.getOrDefault("keyFormat", "HEX");
        String keyStr = node.configuration.get("key");
        if (keyStr == null || keyStr.isBlank()) {
            throw new IllegalArgumentException("Key is missing.");
        }

        if ("HEX".equals(format)) {
            return com.cryptocarver.model.process.Encoded.hex(keyStr);
        } else if ("BASE64".equals(format)) {
            return com.cryptocarver.model.process.Encoded.base64(keyStr.trim());
        } else if ("UTF-8".equals(format)) {
            return keyStr.getBytes(StandardCharsets.UTF_8);
        } else {
            throw new IllegalArgumentException("Unknown key format: " + format);
        }
    }

    private byte[] keyFrom(ProcessDefinition.Node node, Map<String, FlowValue> inputs) {
        FlowValue flowKey = inputs.get("key");
        if (flowKey != null) return flowKey.bytes().clone();
        return getKeyFromConfig(node);
    }

    private void validateConfiguredIv(ProcessDefinition.Node node, SymmetricCipherSpec spec) {
        if (Boolean.parseBoolean(node.configuration.getOrDefault("ivFromFlow", "false"))) return;
        String configuredIv = node.configuration.get("nonce");
        if (configuredIv == null || configuredIv.isBlank()) {
            if ("DECRYPT".equals(node.type) && "RAW".equals(node.configuration.getOrDefault("outputFormat", "RAW"))) {
                throw new IllegalArgumentException("IV/nonce is required to decrypt RAW ciphertext.");
            }
            if (!"false".equalsIgnoreCase(node.configuration.getOrDefault("generateNonce", "true"))) return;
            throw new IllegalArgumentException("IV/nonce is required when auto-generate is disabled.");
        }
        byte[] iv = decodeConfiguredIv(node, configuredIv);
        try {
            if (iv.length != spec.ivLength) {
                throw new IllegalArgumentException(spec.algorithm + " requires a " + spec.ivLength + "-byte IV/nonce.");
            }
        } finally {
            clearArray(iv);
        }
    }

    private byte[] getOrGenerateIv(ProcessDefinition.Node node, int expectedLength, Map<String, FlowValue> inputs) {
        FlowValue flowIv = inputs.get("iv");
        if (flowIv != null) {
            byte[] iv = flowIv.bytes();
            if (iv.length != expectedLength) {
                throw new IllegalArgumentException("port [iv] requires exactly " + expectedLength + " bytes. Actual: " + iv.length);
            }
            return iv;
        }

        String configuredIv = node.configuration.get("nonce");
        if (configuredIv == null || configuredIv.isBlank()) {
            if ("false".equalsIgnoreCase(node.configuration.getOrDefault("generateNonce", "true"))) {
                throw new IllegalArgumentException("IV/nonce is required when auto-generate is disabled.");
            }
            byte[] iv = new byte[expectedLength];
            new SecureRandom().nextBytes(iv);
            node.configuration.put("nonce", encodeConfiguredIv(node, iv));
            return iv;
        }
        byte[] iv = decodeConfiguredIv(node, configuredIv);
        if (iv.length != expectedLength) {
            clearArray(iv);
            throw new IllegalArgumentException("IV/nonce must be exactly " + expectedLength + " bytes for the selected algorithm.");
        }
        return iv;
    }

    private byte[] getConfiguredIv(ProcessDefinition.Node node, int expectedLength, Map<String, FlowValue> inputs) {
        if (expectedLength == 0) return new byte[0];
        FlowValue flowIv = inputs.get("iv");
        if (flowIv != null) {
            byte[] iv = flowIv.bytes();
            if (iv.length != expectedLength) {
                throw new IllegalArgumentException("port [iv] requires exactly " + expectedLength + " bytes. Actual: " + iv.length);
            }
            return iv;
        }

        String configuredIv = node.configuration.get("nonce");
        if (configuredIv == null || configuredIv.isBlank()) {
            throw new IllegalArgumentException("IV/nonce is required to decrypt RAW ciphertext.");
        }
        byte[] iv = decodeConfiguredIv(node, configuredIv);
        if (iv.length != expectedLength) {
            clearArray(iv);
            throw new IllegalArgumentException("IV/nonce must be exactly " + expectedLength + " bytes for the selected algorithm.");
        }
        return iv;
    }

    private boolean isEnvelope(byte[] value) {
        if (value.length < 7) return false;
        for (int i = 0; i < MAGIC.length; i++) {
            if (value[i] != MAGIC[i]) return false;
        }
        return true;
    }

    /** The nonce is written in the format of the key, except with a text key, whose nonce is hexadecimal. */
    private byte[] decodeConfiguredIv(ProcessDefinition.Node node, String ivString) {
        String format = node.configuration.getOrDefault("keyFormat", "HEX");
        if ("HEX".equals(format) || "UTF-8".equals(format)) {
            return com.cryptocarver.model.process.Encoded.hex(ivString.trim());
        } else if ("BASE64".equals(format)) {
            return com.cryptocarver.model.process.Encoded.base64(ivString.trim());
        } else {
            throw new IllegalArgumentException("Unknown nonce format: " + format);
        }
    }

    private String encodeConfiguredIv(ProcessDefinition.Node node, byte[] iv) {
        return "BASE64".equals(node.configuration.getOrDefault("keyFormat", "HEX"))
                ? Base64.getEncoder().encodeToString(iv)
                : HexFormat.of().formatHex(iv);
    }

    private byte algorithmId(String algorithm) {
        return switch (algorithm) {
            case "AES/GCM/NoPadding" -> ALGO_AES_GCM;
            case "AES/CCM/NoPadding" -> ALGO_AES_CCM;
            case "AES/CBC/PKCS7Padding" -> ALGO_AES_CBC;
            case "AES/CTR/NoPadding" -> ALGO_AES_CTR;
            case "3DES/CBC/PKCS7Padding" -> ALGO_TDES_CBC;
            case "3DES/CBC/NoPadding" -> ALGO_TDES_CBC_NO_PADDING;
            case "ChaCha20-Poly1305" -> ALGO_CHACHA20_POLY1305;
            case "AES/CFB/NoPadding" -> ALGO_AES_CFB;
            case "AES/OFB/NoPadding" -> ALGO_AES_OFB;
            case "AES/ECB/PKCS7Padding" -> ALGO_AES_ECB;
            case "AES/CBC/NoPadding" -> ALGO_AES_CBC_NO_PADDING;
            case "AES/ECB/NoPadding" -> ALGO_AES_ECB_NO_PADDING;
            case "3DES/ECB/PKCS7Padding" -> ALGO_TDES_ECB;
            case "3DES/ECB/NoPadding" -> ALGO_TDES_ECB_NO_PADDING;
            case "DES/CBC/PKCS7Padding" -> ALGO_DES_CBC;
            case "DES/CBC/NoPadding" -> ALGO_DES_CBC_NO_PADDING;
            case "DES/ECB/PKCS7Padding" -> ALGO_DES_ECB;
            case "DES/ECB/NoPadding" -> ALGO_DES_ECB_NO_PADDING;
            case "XChaCha20-Poly1305" -> ALGO_XCHACHA20_POLY1305;
            case "ChaCha20" -> ALGO_CHACHA20;
            case "Salsa20" -> ALGO_SALSA20;
            default -> throw new IllegalArgumentException("Unsupported envelope encryption algorithm: " + algorithm);
        };
    }

    private String algorithmFromId(byte id) {
        return switch (id) {
            case ALGO_AES_GCM -> "AES/GCM/NoPadding";
            case ALGO_AES_CCM -> "AES/CCM/NoPadding";
            case ALGO_AES_CBC -> "AES/CBC/PKCS7Padding";
            case ALGO_AES_CTR -> "AES/CTR/NoPadding";
            case ALGO_TDES_CBC -> "3DES/CBC/PKCS7Padding";
            case ALGO_TDES_CBC_NO_PADDING -> "3DES/CBC/NoPadding";
            case ALGO_CHACHA20_POLY1305 -> "ChaCha20-Poly1305";
            case ALGO_AES_CFB -> "AES/CFB/NoPadding";
            case ALGO_AES_OFB -> "AES/OFB/NoPadding";
            case ALGO_AES_ECB -> "AES/ECB/PKCS7Padding";
            case ALGO_AES_CBC_NO_PADDING -> "AES/CBC/NoPadding";
            case ALGO_AES_ECB_NO_PADDING -> "AES/ECB/NoPadding";
            case ALGO_TDES_ECB -> "3DES/ECB/PKCS7Padding";
            case ALGO_TDES_ECB_NO_PADDING -> "3DES/ECB/NoPadding";
            case ALGO_DES_CBC -> "DES/CBC/PKCS7Padding";
            case ALGO_DES_CBC_NO_PADDING -> "DES/CBC/NoPadding";
            case ALGO_DES_ECB -> "DES/ECB/PKCS7Padding";
            case ALGO_DES_ECB_NO_PADDING -> "DES/ECB/NoPadding";
            case ALGO_XCHACHA20_POLY1305 -> "XChaCha20-Poly1305";
            case ALGO_CHACHA20 -> "ChaCha20";
            case ALGO_SALSA20 -> "Salsa20";
            default -> throw new IllegalArgumentException("Unsupported envelope algorithm ID: " + id);
        };
    }

    private void clearArray(byte[] array) {
        if (array != null) {
            java.util.Arrays.fill(array, (byte) 0);
        }
    }
}
