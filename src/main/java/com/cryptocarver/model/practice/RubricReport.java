package com.cryptocarver.model.practice;

import java.util.List;

/** Verdict per criterion for one hand-in. Carries nothing about file integrity, on purpose. */
public record RubricReport(String manifestId, int rubricVersion, List<CriterionResult> results, RubricVerdict overall) {
    public RubricReport {
        results = List.copyOf(results);
    }

    public record CriterionResult(String criterionId, RubricVerdict verdict, RubricCause cause) { }

    static RubricReport of(String manifestId, int rubricVersion, List<CriterionResult> results) {
        boolean notMet = false;
        boolean unknown = results.isEmpty();
        for (CriterionResult result : results) {
            if (result.verdict() == RubricVerdict.DOES_NOT_MEET) notMet = true;
            else if (result.verdict() == RubricVerdict.NOT_EVALUABLE) unknown = true;
        }
        RubricVerdict overall = notMet ? RubricVerdict.DOES_NOT_MEET
                : unknown ? RubricVerdict.NOT_EVALUABLE : RubricVerdict.MEETS;
        return new RubricReport(manifestId, rubricVersion, results, overall);
    }
}
