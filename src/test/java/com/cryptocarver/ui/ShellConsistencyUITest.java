package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.MenuPlace;
import com.cryptocarver.model.OperationDescriptor;
import com.cryptocarver.model.OperationRegistry;
import com.cryptocarver.model.OperationTexts;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableView;
import javafx.scene.control.TextInputControl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** The same thing has the same name everywhere, and every field has one. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class ShellConsistencyUITest {
    @TempDir
    Path temporaryDirectory;
    private ModernMainController controller;
    private Parent root;

    @BeforeAll
    static void startFx() throws Exception {
        CompletableFuture<Void> started = new CompletableFuture<>();
        try {
            Platform.startup(() -> started.complete(null));
        } catch (IllegalStateException running) {
            started.complete(null);
        }
        Platform.setImplicitExit(false);
        started.get(20, TimeUnit.SECONDS);
    }

    @BeforeEach
    void open() throws Exception {
        AppSettings.setInstanceForTesting(new AppSettings(temporaryDirectory.resolve("settings.json")));
        onFx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.ES);
            var loader = UiTestFxml.loader("/fxml/main-view-modern.fxml");
            root = loader.load();
            controller = loader.getController();
            new Scene(root, 1280, 800);
            return null;
        });
    }

    @AfterEach
    void close() throws Exception {
        onFx(() -> {
            controller.shutdown();
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            return null;
        });
        AppSettings.resetInstanceForTesting();
    }

    @Test
    void thePathAboveThePageHasTheNamesOfTheMenu() throws Exception {
        I18nService texts = I18nService.getInstance();
        for (OperationDescriptor operation : OperationRegistry.getInstance().getAll()) {
            MenuPlace place = MenuPlace.of(operation);
            onFx(() -> {
                controller.navigateToModule(operation.getNavigationPath());
                assertEquals(texts.text(place.sectionKey()), this.<Button>find("breadcrumbSectionBtn").getText(), operation.getId());
                Button group = find("breadcrumbModuleBtn");
                if (place.groupKey() != null) assertEquals(texts.text(place.groupKey()), group.getText(), operation.getId());
                assertEquals(OperationTexts.title(operation).isBlank(), this.<Label>find("breadcrumbOperationLabel").getText().isBlank());
                return null;
            });
        }
    }

    @Test
    void everyFieldHasANameForAScreenReader() throws Exception {
        Set<String> nameless = onFx(() -> {
            Set<Node> labelled = new HashSet<>();
            MainAction.visit(root, node -> {
                if (node instanceof Label label && label.getLabelFor() != null) labelled.add(label.getLabelFor());
            });
            Set<String> found = new TreeSet<>();
            MainAction.visit(root, node -> {
                boolean field = node instanceof TextInputControl || node instanceof ComboBoxBase || node instanceof Spinner || node instanceof TableView;
                if (!field || node.getParent() instanceof ComboBoxBase || node.getParent() instanceof Spinner || labelled.contains(node)) return;
                if (node.getAccessibleText() == null || node.getAccessibleText().isBlank()) found.add(node.getClass().getSimpleName() + "#" + node.getId());
            });
            return found;
        });
        assertEquals(Set.of(), nameless);
    }

    @Test
    void openingThePageOfAsn1AgainDoesNotRepeatItsLists() throws Exception {
        onFx(() -> {
            for (int visit = 0; visit < 3; visit++) {
                controller.navigateToModule("Encode ASN.1");
                controller.navigateToModule("Parse Certificate");
            }
            ComboBox<?> types = find("asn1EncodeTypeCombo");
            assertNotNull(types);
            assertEquals(new HashSet<>(types.getItems()).size(), types.getItems().size());
            return null;
        });
    }

    /** A library that starts AWT on macOS leaves the JavaFX thread without one. */
    @Test
    void aPageOpensOnAThreadWithoutAClassLoader() throws Exception {
        onFx(() -> {
            ClassLoader before = Thread.currentThread().getContextClassLoader();
            Thread.currentThread().setContextClassLoader(null);
            try {
                assertNotNull(Fxml.loader("/fxml/asn1.fxml").load());
            } finally {
                Thread.currentThread().setContextClassLoader(before);
            }
            return null;
        });
    }

    @SuppressWarnings("unchecked")
    private <T extends Node> T find(String id) {
        Node[] found = new Node[1];
        MainAction.visit(root, node -> {
            if (id.equals(node.getId())) found[0] = node;
        });
        return (T) found[0];
    }

    private static <T> T onFx(Callable<T> action) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(action.call());
            } catch (Throwable error) {
                result.completeExceptionally(error);
            }
        });
        return result.get(120, TimeUnit.SECONDS);
    }
}
