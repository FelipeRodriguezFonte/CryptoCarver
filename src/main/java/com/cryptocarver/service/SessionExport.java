package com.cryptocarver.service;

import com.cryptocarver.model.OperationDetail.Classification;
import com.cryptocarver.model.OperationFact;
import com.cryptocarver.model.OperationFact.Kind;
import com.cryptocarver.model.OperationFacts;
import com.cryptocarver.model.OperationSessionLog;
import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.model.SessionOperationStep;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * A session as it is taken out of the application: what each step was given, what it returned and where each value
 * comes from. The three formats say the same: one to be read, one for programs and one for a spreadsheet.
 */
public record SessionExport(String id, String created, String exported, boolean intact, boolean redacted, Scope scope, List<Step> steps) {
    public enum Format {
        HTML, JSON, CSV;

        public String extension() { return "." + name().toLowerCase(Locale.ROOT); }

        /** The format of a file by its name, HTML when it does not say. */
        public static Format of(String fileName) {
            String name = fileName.toLowerCase(Locale.ROOT);
            for (Format format : values()) if (name.endsWith(format.extension())) return format;
            return HTML;
        }
    }

    /** What is written in clear. The visibility of the application rules over what is asked. */
    public record Scope(boolean keys, boolean sensitive) {
        public static Scope of(SecretVisibilityProfile visibility, boolean keys) {
            boolean everything = visibility == SecretVisibilityProfile.FULL_LAB;
            return new Scope(everything && keys, everything);
        }

        boolean shows(Classification classification) {
            return switch (classification) {
                case SECRET -> keys;
                case SENSITIVE -> sensitive;
                case PUBLIC -> true;
            };
        }
    }

    /** The result of an earlier step that has the same value. */
    public record Origin(int step, OperationFact fact) { }

    /** @param value null when it is left out, which is said and never written as a value */
    public record Datum(OperationFact fact, String value, Origin from) {
        public boolean isHidden() { return value == null; }
        public boolean isReport() { return fact.id().equals(OperationFacts.REPORT_ID); }
    }

    public record Step(int number, SessionOperationStep saved, List<Datum> data) {
        public List<Datum> of(Kind kind) { return data.stream().filter(datum -> datum.fact().kind() == kind && !datum.isReport()).toList(); }
        public Datum report() { return data.stream().filter(Datum::isReport).findFirst().orElse(null); }
        /** What the step was for: the result, or the first thing that came out. */
        public Datum main() {
            List<Datum> outputs = of(Kind.OUTPUT);
            return outputs.stream().filter(datum -> datum.fact().id().equals(OperationFacts.OUTPUT_ID)).findFirst()
                    .orElse(outputs.isEmpty() ? null : outputs.get(0));
        }
        public String algorithm() {
            return data.stream().map(Datum::fact).filter(fact -> fact.kind() == Kind.SETTING && fact.name().equals("Algorithm"))
                    .map(OperationFact::value).findFirst().orElse("");
        }
    }

    public static SessionExport of(OperationSessionLog log, boolean redacted, Scope scope, String exported) {
        List<List<OperationFact>> facts = log.getSteps().stream().map(OperationFacts::of).toList();
        List<String> hidden = facts.stream().flatMap(List::stream).filter(fact -> !scope.shows(fact.classification()) && !fact.id().equals(OperationFacts.REPORT_ID))
                .map(fact -> compact(fact.value())).filter(value -> value.length() >= 8).distinct().toList();
        List<Step> steps = new ArrayList<>();
        for (int index = 0; index < facts.size(); index++) {
            List<Datum> data = new ArrayList<>();
            for (OperationFact fact : facts.get(index)) {
                data.add(new Datum(fact, scope.shows(fact.classification()) && !tells(fact, hidden) ? fact.value() : null, originOf(fact, facts, index)));
            }
            steps.add(new Step(index + 1, log.getSteps().get(index), List.copyOf(data)));
        }
        return new SessionExport(log.getId(), log.getCreatedAt(), exported, log.verifyChain(), redacted, scope, List.copyOf(steps));
    }

    /** A report or a message can have inside what is left out beside it. */
    private static boolean tells(OperationFact fact, List<String> hidden) {
        if (hidden.isEmpty()) return false;
        String text = compact(fact.value());
        return hidden.stream().anyMatch(text::contains);
    }

    private static String compact(String value) { return value.replaceAll("\\s+", "").toUpperCase(Locale.ROOT); }

    private static Origin originOf(OperationFact fact, List<List<OperationFact>> facts, int step) {
        if (fact.kind() != Kind.INPUT || !fact.isTelling()) return null;
        for (int before = step - 1; before >= 0; before--) {
            for (OperationFact other : facts.get(before)) {
                if (other.kind() == Kind.OUTPUT && !other.id().equals(OperationFacts.REPORT_ID) && other.sameValueAs(fact)) return new Origin(before + 1, other);
            }
        }
        return null;
    }

    public String write(Format format) {
        return switch (Objects.requireNonNull(format)) {
            case HTML -> SessionHtml.write(this);
            case JSON -> SessionJson.write(this);
            case CSV -> SessionCsv.write(this);
        };
    }

    /** How the value is written, for programs: "hex", "base64url", "text"… */
    static String encoding(OperationFact fact) { return fact.encoding().name().toLowerCase(Locale.ROOT); }

    boolean hidesSomething() { return steps.stream().flatMap(step -> step.data().stream()).anyMatch(Datum::isHidden); }

    boolean hasKeys() {
        return steps.stream().flatMap(step -> step.data().stream()).anyMatch(datum -> !datum.isHidden() && datum.fact().classification() == Classification.SECRET);
    }
}
