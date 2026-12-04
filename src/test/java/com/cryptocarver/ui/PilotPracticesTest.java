package com.cryptocarver.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cryptocarver.crypto.Tr31TestVectors;
import com.cryptocarver.crypto.icsf.IcsfHex;
import com.cryptocarver.crypto.icsf.IcsfSamples;
import com.cryptocarver.crypto.icsf.IcsfTokenParser;
import com.cryptocarver.crypto.icsf.Origin;
import com.cryptocarver.crypto.icsf.ParseResult;
import com.cryptocarver.model.EvidencePackage;
import com.cryptocarver.model.EvidencePackageCodec;
import com.cryptocarver.model.ExerciseSession;
import com.cryptocarver.model.OperationResult;
import com.cryptocarver.model.OperationSessionLog;
import com.cryptocarver.model.practice.PracticeCatalog;
import com.cryptocarver.model.practice.PracticeManifest;
import com.cryptocarver.model.practice.RubricEvaluator;
import com.cryptocarver.model.practice.RubricReport;
import com.cryptocarver.model.practice.RubricVerdict;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The bundled practices, end to end and without UI: real operation logic in, rubric verdict out. */
class PilotPracticesTest {
    private static final PracticeCatalog CATALOG = PracticeCatalog.bundled();

    private static PracticeManifest practice(String id) {
        return CATALOG.find(id).orElseThrow(() -> new AssertionError("missing practice " + id + ": " + CATALOG.problems()));
    }

    private static EvidencePackage handIn(PracticeManifest practice, OperationResult... results) {
        OperationSessionLog log = new OperationSessionLog();
        for (OperationResult result : results) log.add(result, result.getOperation(), List.of(), Map.of());
        return EvidencePackage.create(new ExerciseSession("Ana", practice.exerciseCode(), "2026-11-02 10:00:00"), log,
                "2026-11-02 11:00:00", "test", false);
    }

    private static OperationResult icsf(String hex, Origin origin) {
        byte[] token = IcsfHex.clean(hex);
        ParseResult parsed = IcsfTokenParser.parse(token, origin);
        assertTrue(parsed.isOk());
        return IcsfTokenPublication.build(token, origin, parsed, "Token analysed");
    }

    private static OperationResult tr31(String block) throws Exception {
        var layout = Tr31Logic.parseHeader(block, key -> key).layout();
        return OperationResult.forOperation("TR-31 Header Parse").input(layout.keyBlock().getBytes(StandardCharsets.UTF_8))
                .details(Tr31Logic.headerDetails(layout)).status("TR-31 header parsed successfully").build();
    }

    @Test void catalogLoadsBothPilotsWithMatchingFixtureHashes() {
        assertTrue(CATALOG.problems().isEmpty(), CATALOG.problems().toString());
        assertEquals(2, CATALOG.practices().size());
        for (PracticeManifest practice : CATALOG.practices()) {
            assertEquals(PracticeManifest.sha256(practice.fixture()), practice.fixtureSha256());
            assertEquals(practice.id() + "@" + practice.version(), practice.exerciseCode());
        }
        assertEquals("ICSF Token Analysis", practice("icsf-provenance").operation());
        assertEquals("TR-31 Header Parse", practice("tr31-parse").operation());
        assertEquals("15-tr31-avanzado.md", practice("tr31-parse").tutorial());
        assertTrue(java.nio.file.Files.exists(java.nio.file.Path.of("tutoriales", practice("tr31-parse").tutorial())));
    }

    @Test void icsfFixtureIsTheSyntheticSampleAndOperationIsThePublishedOne() {
        PracticeManifest practice = practice("icsf-provenance");
        assertEquals(IcsfHex.hex(IcsfSamples.aesFixed()), practice.fixture());
        assertEquals(IcsfTokenPublication.OPERATION, practice.operation());
    }

    @Test void icsfPracticeMeetsWhenTheFixtureIsAnalysedWithTheRightProvenance() throws Exception {
        PracticeManifest practice = practice("icsf-provenance");
        EvidencePackage evidence = handIn(practice, icsf(practice.fixture(), Origin.RAW_KDS));
        RubricReport report = RubricEvaluator.evaluate(practice, evidence);
        assertEquals(RubricVerdict.MEETS, report.overall(), report.toString());
        assertEquals(EvidencePackage.Integrity.VALID, evidence.verify());
        // The token never leaves the machine in a redacted hand-in.
        assertFalse(new EvidencePackageCodec().serialize(evidence).toLowerCase().contains(practice.fixture().toLowerCase()));
    }

    @Test void icsfPracticeDoesNotMeetWithAnotherProvenanceOrAnotherToken() {
        PracticeManifest practice = practice("icsf-provenance");
        RubricReport inferred = RubricEvaluator.evaluate(practice, handIn(practice, icsf(practice.fixture(), Origin.INFER)));
        assertEquals(RubricVerdict.DOES_NOT_MEET, inferred.overall());
        RubricReport other = RubricEvaluator.evaluate(practice,
                handIn(practice, icsf(IcsfHex.hex(IcsfSamples.variableLengthCipher()), Origin.RAW_KDS)));
        assertEquals(RubricVerdict.DOES_NOT_MEET, other.overall());
        assertEquals(RubricVerdict.MEETS, other.results().get(0).verdict());
        assertEquals(RubricVerdict.DOES_NOT_MEET, RubricEvaluator.evaluate(practice, handIn(practice)).overall());
    }

    @Test void tr31PracticeMeetsOnItsFixtureAndNotOnAnotherBlock() throws Exception {
        PracticeManifest practice = practice("tr31-parse");
        assertEquals(Tr31TestVectors.blocks[2], practice.fixture());
        RubricReport meets = RubricEvaluator.evaluate(practice, handIn(practice, tr31(practice.fixture())));
        assertEquals(RubricVerdict.MEETS, meets.overall(), meets.toString());
        RubricReport other = RubricEvaluator.evaluate(practice, handIn(practice, tr31(Tr31TestVectors.blocks[0])));
        assertEquals(RubricVerdict.DOES_NOT_MEET, other.overall());
        assertEquals(RubricVerdict.MEETS, other.results().get(0).verdict());
    }

    @Test void aHandInForAnotherVersionOfThePracticeIsNotGraded() throws Exception {
        PracticeManifest practice = practice("tr31-parse");
        OperationSessionLog log = new OperationSessionLog();
        OperationResult result = tr31(practice.fixture());
        log.add(result, "Parse", List.of(), Map.of());
        EvidencePackage old = EvidencePackage.create(new ExerciseSession("Ana", "tr31-parse@0", "start"), log, "end", "test", false);
        assertEquals(RubricVerdict.NOT_EVALUABLE, RubricEvaluator.evaluate(practice, old).overall());
    }

    @Test void causesResolveInBothLanguages() {
        PracticeManifest practice = practice("tr31-parse");
        RubricReport report = RubricEvaluator.evaluate(practice, handIn(practice));
        var cause = report.results().get(0).cause();
        String en = PracticeRubricText.cause(cause, java.util.Locale.ENGLISH);
        String es = PracticeRubricText.cause(cause, java.util.Locale.forLanguageTag("es"));
        assertTrue(en.contains("TR-31 Header Parse"), en);
        assertTrue(es.contains("TR-31 Header Parse") && !es.equals(en), es);
        assertEquals("Does not meet", PracticeRubricText.verdict(RubricVerdict.DOES_NOT_MEET, java.util.Locale.ENGLISH));
        assertEquals("No cumple", PracticeRubricText.verdict(RubricVerdict.DOES_NOT_MEET, java.util.Locale.forLanguageTag("es")));
    }
}
