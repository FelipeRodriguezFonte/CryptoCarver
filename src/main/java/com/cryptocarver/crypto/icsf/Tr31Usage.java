package com.cryptocarver.crypto.icsf;

/**
 * The key usages TR-31 Translate (CSNBT31X) can put in the header of an exported key block.
 *
 * <p>From Table 419 of the ICSF Application Programmer's Guide (pp. 1040-1046). {@code I0} is left
 * out: it exports an initialization vector, not a key.</p>
 */
public enum Tr31Usage {
    B0("B0", "BDK"),
    B1("B1", "DUKPT"),
    B3("B3", "KDK"),
    C0("C0", "CVK"),
    D0("D0", "ENC"),
    D3("D3", "ENCSENS"),
    E0("E0", "EMVACMK"),
    E1("E1", "EMVSCMK"),
    E2("E2", "EMVSIMK"),
    E3("E3", "EMVDAMK"),
    E4("E4", "EMVDNMK"),
    E5("E5", "EMVCPMK"),
    F0("F0", "EMVAC-F"),
    F1("F1", "EMVSC-F"),
    F2("F2", "EMVSI-F"),
    F3("F3", "EMVDA-F"),
    F4("F4", "EMVDN-F"),
    K0("K0", "KEK"),
    K1("K1", "KEK-WRAP"),
    K4("K4", "KEK-WRK4"),
    M0("M0", "ISOMAC0"),
    M1("M1", "ISOMAC1"),
    M3("M3", "ISOMAC3"),
    M6("M6", "ISOMAC6"),
    M7("M7", "HMAC"),
    P0("P0", "PINENC"),
    V0("V0", "PINVO"),
    V1("V1", "PINV3624"),
    V2("V2", "VISAPVV"),
    DK_10("10", "TYPBTO10"),
    DK_11("11", "TYPATO11"),
    DK_12("12", "DMP0TO12");

    private final String code;
    private final String keyword;

    Tr31Usage(String code, String keyword) {
        this.code = code;
        this.keyword = keyword;
    }

    /** The two characters of the key block header, e.g. {@code V1}. */
    public String code() {
        return code;
    }

    /** The rule array keyword that asks for it, e.g. {@code PINV3624}. */
    public String keyword() {
        return keyword;
    }

    /** What the usage is for, in words. */
    public IcsfText description() {
        return IcsfText.of("icsf.tr31.usage." + name());
    }

    /** The CCA key types and attributes the translation tables ask for. */
    public IcsfText requirement() {
        return IcsfText.of("icsf.tr31.needs." + name());
    }

    /** Looks a usage up by its header code or its rule array keyword. */
    public static Tr31Usage fromCode(String value) {
        String wanted = value == null ? "" : value.strip().toUpperCase(java.util.Locale.ROOT);
        for (Tr31Usage usage : values()) {
            if (usage.code.equals(wanted) || usage.keyword.equals(wanted)) return usage;
        }
        throw new IllegalArgumentException("Unknown TR-31 key usage: " + value);
    }
}
