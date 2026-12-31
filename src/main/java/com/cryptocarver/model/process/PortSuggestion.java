package com.cryptocarver.model.process;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

/** Which input of a block takes what comes out of another: a key goes to the key, a nonce to the IV and data to the data. */
public final class PortSuggestion {
    private static final Set<String> KEYS = Set.of("key", "sk", "cek", "kek", "kbpk", "bdk", "ipek", "imk", "mkac",
            "smMk", "smUdk", "smUdkEnc", "pvk", "cvkA", "cvkB", "luk", "lmk", "mfk", "km", "mkDn", "privateKey",
            "holderKey", "ikm");
    private static final List<String> RANDOM = List.of("iv", "salt", "tweak");
    private static final List<String> DATA = List.of("payload", "input", "message");
    /** What is never data: nobody would guess that a text is the salt. */
    private static final Set<String> ASIDE = Set.of("iv", "salt", "tweak", "aad", "publicKey", "issuerPublicKey",
            "info", "label", "context", "sharedInfo", "header", "padding", "signature");
    private static final Set<String> KEY_MAKERS = Set.of("AES_KEY_GENERATE", "KEYPAIR_GENERATE", "RSA_KEYPAIR_GENERATE",
            "PQC_KEYPAIR_GENERATE", "PQC_KEM_DECAPSULATE", "KEY_COMBINE_XOR", "PARITY_ADJUST", "AES_UNWRAP_3394",
            "AES_UNWRAP_5649", "TR31_UNWRAP", "ATALLA_AKB_UNWRAP", "SAFENET_KM_DECRYPT", "FUTUREX_MFK_DECRYPT",
            "DUKPT_TDES_DERIVE", "DUKPT_AES_DERIVE", "EMV_ICC_MASTER_KEY", "EMV_SESSION_KEY", "EMV_SM_CARD_KEY",
            "EMV_SM_SESSION_KEY", "VISA_HCE_LUK");

    private PortSuggestion() { }

    /** The free input where the value belongs, or null when it does not fit or there is no telling. */
    public static ProcessNodeHandler.PortDefinition best(ProcessDefinition.Node from, Representation outgoing,
                                                         ProcessDefinition.Node to, Set<String> occupied) {
        List<ProcessNodeHandler.PortDefinition> ports;
        try {
            ports = ProcessEngine.getHandlerFor(to.type).inputPorts(to);
        } catch (RuntimeException notConfigured) {
            return null;
        }
        List<ProcessNodeHandler.PortDefinition> free = ports.stream()
                .filter(port -> !occupied.contains(port.name()) && FlowConversion.fits(outgoing, port)).toList();
        if (free.isEmpty()) return null;
        if (ports.size() == 1) return free.get(0);

        String type = from.type.toUpperCase(Locale.ROOT);
        ProcessNodeHandler.PortDefinition found = null;
        if ("RANDOM_BYTES".equals(type)) found = first(free, RANDOM);
        if (found == null && ("RANDOM_BYTES".equals(type) || type.startsWith("KDF_") || KEY_MAKERS.contains(type))) {
            found = first(free, KEYS::contains);
        }
        if ("SIGN".equals(type) || type.endsWith("_SIGN")) found = first(free, "signature"::equals);
        if (found == null) found = first(free, DATA);
        // A block with a place of its own for the data does not take it anywhere else.
        if (found != null || ports.stream().anyMatch(port -> DATA.contains(port.name()))) return found;
        return first(free, name -> !KEYS.contains(name) && !ASIDE.contains(name));
    }

    private static ProcessNodeHandler.PortDefinition first(List<ProcessNodeHandler.PortDefinition> ports, List<String> names) {
        return names.stream().map(name -> first(ports, name::equals)).filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    private static ProcessNodeHandler.PortDefinition first(List<ProcessNodeHandler.PortDefinition> ports, Predicate<String> named) {
        return ports.stream().filter(port -> named.test(port.name())).findFirst().orElse(null);
    }
}
