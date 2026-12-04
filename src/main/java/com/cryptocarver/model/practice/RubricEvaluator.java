package com.cryptocarver.model.practice;

import com.cryptocarver.model.EvidencePackage;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.SessionOperationStep;
import com.cryptocarver.model.practice.RubricReport.CriterionResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Grades a hand-in against a practice rubric. Pure and locale-free: it reads codes and
 * public values, never display text. Integrity is deliberately not an input.
 */
public final class RubricEvaluator {
    private RubricEvaluator() { }

    public static RubricReport evaluate(PracticeManifest manifest, EvidencePackage evidence) {
        Optional<PracticeRef> ref = PracticeRef.parse(evidence.getExercise());
        if (ref.isEmpty() || !ref.get().id().equals(manifest.id()) || ref.get().version() != manifest.version()) {
            RubricCause cause = RubricCause.of("versionMismatch", evidence.getExercise(), manifest.exerciseCode());
            List<CriterionResult> results = new ArrayList<>();
            for (Criterion criterion : manifest.criteria()) {
                results.add(new CriterionResult(criterion.id(), RubricVerdict.NOT_EVALUABLE, cause));
            }
            return RubricReport.of(manifest.id(), manifest.version(), results);
        }
        List<SessionOperationStep> candidates = new ArrayList<>();
        for (SessionOperationStep step : evidence.getSteps()) {
            if (manifest.operation().equals(step.getOperation()) && successful(step)) candidates.add(step);
        }
        List<CriterionResult> results = new ArrayList<>();
        for (Criterion criterion : manifest.criteria()) {
            results.add(evaluate(manifest, criterion, candidates, evidence.isClearTextValues()));
        }
        return RubricReport.of(manifest.id(), manifest.version(), results);
    }

    /** Failed operations are not published today; a status that says so is still not a success. */
    static boolean successful(SessionOperationStep step) {
        String status = step.getStatus() == null ? "" : step.getStatus().toLowerCase(Locale.ROOT);
        return !(status.contains("fail") || status.contains("error"));
    }

    private static CriterionResult evaluate(PracticeManifest manifest, Criterion criterion,
                                            List<SessionOperationStep> candidates, boolean clearText) {
        if (candidates.isEmpty()) {
            return new CriterionResult(criterion.id(), RubricVerdict.DOES_NOT_MEET,
                    RubricCause.of("stepMissing", manifest.operation()));
        }
        CriterionType type = criterion.type();
        if (type == CriterionType.STEP_PRESENT) {
            return new CriterionResult(criterion.id(), RubricVerdict.MEETS, RubricCause.NONE);
        }
        return type == CriterionType.OUTPUT_EQUALS ? output(criterion, candidates, clearText) : detail(criterion, candidates);
    }

    private static CriterionResult detail(Criterion criterion, List<SessionOperationStep> candidates) {
        boolean contains = criterion.type() == CriterionType.DETAIL_CONTAINS;
        List<String> found = new ArrayList<>();
        for (SessionOperationStep step : candidates) {
            for (OperationDetail detail : step.getDetails()) {
                if (detail.classification() != OperationDetail.Classification.PUBLIC
                        || !criterion.detail().equals(detail.name())) continue;
                String value = detail.value() == null ? "" : detail.value().trim();
                if (matches(value, criterion, contains)) {
                    return new CriterionResult(criterion.id(), RubricVerdict.MEETS, RubricCause.NONE);
                }
                found.add(value);
            }
        }
        if (found.isEmpty()) {
            return new CriterionResult(criterion.id(), RubricVerdict.DOES_NOT_MEET,
                    RubricCause.of("detailMissing", criterion.detail()));
        }
        return new CriterionResult(criterion.id(), RubricVerdict.DOES_NOT_MEET,
                RubricCause.of(contains ? "detailLacks" : "detailDiffers", criterion.detail(), criterion.expected(),
                        String.join(" | ", found)));
    }

    private static CriterionResult output(Criterion criterion, List<SessionOperationStep> candidates, boolean clearText) {
        boolean hex = criterion.outputForm().equals("HEX");
        boolean redacted = false;
        boolean anyOutput = false;
        List<String> found = new ArrayList<>();
        for (SessionOperationStep step : candidates) {
            if (!step.isOutputPresent()) continue;
            anyOutput = true;
            String value = hex ? step.getOutputHex() : step.getOutputText();
            if (value == null) {
                if (!clearText && step.getOutputClassification() != OperationDetail.Classification.PUBLIC) redacted = true;
                continue;
            }
            if (matches(value.trim(), criterion, false)) {
                return new CriterionResult(criterion.id(), RubricVerdict.MEETS, RubricCause.NONE);
            }
            found.add(value.trim());
        }
        if (redacted) {
            return new CriterionResult(criterion.id(), RubricVerdict.NOT_EVALUABLE, RubricCause.of("outputRedacted"));
        }
        if (!anyOutput) {
            return new CriterionResult(criterion.id(), RubricVerdict.DOES_NOT_MEET, RubricCause.of("outputMissing"));
        }
        if (found.isEmpty()) {
            return new CriterionResult(criterion.id(), RubricVerdict.DOES_NOT_MEET,
                    RubricCause.of("outputNotReadable", criterion.outputForm()));
        }
        return new CriterionResult(criterion.id(), RubricVerdict.DOES_NOT_MEET,
                RubricCause.of("outputDiffers", criterion.expected(), String.join(" | ", found)));
    }

    private static boolean matches(String value, Criterion criterion, boolean contains) {
        String expected = criterion.expected();
        if (criterion.ignoreCase()) {
            value = value.toLowerCase(Locale.ROOT);
            expected = expected.toLowerCase(Locale.ROOT);
        }
        return contains ? value.contains(expected) : value.equals(expected);
    }
}
