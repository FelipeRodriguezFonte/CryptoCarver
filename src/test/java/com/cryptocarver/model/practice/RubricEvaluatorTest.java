package com.cryptocarver.model.practice;

import static com.cryptocarver.model.practice.PracticeManifestTest.criterion;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.cryptocarver.model.EvidencePackage;
import com.cryptocarver.model.ExerciseSession;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.OperationResult;
import com.cryptocarver.model.OperationSessionLog;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RubricEvaluatorTest {
    private static final PracticeManifest MANIFEST = manifest();

    private static PracticeManifest manifest() {
        try {
            return PracticeManifest.parse(PracticeManifestTest.json("["
                    + criterion("present", "STEP_PRESENT", "") + ","
                    + criterion("version", "DETAIL_EQUALS", ",\"detail\":\"Version\",\"expected\":\"C\"") + ","
                    + criterion("mode", "DETAIL_CONTAINS", ",\"detail\":\"Mode\",\"expected\":\"x (\",\"ignoreCase\":true") + ","
                    + criterion("out", "OUTPUT_EQUALS", ",\"expected\":\"hello\"") + "]"));
        } catch (InvalidPracticeException error) { throw new AssertionError(error); }
    }

    private static OperationResult.Builder result(String operation) {
        return OperationResult.forOperation(operation)
                .detail(OperationDetail.publicDetail("Version", "C"))
                .detail(OperationDetail.publicDetail("Mode", "X (Key derivation)"))
                .output("hello".getBytes(StandardCharsets.UTF_8), OperationDetail.Classification.PUBLIC)
                .status("done");
    }

    private static EvidencePackage evidence(String exercise, boolean clearText, OperationResult... results) {
        OperationSessionLog log = new OperationSessionLog();
        for (OperationResult result : results) log.add(result, "step", List.of(), Map.of());
        return EvidencePackage.create(new ExerciseSession("Ana", exercise, "2026-11-02 10:00:00"), log,
                "2026-11-02 11:00:00", "test", clearText);
    }

    private static RubricVerdict verdict(RubricReport report, String id) {
        return report.results().stream().filter(r -> r.criterionId().equals(id)).findFirst().orElseThrow().verdict();
    }

    @Test void allMeet() {
        RubricReport report = RubricEvaluator.evaluate(MANIFEST, evidence("demo-practice@2", false, result("Demo Op").build()));
        assertEquals(RubricVerdict.MEETS, report.overall());
        assertEquals(2, report.rubricVersion());
        report.results().forEach(r -> assertEquals(RubricVerdict.MEETS, r.verdict()));
    }

    @Test void missingStepDoesNotMeet() {
        RubricReport report = RubricEvaluator.evaluate(MANIFEST, evidence("demo-practice@2", false, result("Other Op").build()));
        assertEquals(RubricVerdict.DOES_NOT_MEET, report.overall());
        report.results().forEach(r -> assertEquals(RubricVerdict.DOES_NOT_MEET, r.verdict()));
        assertEquals("stepMissing", report.results().get(0).cause().code());
        assertEquals(RubricVerdict.DOES_NOT_MEET, RubricEvaluator.evaluate(MANIFEST, evidence("demo-practice@2", false)).overall());
    }

    @Test void failedStepsDoNotCount() {
        RubricReport report = RubricEvaluator.evaluate(MANIFEST,
                evidence("demo-practice@2", false, result("Demo Op").status("Operation failed").build()));
        assertEquals(RubricVerdict.DOES_NOT_MEET, report.overall());
    }

    @Test void wrongDetailValueDoesNotMeetAndSaysWhy() {
        OperationResult wrong = result("Demo Op").build();
        OperationResult other = OperationResult.forOperation("Demo Op").detail("Version", "A").detail("Mode", "Z")
                .output("hello".getBytes(StandardCharsets.UTF_8)).status("ok").build();
        RubricReport report = RubricEvaluator.evaluate(MANIFEST, evidence("demo-practice@2", false, other));
        assertEquals(RubricVerdict.DOES_NOT_MEET, verdict(report, "version"));
        assertEquals("detailDiffers", report.results().get(1).cause().code());
        assertEquals(List.of("Version", "C", "A"), report.results().get(1).cause().args());
        assertEquals("detailLacks", report.results().get(2).cause().code());
        // Any one matching step is enough.
        assertEquals(RubricVerdict.MEETS, RubricEvaluator.evaluate(MANIFEST, evidence("demo-practice@2", false, other, wrong)).overall());
    }

    @Test void redactedOutputIsNotEvaluableNotWrong() {
        OperationResult secret = result("Demo Op").output("hello".getBytes(StandardCharsets.UTF_8),
                OperationDetail.Classification.SECRET).build();
        RubricReport report = RubricEvaluator.evaluate(MANIFEST, evidence("demo-practice@2", false, secret));
        assertEquals(RubricVerdict.NOT_EVALUABLE, verdict(report, "out"));
        assertEquals("outputRedacted", report.results().get(3).cause().code());
        assertEquals(RubricVerdict.MEETS, verdict(report, "version"));
        assertEquals(RubricVerdict.NOT_EVALUABLE, report.overall());
        // With clear text included the same output can be graded.
        assertEquals(RubricVerdict.MEETS, RubricEvaluator.evaluate(MANIFEST, evidence("demo-practice@2", true, secret)).overall());
    }

    @Test void aRedactedOutputStaysNotEvaluableWhateverElseHappens() {
        OperationResult secret = result("Demo Op").output(new byte[] {1}, OperationDetail.Classification.SECRET).build();
        OperationResult noVersion = OperationResult.forOperation("Demo Op").status("ok").build();
        RubricReport report = RubricEvaluator.evaluate(MANIFEST, evidence("demo-practice@2", false, secret, noVersion));
        assertEquals(RubricVerdict.NOT_EVALUABLE, verdict(report, "out"));
        assertEquals(RubricVerdict.NOT_EVALUABLE, report.overall());
    }

    @Test void versionOrIdMismatchIsNotEvaluableEverywhere() {
        for (String exercise : new String[] {"demo-practice@1", "demo-practice@3", "other-practice@2", "LAB-1"}) {
            RubricReport report = RubricEvaluator.evaluate(MANIFEST, evidence(exercise, false, result("Demo Op").build()));
            assertEquals(RubricVerdict.NOT_EVALUABLE, report.overall(), exercise);
            report.results().forEach(r -> {
                assertEquals(RubricVerdict.NOT_EVALUABLE, r.verdict());
                assertEquals("versionMismatch", r.cause().code());
                assertEquals(List.of(exercise, "demo-practice@2"), r.cause().args());
            });
        }
    }

    @Test void overallAggregation() {
        RubricReport.CriterionResult meets = new RubricReport.CriterionResult("a", RubricVerdict.MEETS, RubricCause.NONE);
        RubricReport.CriterionResult no = new RubricReport.CriterionResult("b", RubricVerdict.DOES_NOT_MEET, RubricCause.NONE);
        RubricReport.CriterionResult unknown = new RubricReport.CriterionResult("c", RubricVerdict.NOT_EVALUABLE, RubricCause.NONE);
        assertEquals(RubricVerdict.MEETS, RubricReport.of("x", 1, List.of(meets, meets)).overall());
        assertEquals(RubricVerdict.DOES_NOT_MEET, RubricReport.of("x", 1, List.of(meets, unknown, no)).overall());
        assertEquals(RubricVerdict.NOT_EVALUABLE, RubricReport.of("x", 1, List.of(meets, unknown)).overall());
    }

    @Test void verdictsDoNotDependOnTheDefaultLocale() {
        Locale previous = Locale.getDefault();
        try {
            for (String tag : new String[] {"tr", "es", "en"}) {
                Locale.setDefault(Locale.forLanguageTag(tag));
                RubricReport report = RubricEvaluator.evaluate(MANIFEST, evidence("demo-practice@2", false, result("Demo Op").build()));
                assertEquals(RubricVerdict.MEETS, report.overall(), tag);
            }
        } finally { Locale.setDefault(previous); }
    }
}
