package com.cryptocarver.crypto;

import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.ArrayList;

/** Minimal strict BER-TLV parser with the EMV tag dictionary. */
public final class EmvTlv {
    private EmvTlv() { }
    private static final Map<String, String> NAMES = new java.util.HashMap<>();
    private static final Map<String, Integer> FIXED_LENGTHS = new java.util.HashMap<>();

    /** The data elements of EMV Book 3, annex A; those that each payment system defines for itself (9F50 to 9F7F) are not here. */
    static {
        // Application
        tag("4F", "Application Identifier (AID)");
        tag("50", "Application Label");
        tag("57", "Track 2 Equivalent Data");
        tag("5A", "Application PAN");
        tag("5F20", "Cardholder Name");
        tag("5F24", "Application Expiration Date", 3);
        tag("5F25", "Application Effective Date", 3);
        tag("5F28", "Issuer Country Code", 2);
        tag("5F2D", "Language Preference");
        tag("5F30", "Service Code", 2);
        tag("5F34", "PAN Sequence Number", 1);
        tag("5F50", "Issuer URL");
        tag("5F53", "International Bank Account Number (IBAN)");
        tag("5F54", "Bank Identifier Code (BIC)");
        tag("5F55", "Issuer Country Code (alpha-2)", 2);
        tag("5F56", "Issuer Country Code (alpha-3)", 3);
        tag("5F57", "Account Type", 1);
        tag("42", "Issuer Identification Number (IIN)", 3);
        tag("82", "Application Interchange Profile", 2);
        tag("84", "Dedicated File Name");
        tag("87", "Application Priority Indicator", 1);
        tag("88", "Short File Identifier (SFI)", 1);
        tag("8C", "Card Risk Management Data Object List 1 (CDOL1)");
        tag("8D", "Card Risk Management Data Object List 2 (CDOL2)");
        tag("8E", "Cardholder Verification Method (CVM) List");
        tag("8F", "Certification Authority Public Key Index (card)", 1);
        tag("90", "Issuer Public Key Certificate");
        tag("92", "Issuer Public Key Remainder");
        tag("93", "Signed Static Application Data");
        tag("94", "Application File Locator (AFL)");
        tag("97", "Transaction Certificate Data Object List (TDOL)");
        tag("9D", "Directory Definition File (DDF) Name");
        tag("9F05", "Application Discretionary Data");
        tag("9F07", "Application Usage Control", 2);
        tag("9F08", "Application Version Number (card)", 2);
        tag("9F0B", "Cardholder Name, Extended");
        tag("9F0D", "Issuer Action Code, Default", 5);
        tag("9F0E", "Issuer Action Code, Denial", 5);
        tag("9F0F", "Issuer Action Code, Online", 5);
        tag("9F10", "Issuer Application Data");
        tag("9F11", "Issuer Code Table Index", 1);
        tag("9F12", "Application Preferred Name");
        tag("9F13", "Last Online Application Transaction Counter Register", 2);
        tag("9F14", "Lower Consecutive Offline Limit", 1);
        tag("9F17", "PIN Try Counter", 1);
        tag("9F19", "Token Requestor ID", 6);
        tag("9F1F", "Track 1 Discretionary Data");
        tag("9F20", "Track 2 Discretionary Data");
        tag("9F23", "Upper Consecutive Offline Limit", 1);
        tag("9F24", "Payment Account Reference (PAR)", 29);
        tag("9F25", "Last 4 Digits of PAN", 2);
        tag("9F26", "Application Cryptogram", 8);
        tag("9F27", "Cryptogram Information Data", 1);
        tag("9F2D", "ICC PIN Encipherment Public Key Certificate");
        tag("9F2E", "ICC PIN Encipherment Public Key Exponent");
        tag("9F2F", "ICC PIN Encipherment Public Key Remainder");
        tag("9F32", "Issuer Public Key Exponent");
        tag("9F36", "Application Transaction Counter", 2);
        tag("9F38", "Processing Options Data Object List (PDOL)");
        tag("9F3B", "Application Reference Currency");
        tag("9F42", "Application Currency Code", 2);
        tag("9F43", "Application Reference Currency Exponent");
        tag("9F44", "Application Currency Exponent", 1);
        tag("9F45", "Data Authentication Code", 2);
        tag("9F46", "ICC Public Key Certificate");
        tag("9F47", "ICC Public Key Exponent");
        tag("9F48", "ICC Public Key Remainder");
        tag("9F49", "Dynamic Data Authentication Data Object List (DDOL)");
        tag("9F4A", "Static Data Authentication Tag List");
        tag("9F4B", "Signed Dynamic Application Data");
        tag("9F4C", "ICC Dynamic Number");
        tag("9F4D", "Log Entry", 2);
        tag("9F4F", "Log Format");
        // Terminal and transaction
        tag("5F2A", "Transaction Currency Code", 2);
        tag("5F36", "Transaction Currency Exponent", 1);
        tag("81", "Amount, Authorised (Binary)", 4);
        tag("95", "Terminal Verification Results", 5);
        tag("98", "Transaction Certificate Hash Value", 20);
        tag("99", "Transaction PIN Data");
        tag("9A", "Transaction Date", 3);
        tag("9B", "Transaction Status Information", 2);
        tag("9C", "Transaction Type", 1);
        tag("9F01", "Acquirer Identifier", 6);
        tag("9F02", "Amount, Authorised", 6);
        tag("9F03", "Amount, Other", 6);
        tag("9F04", "Amount, Other (Binary)", 4);
        tag("9F06", "Application Identifier (terminal)");
        tag("9F09", "Application Version Number (terminal)", 2);
        tag("9F15", "Merchant Category Code", 2);
        tag("9F16", "Merchant Identifier", 15);
        tag("9F1A", "Terminal Country Code", 2);
        tag("9F1B", "Terminal Floor Limit", 4);
        tag("9F1C", "Terminal Identification", 8);
        tag("9F1D", "Terminal Risk Management Data");
        tag("9F1E", "Interface Device (IFD) Serial Number", 8);
        tag("9F21", "Transaction Time", 3);
        tag("9F22", "Certification Authority Public Key Index (terminal)", 1);
        tag("9F33", "Terminal Capabilities", 3);
        tag("9F34", "Cardholder Verification Method (CVM) Results", 3);
        tag("9F35", "Terminal Type", 1);
        tag("9F37", "Unpredictable Number", 4);
        tag("9F39", "Point-of-Service (POS) Entry Mode", 1);
        tag("9F3A", "Amount, Reference Currency", 4);
        tag("9F3C", "Transaction Reference Currency Code", 2);
        tag("9F3D", "Transaction Reference Currency Exponent", 1);
        tag("9F40", "Additional Terminal Capabilities", 5);
        tag("9F41", "Transaction Sequence Counter");
        tag("9F4E", "Merchant Name and Location");
        // Issuer
        tag("71", "Issuer Script Template 1");
        tag("72", "Issuer Script Template 2");
        tag("86", "Issuer Script Command");
        tag("89", "Authorisation Code", 6);
        tag("8A", "Authorization Response Code", 2);
        tag("91", "Issuer Authentication Data");
        tag("9F18", "Issuer Script Identifier", 4);
        // Templates
        tag("61", "Application Template");
        tag("6F", "File Control Information (FCI) Template");
        tag("70", "EMV Record Template");
        tag("73", "Directory Discretionary Template");
        tag("77", "Response Message Template Format 2");
        tag("80", "Response Message Template Format 1");
        tag("83", "Command Template");
        tag("A5", "FCI Proprietary Template");
        tag("BF0C", "FCI Issuer Discretionary Data");
    }

    private static void tag(String tag, String name) { NAMES.put(tag, name); }
    private static void tag(String tag, String name, int length) {
        tag(tag, name);
        FIXED_LENGTHS.put(tag, length);
    }

    /** Those that the summary tells. */
    private static final List<String> SUMMARY = List.of("9F02", "9F03", "5F2A", "9F1A", "9A", "9C", "9F36", "9F27", "9F26");
    /** What the terminal puts in: with any of it, the data are those of a transaction. */
    private static final List<String> OF_A_TRANSACTION = List.of("5F2A", "95", "9A", "9C", "9F02", "9F03", "9F37");

    public record Item(String tag, String name, int length, String value, boolean constructed, List<Item> children) { }
    /** A non-cryptographic structural assessment of a decoded EMV data set. */
    public record Analysis(int topLevelItems, int totalItems, int totalValueBytes,
            Map<String, String> firstValues, List<String> warnings) { }
    /** Exact DOL material, including zero-filled fields, for reproducible ARQC inputs. */
    public record DolField(String tag, String name, int length, String value, boolean supplied) { }
    public record DolBuildResult(String data, List<DolField> fields, List<String> warnings) { }

    public static String interpretation(Item item) {
        String value = item.value();
        return switch (item.tag()) {
            case "9F02", "9F03" -> "amount minor units: " + bcd(value);
            case "5A" -> "PAN: " + bcd(value).replaceAll("F$", "");
            case "5F24" -> bcdDate("expiry", value);
            case "5F25" -> bcdDate("date", value);
            case "9A" -> bcdDate("date", value);
            case "5F2A", "9F42" -> numericCode("currency", value, EmvTlv::currencyName);
            case "9F1A", "5F28" -> numericCode("country", value, EmvTlv::countryName);
            case "9F36" -> "counter: " + Integer.parseInt(value, 16);
            case "5F2D" -> "language: " + new String(hexToBytes(value), java.nio.charset.StandardCharsets.US_ASCII);
            case "50", "9F12" -> "label: " + new String(hexToBytes(value), java.nio.charset.StandardCharsets.US_ASCII);
            case "57" -> "track 2: " + bcd(value).replace('D', '=');
            case "9F27" -> "cryptogram type: " + cryptogramType(value);
            case "9C" -> "transaction type: " + transactionType(value);
            default -> "";
        };
    }

    /** Produces a compact assessment suitable for a UI or a batch report. */
    public static Analysis analyze(String hex) {
        List<Item> roots = parse(hex);
        List<Item> flat = new ArrayList<>(); flatten(roots, flat);
        Map<String, String> firstValues = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>(); int valueBytes = 0;
        for (Item item : flat) {
            valueBytes += item.length();
            if (!item.constructed()) firstValues.putIfAbsent(item.tag(), item.value());
            Integer expected = FIXED_LENGTHS.get(item.tag());
            if (expected != null && item.length() != expected) {
                warnings.add(item.tag() + " declares " + item.length() + " bytes; EMV commonly expects " + expected);
            }
        }
        // A card that says what it is, or a record of it, has neither of them.
        boolean transaction = OF_A_TRANSACTION.stream().anyMatch(firstValues::containsKey);
        if (transaction && !firstValues.containsKey("9F02")) warnings.add("9F02 Amount, Authorised is not present");
        if ((transaction || firstValues.containsKey("9F27")) && !firstValues.containsKey("9F26")) warnings.add("9F26 Application Cryptogram is not present");
        if (firstValues.containsKey("9F26") && !firstValues.containsKey("9F27")) warnings.add("9F26 is present without 9F27 Cryptogram Information Data");
        return new Analysis(roots.size(), flat.size(), valueBytes, Map.copyOf(firstValues), List.copyOf(warnings));
    }

    /** Whether {@link #transactionSummary} has something to tell: what a card says of itself has none of it. */
    public static boolean hasTransactionFields(Analysis analysis) {
        return SUMMARY.stream().anyMatch(analysis.firstValues()::containsKey);
    }

    /** Formats the key transaction fields without treating this as an ARQC verification. */
    public static String transactionSummary(Analysis analysis) {
        StringBuilder out = new StringBuilder(); Map<String, String> values = analysis.firstValues();
        if (values.containsKey("9F02")) appendSummary(out, "Amount, authorised", interpretation(new Item("9F02", "", 6, values.get("9F02"), false, List.of())));
        if (values.containsKey("9F03")) appendSummary(out, "Amount, other", interpretation(new Item("9F03", "", 6, values.get("9F03"), false, List.of())));
        if (values.containsKey("5F2A")) appendSummary(out, "Currency", interpretation(new Item("5F2A", "", 2, values.get("5F2A"), false, List.of())));
        if (values.containsKey("9F1A")) appendSummary(out, "Terminal country", interpretation(new Item("9F1A", "", 2, values.get("9F1A"), false, List.of())));
        if (values.containsKey("9A")) appendSummary(out, "Date", interpretation(new Item("9A", "", 3, values.get("9A"), false, List.of())));
        if (values.containsKey("9C")) appendSummary(out, "Transaction type", transactionType(values.get("9C")));
        if (values.containsKey("9F36")) appendSummary(out, "ATC", interpretation(new Item("9F36", "", 2, values.get("9F36"), false, List.of())));
        if (values.containsKey("9F27")) appendSummary(out, "Cryptogram type", cryptogramType(values.get("9F27")));
        if (values.containsKey("9F26")) appendSummary(out, "Application cryptogram", values.get("9F26"));
        if (out.isEmpty()) out.append("No common transaction fields found.");
        return out.toString();
    }

    private static void appendSummary(StringBuilder out, String label, String value) { if (value != null && !value.isBlank()) out.append(label).append(": ").append(value).append("\n"); }
    private static void flatten(List<Item> items, List<Item> output) { for (Item item : items) { output.add(item); flatten(item.children(), output); } }
    private static String bcdDate(String label, String value) { String bcd = bcd(value); return bcd.length() == 6 && !bcd.startsWith("(") ? label + ": 20" + bcd.substring(0, 2) + "-" + bcd.substring(2, 4) + "-" + bcd.substring(4, 6) : label + ": invalid BCD date"; }
    /** ISO 4217 and ISO 3166 numeric codes travel as BCD (format n 3), so 0978 reads 978, not 0x0978. */
    private static String numericCode(String label, String value, java.util.function.IntFunction<String> name) {
        if (!value.matches("[0-9]{4}")) return label + ": invalid BCD code";
        int code = Integer.parseInt(value, 10);
        return label + ": " + name.apply(code) + " (" + String.format(java.util.Locale.ROOT, "%03d", code) + ")";
    }
    private static String currencyName(int code) { return switch (code) { case 978 -> "EUR"; case 840 -> "USD"; case 826 -> "GBP"; case 392 -> "JPY"; default -> "ISO 4217 numeric"; }; }
    private static String countryName(int code) { return switch (code) { case 724 -> "Spain"; case 250 -> "France"; case 276 -> "Germany"; case 380 -> "Italy"; case 826 -> "United Kingdom"; case 840 -> "United States"; default -> "ISO 3166 numeric"; }; }
    private static String transactionType(String value) { return switch (value == null ? "" : value.toUpperCase(java.util.Locale.ROOT)) { case "00" -> "purchase"; case "01" -> "cash advance"; case "09" -> "purchase with cashback"; case "20" -> "return/refund"; default -> "EMV code " + value; }; }
    private static String cryptogramType(String value) { if (value == null || value.length() != 2) return "invalid CID"; int cid = Integer.parseInt(value, 16); return switch (cid & 0xC0) { case 0x00 -> "AAC (decline)"; case 0x40 -> "TC (offline approval)"; case 0x80 -> "ARQC (online authorization request)"; default -> "RFU"; }; }

    /** Parses a CDOL/DDOL value: tag followed by its one-byte requested length. */
    public static List<Item> parseDol(String hex) {
        String value = hex == null ? "" : hex.replaceAll("\\s+", "").toUpperCase(java.util.Locale.ROOT);
        if (!value.matches("[0-9A-F]*") || (value.length() & 1) != 0) throw new IllegalArgumentException("DOL must be even-length hexadecimal");
        byte[] data = new byte[value.length() / 2];
        for (int i = 0; i < data.length; i++) data[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        java.util.ArrayList<Item> fields = new java.util.ArrayList<>(); int p = 0;
        while (p < data.length) {
            int start = p, first = data[p++] & 0xFF;
            if ((first & 0x1F) == 0x1F) { do { if (p >= data.length) throw new IllegalArgumentException("Truncated DOL tag"); } while ((data[p++] & 0x80) != 0); }
            if (p >= data.length) throw new IllegalArgumentException("Missing requested length in DOL");
            String tag = hex(data, start, p); int length = data[p++] & 0xFF;
            fields.add(new Item(tag, NAMES.getOrDefault(tag, "Unknown EMV tag"), length, "", false, List.of()));
        }
        return fields;
    }

    /** Builds the exact byte sequence requested by a CDOL/DDOL; missing values are zero-filled. */
    public static String buildDol(String dolHex, Map<String, String> valuesByTag) {
        return buildDolDetailed(dolHex, valuesByTag).data();
    }

    /** Builds a DOL while retaining exactly which values were supplied or zero-filled. */
    public static DolBuildResult buildDolDetailed(String dolHex, Map<String, String> valuesByTag) {
        StringBuilder out = new StringBuilder();
        Map<String, String> values = new LinkedHashMap<>();
        if (valuesByTag != null) valuesByTag.forEach((tag, value) -> values.put(tag == null ? "" : tag.trim().toUpperCase(java.util.Locale.ROOT), value));
        List<DolField> fields = new ArrayList<>(); List<String> warnings = new ArrayList<>(); java.util.Set<String> requested = new java.util.HashSet<>();
        for (Item field : parseDol(dolHex)) {
            requested.add(field.tag());
            String value = values.get(field.tag());
            if (value == null || value.isBlank()) {
                String zero = "00".repeat(field.length()); out.append(zero);
                fields.add(new DolField(field.tag(), field.name(), field.length(), zero, false));
                warnings.add(field.tag() + " was not supplied and was zero-filled (" + field.length() + " bytes)");
                continue;
            }
            String normalized = value.replaceAll("\\s+", "").toUpperCase(java.util.Locale.ROOT);
            if (!normalized.matches("[0-9A-F]*") || normalized.length() != field.length() * 2) {
                throw new IllegalArgumentException("DOL value for " + field.tag() + " must be exactly " + field.length() + " bytes of hexadecimal");
            }
            out.append(normalized);
            fields.add(new DolField(field.tag(), field.name(), field.length(), normalized, true));
        }
        for (String tag : values.keySet()) if (!requested.contains(tag)) warnings.add(tag + " was supplied but is not requested by this DOL");
        return new DolBuildResult(out.toString(), List.copyOf(fields), List.copyOf(warnings));
    }

    private static String bcd(String hex) {
        if (!hex.matches("[0-9A-F]+") || hex.matches(".*[A-CE].*")) return "(not valid BCD)";
        return hex;
    }

    private static byte[] hexToBytes(String hex) {
        byte[] bytes = new byte[hex.length() / 2];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        return bytes;
    }

    public static List<Item> parse(String hex) {
        String value = hex == null ? "" : hex.replaceAll("\\s+", "").toUpperCase(java.util.Locale.ROOT);
        if (value.isEmpty() || !value.matches("[0-9A-F]+") || (value.length() & 1) != 0) throw new IllegalArgumentException("TLV must be non-empty even-length hexadecimal");
        byte[] bytes = new byte[value.length() / 2];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        return parse(bytes, 0, bytes.length).items;
    }
    private static Result parse(byte[] data, int start, int end) {
        java.util.ArrayList<Item> items = new java.util.ArrayList<>(); int p = start;
        while (p < end) {
            int tagStart = p; int first = data[p++] & 0xFF;
            if ((first & 0x1F) == 0x1F) { do { if (p >= end) throw new IllegalArgumentException("Truncated multi-byte TLV tag"); } while ((data[p++] & 0x80) != 0); }
            String tag = hex(data, tagStart, p); boolean constructed = (first & 0x20) != 0;
            if (p >= end) throw new IllegalArgumentException("Missing length for tag " + tag);
            int lengthByte = data[p++] & 0xFF, length;
            if ((lengthByte & 0x80) == 0) length = lengthByte;
            else { int count = lengthByte & 0x7F; if (count == 0 || count > 3 || p + count > end) throw new IllegalArgumentException("Invalid length for tag " + tag); length = 0; for (int i=0;i<count;i++) length=(length<<8)|(data[p++]&0xFF); }
            if (p + length > end) throw new IllegalArgumentException("Truncated value for tag " + tag);
            int valueStart = p; p += length;
            List<Item> children = constructed ? parse(data, valueStart, p).items : List.of();
            items.add(new Item(tag, NAMES.getOrDefault(tag, "Unknown EMV tag"), length, hex(data, valueStart, p), constructed, children));
        }
        return new Result(items);
    }
    private record Result(List<Item> items) { }
    private static String hex(byte[] data, int start, int end) { StringBuilder out = new StringBuilder((end-start)*2); for(int i=start;i<end;i++) out.append(String.format("%02X",data[i])); return out.toString(); }
}
