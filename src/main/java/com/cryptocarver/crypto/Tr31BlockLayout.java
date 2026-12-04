package com.cryptocarver.crypto;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Field-by-field layout of a TR-31 key block (offset / field / value / meaning). Offsets and lengths are in
 * characters of the key block, which TR-31 defines as ASCII. The layout never throws on malformed input: it
 * records warnings and keeps whatever it can place. It is read-only and does no cryptography.
 *
 * <p>The authenticator length per version mirrors {@code TR31} (A/C: 4 bytes, B: 8 bytes, D: 16 bytes).
 */
public final class Tr31BlockLayout {
    public enum SectionType { HEADER, OPTIONAL_BLOCKS, ENCRYPTED_KEY_DATA, AUTHENTICATOR }

    public record Segment(int offset, int length, String field, String value, String meaning) { }

    /** @param bytes size in bytes for encrypted data and authenticator, -1 otherwise */
    public record Section(SectionType type, List<Segment> segments, int characters, int bytes) { }

    private final String keyBlock;
    private final List<Section> sections;
    private final List<String> warnings;
    private final String versionId, usage, algorithm, modeOfUse;
    private final int optionalBlockCount;
    private final int declaredLength;

    private Tr31BlockLayout(String keyBlock, List<Section> sections, List<String> warnings, String versionId,
            String usage, String algorithm, String modeOfUse, int optionalBlockCount, int declaredLength) {
        this.keyBlock = keyBlock;
        this.sections = List.copyOf(sections);
        this.warnings = List.copyOf(warnings);
        this.versionId = versionId;
        this.usage = usage;
        this.algorithm = algorithm;
        this.modeOfUse = modeOfUse;
        this.optionalBlockCount = optionalBlockCount;
        this.declaredLength = declaredLength;
    }

    public String keyBlock() { return keyBlock; }
    public List<Section> sections() { return sections; }
    public List<String> warnings() { return warnings; }
    /** Header values; null when the block is too short to carry them. */
    public String versionId() { return versionId; }
    public String usage() { return usage; }
    public String algorithm() { return algorithm; }
    public String modeOfUse() { return modeOfUse; }
    public int optionalBlockCount() { return optionalBlockCount; }
    /** Declared key block length, or -1 when it is not a number. */
    public int declaredLength() { return declaredLength; }

    public List<Segment> segments() {
        List<Segment> all = new ArrayList<>();
        for (Section section : sections) all.addAll(section.segments());
        return all;
    }

    public Section section(SectionType type) {
        return sections.stream().filter(s -> s.type() == type).findFirst().orElseThrow();
    }

    /** Authenticator length in characters for the version, or -1 for an unknown version. */
    public static int authenticatorCharacters(char version) {
        return switch (version) {
            case 'A', 'C' -> 8;
            case 'B' -> 16;
            case 'D' -> 32;
            default -> -1;
        };
    }

    private static int cipherBlockBytes(char version) {
        return version == 'D' ? 16 : 8;
    }

    private static String describeVersion(char v) {
        return switch (v) {
            case 'A' -> "TDES key variant binding (deprecated)";
            case 'B' -> "TDES key derivation binding";
            case 'C' -> "TDES key variant binding";
            case 'D' -> "AES key derivation binding";
            default -> "Unknown version";
        };
    }

    public static Tr31BlockLayout of(String input) {
        String s = input == null ? "" : input.strip().replaceAll("\\s+", "");
        int len = s.length();
        List<String> warnings = new ArrayList<>();
        List<Section> sections = new ArrayList<>();

        // ---- header
        List<Segment> header = new ArrayList<>();
        int headerChars = Math.min(16, len);
        if (len < 16) warnings.add("Key block has " + len + " characters; the fixed header needs 16");
        String versionId = null, usage = null, algorithm = null, mode = null;
        int count = 0;
        int declared = -1;
        if (len >= 1) {
            char v = s.charAt(0);
            versionId = String.valueOf(v);
            if (authenticatorCharacters(v) < 0) warnings.add("Unknown version ID '" + v + "'");
            header.add(new Segment(0, 1, "Version ID", versionId, describeVersion(v)));
        }
        if (len >= 5) {
            String f = s.substring(1, 5);
            String meaning;
            if (f.matches("[0-9]{4}")) {
                declared = Integer.parseInt(f);
                if (declared == len) meaning = declared + " characters (matches the input)";
                else {
                    meaning = "Declared " + declared + " characters, input has " + len;
                    warnings.add("Declared key block length " + declared + " differs from the actual length " + len);
                }
            } else {
                meaning = "Not a decimal number";
                warnings.add("Key block length field '" + f + "' is not four decimal digits");
            }
            header.add(new Segment(1, 4, "Key Block Length", f, meaning));
        }
        if (len >= 7) {
            usage = s.substring(5, 7);
            String d = TR31Operations.getKeyUsageDescription(usage);
            header.add(new Segment(5, 2, "Key Usage", usage, d.equals(usage) ? "Unknown key usage" : d));
        }
        if (len >= 8) {
            algorithm = s.substring(7, 8);
            String d = TR31Operations.getAlgorithmDescription(algorithm.charAt(0));
            header.add(new Segment(7, 1, "Algorithm", algorithm, d.equals(algorithm) ? "Unknown algorithm" : d));
        }
        if (len >= 9) {
            mode = s.substring(8, 9);
            String d = TR31Operations.getModeOfUseDescription(usage, mode.charAt(0));
            header.add(new Segment(8, 1, "Mode of Use", mode, d.equals(mode) ? "Unknown mode of use" : d));
        }
        if (len >= 11) {
            String kv = s.substring(9, 11);
            String meaning = kv.equals("00") ? "Key versioning not used"
                    : kv.charAt(0) == 'c' ? "Key component number " + kv.charAt(1)
                    : "Key version " + kv;
            header.add(new Segment(9, 2, "Key Version Number", kv, meaning));
        }
        if (len >= 12) {
            String e = s.substring(11, 12);
            String d = TR31Operations.getExportabilityDescription(e.charAt(0));
            header.add(new Segment(11, 1, "Exportability", e, d.equals(e) ? "Unknown exportability" : d));
        }
        if (len >= 14) {
            String c = s.substring(12, 14);
            String meaning;
            if (c.matches("[0-9]{2}")) {
                count = Integer.parseInt(c);
                meaning = count + " optional block" + (count == 1 ? "" : "s");
            } else {
                meaning = "Not a decimal number";
                warnings.add("Optional-block count '" + c + "' is not two decimal digits");
            }
            header.add(new Segment(12, 2, "Number of Optional Blocks", c, meaning));
        }
        if (len >= 16) {
            String r = s.substring(14, 16);
            header.add(new Segment(14, 2, "Reserved", r, r.equals("00") ? "Reserved (00)" : "Reserved; expected 00"));
        }
        sections.add(new Section(SectionType.HEADER, header, headerChars, -1));

        // ---- bounds
        int end = len;
        if (declared >= 16 && declared < len) {
            end = declared;
            warnings.add((len - declared) + " trailing character(s) beyond the declared key block length are not part of the layout");
        } else if (declared > len) {
            warnings.add("Key block is truncated: declares " + declared + " characters but contains " + len);
        } else if (declared >= 0 && declared < 16) {
            warnings.add("Declared key block length " + declared + " is below the 16-character header");
        }

        // ---- optional blocks
        List<Segment> optional = new ArrayList<>();
        int start = Math.min(16, len);
        int pos = start;
        if (len >= 16) {
            for (int i = 0; i < count; i++) {
                int n = i + 1;
                if (pos + 4 > end) {
                    warnings.add("Optional block " + n + " header is truncated");
                    if (pos < end) optional.add(new Segment(pos, end - pos, "Truncated optional block " + n, s.substring(pos, end), "Truncated"));
                    pos = Math.max(pos, end);
                    break;
                }
                String id = s.substring(pos, pos + 2);
                String lenField = s.substring(pos + 2, pos + 4);
                int blockLength;
                try {
                    blockLength = Integer.parseInt(lenField, 16);
                } catch (NumberFormatException ex) {
                    warnings.add("Optional block " + id + " has an invalid hexadecimal length '" + lenField + "'");
                    optional.add(new Segment(pos, end - pos, "Malformed optional block " + n, s.substring(pos, end), "Invalid length field; rest of the block not parsed"));
                    pos = end;
                    break;
                }
                optional.add(new Segment(pos, 2, "Block " + n + " ID", id, describeBlockId(id)));
                if (blockLength < 4) {
                    warnings.add("Optional block " + id + " declares a length of " + blockLength + "; the minimum is 4");
                    optional.add(new Segment(pos + 2, 2, "Block " + n + " Length", lenField, "Invalid length " + blockLength));
                    if (pos + 4 < end) optional.add(new Segment(pos + 4, end - pos - 4, "Remaining data", s.substring(pos + 4, end), "Not parsed"));
                    pos = end;
                    break;
                }
                optional.add(new Segment(pos + 2, 2, "Block " + n + " Length", lenField,
                        "0x" + lenField.toUpperCase(Locale.ROOT) + " = " + blockLength + " characters (ID and length included)"));
                int blockEnd = pos + blockLength;
                boolean truncated = blockEnd > end;
                if (truncated) {
                    warnings.add("Optional block " + id + " is truncated (declares " + blockLength + " characters)");
                    blockEnd = end;
                }
                String data = s.substring(pos + 4, blockEnd);
                String dataMeaning;
                if (truncated) dataMeaning = "Truncated: " + data.length() + " of " + (blockLength - 4) + " data characters present";
                else if (isNumericId(id)) dataMeaning = "Proprietary data (not decoded)";
                else if (!TR31Operations.OPTIONAL_BLOCKS.containsKey(id)) dataMeaning = "Raw data";
                else {
                    try { dataMeaning = TR31Operations.describeOptionalBlockData(id, data); }
                    catch (RuntimeException ex) { dataMeaning = "Raw data"; }
                }
                optional.add(new Segment(pos + 4, data.length(), "Block " + n + " Data", data, dataMeaning));
                pos = blockEnd;
                if (truncated) break;
            }
        }
        sections.add(new Section(SectionType.OPTIONAL_BLOCKS, optional, pos - start, -1));

        // ---- encrypted key data and authenticator
        List<Segment> encrypted = new ArrayList<>();
        List<Segment> mac = new ArrayList<>();
        int remaining = Math.max(0, end - pos);
        char version = versionId == null ? '?' : versionId.charAt(0);
        int macChars = Math.max(0, authenticatorCharacters(version));
        if (remaining < macChars) {
            warnings.add("Only " + remaining + " characters remain for the authenticator, which needs " + macChars);
            macChars = remaining;
        }
        int encChars = remaining - macChars;
        if (encChars > 0) {
            String data = s.substring(pos, pos + encChars);
            int blockBytes = cipherBlockBytes(version);
            String meaning = encChars / 2 + " bytes";
            if (encChars % 2 != 0 || (encChars / 2) % blockBytes != 0) {
                warnings.add("Encrypted key data is " + encChars + " characters, not a whole number of " + blockBytes + "-byte cipher blocks");
                meaning += "; not a multiple of the " + blockBytes + "-byte cipher block";
            } else {
                int blocks = encChars / 2 / blockBytes;
                meaning += " (" + blocks + " cipher block" + (blocks == 1 ? "" : "s") + ")";
            }
            if (!data.matches("[0-9A-Fa-f]*")) warnings.add("Encrypted key data contains non-hexadecimal characters");
            encrypted.add(new Segment(pos, encChars, "Encrypted Key Data", data, meaning));
        }
        pos += encChars;
        if (macChars > 0) {
            String data = s.substring(pos, pos + macChars);
            if (!data.matches("[0-9A-Fa-f]*")) warnings.add("Authenticator contains non-hexadecimal characters");
            mac.add(new Segment(pos, macChars, "Authenticator (MAC)", data, macChars / 2 + " bytes; not verified without the KBPK"));
        }
        sections.add(new Section(SectionType.ENCRYPTED_KEY_DATA, encrypted, encChars, encChars / 2));
        sections.add(new Section(SectionType.AUTHENTICATOR, mac, macChars, macChars / 2));

        return new Tr31BlockLayout(s, sections, warnings, versionId, usage, algorithm, mode, count, declared);
    }

    private static boolean isNumericId(String id) {
        return !id.isEmpty() && id.charAt(0) >= '0' && id.charAt(0) <= '9';
    }

    private static String describeBlockId(String id) {
        if (isNumericId(id)) {
            String thales = ThalesKeyBlockOperations.optionalBlockName(id);
            return "Proprietary (numeric ID)" + (thales != null ? " — Thales: " + thales : "");
        }
        return TR31Operations.OPTIONAL_BLOCKS.getOrDefault(id, "Unknown optional block");
    }
}
