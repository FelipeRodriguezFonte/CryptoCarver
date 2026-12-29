package com.cryptocarver.crypto.icsf;

import com.cryptocarver.crypto.icsf.IcsfVocabulary.DesKeyForm;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a CCA key token can become when TR-31 Translate (CSNBT31X) exports it.
 *
 * <p>An exportable token is not exportable <em>as anything</em>. The service only makes the
 * translations of Tables 421-432 of the ICSF Application Programmer's Guide (pp. 1050-1075), and
 * "any translation not listed here will result in an error" (p. 1081): a DATA key leaves as D0,
 * C0 or a MAC key, never as a PIN key, however exportable it is. This class reads those tables.</p>
 *
 * <p>It says what the token permits. Whether the service does it also depends on the access
 * control points of the domain role, which are not in the token; each route names its own.</p>
 */
public final class Tr31Export {

    private Tr31Export() { }

    /** Why there are routes, or why there are none. */
    public enum Verdict {
        /** At least one translation is defined for this key. */
        AVAILABLE,
        /** The key itself forbids it: NO-XPORT, NOT31XPT, NOEX-SYM, NOEX-AES or the flag byte. */
        PROHIBITED,
        /** Nothing forbids it, but no table translates this key type and attributes. */
        NO_TRANSLATION,
        /** The service does not take this kind of token. */
        UNSUPPORTED_TOKEN,
        /** The token carries no control bits to read. */
        NOT_DETERMINABLE,
        /** No key to export. */
        NOT_APPLICABLE
    }

    /** Something to know about a route before counting on it. */
    public enum Note {
        /** Zero-CV DATA, read as the default DATA control vector (p. 1018). */
        ZERO_CV,
        /** The table asks for a length that WRAPENH3 hides, or that the token leaves open. */
        LENGTH_UNKNOWN,
        /** The manual contradicts itself about this translation. */
        MANUAL_UNCLEAR,
        /** Needs a Crypto Express8 with CCA 8.1 or later (Table 435). */
        CCA_8_1;

        public IcsfText text() {
            return IcsfText.of("icsf.tr31.note." + name());
        }
    }

    /**
     * One row of the translation tables that this key satisfies.
     *
     * @param mode           mode of use, as in the header
     * @param versions       key block versions the row admits, e.g. {@code ABCD}
     * @param accessControls offsets of the access control points it needs, in hexadecimal
     */
    public record Route(Tr31Usage usage, char mode, String versions, List<String> accessControls,
                        Set<Note> notes) {

        /** The version to ask for when nobody wants another: D, or else B. A is deprecated (Table 633). */
        public char version() {
            for (char version : "DBCA".toCharArray()) {
                if (versions.indexOf(version) >= 0) return version;
            }
            throw new IllegalStateException("No key block version for " + usage);
        }

        /** The rest of the versions, in the same order of preference. */
        public String otherVersions() {
            StringBuilder others = new StringBuilder();
            for (char version : "DBCA".toCharArray()) {
                if (version != version() && versions.indexOf(version) >= 0) others.append(version);
            }
            return others.toString();
        }
    }

    /** Rule array keyword of each key block version (Table 418). */
    private static final Map<Character, String> VERSION_KEYWORDS =
            Map.of('A', "VARXOR-A", 'B', "VARDRV-B", 'C', "VARXOR-C", 'D', "VARDRV-D");
    /** Rule array keyword of each mode of use (Table 419). */
    private static final Map<Character, String> MODE_KEYWORDS = Map.of('B', "ENCDEC", 'D', "DEC-ONLY",
            'E', "ENC-ONLY", 'C', "GENVER", 'G', "GEN-ONLY", 'V', "VER-ONLY", 'X', "DERIVE", 'N', "ANY");

    /** The rule array keyword that asks for a key block version, e.g. {@code VARDRV-D}. */
    public static String versionKeyword(char version) {
        return VERSION_KEYWORDS.get(version);
    }

    /** The algorithm byte when the token does not let the key length be seen: T, or D for a single-length key. */
    public static final char UNKNOWN = '?';

    /**
     * @param reason why there are no routes; empty when there are
     * @param source the key in a few words: type and length
     * @param algorithm byte 7 of the header: A, T, D, H or {@link #UNKNOWN} (Table 633)
     * @param hashes the hash keywords an HMAC key allows; the service asks for one of them
     */
    public record Analysis(Verdict verdict, List<Route> routes, IcsfText reason, IcsfText source,
                           char algorithm, List<String> hashes) {

        public static final Analysis NOT_APPLICABLE = new Analysis(Verdict.NOT_APPLICABLE, List.of(),
                IcsfText.of("icsf.tr31.reason.noKey"), IcsfText.EMPTY, UNKNOWN, List.of());

        /**
         * The 16 characters of the header of the block a route makes, with what the service does by default: key
         * version number 00, exportability S and context 0. What only ICSF knows is a question mark: the length
         * and, for the keys that carry one of their own, the number of optional blocks.
         */
        public String header(Route route) {
            boolean ownBlock = route.usage() == Tr31Usage.M7 || route.usage() == Tr31Usage.DK_10
                    || route.usage() == Tr31Usage.DK_11 || route.usage() == Tr31Usage.DK_12;
            return route.version() + "????" + route.usage().code() + algorithm + route.mode() + "00S"
                    + (ownBlock ? "??" : "00") + "00";
        }

        /** The rule array that asks TR-31 Translate for that block (Tables 418 and 419). */
        public String ruleArray(Route route) {
            String source = algorithm == 'A' ? "SKEY-AES" : algorithm == 'H' ? "SKEYHMAC" : "SKEY-DES";
            String keywords = String.join(" ", source, versionKeyword(route.version()), route.usage().keyword(),
                    MODE_KEYWORDS.get(route.mode()));
            return hashes.isEmpty() ? keywords : keywords + " " + String.join("|", hashes);
        }

        /** The usages available, in table order and without repeats. */
        public List<Tr31Usage> usages() {
            Set<Tr31Usage> found = EnumSet.noneOf(Tr31Usage.class);
            for (Route route : routes) found.add(route.usage());
            return List.copyOf(found);
        }

        public boolean allows(Tr31Usage usage) {
            for (Route route : routes) {
                if (route.usage() == usage) return true;
            }
            return false;
        }

        public List<Route> routes(Tr31Usage usage) {
            return routes.stream().filter(route -> route.usage() == usage).toList();
        }

        /** The available usages as one countable cell, {@code D0 M1 M3}, or {@code NONE}. */
        public String code() {
            if (verdict == Verdict.NOT_APPLICABLE || verdict == Verdict.NOT_DETERMINABLE) return verdict.name();
            if (routes.isEmpty()) return "NONE";
            StringBuilder out = new StringBuilder();
            for (Tr31Usage usage : usages()) {
                if (out.length() > 0) out.append(' ');
                out.append(usage.code());
            }
            return out.toString();
        }

        /** The modes of use available for a usage, e.g. {@code G C}. */
        public String modes(Tr31Usage usage) {
            Set<String> modes = new LinkedHashSet<>();
            for (Route route : routes(usage)) modes.add(String.valueOf(route.mode()));
            return String.join(" ", modes);
        }

        /** Whether this key can leave as {@code usage}, and why or why not, in full sentences. */
        public IcsfText answer(Tr31Usage usage) {
            List<Route> found = routes(usage);
            if (!found.isEmpty()) {
                Set<String> controls = new LinkedHashSet<>();
                Set<Note> notes = EnumSet.noneOf(Note.class);
                for (Route route : found) {
                    route.accessControls().forEach(control -> controls.add("X'" + control + "'"));
                    notes.addAll(route.notes());
                }
                IcsfText text = IcsfText.of("icsf.tr31.answer.yes", usage.code(), usage.description(),
                        modes(usage), versions(found), String.join(", ", controls));
                for (Note note : notes) text = IcsfText.of("icsf.tr31.answer.join", text, note.text());
                return text;
            }
            if (verdict == Verdict.AVAILABLE || verdict == Verdict.NO_TRANSLATION) {
                IcsfText no = IcsfText.of("icsf.tr31.answer.no", usage.code(), usage.description(),
                        usage.requirement(), source);
                return IcsfText.of("icsf.tr31.answer.join", no, routes.isEmpty()
                        ? reason : IcsfText.of("icsf.tr31.answer.others", code()));
            }
            return IcsfText.of("icsf.tr31.answer.noKeyReason", usage.code(), usage.description(), reason);
        }

        /** {@link #answer} in a few words, for a table where the usage is already known. */
        public IcsfText shortAnswer(Tr31Usage usage) {
            List<Route> found = routes(usage);
            if (found.isEmpty()) {
                return verdict == Verdict.AVAILABLE || verdict == Verdict.NO_TRANSLATION
                        ? IcsfText.of("icsf.tr31.short.no", source)
                        : IcsfText.of("icsf.tr31.short.reason", reason);
            }
            IcsfText text = IcsfText.of("icsf.tr31.short.yes", modes(usage), versions(found));
            Set<Note> notes = EnumSet.noneOf(Note.class);
            for (Route route : found) notes.addAll(route.notes());
            for (Note note : notes) text = IcsfText.of("icsf.tr31.answer.join", text, note.text());
            return text;
        }

        private static String versions(List<Route> routes) {
            Set<String> versions = new java.util.TreeSet<>();
            for (Route route : routes) versions.addAll(List.of(route.versions().split("")));
            return String.join(", ", versions);
        }

        /** The line that goes beside {@link #code()} on the summary card. */
        public IcsfText summary() {
            return routes.isEmpty() ? reason : IcsfText.of("icsf.tr31.summary", source);
        }
    }

    // =====================================================================
    // Collecting routes
    // =====================================================================

    private static final Set<DesKeyForm> ANY_LENGTH =
            EnumSet.of(DesKeyForm.SINGLE, DesKeyForm.DOUBLE, DesKeyForm.TRIPLE);
    private static final Set<DesKeyForm> DOUBLE_UP = EnumSet.of(DesKeyForm.DOUBLE, DesKeyForm.TRIPLE);
    private static final Set<DesKeyForm> DOUBLE = EnumSet.of(DesKeyForm.DOUBLE);
    private static final Set<DesKeyForm> SINGLE_DOUBLE = EnumSet.of(DesKeyForm.SINGLE, DesKeyForm.DOUBLE);

    /** Adds the rows a key satisfies, checking the length the row asks for. */
    private static final class Rows {
        private final List<Route> routes = new ArrayList<>();
        private final DesKeyForm form;
        private final Set<Note> common = EnumSet.noneOf(Note.class);
        private char algorithm = UNKNOWN;
        private List<String> hashes = List.of();

        Rows(DesKeyForm form) {
            this.form = form;
        }

        void add(Tr31Usage usage, char mode, String versions, Set<DesKeyForm> lengths,
                 String accessControls, Note... notes) {
            Set<Note> all = EnumSet.noneOf(Note.class);
            all.addAll(common);
            all.addAll(List.of(notes));
            if (form == DesKeyForm.OBFUSCATED) {
                if (!lengths.containsAll(ANY_LENGTH)) all.add(Note.LENGTH_UNKNOWN);
            } else if (form == DesKeyForm.DOUBLE_OR_TRIPLE) {
                if (!lengths.containsAll(DOUBLE_UP)) all.add(Note.LENGTH_UNKNOWN);
            } else if (form != null && !lengths.contains(form)) {
                return;
            }
            routes.add(new Route(usage, mode, versions, List.of(accessControls.split(" ")), Set.copyOf(all)));
        }

        /** The N row, for every version, and the X row, which version A does not have. */
        void derive(Tr31Usage usage, String accessControl, Note... notes) {
            add(usage, 'N', "ABCD", DOUBLE, accessControl, notes);
            add(usage, 'X', "BCD", DOUBLE, accessControl, notes);
        }

        void aes(Tr31Usage usage, char mode, String accessControl, Note... notes) {
            add(usage, mode, "D", ANY_LENGTH, accessControl, notes);
        }
    }

    // =====================================================================
    // DES fixed-length tokens
    // =====================================================================

    static Analysis analyseDes(byte[] token, DesKeyForm form, DesControlVector.Info info) {
        boolean nocv = IcsfHex.bit(IcsfHex.u8(token, 6), 2);
        boolean internal = IcsfHex.u8(token, 0) == 0x01;
        byte[] cv = IcsfHex.slice(token, 32, 40);
        boolean zeroCv = !nocv && IcsfHex.isAllZero(token, 32, 40);

        IcsfText type = zeroCv ? IcsfText.of("icsf.tr31.source.zeroCv")
                : info == null ? IcsfText.raw("NOCV")
                : info.keyType().isEmpty() ? info.family()
                : IcsfText.raw(info.keyType() + DesControlVector.pinMethod(cv));
        IcsfText source = IcsfText.of("icsf.tr31.source", type, IcsfText.of("icsf.tr31.length." + form.name()));

        if (internal && IcsfHex.bit(IcsfHex.u8(token, 6), 7)) {
            return none(Verdict.PROHIBITED, "icsf.tr31.reason.flagByte", source);
        }
        if (nocv) return none(Verdict.NOT_DETERMINABLE, "icsf.tr31.reason.nocv", source);
        if (!zeroCv && !DesControlVector.bit(cv, 17)) {
            return none(Verdict.PROHIBITED, "icsf.tr31.reason.noXport", source);
        }
        if (!zeroCv && DesControlVector.bit(cv, 57)) {
            return none(Verdict.PROHIBITED, "icsf.tr31.reason.not31xpt", source);
        }

        Rows rows = new Rows(form);
        rows.algorithm = switch (form) {
            case SINGLE -> 'D';
            case DOUBLE, TRIPLE, DOUBLE_OR_TRIPLE -> 'T';
            case OBFUSCATED, NOT_APPLICABLE -> UNKNOWN;
        };
        if (zeroCv) {
            // Table 414 turns the default DATA vector into a zero CV on import: they are the same key.
            rows.common.add(Note.ZERO_CV);
            cv = IcsfHex.clean("00007D0003000000");
        }
        int byte1 = cv[1] & 0xFF;
        int main = byte1 >> 4;
        int subtype = (byte1 >> 1) & 0x07;
        int nibble = (cv[0] & 0xFF) >> 4;
        switch (main) {
            case 0b0000 -> {
                switch (subtype) {
                    case 0b000 -> data(rows, cv);
                    case 0b001 -> cipher(rows, cv);
                    case 0b010 -> mac(rows, cv, nibble);
                    case 0b101 -> secureMessaging(rows, cv);
                    case 0b110 -> cipherTranslation(rows, cv);
                    default -> { }
                }
            }
            case 0b0010 -> {
                switch (subtype) {
                    case 0b000 -> pinEncryption(rows, 'D', "0192");
                    case 0b001 -> pinCalculation(rows, cv, nibble);
                    case 0b010 -> pinEncryption(rows, 'E', "0191");
                    default -> { }
                }
            }
            case 0b0100 -> kek(rows, cv, subtype);
            case 0b0101 -> {
                if (byte1 == 0x53 && DesControlVector.bit(cv, 18)) {
                    rows.derive(Tr31Usage.B0, "0180");
                    rows.add(Tr31Usage.B1, 'X', "BCD", DOUBLE, "03DF", Note.CCA_8_1);
                }
            }
            case 0b0111 -> diversified(rows, subtype, (cv[2] >> 1) & 0x0F);
            default -> { }
        }
        return result(rows, source);
    }

    /** DATA, DATAC, DATAM and DATAMV: Tables 422, 423, 425, 426 and 429. */
    private static void data(Rows rows, byte[] cv) {
        boolean encipher = DesControlVector.bit(cv, 18);
        boolean decipher = DesControlVector.bit(cv, 19);
        boolean generate = DesControlVector.bit(cv, 20);
        boolean verify = DesControlVector.bit(cv, 21);
        encryption(rows, encipher, decipher, "0186");
        if (generate || verify) {
            rows.add(Tr31Usage.C0, macMode(generate, verify), "ABCD", DOUBLE_UP, "0184");
        }
        macs(rows, generate, verify);
        if (encipher || decipher || generate) masterKeyForDataAuthentication(rows);
    }

    private static void cipher(Rows rows, byte[] cv) {
        boolean encipher = DesControlVector.bit(cv, 18);
        encryption(rows, encipher, DesControlVector.bit(cv, 19), "0185");
        if (encipher) masterKeyForDataAuthentication(rows);
    }

    private static void encryption(Rows rows, boolean encipher, boolean decipher, String accessControl) {
        if (!encipher && !decipher) return;
        rows.add(Tr31Usage.D0, encipher && decipher ? 'B' : encipher ? 'E' : 'D', "ABCD", ANY_LENGTH,
                accessControl);
    }

    private static void cipherTranslation(Rows rows, byte[] cv) {
        boolean encipher = DesControlVector.bit(cv, 18);
        boolean decipher = DesControlVector.bit(cv, 19);
        if (!encipher && !decipher) return;
        rows.add(Tr31Usage.D3, encipher && decipher ? 'B' : encipher ? 'E' : 'D', "BD", ANY_LENGTH, "03E1",
                Note.CCA_8_1);
    }

    /** MAC and MACVER. Bits 0-3 only matter for a card verification key (Table 422). */
    private static void mac(Rows rows, byte[] cv, int nibble) {
        boolean generate = DesControlVector.bit(cv, 20);
        boolean verify = DesControlVector.bit(cv, 21);
        if (!generate && !verify) return;
        char mode = macMode(generate, verify);
        switch (nibble) {
            case 0b0000 -> rows.add(Tr31Usage.C0, mode, "ABCD", DOUBLE_UP, "0183");
            case 0b0010 -> rows.add(Tr31Usage.C0, mode, "ABCD", DOUBLE, "0182");
            case 0b0100 -> rows.add(Tr31Usage.C0, mode, "ABCD", SINGLE_DOUBLE, "0181");
            default -> { }
        }
        macs(rows, generate, verify);
        if (generate) masterKeyForDataAuthentication(rows);
    }

    private static char macMode(boolean generate, boolean verify) {
        return generate && verify ? 'C' : generate ? 'G' : 'V';
    }

    /** Table 425. A key that generates may always leave as generate-only. */
    private static void macs(Rows rows, boolean generate, boolean verify) {
        macs(rows, Tr31Usage.M0, "ABCD", DOUBLE_UP, generate, verify, "018B", "018C");
        macs(rows, Tr31Usage.M1, "ABCD", ANY_LENGTH, generate, verify, "018D", "018E");
        macs(rows, Tr31Usage.M3, "ABCD", ANY_LENGTH, generate, verify, "018F", "0190");
        macs(rows, Tr31Usage.M6, "BCD", DOUBLE_UP, generate, verify, "03E7", "03E7", Note.CCA_8_1);
    }

    private static void macs(Rows rows, Tr31Usage usage, String versions, Set<DesKeyForm> lengths,
                             boolean generate, boolean verify, String generateControl,
                             String verifyControl, Note... notes) {
        if (generate) rows.add(usage, 'G', versions, lengths, generateControl, notes);
        if (generate && verify) rows.add(usage, 'C', versions, lengths, generateControl, notes);
        if (!generate && verify) rows.add(usage, 'V', versions, lengths, verifyControl, notes);
    }

    private static void masterKeyForDataAuthentication(Rows rows) {
        rows.derive(Tr31Usage.E3, "01A9");
        rows.derive(Tr31Usage.F3, "03FA", Note.CCA_8_1);
    }

    private static void secureMessaging(Rows rows, byte[] cv) {
        if (DesControlVector.bit(cv, 18)) {
            rows.add(Tr31Usage.K0, 'E', "ABCD", ANY_LENGTH, "03E3", Note.CCA_8_1);
        }
        if (DesControlVector.bit(cv, 19)) {
            rows.add(Tr31Usage.P0, 'E', "ABCD", ANY_LENGTH, "03E2", Note.CCA_8_1);
        }
    }

    private static void pinEncryption(Rows rows, char mode, String accessControl) {
        rows.add(Tr31Usage.P0, mode, "ABCD", DOUBLE_UP, accessControl);
        rows.add(Tr31Usage.P0, 'B', "ABCD", DOUBLE_UP, "039E");
    }

    /** PINGEN and PINVER: Table 428. The calculation method in bits 0-3 picks the usage. */
    private static void pinCalculation(Rows rows, byte[] cv, int method) {
        boolean generates = DesControlVector.bit(cv, 18) || DesControlVector.bit(cv, 19)
                || DesControlVector.bit(cv, 20) || DesControlVector.bit(cv, 21);
        boolean verifies = DesControlVector.bit(cv, 22);
        if (!generates && !verifies) return;
        if (method == 0b0000) {
            pinCalculation(rows, Tr31Usage.V0, generates, verifies, "0193", "0194");
        }
        if (method == 0b0000 || method == 0b0001) {
            pinCalculation(rows, Tr31Usage.V1, generates, verifies, "0195", "0196");
        }
        if (method == 0b0000 || method == 0b0010) {
            pinCalculation(rows, Tr31Usage.V2, generates, verifies, "0197", "0198");
        }
    }

    private static void pinCalculation(Rows rows, Tr31Usage usage, boolean generates, boolean verifies,
                                       String verifyControl, String generateControl) {
        String control = generates ? generateControl : verifyControl;
        rows.add(usage, generates ? verifies ? 'C' : 'G' : 'V', "ABCD", DOUBLE_UP, control);
        rows.add(usage, 'N', "ABC", DOUBLE_UP, control + " 01B0");
    }

    /** Table 424. IMP-PKA shares the IMPORTER subtype but is not one of the types it lists. */
    private static void kek(Rows rows, byte[] cv, int subtype) {
        if (subtype > 1) return;
        boolean sending = subtype == 0;
        boolean transports = DesControlVector.bit(cv, 21);
        boolean translates = DesControlVector.bit(cv, 22);
        boolean generates = DesControlVector.bit(cv, 18) || DesControlVector.bit(cv, 19)
                || DesControlVector.bit(cv, 20);
        if (!sending && transports && !translates && !generates) return;
        if (!transports && !translates) return;
        char mode = sending ? 'E' : 'D';
        Set<DesKeyForm> lengths = transports ? DOUBLE_UP : DOUBLE;
        rows.add(Tr31Usage.K0, mode, "ABCD", lengths, sending ? "0187" : "0188");
        rows.add(Tr31Usage.K1, mode, "BCD", lengths, sending ? "0189" : "018A");
        // Named by the keyword and by the access control, absent from Table 424.
        rows.add(Tr31Usage.K4, mode, "BCD", lengths, sending ? "0189" : "018A", Note.MANUAL_UNCLEAR);
        if (transports) {
            rows.add(Tr31Usage.K0, 'B', "ABCD", lengths, sending ? "02AD" : "02AE");
            rows.add(Tr31Usage.K1, 'B', "BCD", lengths, sending ? "02AD" : "02AE");
        }
    }

    private static final int DDATA = 0b0001;
    private static final int DMAC = 0b0010;
    private static final int DMV = 0b0011;
    private static final int DEXP = 0b0101;
    private static final int DMPIN = 0b1001;
    private static final int DALL = 0b1111;

    /** DKYGENKY: Tables 421, 426, 429 and 430. {@code level} is DKYL0 to DKYL7, {@code type} what it generates. */
    private static void diversified(Rows rows, int level, int type) {
        rows.add(Tr31Usage.B3, 'X', "BCD", DOUBLE, "03E0", Note.CCA_8_1);
        if (level > 1) return;
        boolean last = level == 0;
        switch (type) {
            case DMAC -> {
                rows.derive(Tr31Usage.E0, last ? "0199" : "019C");
                rows.derive(Tr31Usage.E2, last ? "01A5" : "01A7");
                if (last) {
                    rows.derive(Tr31Usage.E5, "01AD");
                    rows.derive(Tr31Usage.F0, "03E4", Note.CCA_8_1);
                }
                // The table asks for DKYL1, the access control of the same row says DKYL0.
                rows.derive(Tr31Usage.F2, "03F8", Note.CCA_8_1, Note.MANUAL_UNCLEAR);
            }
            case DMV -> {
                rows.derive(Tr31Usage.E0, last ? "019A" : "019D");
                if (last) rows.derive(Tr31Usage.F0, "03E5", Note.CCA_8_1);
            }
            case DDATA -> {
                rows.derive(Tr31Usage.E1, last ? "019F" : "01A2");
                if (last) {
                    rows.derive(Tr31Usage.E4, "01AA");
                    rows.derive(Tr31Usage.E5, "01AE");
                    rows.derive(Tr31Usage.F1, "03F5", Note.CCA_8_1);
                    rows.derive(Tr31Usage.F4, "03FB", Note.CCA_8_1);
                }
            }
            case DMPIN -> {
                rows.derive(Tr31Usage.E1, last ? "01A0" : "01A3");
                if (last) {
                    rows.derive(Tr31Usage.F1, "03F6", Note.CCA_8_1);
                    rows.add(Tr31Usage.DK_12, 'X', "D", DOUBLE, "0385");
                }
            }
            case DEXP -> {
                if (last) rows.derive(Tr31Usage.E5, "01AC");
            }
            case DALL -> {
                rows.derive(Tr31Usage.E0, last ? "019B" : "019E");
                rows.derive(Tr31Usage.E1, last ? "01A1" : "01A4");
                rows.derive(Tr31Usage.E2, last ? "01A6" : "01A8");
                if (last) {
                    rows.derive(Tr31Usage.E4, "01AB");
                    rows.derive(Tr31Usage.E5, "01AF");
                    rows.derive(Tr31Usage.F0, "03E6", Note.CCA_8_1);
                    rows.derive(Tr31Usage.F1, "03F7", Note.CCA_8_1);
                    rows.derive(Tr31Usage.F2, "03F9", Note.CCA_8_1);
                    rows.derive(Tr31Usage.F4, "03FC", Note.CCA_8_1);
                }
            }
            default -> { }
        }
    }

    // =====================================================================
    // Variable-length tokens: AES and HMAC
    // =====================================================================

    /**
     * @param algorithm  offset 41: 1 DES, 2 AES, 3 HMAC
     * @param keyType    the type's name, as the analyser read it
     * @param usage      the key-usage fields, two bytes each
     * @param management the key-management fields, two bytes each
     */
    static Analysis analyseVariable(int algorithm, String keyType, int bits, byte[] usage, byte[] management) {
        IcsfText name = IcsfText.raw((algorithm == 0x02 ? "AES " : algorithm == 0x03 ? "HMAC " : "") + keyType);
        IcsfText source = bits > 0
                ? IcsfText.of("icsf.tr31.source", name, IcsfText.of("icsf.length.bits", bits)) : name;
        if (algorithm != 0x02 && algorithm != 0x03) {
            return none(Verdict.UNSUPPORTED_TOKEN, "icsf.tr31.reason.desusecv", source);
        }
        if (management.length < 2) {
            return none(Verdict.NOT_DETERMINABLE, "icsf.export.noManagementFields", source);
        }
        if ((management[0] & 0x80) == 0) return none(Verdict.PROHIBITED, "icsf.tr31.reason.noexSym", source);
        // These keys only fit in a version D block, which an AES key wraps.
        if ((management[1] & 0x40) != 0) return none(Verdict.PROHIBITED, "icsf.tr31.reason.noexAes", source);

        Rows rows = new Rows(null);
        rows.algorithm = algorithm == 0x02 ? 'A' : 'H';
        int operation = high(usage, 1);
        if (algorithm == 0x03) {
            rows.hashes = hashes(high(usage, 2));
            if ("MAC".equals(keyType)) {
                boolean generate = (operation & 0x80) != 0;
                boolean verify = (operation & 0x40) != 0;
                if (generate) rows.aes(Tr31Usage.M7, 'G', "020D");
                if (generate && verify) rows.aes(Tr31Usage.M7, 'C', "020D");
                if (!generate && verify) rows.aes(Tr31Usage.M7, 'V', "020D");
            }
            return result(rows, source);
        }
        switch (keyType) {
            case "CIPHER" -> aesCipher(rows, operation);
            case "MAC" -> {
                if ((operation & 0xC0) != 0) {
                    rows.aes(Tr31Usage.M6, macMode((operation & 0x80) != 0, (operation & 0x40) != 0), "01D1");
                }
            }
            case "PINPROT" -> {
                if ((operation & 0xC0) != 0) {
                    rows.aes(Tr31Usage.P0, (operation & 0x80) != 0 ? 'E' : 'D', "01D2");
                    rows.aes(Tr31Usage.P0, 'B', "050A");
                }
            }
            case "EXPORTER" -> aesKek(rows, 'E', operation == 0x01, "01D3", "01D4", "01D5");
            case "IMPORTER" -> aesKek(rows, 'D', operation == 0x01, "01D6", "01D7", "01D8");
            case "DKYGENKY" -> aesDiversified(rows, operation, (low(usage, 1) & 0x80) != 0, low(usage, 2));
            case "KDKGENKY" -> {
                rows.aes(Tr31Usage.B3, 'X', "03E0", Note.CCA_8_1);
                if (operation == 0x00) rows.aes(Tr31Usage.DK_11, 'X', "0383");
                if (operation == 0x01) rows.aes(Tr31Usage.DK_10, 'X', "0384");
            }
            default -> { }
        }
        return result(rows, source);
    }

    /** Key-usage field 2 of an HMAC key says which hashes it allows; the export has to name one. */
    private static List<String> hashes(int allowed) {
        List<String> hashes = new ArrayList<>();
        String[] names = {"SHA-1", "SHA-224", "SHA-256", "SHA-384", "SHA-512"};
        for (int i = 0; i < names.length; i++) if ((allowed & 0x80 >> i) != 0) hashes.add(names[i]);
        return List.copyOf(hashes);
    }

    private static void aesCipher(Rows rows, int operation) {
        boolean encrypt = (operation & 0x80) != 0;
        boolean decrypt = (operation & 0x40) != 0;
        if (!encrypt && !decrypt) return;
        char mode = encrypt && decrypt ? 'B' : encrypt ? 'E' : 'D';
        if ((operation & 0x20) != 0) {
            rows.aes(Tr31Usage.D3, mode, "03E1", Note.CCA_8_1);
            return;
        }
        rows.aes(Tr31Usage.D0, mode, "01D0");
        if (encrypt) {
            rows.aes(Tr31Usage.E3, mode, "01DC");
            rows.aes(Tr31Usage.F3, mode, "0500", Note.CCA_8_1);
        }
    }

    private static void aesKek(Rows rows, char mode, boolean keyBlockBinding, String k0, String k1, String k4) {
        rows.aes(Tr31Usage.K0, mode, k0);
        rows.aes(Tr31Usage.K0, 'B', k0);
        if (!keyBlockBinding) return;
        rows.aes(Tr31Usage.K1, mode, k1);
        rows.aes(Tr31Usage.K1, 'B', k1);
        rows.aes(Tr31Usage.K4, mode, k4);
    }

    /** Tables 421, 431 and 432. A-DUKPT marks a DUKPT base key, which generates nothing else. */
    private static void aesDiversified(Rows rows, int type, boolean dukpt, int level) {
        if (dukpt) {
            rows.aes(Tr31Usage.B0, 'X', "01CF");
            rows.aes(Tr31Usage.B1, 'X', "03DF", Note.CCA_8_1);
            return;
        }
        rows.aes(Tr31Usage.B3, 'X', "03E0", Note.CCA_8_1, Note.MANUAL_UNCLEAR);
        if (level > 2) return;
        boolean last = level == 0;
        boolean all = type == 0x00;
        if (all || type == 0x02) {
            rows.aes(Tr31Usage.E0, 'X', "01D9");
            rows.aes(Tr31Usage.E2, 'X', "01DB");
            rows.aes(Tr31Usage.E5, 'X', "01DE");
            if (last) {
                rows.aes(Tr31Usage.F0, 'X', "03FD", Note.CCA_8_1);
                rows.aes(Tr31Usage.F2, 'X', "03FF", Note.CCA_8_1);
            }
        }
        if (all || type == 0x08) {
            rows.aes(Tr31Usage.E1, 'X', "01DA");
            if (last) rows.aes(Tr31Usage.F1, 'X', "03FE", Note.CCA_8_1);
        }
        if (all || type == 0x01) {
            rows.aes(Tr31Usage.E3, 'X', "01DC");
            rows.aes(Tr31Usage.E4, 'X', "01DD");
            if (last) {
                rows.aes(Tr31Usage.F3, 'X', "0500", Note.CCA_8_1);
                rows.aes(Tr31Usage.F4, 'X', "0501", Note.CCA_8_1);
            }
        }
    }

    private static int high(byte[] fields, int field) {
        int offset = (field - 1) * 2;
        return offset < fields.length ? fields[offset] & 0xFF : 0;
    }

    private static int low(byte[] fields, int field) {
        int offset = (field - 1) * 2 + 1;
        return offset < fields.length ? fields[offset] & 0xFF : 0;
    }

    // =====================================================================
    // Results
    // =====================================================================

    /** For a token the service does not take, or that carries no key of its own. */
    static Analysis unsupported(String reasonKey, String type) {
        return none(Verdict.UNSUPPORTED_TOKEN, reasonKey, IcsfText.raw(type));
    }

    private static Analysis none(Verdict verdict, String reasonKey, IcsfText source) {
        return new Analysis(verdict, List.of(), IcsfText.of(reasonKey), source, UNKNOWN, List.of());
    }

    private static Analysis result(Rows rows, IcsfText source) {
        if (rows.routes.isEmpty()) {
            return new Analysis(Verdict.NO_TRANSLATION, List.of(),
                    IcsfText.of("icsf.tr31.reason.noTranslation", source), source, rows.algorithm, rows.hashes);
        }
        List<Route> sorted = new ArrayList<>(rows.routes);
        sorted.sort(java.util.Comparator.comparing(Route::usage));
        return new Analysis(Verdict.AVAILABLE, List.copyOf(sorted), IcsfText.EMPTY, source, rows.algorithm, rows.hashes);
    }

    /**
     * The routes, written as a section of the field-by-field report.
     *
     * @param anchor offset the entries hang from: the Control Vector, or the management fields
     */
    static IcsfSection section(Analysis analysis, int anchor) {
        IcsfSection section = new IcsfSection(IcsfText.of("icsf.section.tr31Export"));
        if (analysis.routes().isEmpty()) {
            return section.add(IcsfSection.Field.derived(anchor, IcsfText.of("icsf.tr31.field.none"),
                    analysis.reason()));
        }
        for (Tr31Usage usage : analysis.usages()) {
            IcsfText value = IcsfText.EMPTY;
            Set<Note> notes = EnumSet.noneOf(Note.class);
            for (Route route : analysis.routes(usage)) {
                IcsfText line = IcsfText.of("icsf.tr31.route", String.valueOf(route.mode()),
                        IcsfText.of("icsf.tr31.mode." + route.mode()),
                        String.join(", ", route.versions().split("")),
                        "X'" + String.join("' + X'", route.accessControls()) + "'");
                line = IcsfText.of("icsf.tr31.routes", line, IcsfText.of("icsf.tr31.block",
                        analysis.header(route), analysis.ruleArray(route)));
                value = value.isEmpty() ? line : IcsfText.of("icsf.tr31.routes", value, line);
                notes.addAll(route.notes());
            }
            for (Note note : notes) value = IcsfText.of("icsf.tr31.routes", value, note.text());
            section.add(IcsfSection.Field.derived(anchor, IcsfText.of("icsf.tr31.field.usage",
                    usage.code(), usage.description(), usage.keyword()), value));
        }
        section.add(IcsfSection.Field.derived(anchor, IcsfText.of("icsf.tr31.field.others"),
                IcsfText.of("icsf.tr31.field.othersText")));
        return section;
    }
}
