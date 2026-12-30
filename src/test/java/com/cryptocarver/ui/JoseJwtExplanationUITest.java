package com.cryptocarver.ui;

import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.OperationDetail;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.junit.jupiter.api.Assertions.*;
import static com.cryptocarver.ui.JoseCharacterizationSupport.startFx;

@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class JoseJwtExplanationUITest {
    @BeforeAll static void start() throws Exception { startFx(); }

    private static String detail(JoseCharacterizationSupport p, String name) {
        return p.reporter.result.getDetails().stream().filter(d -> d.name().equals(name)).map(OperationDetail::value)
                .findFirst().orElse(null);
    }

    @Test void wrongAudienceScenarioShowsTheDecisiveLayer() throws Exception {
        UiTestLifecycleExtension.onFx(() -> {
            try (var p = new JoseCharacterizationSupport()) {
                p.language(LanguagePreference.EN);
                var combo = p.combo("jwtScenarioCombo");
                assertEquals(8, combo.getItems().size());
                combo.setValue("wrongAudience");
                p.invoke("handleLoadJwtScenario");
                String token = p.area("jwtValidateTokenArea").getText();
                assertFalse(token.isBlank());
                assertTrue(p.area("jwtValidateKeyArea").getText().contains("keys"));
                assertEquals("client-app.example.test", ((javafx.scene.control.TextField) p.control("jwtExpectedAudField")).getText());
                p.invoke("handleValidateJWT");
                String explanation = p.area("jwtExplanationArea").getText();
                assertTrue(explanation.contains("Signature and key [PASS]"), explanation);
                assertTrue(explanation.contains("Audience [FAIL]"), explanation);
                assertTrue(p.label("jwtVerdictLabel").getText().contains("another audience"));
                assertTrue(p.label("jwtVerdictLabel").getStyle().contains("-cc-danger"));
                assertTrue(p.label("jwtStatusLabel").getStyle().contains("-cc-warning"));
                assertEquals("PASS", detail(p, "Layer Signature"));
                assertEquals("FAIL", detail(p, "Layer Audience"));
                assertEquals("REJECTED", detail(p, "Verdict"));
                for (OperationDetail d : p.reporter.result.getDetails()) {
                    if (d.classification() == OperationDetail.Classification.PUBLIC && d.value() != null) {
                        assertFalse(d.value().contains(token), d.name());
                    }
                }
                p.language(LanguagePreference.ES);
                p.invoke("handleValidateJWT");
                assertTrue(p.area("jwtExplanationArea").getText().contains("Audiencia [FALLA]"));
            } catch (Exception e) { throw new RuntimeException(e); }
        });
    }

    @Test void eachLayerIsARowWithItsReasonUnderIt() throws Exception {
        UiTestLifecycleExtension.onFx(() -> {
            try (var p = new JoseCharacterizationSupport()) {
                p.language(LanguagePreference.EN);
                assertFalse(((javafx.scene.Node) p.control("jwtExplanationBox")).isVisible(), "there is nothing to explain yet");
                p.combo("jwtScenarioCombo").setValue("wrongAudience");
                p.invoke("handleLoadJwtScenario");
                p.invoke("handleValidateJWT");
                assertTrue(((javafx.scene.Node) p.control("jwtExplanationBox")).isVisible());
                var blocks = JoseJwtCoordinator.layers(p.area("jwtExplanationArea").getText());
                assertEquals(14, blocks.size(), blocks::toString);
                assertEquals(new ReportText.Row("2. Signature and key", "Pass", ReportText.Tone.GOOD), blocks.get(2));
                assertEquals(new ReportText.Row("4. Audience", "Fail", ReportText.Tone.BAD), blocks.get(6));
                assertInstanceOf(ReportText.Note.class, blocks.get(7));
            } catch (Exception e) { throw new RuntimeException(e); }
        });
    }

    @Test void validScenarioIsAcceptedAndKidMissingStillExplains() throws Exception {
        UiTestLifecycleExtension.onFx(() -> {
            try (var p = new JoseCharacterizationSupport()) {
                p.language(LanguagePreference.EN);
                p.combo("jwtScenarioCombo").setValue("validIdToken");
                p.invoke("handleLoadJwtScenario");
                p.invoke("handleValidateJWT");
                assertTrue(p.label("jwtStatusLabel").getStyle().contains("-cc-success"));
                assertTrue(p.label("jwtVerdictLabel").getStyle().contains("-cc-success"));
                assertEquals("ACCEPTED", detail(p, "Verdict"));
                p.combo("jwtScenarioCombo").setValue("kidMissing");
                p.invoke("handleLoadJwtScenario");
                p.invoke("handleValidateJWT");
                assertTrue(p.label("jwtStatusLabel").getStyle().contains("-cc-danger"));
                assertTrue(p.area("jwtExplanationArea").getText().contains("Signature and key [FAIL]"));
            } catch (Exception e) { throw new RuntimeException(e); }
        });
    }
}
