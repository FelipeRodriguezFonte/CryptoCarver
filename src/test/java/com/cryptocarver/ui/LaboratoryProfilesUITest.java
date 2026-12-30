package com.cryptocarver.ui;

import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.payments.PaymentProfile;
import com.cryptocarver.model.payments.PaymentProfileManager;
import com.cryptocarver.service.I18nService;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.HBox;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** «Load data» of the Laboratory menu: it leaves ready the page where the profile gives what it should. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class LaboratoryProfilesUITest extends UiMinorFixesFixture {
    /** The page of the cryptograms starts from the session key that comes out of these. */
    private static final List<String> OF_THE_SESSION_KEY = List.of("imk", "pan", "panSeq", "atc", "transactionData");

    @ParameterizedTest @EnumSource(value = LanguagePreference.class, names = {"EN", "ES"})
    void everyProfileGivesWhatItShouldOnItsPage(LanguagePreference language) throws Exception {
        fx(() -> I18nService.getInstance().setPreference(language));
        List<String> wrong = new ArrayList<>();
        for (PaymentProfile profile : PaymentProfileManager.getAllProfiles()) {
            fx(() -> loadProfile(profile));
            fx(() -> {
                String problem = check(profile);
                if (problem != null) wrong.add(profile.getId() + ": " + problem);
            });
        }
        assertTrue(wrong.isEmpty(), String.join("\n", wrong));
    }

    private String check(PaymentProfile profile) throws Exception {
        List<TextInputControl> fields = fields();
        String written = fields.stream().map(TextInputControl::getText).collect(Collectors.joining("\n"));
        // What the one before gave is gone, and so is its warning.
        for (TextInputControl field : fields) {
            if (!field.isEditable() && !field.getText().isBlank()) return "it opens with a result: " + field.getText();
        }
        if (this.<HBox>field(shell, "errorBanner").isVisible()) return "it opens with a warning";
        for (var input : profile.getInputs().entrySet()) {
            if (!written.contains(input.getValue()) && !(profile.getType() == PaymentProfile.ProfileType.EMV
                    && OF_THE_SESSION_KEY.contains(input.getKey()))) return "without its " + input.getKey();
        }
        Matcher press = Pattern.compile("[«“](.+)[»”]").matcher(status().getText());
        if (!press.find()) return "it does not say what to press: " + status().getText();
        Button button = (Button) ShownNodes.first(content(), node -> node instanceof Button found && press.group(1).equals(found.getText()));
        if (button == null) return "there is no " + press.group(1);
        if (stage.getScene().getFocusOwner() != button) return "the focus is on " + stage.getScene().getFocusOwner();
        button.fire();
        String result = fields().stream().filter(field -> !field.isEditable()).map(TextInputControl::getText).collect(Collectors.joining("\n"));
        boolean warned = this.<HBox>field(shell, "errorBanner").isVisible();
        if (profile.getExpectedResult() == PaymentProfile.ExpectedResult.FAILURE) return warned ? null : "it does not fail: " + result;
        if (warned) return "it fails: " + status().getText();
        String expected = List.copyOf(profile.getOutputs().values()).get(profile.getOutputs().size() - 1);
        return result.toUpperCase().contains(expected.toUpperCase()) ? null : "it does not give " + expected + " but " + result;
    }

    /** Sometimes it stayed on a tab: it depended on whether the module was drawn before the focus was asked for. */
    @ParameterizedTest @ValueSource(strings = {"emv_pos_1", "tr31_pos_1", "pin_pos_1"})
    void theButtonTakesTheFocusBeforeTheModuleIsDrawn(String id) throws Exception {
        Node[] button = new Node[1];
        // All in the same event, so that nothing is drawn in between.
        fx(() -> {
            loadProfile(profile(id));
            button[0] = ShownNodes.first(content(), node -> node instanceof Button && node.getStyleClass().contains("primary-button"));
            LaboratoryMenuCoordinator.focus(content(), button[0]);
            assertEquals(button[0], stage.getScene().getFocusOwner());
        });
        fx(() -> assertEquals(button[0], stage.getScene().getFocusOwner()));
    }

    /** A TR-31 profile opened the page that generates keys. */
    @Test
    void everyKindOpensThePageThatHasItsData() throws Exception {
        for (var expected : List.of(List.of("tr31_pos_1", "TR-31"), List.of("dukpt_aes_pos_1", "DUKPT"), List.of("pin_pos_2", "Encrypted PIN Blocks"),
                List.of("emv_pos_1", "ARQC Generation"), List.of("emv_pos_2", "ARPC"), List.of("emv_neg_2", "Session Key Derivation"),
                List.of("sm_pos_2", "Secure Messaging"))) {
            fx(() -> loadProfile(profile(expected.get(0))));
            fx(() -> assertTrue(ShownNodes.first(content(), node -> node instanceof javafx.scene.control.TitledPane page
                    && page.getText().contains(expected.get(1))) != null, expected + " is not on screen"));
        }
    }

    /** What the optional blocks of one said was still there for the next. */
    @Test
    void nothingOfTheProfileBeforeIsLeft() throws Exception {
        fx(() -> loadProfile(profile("tr31_pos_3")));
        fx(() -> assertTrue(texts().contains("0100KS08ABCD"), texts()));
        fx(() -> loadProfile(profile("tr31_pos_1")));
        fx(() -> assertFalse(texts().contains("0100KS08ABCD"), texts()));
        fx(() -> loadProfile(profile("pin_pos_1")));
        fx(() -> loadProfile(profile("pin_pos_2")));
        fx(() -> assertFalse(texts().contains("4512345678901234"), texts()));
    }

    /** The result kept being compared with the key of the profile after its data were changed. */
    @Test
    void withOtherDataItIsNoLongerTheProfile() throws Exception {
        for (String id : List.of("dukpt_tdes_pos_1", "dukpt_aes_pos_1")) {
            PaymentProfile profile = profile(id);
            fx(() -> loadProfile(profile));
            fx(() -> {
                MainAction.find(content()).orElseThrow().fire();
                assertTrue(texts().contains(LaboratoryMenuCoordinator.nameOf(profile)), texts());
                TextInputControl ksn = fields().stream().filter(field -> "dukptKsnField".equals(field.getId())).findFirst().orElseThrow();
                ksn.setText(ksn.getText().substring(0, ksn.getLength() - 1) + "7");
                MainAction.find(content()).orElseThrow().fire();
                assertFalse(texts().contains(LaboratoryMenuCoordinator.nameOf(profile)), texts());
            });
        }
    }

    /** The key type stayed as the last person to use the page had left it. */
    @Test
    void theChoicesAreThoseOfTheProfileToo() throws Exception {
        fx(() -> loadProfile(profile("dukpt_aes_pos_1")));
        fx(() -> combo("dukptAesKeyTypeCombo").setValue("AES-256"));
        fx(() -> loadProfile(profile("dukpt_aes_pos_1")));
        fx(() -> assertEquals("AES-128", combo("dukptAesKeyTypeCombo").getValue()));
        fx(() -> loadProfile(profile("emv_pos_1")));
        fx(() -> combo("arqcPaddingMethodCombo").getSelectionModel().select(1));
        fx(() -> loadProfile(profile("emv_pos_1")));
        fx(() -> assertTrue(combo("arqcPaddingMethodCombo").getValue().startsWith("Method 1")));
    }

    @SuppressWarnings("unchecked")
    private ComboBox<String> combo(String id) throws Exception {
        return (ComboBox<String>) ShownNodes.first(content(), node -> id.equals(node.getId()));
    }

    private Node content() throws Exception { return field(shell, "contentContainer"); }

    private List<TextInputControl> fields() throws Exception {
        return ShownNodes.matching(content(), TextInputControl.class::isInstance).stream().map(TextInputControl.class::cast)
                .filter(field -> field.getText() != null).toList();
    }

    private String texts() throws Exception { return fields().stream().map(TextInputControl::getText).collect(Collectors.joining("\n")); }
}
