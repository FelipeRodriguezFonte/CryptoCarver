package com.cryptocarver.crypto;

import com.cryptocarver.model.payments.PaymentProfile;
import com.cryptocarver.util.DataConverter;

public class PaymentProfileVerifier {

    public static VerificationResult verify(PaymentProfile p) {
        try {
            switch (p.getType()) {
                case DUKPT_TDES:
                    verifyDukptTdes(p);
                    break;
                case DUKPT_AES:
                    verifyDukptAes(p);
                    break;
                case TR31:
                    verifyTr31(p);
                    break;
                case EMV:
                    verifyEmv(p);
                    break;
                case PIN:
                    verifyPin(p);
                    break;
                case SECURE_MESSAGING:
                    verifySecureMessaging(p);
                    break;
                default:
                    throw new IllegalArgumentException("Unknown profile type: " + p.getType());
            }

            if (p.getExpectedResult() == PaymentProfile.ExpectedResult.FAILURE) {
                return new VerificationResult(false, "Profile expected FAILURE but succeeded unexpectedly.");
            }

            return new VerificationResult(true, "Profile verified successfully.");

        } catch (Exception e) {
            if (p.getExpectedResult() == PaymentProfile.ExpectedResult.SUCCESS) {
                return new VerificationResult(false, "Profile expected SUCCESS but failed: " + e.getMessage());
            } else {
                // Passed negative test. Verify the error fragment.
                String expectedFragment = p.getExpectedErrorFragment();
                if (expectedFragment != null && !expectedFragment.isEmpty()) {
                    String errorMessage = e.getMessage() == null ? e.toString() : e.getMessage();
                    if (errorMessage.contains(expectedFragment)) {
                        return new VerificationResult(true, "Negative profile verified successfully. Caught expected error: " + errorMessage);
                    } else {
                        return new VerificationResult(false, "Profile expected error containing '" + expectedFragment + "' but got '" + errorMessage + "'");
                    }
                } else {
                    return new VerificationResult(true, "Negative profile verified successfully.");
                }
            }
        }
    }

    private static void verifyDukptTdes(PaymentProfile p) throws Exception {
        String bdk = p.getInput("bdk");
        String ksn = p.getInput("ksn");
        DukptKsn.parseTdes(ksn);
        String ipek = DukptKsn.deriveIpek(bdk, ksn);

        if (p.getOutputs().containsKey("ipek")) {
            if (!p.getOutput("ipek").equalsIgnoreCase(ipek)) {
                throw new Exception("IPEK mismatch");
            }
        }
        if (p.getOutputs().containsKey("workingKey")) {
            String usage = p.getParameter("usage");
            DukptKsn.TdesKeyUsage keyUsage = usage != null && usage.toLowerCase().contains("mac")
                    ? DukptKsn.TdesKeyUsage.MAC_REQUEST : DukptKsn.TdesKeyUsage.PIN_ENCRYPTION;
            String workingKey = DukptKsn.deriveWorkingKey(ipek, ksn, keyUsage).workingKeyHex();
            if (!p.getOutput("workingKey").equalsIgnoreCase(workingKey)) {
                throw new Exception("DUKPT working key mismatch");
            }
        }
    }

    private static void verifyDukptAes(PaymentProfile p) throws Exception {
        String bdk = p.getInput("bdk");
        String ksn = p.getInput("ksn");
        String usage = p.getParameters().getOrDefault("usage", "");
        AesDukpt.KeyUsage keyUsage = usage.contains("MAC") ? AesDukpt.KeyUsage.MAC_GENERATION
                : usage.contains("Data") ? AesDukpt.KeyUsage.DATA_ENCRYPTION_ENCRYPT : AesDukpt.KeyUsage.PIN_ENCRYPTION;
        String workingKey = AesDukpt.deriveWorkingKey(bdk, ksn, keyUsage, aesKeyType(p)).workingKeyHex();
        if (p.getOutputs().containsKey("workingKey") && !p.getOutput("workingKey").equalsIgnoreCase(workingKey)) {
            throw new Exception("AES Working key mismatch");
        }
    }

    /** The size of the key that is derived, which the name of the scheme ends with: "DUKPT AES-128". */
    private static AesDukpt.KeyType aesKeyType(PaymentProfile p) {
        String scheme = p.getParameter("scheme");
        return scheme.endsWith("256") ? AesDukpt.KeyType.AES256 : scheme.endsWith("192") ? AesDukpt.KeyType.AES192 : AesDukpt.KeyType.AES128;
    }

    private static void verifyTr31(PaymentProfile p) throws Exception {
        String kbpk = p.getInput("kbpk");
        String keyToWrap = p.getInput("keyToWrap");

        char version = p.getParameter("version").charAt(0);
        char algorithm = p.getParameter("algorithm").charAt(0);
        String usage = p.getParameter("usage").substring(0, 2);
        char mode = p.getParameter("mode").charAt(0);
        char exportability = p.getParameter("exportability").charAt(0);
        String optionalBlocks = p.getInput("optionalBlocks") != null ? p.getInput("optionalBlocks") : "";

        String block = TR31Operations.wrapKey(kbpk, keyToWrap, usage, version, algorithm, mode, exportability, optionalBlocks);

        if (p.getOutputs().containsKey("header")) {
            if (!block.startsWith(p.getOutput("header"))) {
                throw new Exception("Header mismatch: expected " + p.getOutput("header") + " but got " + block.substring(0, Math.min(block.length(), p.getOutput("header").length())));
            }
        }

        if (p.getOutputs().containsKey("keyBlock")) {
            if (!block.equalsIgnoreCase(p.getOutput("keyBlock"))) {
                throw new Exception("TR-31 block mismatch");
            }
        }

        // Unwrap and verify
        String unwrappedKey = TR31Operations.unwrapKey(kbpk, block);
        if (!keyToWrap.equalsIgnoreCase(unwrappedKey)) {
            throw new Exception("Unwrapped key mismatch: expected " + keyToWrap + " but got " + unwrappedKey);
        }
    }

    private static void verifyEmv(PaymentProfile p) throws Exception {
        String imk = p.getInput("imk");
        String pan = p.getInput("pan");
        String panSeq = p.getInput("panSeq");
        String atc = p.getInput("atc");

        String iccMasterKey = EMVOperations.deriveICCMasterKey(imk, pan, panSeq,
                EMVOperations.IccMasterKeyMethod.AUTO).key();
        String sessionKey = EMVOperations.deriveSessionKey(iccMasterKey, atc, "");

        if (p.getOutputs().containsKey("iccMasterKey")) {
            if (!p.getOutput("iccMasterKey").equalsIgnoreCase(iccMasterKey)) {
                throw new Exception("ICC Master Key mismatch");
            }
        }
        if (p.getOutputs().containsKey("sessionKey")) {
            if (!p.getOutput("sessionKey").equalsIgnoreCase(sessionKey)) {
                throw new Exception("Session Key mismatch");
            }
        }

        if (p.getInputs().containsKey("transactionData")) {
            String txnData = p.getInput("transactionData");
            String arqc = EMVOperations.generateARQC(sessionKey, txnData, 1);
            if (p.getOutputs().containsKey("arqc")) {
                if (!p.getOutput("arqc").equalsIgnoreCase(arqc)) {
                    throw new Exception("ARQC mismatch");
                }
            }
        }

        if (p.getInputs().containsKey("arqc") && p.getInputs().containsKey("arc")) {
            String arqc = p.getInput("arqc");
            String arc = p.getInput("arc");
            String arpc = EMVOperations.generateARPC_Method1(sessionKey, arqc, arc);
            if (p.getOutputs().containsKey("arpc")) {
                if (!p.getOutput("arpc").equalsIgnoreCase(arpc)) {
                    throw new Exception("ARPC mismatch");
                }
            }
        }
    }

    private static void verifyPin(PaymentProfile p) throws Exception {
        String format = p.getParameter("format");
        if (format == null) {
            throw new IllegalArgumentException("PIN profile missing mandatory 'format' parameter");
        }

        if ("Translate".equals(p.getParameter("method"))) {
            String inPinBlock = p.getInput("inPinBlock");
            String inKey = p.getInput("inKey");
            String outKey = p.getInput("outKey");
            String inPan = p.getInput("inPan");
            String outPan = p.getInput("outPan");
            String inFormat = p.getInput("inFormat");
            String outFormat = p.getInput("outFormat");

            if (inKey.length() < 16) throw new IllegalArgumentException("inKey too short");
            if (outKey.length() < 16) throw new IllegalArgumentException("outKey too short");

            // Decrypt with inKey
            byte[] inPinBlockBytes = DataConverter.hexToBytes(inPinBlock);
            byte[] inKeyBytes = DataConverter.hexToBytes(inKey);
            byte[] clearInBlockBytes = PaymentOperations.decryptDesEcb(inPinBlockBytes, inKeyBytes);
            String clearInBlock = DataConverter.bytesToHex(clearInBlockBytes);

            String clearOutBlock = PaymentOperations.translatePinBlock(clearInBlock, inPan != null ? inPan : outPan, inFormat, outFormat);

            byte[] outKeyBytes = DataConverter.hexToBytes(outKey);
            byte[] clearOutBlockBytes = DataConverter.hexToBytes(clearOutBlock);
            byte[] outPinBlockBytes = PaymentOperations.encryptDesEcb(clearOutBlockBytes, outKeyBytes);
            String calculatedOutBlock = DataConverter.bytesToHex(outPinBlockBytes);

            String expectedOutBlock = p.getOutput("outPinBlock");
            if (expectedOutBlock == null) {
                // Try alternate name
                expectedOutBlock = p.getOutput("pinBlock");
            }
            if (expectedOutBlock != null && !calculatedOutBlock.equalsIgnoreCase(expectedOutBlock)) {
                throw new IllegalStateException("Translation failed. Expected: " + expectedOutBlock + ", Got: " + calculatedOutBlock);
            }
        } else {
            String pan = p.getInput("pan");
            String key = p.getInput("key");
            String pin = p.getInput("pin") != null ? p.getInput("pin") : p.getOutput("pin");

            boolean iso4 = format.replace("ISO ", "").replace("ISO-", "").trim().equals("4");
            if (iso4 && key != null) {
                // Format 4 is AES with the PAN bound between two encryptions, not TDES over a clear block.
                byte[] keyBytes = DataConverter.hexToBytes(key);
                if (p.getInputs().containsKey("pinBlock") && p.getOutputs().containsKey("pin")) {
                    if (!p.getOutput("pin").equals(PaymentOperations.decipherPinBlockISO4(keyBytes, p.getInput("pinBlock"), pan))) {
                        throw new Exception("Decoded PIN mismatch");
                    }
                }
                // The random PIN-field padding makes an ISO-4 block unrepeatable, so an
                // expected enciphered block cannot be recomputed; decipher it instead.
                else if (p.getOutputs().containsKey("pinBlock")) {
                    if (!pin.equals(PaymentOperations.decipherPinBlockISO4(keyBytes, p.getOutput("pinBlock"), pan))) {
                        throw new Exception("PIN block mismatch");
                    }
                }
            } else if (p.getInputs().containsKey("pinBlock") && key != null && p.getOutputs().containsKey("pin")) {
                // Test decryption instead
                byte[] keyBytes = DataConverter.hexToBytes(key);
                byte[] encBytes = DataConverter.hexToBytes(p.getInput("pinBlock"));
                byte[] clearBytes = PaymentOperations.decryptDesEcb(encBytes, keyBytes);
                String decClearBlock = DataConverter.bytesToHex(clearBytes).toUpperCase();

                String expectedFormatName = "Format " + format.replace("ISO ", "") + " (ISO-" + format.replace("ISO ", "") + ")";
                String decodedPin = PaymentOperations.decodePinBlock(decClearBlock, pan == null ? "" : pan, expectedFormatName);

                if (!p.getOutput("pin").equals(decodedPin)) {
                    throw new Exception("Decoded PIN mismatch");
                }
            } else if (key != null) {
                String clearPinBlock = PaymentOperations.encodePinBlock(pin, pan == null ? "" : pan, "Format " + format.replace("ISO ", "") + " (ISO-" + format.replace("ISO ", "") + ")");
                byte[] keyBytes = DataConverter.hexToBytes(key);
                byte[] clearBytes = DataConverter.hexToBytes(clearPinBlock);
                byte[] encBytes = PaymentOperations.encryptDesEcb(clearBytes, keyBytes);
                String pinBlock = DataConverter.bytesToHex(encBytes).toUpperCase();

                if (p.getOutputs().containsKey("pinBlock") && !p.getOutput("pinBlock").equalsIgnoreCase(pinBlock)) {
                    throw new Exception("PIN block mismatch");
                }
            }
        }
    }

    private static void verifySecureMessaging(PaymentProfile p) throws Exception {
        String mac = EmvSecureMessaging.commandMac(p.getInput("sessionKey"), p.getInput("header"), p.getInput("atc"),
                p.getInput("ac"), p.getInput("data"));

        if (p.getOutputs().containsKey("mac")) {
            if (!p.getOutput("mac").equalsIgnoreCase(mac)) {
                throw new Exception("Script MAC mismatch");
            }
        }
    }
}
