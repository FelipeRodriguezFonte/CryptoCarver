package com.cryptocarver.crypto;

import static org.junit.jupiter.api.Assertions.*;

import com.cryptocarver.crypto.JwtExplanation.Status;
import com.cryptocarver.crypto.JwtTeachingScenarios.Scenario;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.service.I18nService;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

class JwtExplanationTest {
    private static final Instant NOW = Instant.parse("2030-01-01T12:00:00Z");

    private static JwtExplanation explain(String id) throws Exception {
        Scenario s = JwtTeachingScenarios.scenario(id, NOW);
        return JwtExplanation.evaluate(s.token(), s.key(), s.options(), NOW);
    }

    private static void layers(JwtExplanation e, Status structure, Status signature, Status issuer, Status audience,
            Status validity, Status profile, Status binding) {
        assertEquals(List.of(structure, signature, issuer, audience, validity, profile, binding),
                e.layers().stream().map(JwtExplanation.Layer::status).toList());
        assertEquals(JwtExplanation.LAYER_IDS, e.layers().stream().map(JwtExplanation.Layer::id).toList());
    }

    @Test
    void validIdTokenIsAcceptedAndUnconfiguredLayersAreNotChecked() throws Exception {
        JwtExplanation e = explain("validIdToken");
        layers(e, Status.PASS, Status.PASS, Status.PASS, Status.PASS, Status.PASS, Status.PASS, Status.NOT_CHECKED);
        assertTrue(e.accepted());
        assertTrue(e.decisiveLayers().isEmpty());
    }

    @Test
    void wrongAudienceIsSignedButRejected() throws Exception {
        JwtExplanation e = explain("wrongAudience");
        layers(e, Status.PASS, Status.PASS, Status.PASS, Status.FAIL, Status.PASS, Status.PASS, Status.NOT_CHECKED);
        assertFalse(e.accepted());
        assertEquals(List.of("audience"), e.decisiveLayers());
        assertTrue(e.layer("audience").notes().stream().anyMatch(n -> n.code().equals("audience.signedButWrong")));
        assertTrue(e.verdictNotes().stream().anyMatch(n -> n.code().equals("verdict.signedButWrongAudience")));
    }

    @Test
    void noAudienceConfiguredIsNotCheckedNeverPass() throws Exception {
        Scenario s = JwtTeachingScenarios.scenario("wrongAudience", NOW);
        JwtValidator.Options o = new JwtValidator.Options(s.expectedIssuer(), "", 60, true, true, s.secretEncoding());
        JwtExplanation e = JwtExplanation.evaluate(s.token(), s.key(), o, NOW);
        assertEquals(Status.NOT_CHECKED, e.status("audience"));
        assertTrue(e.layer("audience").notes().stream().anyMatch(n -> n.code().equals("audience.notConfigured")));
        assertTrue(e.accepted());
        JwtValidator.Options noIssuer = new JwtValidator.Options("", "", 60, false, false, s.secretEncoding());
        JwtExplanation none = JwtExplanation.evaluate(s.token(), s.key(), noIssuer, NOW);
        assertEquals(Status.NOT_CHECKED, none.status("issuer"));
        assertEquals(Status.NOT_CHECKED, none.status("validity"));
        assertEquals(Status.NOT_CHECKED, none.status("profile"));
    }

    @Test
    void expiredFailsOnlyTheValidityWindow() throws Exception {
        JwtExplanation e = explain("expired");
        layers(e, Status.PASS, Status.PASS, Status.PASS, Status.PASS, Status.FAIL, Status.PASS, Status.NOT_CHECKED);
        assertEquals(List.of("validity"), e.decisiveLayers());
    }

    @Test
    void expiredInsideSkewIsAcceptedWithWarning() throws Exception {
        JwtExplanation e = explain("insideSkew");
        assertEquals(Status.WARN, e.status("validity"));
        assertTrue(e.accepted());
    }

    @Test
    void wrongIssuerFailsOnlyTheIssuer() throws Exception {
        JwtExplanation e = explain("wrongIssuer");
        layers(e, Status.PASS, Status.PASS, Status.FAIL, Status.PASS, Status.PASS, Status.PASS, Status.NOT_CHECKED);
        assertEquals(List.of("issuer"), e.decisiveLayers());
    }

    @Test
    void algNoneIsRejectedAtTheSignature() throws Exception {
        JwtExplanation e = explain("algNone");
        assertEquals(Status.FAIL, e.status("signature"));
        assertTrue(e.layer("structure").notes().stream().anyMatch(n -> n.code().equals("structure.none")));
        assertFalse(e.accepted());
    }

    @Test
    void algorithmConfusionIsRejected() throws Exception {
        JwtExplanation e = explain("algConfusion");
        assertEquals(Status.FAIL, e.status("structure"));
        assertEquals(Status.FAIL, e.status("signature"));
        assertTrue(e.layer("structure").notes().stream().anyMatch(n -> n.code().equals("structure.confusion")));
        assertFalse(e.accepted());
    }

    @Test
    void kidMissingFailsTheSignatureButStillEvaluatesTheClaims() throws Exception {
        JwtExplanation e = explain("kidMissing");
        layers(e, Status.PASS, Status.FAIL, Status.PASS, Status.PASS, Status.PASS, Status.PASS, Status.NOT_CHECKED);
        assertTrue(e.layer("signature").notes().stream().anyMatch(n -> n.code().equals("signature.kidMissing")));
    }

    @Test
    void everyScenarioMatchesItsDeclaredOutcome() throws Exception {
        for (Scenario s : JwtTeachingScenarios.all(NOW)) {
            JwtExplanation e = JwtExplanation.evaluate(s.token(), s.key(), s.options(), NOW);
            assertEquals(s.expectedAccepted(), e.accepted(), s.id());
        }
    }

    @Test
    void publicDetailsNameEachLayerAndNeverContainTheToken() throws Exception {
        Scenario s = JwtTeachingScenarios.scenario("wrongAudience", NOW);
        JwtExplanation e = JwtExplanation.evaluate(s.token(), s.key(), s.options(), NOW);
        var details = e.publicDetails();
        assertEquals("PASS", details.get("Layer Signature"));
        assertEquals("FAIL", details.get("Layer Audience"));
        assertEquals("REJECTED", details.get("Verdict"));
        details.values().forEach(v -> assertFalse(s.token().contains(v) && v.length() > 20));
    }

    @Test
    void textResolvesInSpanishAndEnglish() throws Exception {
        I18nService i18n = I18nService.getInstance();
        LanguagePreference previous = i18n.getPreference();
        try {
            JwtExplanation e = explain("wrongAudience");
            i18n.setPreference(LanguagePreference.EN);
            String en = e.render(i18n::text);
            i18n.setPreference(LanguagePreference.ES);
            String es = e.render(i18n::text);
            assertTrue(en.contains("another audience"), en);
            assertTrue(es.contains("otra audiencia"), es);
            assertNotEquals(en, es);
            assertFalse(en.contains("module.jose."), en);
            assertFalse(es.contains("module.jose."), es);
            assertTrue(en.contains("billing-api.example.test"));
        } finally {
            i18n.setPreference(previous);
        }
    }

    @Test
    void scenarioCatalogIsDeterministicForAFixedInstant() throws Exception {
        List<Scenario> first = JwtTeachingScenarios.all(NOW);
        List<Scenario> second = JwtTeachingScenarios.all(NOW);
        assertEquals(first, second);
        assertEquals(JwtTeachingScenarios.IDS, first.stream().map(Scenario::id).toList());
        assertNotEquals(first.get(0).token(), JwtTeachingScenarios.scenario("validIdToken", NOW.plusSeconds(1)).token());
        for (Scenario s : first) {
            assertFalse(s.key().contains("PRIVATE"), s.id());
            assertFalse(s.key().contains("\"d\""), s.id());
            assertTrue(s.expectedIssuer().endsWith(".example.test"));
        }
    }
}
