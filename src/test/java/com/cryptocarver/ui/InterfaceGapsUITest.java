package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.OperationDescriptor;
import com.cryptocarver.model.OperationRegistry;
import com.cryptocarver.model.OperationTexts;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Accordion;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Text;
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

/** What a person sees on first start, in Spanish and in the dark theme. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class InterfaceGapsUITest {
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
    void firstStartOpensQuickStartInSpanish() throws Exception {
        fx(() -> {
            Node quickStart = root.lookup("#quickStartContainer");
            assertTrue(quickStart.isVisible(), "Quick Start must be the first screen");
            List<String> texts = texts(quickStart);
            assertTrue(texts.contains("Inicio rápido del laboratorio"), texts::toString);
            assertFalse(texts.contains("Start guided flow"), texts::toString);
        });
    }

    @Test
    void operationNamesHeaderAndInspectorAreInSpanish() throws Exception {
        open("Symmetric Ciphers");
        fx(() -> {
            OperationDescriptor cipher = OperationRegistry.getInstance().getById("op_sym_ciphers").orElseThrow();
            assertEquals("Cifrados simétricos", OperationTexts.title(cipher));
            List<String> texts = texts(root);
            assertTrue(texts.contains("Cifrados simétricos"), texts::toString);
            controller.handleToggleInspector();
            texts = texts(root);
            assertTrue(texts.contains("Para qué sirve:"), texts::toString);
            assertFalse(texts.contains("Purpose:"), texts::toString);
            // The identifiers kept in history and favourites do not change with the language.
            assertEquals("Symmetric Ciphers", cipher.getTitle());
        });
    }

    @Test
    void operationsThatHadNoEntryOfTheirOwnOpenTheirPane() throws Exception {
        for (String[] expected : new String[][] {
                {"UUID Generator", "UUID"}, {"CRL Management", "CRL"},
                {"PIN Utilities (Offset & PVV)", "PVV"}, {"KEM Educational Demo", "KEM"}}) {
            open(expected[0]);
            fx(() -> {
                List<String> open = expandedPanes();
                assertTrue(open.stream().anyMatch(title -> title.contains(expected[1])), expected[0] + " → " + open);
            });
        }
    }

    @Test
    void modulesOpenWithAPaneAlreadyExpanded() throws Exception {
        for (String operation : List.of("JWT (Signed)", "COSE Sign1", "PAdES PDF Signatures", "ASiC-S Containers")) {
            open(operation);
            fx(() -> assertFalse(expandedPanes().isEmpty(), operation + " opens fully collapsed"));
        }
    }

    @Test
    void errorBannerKeepsItsButtonsWholeInANarrowWindow() throws Exception {
        open("Symmetric Ciphers");
        fx(() -> {
            root.getScene().getWindow().setWidth(1000);
            controller.showError("Encryption Error", "Please enter data to encrypt");
        });
        fx(() -> {
            root.applyCss();
            root.layout();
            Node banner = root.lookup("#errorBannerGoToFieldBtn").getParent();
            int buttons = 0;
            for (Node child : ((Parent) banner).getChildrenUnmodifiable()) {
                if (!(child instanceof Button button) || !button.isVisible()) continue;
                buttons++;
                assertEquals(button.getText(), shownText(button), "truncated button");
            }
            assertTrue(buttons >= 2, "the banner has no visible buttons");
            assertTrue(texts(root).stream().anyMatch(text -> text.startsWith("Introduce los datos que cifrar.")),
                    () -> texts(root).toString());
        });
    }

    @Test
    void darkThemeCoversTheWindowFrame() throws Exception {
        fx(() -> {
            root.applyCss();
            for (Node node : List.of(root.lookupAll(".menu-bar").iterator().next(), root.lookup("#navigationRail") == null
                    ? root.lookupAll(".navigation-rail").iterator().next() : root.lookup("#navigationRail"))) {
                Color background = (Color) ((Region) node).getBackground().getFills()
                        .get(((Region) node).getBackground().getFills().size() - 1).getFill();
                assertTrue(background.getBrightness() < 0.35, node + " is light: " + background);
            }
        });
    }

    private void open(String operation) throws Exception {
        fx(() -> controller.navigateToModule(operation));
        for (int turn = 0; turn < 4; turn++) fx(() -> { });
    }

    private static String shownText(Labeled labeled) {
        return labeled.getChildrenUnmodifiable().stream().filter(Text.class::isInstance)
                .map(node -> ((Text) node).getText()).findFirst().orElse("");
    }

    private List<String> expandedPanes() {
        List<String> titles = new ArrayList<>();
        walk(root, node -> {
            if (node instanceof TitledPane pane && pane.isExpanded() && pane.getParent() instanceof Accordion) {
                titles.add(pane.getText());
            }
        });
        return titles;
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
