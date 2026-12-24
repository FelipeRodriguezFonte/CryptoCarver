package com.cryptocarver.model;

import java.util.List;

/**
 * Where an operation is in the side menu. The menu lists it from here and the path above the page
 * names it from here, so both always say the same.
 *
 * @param sectionKey text key of the section
 * @param groupKey   text key of the group inside the section, or {@code null} when it has none
 */
public record MenuPlace(String sectionKey, String groupKey) {
    public static final String SYMMETRIC_KEYS = "side.keys.symmetric";
    public static final String ASYMMETRIC_KEYS = "side.keys.asymmetric";
    public static final String KEY_TOOLS = "side.keys.tools";
    private static final List<String> ASYMMETRIC = List.of("op_keys_rsa", "op_keys_ecdsa", "op_keys_dsa", "op_keys_eddsa", "op_keys_compare");
    private static final List<String> TOOLS = List.of("op_keys_material", "op_keys_store", "op_keys_pkcs11", "op_keys_icsf",
            "op_keys_format");

    /** The place of {@code operation}, or {@code null} when the menu does not list it. */
    public static MenuPlace of(OperationDescriptor operation) {
        String section = switch (operation.getCategory()) {
            case "Cipher" -> "nav.cipher";
            case "Generic" -> "op_gen_process_designer".equals(operation.getId()) ? "nav.processDesigner" : "nav.generic";
            case "Authentication" -> "nav.authentication";
            case "Keys" -> "nav.keys";
            case "Post-Quantum" -> "nav.postQuantum";
            case "XML Security" -> "nav.xmlSecurity";
            case "Certificates" -> "nav.certificates";
            case "JOSE" -> "nav.jose";
            case "COSE" -> "nav.cose";
            case "Wallet" -> "nav.wallet";
            case "Payments" -> "nav.payments";
            case "ASN1" -> "nav.asn1";
            case "History" -> "nav.history";
            default -> null;
        };
        return section == null ? null : new MenuPlace(section, "Keys".equals(operation.getCategory()) ? keyGroup(operation) : null);
    }

    /** The keys are too many for one list. */
    private static String keyGroup(OperationDescriptor operation) {
        if (startsWithAny(operation.getId(), ASYMMETRIC)) return ASYMMETRIC_KEYS;
        return startsWithAny(operation.getId(), TOOLS) ? KEY_TOOLS : SYMMETRIC_KEYS;
    }

    /** The first operation of the group, where its name in the path leads. */
    public static OperationDescriptor firstOf(String groupKey) {
        return OperationRegistry.getInstance().getAll().stream()
                .filter(operation -> "Keys".equals(operation.getCategory()) && keyGroup(operation).equals(groupKey))
                .findFirst().orElse(null);
    }

    private static boolean startsWithAny(String id, List<String> beginnings) {
        return beginnings.stream().anyMatch(id::startsWith);
    }
}
