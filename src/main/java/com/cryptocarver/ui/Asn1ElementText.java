package com.cryptocarver.ui;

import com.cryptocarver.asn1.ASN1TreeNode;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.util.DataConverter;

import java.math.BigInteger;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** How an element of an ASN.1 structure is named, typed and written on screen. */
final class Asn1ElementText {
    private static final Pattern TAGGED = Pattern.compile("\\[\\d+\\] (?:EXPLICIT|IMPLICIT)$");

    private Asn1ElementText() { }

    /** What the structure calls it, such as "digestAlgorithms"; empty when only its type is known. */
    static String name(ASN1TreeNode node) { return node.getName() == null ? "" : node.getName(); }

    /** The ASN.1 type, or the context tag of an element that has one of its own. */
    static String type(ASN1TreeNode node) {
        Matcher tagged = TAGGED.matcher(node.getLabel());
        return tagged.find() ? tagged.group() : node.getTag();
    }

    /** The name for a row: of "version CMSVersion", the field and not what the standard calls its type. */
    static String shortName(ASN1TreeNode node) { return name(node).replaceFirst("^(\\p{Ll}\\w*) \\p{Lu}\\w*$", "$1"); }

    /** The type for a row, where the usual abbreviation says the same. */
    static String shortType(ASN1TreeNode node) {
        String type = type(node);
        return type.equals("OBJECT IDENTIFIER") ? "OID" : type;
    }

    /** The name when it has one, and its type otherwise: what the tree shows in the row. */
    static String title(ASN1TreeNode node) {
        String name = name(node);
        return name.isEmpty() ? type(node) : name;
    }

    /** The whole value, with bytes as hexadecimal without blanks; for a group, how many elements it has. */
    static String value(ASN1TreeNode node) {
        if (node.getText() != null) return "\"" + node.getText() + "\"";
        byte[] content = node.getContent();
        if (content != null) {
            if (!node.getTag().equals("INTEGER")) return DataConverter.bytesToHex(content);
            BigInteger number = new BigInteger(content);
            return number.bitLength() <= 32 ? node.getDecodedValue() : number.toString();
        }
        if (node.getTag().equals("SEQUENCE") || node.getTag().equals("SET")) {
            int elements = node.getChildren().size();
            return text(elements == 1 ? "module.asn1.element.one" : "module.asn1.element.many", elements);
        }
        if (node.getTag().equals("UNKNOWN")) return DataConverter.bytesToHex(node.getRawValue());
        if (!node.getChildren().isEmpty()) return node.getTag().equals("OCTET STRING") ? text("module.asn1.element.nested") : "";
        return node.getDecodedValue() == null ? "" : node.getDecodedValue();
    }

    /** The value to read and to copy: as text or number when it is one, and all its bytes when it groups others. */
    static String reading(ASN1TreeNode node) {
        if (node.getText() != null) return node.getText();
        if (groups(node) || node.getTag().equals("UNKNOWN")) return DataConverter.bytesToHex(node.getRawValue());
        if (node.getTag().equals("INTEGER") && node.getContent() != null) return new BigInteger(node.getContent()).toString();
        String value = value(node);
        return node.getTag().equals("OBJECT IDENTIFIER") ? value.replaceFirst("\\s.*", "") : value;
    }

    /** What the registry calls an object identifier; empty when it does not know it. */
    static String oidName(ASN1TreeNode node) {
        String value = node.getTag().equals("OBJECT IDENTIFIER") ? node.getDecodedValue() : "";
        int name = value.indexOf(" (");
        return name < 0 ? "" : value.substring(name + 2, value.length() - 1);
    }

    /** Whether it only holds other elements. */
    static boolean groups(ASN1TreeNode node) {
        return !node.getChildren().isEmpty() || node.getTag().equals("SEQUENCE") || node.getTag().equals("SET");
    }

    /** The bytes of the content, when the value on screen is another way of writing them. */
    static String contentHex(ASN1TreeNode node) {
        byte[] content = node.getContent();
        return content == null || content.length == 0 || node.getText() == null && !node.getTag().equals("INTEGER")
                ? "" : DataConverter.bytesToHex(content);
    }

    /** Where it is and how long, with its header apart. */
    static String place(ASN1TreeNode node) {
        int header = headerLength(node.getRawValue());
        String what = name(node).isEmpty() ? "" : type(node) + " · ";
        if (groups(node) && !value(node).isEmpty()) what += value(node) + " · ";
        return what + text("module.asn1.element.place", offset(node), node.getLength(), header,
                Math.max(0, node.getLength() - header));
    }

    static String offset(ASN1TreeNode node) { return String.format("%04X", node.getOffset()); }

    /** Whether the words are in its name, its type, its value or its bytes. */
    static boolean matches(ASN1TreeNode node, String words) {
        String wanted = words.strip().toLowerCase(Locale.ROOT);
        if (wanted.isEmpty()) return true;
        if (node.getLabel().toLowerCase(Locale.ROOT).contains(wanted) || type(node).toLowerCase(Locale.ROOT).contains(wanted)
                || value(node).toLowerCase(Locale.ROOT).contains(wanted)) return true;
        String bytes = wanted.replaceAll("[\\s:]", "");
        return node.getChildren().isEmpty() && bytes.matches("(?:[0-9a-f]{2}){2,}") && node.getRawValue() != null
                && DataConverter.bytesToHex(node.getRawValue()).toLowerCase(Locale.ROOT).contains(bytes);
    }

    private static int headerLength(byte[] encoded) {
        if (encoded == null || encoded.length < 2) return 0;
        int index = 1;
        if ((encoded[0] & 0x1F) == 0x1F) while (index < encoded.length && (encoded[index++] & 0x80) != 0) { }
        if (index >= encoded.length) return encoded.length;
        int length = encoded[index++] & 0xFF;
        return length > 0x80 ? Math.min(encoded.length, index + (length & 0x7F)) : index;
    }

    private static String text(String key, Object... arguments) { return I18nService.getInstance().text(key, arguments); }
}
