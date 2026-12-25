package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.HistoryManager;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Accordion;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TitledPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The generic tools as pages, with results that follow the typing. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class GenericPagesUITest {
    @TempDir
    Path temporaryDirectory;

    private ModernMainController controller;
    private Parent root;

    @BeforeAll
    static void startFx() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(() -> { Platform.setImplicitExit(false); latch.countDown(); });
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        assertTrue(latch.await(15, TimeUnit.SECONDS));
    }

    @BeforeEach
    void openShellInSpanish() throws Exception {
        AppSettings.setInstanceForTesting(new AppSettings(temporaryDirectory.resolve("settings.json")));
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.ES);
            FXMLLoader loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            root = loader.load();
            controller = loader.getController();
            Scene scene = new Scene(root, 1500, 900);
            scene.getStylesheets().addAll(getClass().getResource("/css/styles.css").toExternalForm(),
                    getClass().getResource("/css/theme-dark.css").toExternalForm());
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();
        });
        fx(() -> { });
    }

    @AfterEach
    void restoreSettings() throws Exception {
        fx(() -> I18nService.getInstance().setPreference(LanguagePreference.EN));
        AppSettings.resetInstanceForTesting();
    }

    @Test
    void aModuleShowsOneOperationAtATimeFromItsTop() throws Exception {
        open("Hashing");
        assertOnlyPage("Hashing", "#hashInputArea");
        open("Manual Conversion");
        assertOnlyPage("Manual Conversion", "#manualInputArea");
        open("Check Digits");
        assertOnlyPage("Check Digits", "#checkDigitInput");
        open("Hashing");
        assertOnlyPage("Hashing", "#hashInputArea");
    }

    @Test
    void aPageCannotBeFoldedAway() throws Exception {
        open("Hashing");
        fx(() -> module().setExpandedPane(null));
        fx(() -> { });
        assertOnlyPage("Hashing", "#hashInputArea");
    }

    @Test
    void theHashFollowsTheTypingWithoutEnteringTheHistory() throws Exception {
        open("Hashing");
        int before = new HistoryManager().getHistoryItems().size();
        fx(() -> area("hashInputArea").setText("abc"));
        settle();
        fx(() -> {
            assertEquals("BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD",
                    area("hashOutputArea").getText());
            assertEquals("3 bytes", label("hashInputInfoLabel").getText());
            combo("hashAlgorithmCombo").setValue("MD5");
        });
        settle();
        fx(() -> {
            assertEquals("900150983CD24FB0D6963F7D28E17F72", area("hashOutputArea").getText());
            area("hashInputArea").clear();
        });
        settle();
        fx(() -> assertEquals("", area("hashOutputArea").getText()));
        assertEquals(before, new HistoryManager().getHistoryItems().size());
    }

    @Test
    void aHalfTypedValueExplainsItselfNextToTheField() throws Exception {
        open("Hashing");
        fx(() -> {
            combo("inputFormatCombo").setValue("Hexadecimal");
            area("hashInputArea").setText("616");
        });
        settle();
        fx(() -> {
            assertEquals("Todavía no es válido como Hexadecimal", label("hashInputInfoLabel").getText());
            assertEquals("", area("hashOutputArea").getText());
            assertFalse(root.lookup("#errorBanner").isVisible(), "typing must not raise the error banner");
            area("hashInputArea").setText("6162");
        });
        settle();
        fx(() -> assertEquals("2 bytes", label("hashInputInfoLabel").getText()));
    }

    @Test
    void theButtonHasTheLastWordOverAPendingPreview() throws Exception {
        open("Hashing");
        fx(() -> area("hashInputArea").setText("abc"));
        settle();
        fx(() -> {
            area("hashInputArea").clear();
            ((Button) root.lookup("#help_handleCalculateHash")).fire();
        });
        settle();
        // The hash of nothing is a valid result, and the button is how it is asked for.
        fx(() -> assertEquals("E3B0C44298FC1C149AFBF4C8996FB92427AE41E4649B934CA495991B7852B855",
                area("hashOutputArea").getText()));
    }

    @Test
    void theConversionFollowsTheTypingAndTheFormats() throws Exception {
        open("Manual Conversion");
        fx(() -> {
            combo("manualInputFormatCombo").setValue("Text (UTF-8)");
            combo("manualOutputFormatCombo").setValue("Hexadecimal");
            area("manualInputArea").setText("ñ");
        });
        settle();
        fx(() -> {
            assertEquals("C3B1", area("manualOutputArea").getText());
            assertEquals("2 bytes", label("manualInputInfoLabel").getText());
            combo("manualOutputFormatCombo").setValue("Base64");
        });
        settle();
        fx(() -> {
            assertEquals("w7E=", area("manualOutputArea").getText());
            combo("manualOutputFormatCombo").setValue("BCD");
        });
        settle();
        fx(() -> {
            assertEquals("", area("manualOutputArea").getText());
            assertTrue(label("manualInputInfoLabel").getText().startsWith("2 bytes · "), "an empty result says why");
        });
    }

    @Test
    void theInspectorHelpShowsNoMarkup() throws Exception {
        open("Hashing");
        fx(() -> {
            List<String> texts = texts(root.lookup("#contextualHelpContent"));
            assertTrue(texts.stream().anyMatch(text -> text.contains("La huella se calcula sobre los bytes")), texts::toString);
            assertFalse(texts.stream().anyMatch(text -> text.contains("**") || text.contains("`") || text.startsWith("#")),
                    texts::toString);
        });
    }

    private void assertOnlyPage(String name, String control) throws Exception {
        fx(() -> {
            root.applyCss();
            root.layout();
            Accordion module = module();
            List<TitledPane> shown = module.getPanes().stream().filter(Node::isVisible).toList();
            assertEquals(1, shown.size(), name);
            assertEquals(module.getExpandedPane(), shown.get(0), name);
            Node field = root.lookup(control);
            assertTrue(shown.get(0).lookupAll(control).contains(field), name + " must hold " + control);
            assertEquals(0, ((ScrollPane) root.lookup(".content-scroll-pane")).getVvalue(), 0.001, name + " must start at its top");
            double gap = shown.get(0).localToScene(shown.get(0).getBoundsInLocal()).getMinY()
                    - module.localToScene(module.getBoundsInLocal()).getMinY();
            assertTrue(gap < 12, name + " leaves " + gap + " px for headers nobody sees");
        });
    }

    private Accordion module() {
        return (Accordion) root.lookup("#genericContainer .module-accordion");
    }

    private TextArea area(String id) { return (TextArea) root.lookup("#" + id); }

    private Label label(String id) { return (Label) root.lookup("#" + id); }

    @SuppressWarnings("unchecked")
    private ComboBox<String> combo(String id) { return (ComboBox<String>) root.lookup("#" + id); }

    /** Longer than the pause after the last change. */
    private static void settle() throws Exception {
        Thread.sleep(400);
        fx(() -> { });
    }

    private void open(String operation) throws Exception {
        fx(() -> controller.navigateToModule(operation));
        for (int turn = 0; turn < 4; turn++) fx(() -> { });
    }

    private static List<String> texts(Node start) {
        List<String> texts = new ArrayList<>();
        walk(start, node -> {
            if (node instanceof Labeled labeled && labeled.getText() != null) texts.add(labeled.getText());
        });
        return texts;
    }

    private static void walk(Node node, java.util.function.Consumer<Node> visitor) {
        if (!node.isVisible()) return;
        visitor.accept(node);
        if (node instanceof Parent parent) for (Node child : parent.getChildrenUnmodifiable()) walk(child, visitor);
    }

    private interface Action { void run() throws Exception; }

    private static void fx(Action action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try { action.run(); } catch (Throwable error) { failure.set(error); } finally { done.countDown(); }
        });
        assertTrue(done.await(60, TimeUnit.SECONDS));
        if (failure.get() instanceof Error error) throw error;
        if (failure.get() instanceof Exception error) throw error;
    }
}
