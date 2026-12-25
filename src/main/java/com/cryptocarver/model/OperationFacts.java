package com.cryptocarver.model;

import com.cryptocarver.model.ClipboardEntry.Format;
import com.cryptocarver.model.OperationDetail.Classification;
import com.cryptocarver.model.OperationFact.Kind;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Everything an operation worked with and returned, each datum once and with a name.
 *
 * <p>The same value reaches here several ways: typed in a field, told by the operation as a detail and
 * returned as bytes. It is kept once, under the name that says most about it and with the strictest of
 * the classifications, so that a key that was told apart as secret is not shown as an ordinary output.</p>
 */
public final class OperationFacts {
    /** The result itself, for whoever looks for it without knowing what the operation returns. */
    public static final String OUTPUT_ID = "output";
    /** What a page writes to be read, when it is not a value by itself. */
    public static final String REPORT_ID = "report";
    private static final int LONGEST_ID = 24;
    private static final Pattern QUANTITY = Pattern.compile("bytes|startPos|length|\\w+Length(?:Ca|CA)?|\\w*(?:[Ss]ize|[Dd]ays|[Ii]terations|Count|Digests)");
    private static final String HIDDEN = "***MASKED***";
    private static final Pattern HIDDEN_VALUE = Pattern.compile("\\*{3}(?:MASKED|REDACTED)\\*{3}|\\[(?:MASKED|REDACTED)[^\\]]*]");
    private static final Pattern PAYLOAD_IN = Pattern.compile("(?i)input(?: \\(\\d+ bytes?\\))?"), PAYLOAD_OUT = Pattern.compile("(?i)output(?: \\(\\d+ bytes?\\))?");
    private static final Pattern MASKED = Pattern.compile("\\*{4,}(\\w*)|\\*{3}MASKED\\*{3}|\\[REDACTED.*]");
    /** What each datum already says of itself. */
    private static final Pattern OWN_SIZE = Pattern.compile("(?i).*\\b(?:size|length|bytes)");
    private static final Pattern NAMELESS = Pattern.compile("(?i)(?:output|input|result|value|data|operation|status)");
    private static final Pattern PASSWORD = Pattern.compile("(?i).*(?:password|passphrase|passwd|pwd|contraseña|frase de paso).*");
    private static final Pattern MATERIAL = Pattern.compile("(?:[0-9A-Fa-f]{2}){3,}|[A-Za-z0-9+/_\\-]{24,}={0,2}|(?s).*-----BEGIN .*");
    /** How the result of each kind of operation is called, the first that matches. */
    private static final Map<Pattern, String> RESULTS = new LinkedHashMap<>();

    static {
        result("decrypt|decipher|unwrap", "Plaintext");
        result("verif|validat|compar|check|inspect|analy|pars", "Result");
        result("\\bjwe\\b", "JWE");
        result("\\bjw[ts]\\b", "JWT");
        result("\\bcose\\b", "COSE message");
        result("xades|soap|wss", "XML document");
        result("pqc key gen", "Public Key");
        result("encrypt|encipher", "Ciphertext");
        result("^mac\\b|\\bmac\\b|cmac|hmac", "MAC");
        result("hash|digest|checksum", "Hash");
        result("sign", "Signature");
        result("cavv", "CAVV");
        result("cvv|cvc", "CVV");
        result("pvv", "PVV");
        result("pin block", "PIN block");
        result("random", "Random bytes");
        result("uuid", "UUID");
        result("wrap", "Wrapped key");
        result("deriv|kdf|agreement", "Derived key");
    }

    private static final Set<String> TO_BE_SENT = Set.of("Signature", "MAC", "Hash", "Ciphertext", "CAVV", "Wrapped key",
            "JWE", "JWT", "COSE message", "XML document");

    private OperationFacts() { }

    /**
     * @param typed  what the page asked for, as it was when the operation ran
     * @param result what the operation told
     * @param shown  what the page shows of the result, already with its names
     */
    public static List<OperationFact> of(List<OperationFact> typed, OperationResult result, List<OperationFact> shown) {
        List<OperationFact> facts = new ArrayList<>(typed == null ? List.of() : typed);
        List<OperationFact> screen = shown == null ? List.of() : shown;
        boolean reports = screen.stream().anyMatch(fact -> fact.id().equals(REPORT_ID));
        boolean valued = screen.stream().anyMatch(fact -> fact.id().equals(OUTPUT_ID));
        // Nothing was typed: it came from a file, from a process or from another window.
        if (result != null && facts.stream().noneMatch(fact -> fact.kind() == Kind.INPUT)) {
            OperationFact input = input(result);
            if (input != null) facts.add(input);
        }
        for (OperationFact fact : screen) mergeInto(facts, fact, !reports || fact.id().equals(REPORT_ID));
        if (result != null) {
            OperationFact output = output(result);
            // The page already shows it, perhaps written in another way: a signature as PEM and as bytes.
            if (output != null && !valued && !(reports && isReport(output))) mergeInto(facts, output, true);
            for (OperationDetail detail : result.getDetails()) {
                if (!reports || !NAMELESS.matcher(detail.name()).matches()) addDetail(facts, detail);
            }
            if (facts.stream().noneMatch(fact -> fact.kind() == Kind.OUTPUT) && result.getEnrichedOutput() != null && !result.getEnrichedOutput().isBlank()) {
                facts.add(new OperationFact(REPORT_ID, "Report", result.getEnrichedOutput().strip(), Kind.OUTPUT, result.getEnrichedOutputClassification(), Format.TEXT));
            }
        }
        return ordered(facts);
    }

    /** What a step saved by an earlier version holds, whose data only have the name of the field they were in. */
    public static List<OperationFact> of(SessionOperationStep step) {
        if (!step.getFacts().isEmpty()) return step.getFacts();
        List<OperationFact> facts = new ArrayList<>();
        step.getParameters().forEach((field, value) -> {
            if (value == null || value.isBlank() || value.equals("false") || value.equals("true")) return;
            String control = field.substring(field.lastIndexOf('.') + 1);
            boolean choice = control.matches(".*(?:Combo|Spinner|Toggle|Check|Radio)");
            if (choice && !relevant(control, step)) return;
            facts.add(new OperationFact(idOfControl(control), nameOfControl(control), value, choice ? Kind.SETTING : Kind.INPUT,
                    choice ? Classification.PUBLIC : classificationOf(control, value), null));
        });
        if (step.isInputPresent() && step.getInputHex() != null) {
            OperationFact input = bytes("input", "Input", step.getInputHex(), step.getInputText(), Kind.INPUT, Classification.SENSITIVE);
            if (facts.stream().noneMatch(input::sameValueAs)) facts.add(0, input);
        }
        if (step.isOutputPresent() && step.getOutputHex() != null && !step.getOutputHex().isEmpty()) {
            mergeInto(facts, bytes(OUTPUT_ID, resultName(step.getOperation()), step.getOutputHex(), step.getOutputText(),
                    Kind.OUTPUT, classificationOfResult(step.getOperation(), step.getOutputClassification())), true);
        }
        for (OperationDetail detail : step.getDetails()) addDetail(facts, detail);
        String report = step.getEnrichedOutput() == null ? "" : step.getEnrichedOutput().strip();
        if (!report.isEmpty() && !report.equals(step.getOutputText() == null ? "" : step.getOutputText().strip())) {
            facts.add(new OperationFact(REPORT_ID, "Report", report, Kind.OUTPUT, step.getEnrichedOutputClassification(), Format.TEXT));
        }
        return ordered(facts);
    }

    /** What the history keeps of a run. The records of earlier versions only have the details of the operation. */
    public static List<OperationFact> of(HistoryCommand run) {
        if (!run.getFacts().isEmpty()) return run.getFacts();
        List<OperationDetail> details = run.getStructuredDetails() == null ? List.of()
                : run.getStructuredDetails().stream().filter(detail -> detail != null && detail.name() != null && detail.value() != null && !detail.value().isBlank()).toList();
        List<OperationFact> facts = new ArrayList<>();
        if (details.isEmpty()) {
            String told = run.getDetails() == null ? "" : run.getDetails().strip();
            return told.isEmpty() ? List.of() : List.of(new OperationFact(REPORT_ID, "Report", told, Kind.OUTPUT, Classification.SENSITIVE, Format.TEXT));
        }
        List<OperationDetail> rest = new ArrayList<>();
        for (OperationDetail detail : details) {
            String name = com.cryptocarver.service.FactNames.clean(detail.name()), value = detail.value().strip();
            boolean input = PAYLOAD_IN.matcher(detail.name()).matches(), output = PAYLOAD_OUT.matcher(detail.name()).matches();
            if (detail.name().equals(HistoryCommandPolicy.LABEL_DETAIL)) continue;
            if (output) {
                OperationFact fact = new OperationFact(OUTPUT_ID, resultName(run.getOperation()), value, Kind.OUTPUT,
                        classificationOfResult(run.getOperation(), detail.classification()), encodingOf(detail));
                facts.add(isReport(fact) ? new OperationFact(REPORT_ID, "Report", value, Kind.OUTPUT, fact.classification(), Format.TEXT) : fact);
            } else if (input) facts.add(new OperationFact("input", "Input", value, Kind.INPUT, detail.classification(), encodingOf(detail)));
            else if (isHidden(value)) facts.add(new OperationFact(null, name, value, detail.classification() == Classification.SECRET ? Kind.INPUT : Kind.OUTPUT, detail.classification(), Format.TEXT));
            else if (wasTyped(value, run)) facts.add(new OperationFact(null, name, value, Kind.INPUT, detail.classification(), null));
            // Four asterisks and the last figures of a card are what the operation told of it.
            else if (MASKED.matcher(value).matches()) facts.add(new OperationFact(null, name, value, Kind.SETTING, Classification.PUBLIC, Format.TEXT));
            else rest.add(detail);
        }
        rest.forEach(detail -> addDetail(facts, detail));
        return ordered(facts);
    }

    /**
     * What the history may keep of a run: nothing that the visibility hid, never a password, and no secret that its
     * record leaves out. Some pages do not record on purpose the private key that they have just made.
     */
    public static List<OperationFact> forHistory(HistoryCommand run, List<OperationFact> facts, SecretVisibilityProfile visibility) {
        boolean everything = visibility == SecretVisibilityProfile.FULL_LAB;
        // A report only tells again the data that go with it: with nothing hidden, one that says that it is hidden is of no use.
        return facts.stream().filter(fact -> !isPassword(fact) && !(everything && fact.id().equals(REPORT_ID)
                && fact.classification() == Classification.SECRET && !isRecorded(fact.value(), run))).map(fact -> {
            boolean kept = fact.classification() == Classification.PUBLIC || everything
                    && (fact.classification() != Classification.SECRET || isRecorded(fact.value(), run));
            return kept ? fact : new OperationFact(fact.id(), fact.name(), HIDDEN, fact.kind(), fact.classification(), fact.encoding());
        }).toList();
    }

    private static boolean isRecorded(String value, HistoryCommand run) {
        String wanted = compact(value);
        boolean told = run.getStructuredDetails() != null && run.getStructuredDetails().stream()
                .anyMatch(detail -> detail != null && detail.value() != null && compact(detail.value()).contains(wanted));
        return told || run.getParameters() != null && run.getParameters().values().stream()
                .anyMatch(typed -> typed instanceof String text && compact(text).contains(wanted));
    }

    private static String compact(String value) { return value.replaceAll("\\s+", "").toUpperCase(java.util.Locale.ROOT); }

    /** Whether it says that there was a value and not which one. */
    public static boolean isHidden(String value) { return HIDDEN_VALUE.matcher(value.strip()).matches(); }

    private static boolean wasTyped(String value, HistoryCommand run) {
        return value.length() >= 8 && run.getParameters() != null && run.getParameters().entrySet().stream().anyMatch(field ->
                field.getValue() instanceof String typed && typed.strip().equalsIgnoreCase(value) && !field.getKey().matches("(?i).*(?:result|output).*|.*(?:Combo|Spinner)"));
    }

    private static Format encodingOf(OperationDetail detail) {
        return "Hex".equalsIgnoreCase(detail.format()) && !isHidden(detail.value()) ? Format.HEX : null;
    }

    /** What the result of an operation is called when nothing else says it. */
    public static String resultName(String operation) {
        String name = operation == null ? "" : operation;
        return RESULTS.entrySet().stream().filter(rule -> rule.getKey().matcher(name).find()).map(Map.Entry::getValue)
                .findFirst().orElse("Result");
    }

    /** Something that opens another thing and is never offered to be used again. */
    public static boolean isPassword(OperationFact fact) {
        return PASSWORD.matcher(fact.id()).matches() || PASSWORD.matcher(fact.name()).matches();
    }

    // ---- What a field is ---------------------------------------------------------------------

    /** "symmetricKeyField" is {@code symmetricKey}. */
    public static String idOfControl(String control) {
        String id = control.replaceFirst("(?:Field|Area|Combo|Check|CheckBox|Spinner|Toggle|Radio|Picker|TextField|TextArea)\\d*$", "")
                .replaceAll("(?<=[a-z0-9])Field(?=[A-Z])", "");
        return id.isEmpty() ? control : Character.toLowerCase(id.charAt(0)) + id.substring(1);
    }

    public static String nameOfControl(String control) {
        String words = idOfControl(control).replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ");
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    /** Names that are always of a key. */
    private static final Set<String> KEYS = Set.of("kbpk", "kek", "cvk", "pvk", "bdk", "imk", "mk", "udk", "luk", "sk", "lmk", "mfk", "pek", "zmk");
    /** What makes it something about the key, and not the key. */
    private static final Set<String> ABOUT = Set.of("public", "block", "kcv", "check", "cryptogram", "path", "file", "format", "id", "name", "alias", "label");
    private static final Set<String> PROTECTED = Set.of("encrypted", "wrapped", "under", "cryptogram");
    /** What can follow "key" and "PIN" without them being anything else. */
    private static final String OF_THE_FIELD = "(?:to|wrap|unwrap|split|distribute|material|input|import|export|encode|decode|sign|verify|encrypt|decrypt|session"
            + "|field|area|bytes|hex|pem|secret|value|clear|\\d|[a-z])";
    private static final Pattern SECRET = Pattern.compile("(?:.* )?(?:(?:key|pin|component|secret)(?: " + OF_THE_FIELD + ")*"
            + "|(?:private key|password|passphrase|pwd)(?: " + OF_THE_FIELD + ")*)");
    private static final Set<String> KNOWN_TO_ALL = Set.of("iv", "nonce", "ksn", "salt", "public", "cert", "certificate", "csr", "crl", "kcv",
            "usage", "type", "version", "label", "alias", "format", "service", "expiry", "date", "url", "uri", "algorithm", "atc", "length", "size");

    /** How careful to be with what a field holds, from what it is called and from what is in it. */
    public static Classification classificationOf(String field, String value) {
        if (value != null && value.contains("PRIVATE KEY-----")) return Classification.SECRET;
        if (value != null && value.matches("(?s)\\s*-----BEGIN (?:PUBLIC KEY|CERTIFICATE).*")) return Classification.PUBLIC;
        String name = field.replaceAll("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])|(?<=[a-z])(?=\\d)", " ")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z\\d]+", " ").strip();
        Set<String> words = Set.copyOf(List.of(name.split(" ")));
        boolean about = words.stream().anyMatch(ABOUT::contains);
        // Closed under another key, which is how keys are sent.
        if (words.stream().anyMatch(PROTECTED::contains)) return Classification.SENSITIVE;
        if (value != null && value.matches("\\d+ (?:bytes|bits|characters)\\b.*")) return Classification.PUBLIC;
        if (words.contains("clear") && (words.contains("pin") || words.contains("key"))) return Classification.SECRET;
        if (SECRET.matcher(name).matches() && !words.contains("public")
                || !about && words.stream().anyMatch(KEYS::contains)) return Classification.SECRET;
        return words.stream().anyMatch(KNOWN_TO_ALL::contains) ? Classification.PUBLIC : Classification.SENSITIVE;
    }

    /** Whether a selector of the old captures had anything to do: they brought every one of the module. */
    private static boolean relevant(String control, SessionOperationStep step) {
        String id = idOfControl(control);
        return !id.startsWith("icsfOrient") && !(id.startsWith("asymmetric") && step.getOperation() != null
                && step.getOperation().startsWith("Symmetric"));
    }

    // ---- Putting them together ---------------------------------------------------------------

    private static OperationFact input(OperationResult result) {
        byte[] bytes = result.getInput();
        if (bytes == null || bytes.length == 0) return null;
        return bytes("input", "Input", java.util.HexFormat.of().withUpperCase().formatHex(bytes), ResultPresentationPolicy.isPrintableUtf8(bytes)
                ? new String(bytes, java.nio.charset.StandardCharsets.UTF_8) : null, Kind.INPUT, Classification.SENSITIVE);
    }

    private static OperationFact output(OperationResult result) {
        byte[] bytes = result.getOutput();
        if (bytes == null || bytes.length == 0) return null;
        boolean text = ResultPresentationPolicy.isPrintableUtf8(bytes);
        String hex = java.util.HexFormat.of().withUpperCase().formatHex(bytes);
        String written = text ? new String(bytes, java.nio.charset.StandardCharsets.UTF_8) : null;
        // A page that returns the text of its own report has no value apart from what the report says.
        if (written != null && written.strip().equals(result.getEnrichedOutput() == null ? "" : result.getEnrichedOutput().strip())) return null;
        return bytes(OUTPUT_ID, resultName(result.getOperation()), hex, written, Kind.OUTPUT,
                classificationOfResult(result.getOperation(), result.getOutputClassification()));
    }

    /** Operations are careful and call secret all that comes out of a key; what is made to be sent is not one. */
    public static Classification classificationOfResult(String operation, Classification told) {
        // Nobody says it when publishing it, but whoever hides the values does not want the code of a card in a file.
        if (told == Classification.PUBLIC && resultName(operation).equals("CVV")) return Classification.SENSITIVE;
        return told == Classification.SECRET && TO_BE_SENT.contains(resultName(operation)) ? Classification.SENSITIVE : told;
    }

    /** The same report told by the operation in its own way, which the page already gives. */
    private static boolean isReport(OperationFact output) {
        return output.encoding() == Format.TEXT && output.value().lines().count() > 2 && !output.value().startsWith("<");
    }

    private static OperationFact bytes(String id, String name, String hex, String text, Kind kind, Classification classification) {
        return new OperationFact(id, name, text == null ? hex : text, kind, classification,
                text == null ? Format.HEX : null);
    }

    private static void addDetail(List<OperationFact> facts, OperationDetail detail) {
        if (detail == null || detail.value() == null || detail.value().isBlank()) return;
        String name = com.cryptocarver.service.FactNames.clean(detail.name());
        String value = detail.value().strip();
        java.util.regex.Matcher masked = MASKED.matcher(value);
        // The page has it whole, or it was hidden on purpose: either way asterisks are not a datum.
        if (masked.matches()) return;
        if (name.matches("(?i)(?:input|output) (?:format|encoding)|input parameters")) return;
        if (isOwnSize(name, value)) return;
        boolean telling = detail.classification() != Classification.PUBLIC || detail.multiline() || MATERIAL.matcher(value).matches()
                || name.matches("(?i)result|verdict|valid|match(?:es)?|kcv.*|.*fingerprint.*|.*thumbprint.*");
        mergeInto(facts, new OperationFact(null, name, value, telling ? Kind.OUTPUT : Kind.SETTING,
                detail.classification(), telling ? null : Format.TEXT), false);
    }

    /** "Bytes: 16", "Validity (days): 365": a number that is typed to say how much. */
    public static boolean isQuantity(String id, String value) { return value.matches("\\d{1,9}") && QUANTITY.matcher(id).matches(); }

    /** "Input: 16 bytes" only says how long is something that is already here. */
    public static boolean isOwnSize(String name, String value) {
        return value.matches("\\d+ (?:bytes|bits|characters)") && (OWN_SIZE.matcher(name).matches() || NAMELESS.matcher(name).matches()
                || KEYS.contains(name.toLowerCase(Locale.ROOT)));
    }

    /** Adds the datum, or what it says of one that is already there. An output never hides in an input it is equal to. */
    private static void mergeInto(List<OperationFact> facts, OperationFact added, boolean returned) {
        for (int index = 0; index < facts.size(); index++) {
            OperationFact known = facts.get(index);
            if (returned && known.kind() != Kind.OUTPUT) continue;
            if (!known.sameValueAs(added) || !returned && !sameDatum(known, added)) continue;
            // A report is as secret as the most secret of what it says, and that says nothing of what was typed.
            OperationFact best = known.kind() == Kind.INPUT && added.kind() == Kind.OUTPUT && !returned
                    ? known.classified(classificationOf(added.name(), added.value())) : known.classified(added.classification());
            boolean better = !NAMELESS.matcher(added.name()).matches()
                    && (!returned || NAMELESS.matcher(known.name()).matches()) && !sameName(known, added);
            boolean fixed = known.id().equals(OUTPUT_ID) || known.id().equals(REPORT_ID);
            facts.set(index, better ? best.named(fixed ? known.id() : added.id(), added.name()) : best);
            return;
        }
        // The same choice told in another way: "AES-256" on the page and "AES" by the operation.
        if (added.kind() == Kind.SETTING && facts.stream().anyMatch(known -> known.kind() != Kind.OUTPUT && sameName(known, added)
                || OperationFact.idOf(known.name()).equalsIgnoreCase(added.id()))) return;
        if (!returned && facts.stream().anyMatch(known -> known.value().equalsIgnoreCase(added.value()) && sameName(known, added))) return;
        facts.add(added);
    }

    /** Two short values can be equal by chance; a long one cannot. */
    private static boolean sameDatum(OperationFact known, OperationFact detail) {
        if (known.value().length() >= 8) return true;
        return sameName(known, detail);
    }

    private static boolean sameName(OperationFact one, OperationFact other) {
        String first = one.id().toLowerCase(Locale.ROOT) + " " + OperationFact.idOf(one.name()).toLowerCase(Locale.ROOT);
        String second = OperationFact.idOf(other.name()).toLowerCase(Locale.ROOT);
        String name = OperationFact.idOf(one.name()).toLowerCase(Locale.ROOT);
        return second.length() > 2 && first.contains(second) || name.length() > 3 && one.kind() == Kind.INPUT && second.contains(name);
    }

    /** "kbpk" and "algorithm" in every operation, and not what each page calls its own field, unless the name is a sentence. */
    private static String plainId(OperationFact fact) {
        String named = OperationFact.idOf(fact.name());
        return named.length() > LONGEST_ID || named.startsWith(fact.id()) ? fact.id() : named;
    }

    /** What went in, what was chosen and what came out, with no two under the same id. */
    private static List<OperationFact> ordered(List<OperationFact> facts) {
        List<OperationFact> ordered = new ArrayList<>();
        Set<String> taken = new HashSet<>();
        for (Kind kind : Kind.values()) {
            for (OperationFact fact : facts) {
                if (fact.kind() != kind || fact.value().isBlank()) continue;
                String own = kind == Kind.OUTPUT ? fact.id() : plainId(fact);
                String id = own;
                for (int copy = 2; !taken.add(id); copy++) id = own + copy;
                ordered.add(id.equals(fact.id()) ? fact : fact.named(id, fact.name()));
            }
        }
        return List.copyOf(ordered);
    }

    private static void result(String operation, String name) {
        RESULTS.put(Pattern.compile("(?i)" + operation), name);
    }
}
