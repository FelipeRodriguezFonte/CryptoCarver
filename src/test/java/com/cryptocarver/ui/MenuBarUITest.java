package com.cryptocarver.ui;

import com.cryptocarver.crypto.PaymentProfileVerifier;
import com.cryptocarver.crypto.hsm.KeyExportability;
import com.cryptocarver.crypto.hsm.KeyFormat;
import com.cryptocarver.crypto.hsm.KeyMaterial;
import com.cryptocarver.crypto.hsm.KeyType;
import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.KeyboardShortcutEntry;
import com.cryptocarver.model.KeyboardShortcutRegistry;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.MenuPlace;
import com.cryptocarver.model.OperationRegistry;
import com.cryptocarver.model.OperationTexts;
import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.model.payments.PaymentProfile;
import com.cryptocarver.model.payments.PaymentProfileManager;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCombination;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The menu bar: what each menu has, when it can be chosen and what it does. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
@ExtendWith(UiTestLifecycleExtension.class)
class MenuBarUITest {
    @TempDir
    Path temporaryDirectory;

    private ModernMainController controller;
    private Parent root;
    private Stage stage;

    @BeforeAll
    static void startFx() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(() -> { Platform.setImplicitExit(false); started.countDown(); });
        } catch (IllegalStateException alreadyStarted) {
            started.countDown();
        }
        assertTrue(started.await(15, TimeUnit.SECONDS));
    }

    @BeforeEach
    void openShell() throws Exception {
        AppSettings settings = new AppSettings(temporaryDirectory.resolve("settings.json"));
        settings.setSecretVisibilityProfile(SecretVisibilityProfile.MASKED);
        AppSettings.setInstanceForTesting(settings);
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.ES);
            var loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            root = loader.load();
            controller = loader.getController();
            stage = new Stage();
            stage.setScene(new Scene(root, 1600, 900));
            stage.show();
        });
        settle();
    }

    @AfterEach
    void closeShell() throws Exception {
        fx(() -> {
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            controller.shutdown();
            stage.close();
        });
    }

    @Test
    void eachShortcutBelongsToOneEntryAndTheReferenceListsIt() throws Exception {
        for (LanguagePreference language : List.of(LanguagePreference.ES, LanguagePreference.EN)) {
            fx(() -> {
                I18nService.getInstance().setPreference(language);
                List<String> inMenus = entries().stream().map(MenuItem::getAccelerator).filter(java.util.Objects::nonNull)
                        .map(KeyCombination::getName).sorted().toList();
                List<String> listed = KeyboardShortcutRegistry.getShortcuts().stream().map(KeyboardShortcutEntry::getKeyCombination)
                        .map(keys -> KeyCombination.valueOf(keys).getName()).sorted().toList();
                assertEquals(listed, inMenus, language.name());
            });
        }
    }

    @Test
    void theSpanishMenusHaveNoEnglish() throws Exception {
        fx(() -> {
            List<String> spanish = texts();
            I18nService.getInstance().setPreference(LanguagePreference.EN);
            List<String> english = texts();
            assertEquals(english.size(), spanish.size());
            TreeSet<String> same = new TreeSet<>();
            for (int i = 0; i < english.size(); i++) if (english.get(i).equals(spanish.get(i))) same.add(english.get(i));
            // Proper names, standards and the languages, which are always written in their own.
            same.removeIf(text -> List.of("Inspector", "Shelf", "Español", "English").contains(text));
            same.removeIf(text -> OperationRegistry.getInstance().getAll().stream().anyMatch(operation -> OperationTexts.title(operation).equals(text)));
            same.removeIf(text -> text.matches("[A-Z0-9 ./:-]+|Wallet / eIDAS|Terminal|Dracula|Gruvbox|Latte|Nord|Tokyo Night"));
            assertEquals(java.util.Set.of(), same);
        });
    }

    @Test
    void theSavedVisibilityIsTheOneMarked() throws Exception {
        fx(() -> {
            assertTrue(this.<RadioMenuItem>field("visibilityMaskedMenuItem").isSelected());
            this.<MenuItem>field("visibilityRedactedMenuItem").fire();
            assertTrue(this.<RadioMenuItem>field("visibilityRedactedMenuItem").isSelected());
            assertEquals(SecretVisibilityProfile.REDACTED, AppSettings.getInstance().getSecretVisibilityProfile());
        });
    }

    @Test
    void everyOperationCanBeOpenedFromTheMenu() throws Exception {
        fx(() -> {
            List<String> listed = new ArrayList<>();
            collect(this.<Menu>field("goMenu"), listed);
            List<String> missing = OperationRegistry.getInstance().getAll().stream()
                    .filter(operation -> MenuPlace.of(operation) != null && !"op_hist_export".equals(operation.getId()))
                    .map(OperationTexts::title).filter(title -> !listed.contains(title)).toList();
            assertEquals(List.of(), missing);
            entry(this.<Menu>field("goMenu"), OperationTexts.title(OperationRegistry.getInstance().getById("op_gen_hash").orElseThrow())).fire();
        });
        settle();
        fx(() -> assertEquals(OperationTexts.title(OperationRegistry.getInstance().getById("op_gen_hash").orElseThrow()),
                this.<Label>node("breadcrumbOperationLabel").getText()));
    }

    /** With the menu closed nothing is dimmed, because that would also disable the shortcuts. */
    @Test
    void whatWouldDoNothingIsDimmedOnlyWhileTheMenuIsOpen() throws Exception {
        open("Hashing");
        fx(() -> {
            Menu operation = field("operationMenu");
            opened(operation, true);
            assertTrue(this.<MenuItem>field("copyOutputMenuItem").isDisable());
            assertTrue(this.<MenuItem>field("recordResultMenuItem").isDisable());
            assertFalse(this.<MenuItem>field("clearInputMenuItem").isDisable());
            assertFalse(this.<MenuItem>field("loadExampleMenuItem").isDisable());
            opened(operation, false);
            assertFalse(this.<MenuItem>field("copyOutputMenuItem").isDisable());

            this.<TextInputControl>node("hashInputArea").setText("hola");
            this.<MenuItem>field("runOperationMenuItem").fire();
            opened(operation, true);
            assertFalse(this.<MenuItem>field("copyOutputMenuItem").isDisable());
            assertFalse(this.<MenuItem>field("recordResultMenuItem").isDisable());
            opened(operation, false);
        });
    }

    @Test
    void thePanelsThatAreOpenHaveTheirMark() throws Exception {
        fx(() -> {
            CheckMenuItem operations = field("toggleSidePanelMenuItem");
            CheckMenuItem inspector = field("toggleInspectorMenuItem");
            CheckMenuItem shelf = field("clipboardShelfMenuItem");
            assertTrue(operations.isSelected());
            operations.fire();
            assertFalse(operations.isSelected());
            operations.fire();
            assertTrue(operations.isSelected());
            boolean before = inspector.isSelected();
            if (before) inspector.fire();
            assertFalse(inspector.isSelected());
            shelf.fire();
            assertTrue(shelf.isSelected());
            assertTrue(inspector.isSelected(), "The Shelf is one of the tabs of the inspector");
            shelf.fire();
            assertFalse(shelf.isSelected());
        });
    }

    /** It said the page had been cleared in the modules where it did nothing. */
    @Test
    void clearingThePageIsPressingItsOwnButton() throws Exception {
        for (String page : List.of("Hashing", "ASN.1 Decoder", "Parse Certificate", "CMS Inspector")) {
            open(page);
            fx(() -> {
                List<TextInputControl> fields = ShownNodes.matching(this.node("contentContainer"), TextInputControl.class::isInstance).stream()
                        .map(TextInputControl.class::cast)
                        .filter(input -> input.isEditable() && !input.isDisabled() && input.getText() != null && input.getText().isEmpty()
                                && input instanceof javafx.scene.control.TextArea).toList();
                assertFalse(fields.isEmpty(), page + " " + this.<Label>node("breadcrumbOperationLabel").getText());
                fields.get(0).setText("00");
                this.<MenuItem>field("clearInputMenuItem").fire();
                assertEquals("", fields.get(0).getText(), page);
            });
        }
    }

    @Test
    void theFontGoesBackToItsSize() throws Exception {
        open("Hashing");
        fx(() -> {
            Node field = node("hashInputArea");
            String normal = field.getStyle();
            controller.handleIncreaseFontSize();
            assertFalse(normal.equals(field.getStyle()));
            this.<MenuItem>field("zoomResetMenuItem").fire();
            assertEquals(normal, field.getStyle());
            controller.handleIncreaseFontSize();
            this.<MenuItem>field("resetViewMenuItem").fire();
            assertEquals(normal, field.getStyle());
        });
    }

    /** Its report was a dump in English of the maps of the profile. */
    @Test
    void aProfileSaysWhetherItGivesWhatItShould() throws Exception {
        fx(() -> {
            for (PaymentProfile profile : PaymentProfileManager.getAllProfiles()) {
                Node report = LaboratoryMenuCoordinator.report(profile, PaymentProfileVerifier.verify(profile));
                List<String> texts = ShownNodes.matching(report, Label.class::isInstance).stream().map(node -> ((Label) node).getText()).toList();
                boolean fails = profile.getExpectedResult() == PaymentProfile.ExpectedResult.FAILURE;
                assertEquals(fails ? "✓ Falla, como se esperaba" : "✓ Da el resultado esperado", texts.get(0), profile.getName());
                assertEquals(fails, texts.contains("Motivo"), profile.getName());
                assertTrue(texts.stream().noneMatch(text -> text.matches("[a-z]+[A-Z][A-Za-z]*") || text.contains(" too ") || text.contains("mismatch")),
                        texts.toString());
            }
        });
    }

    /** Deleting them removes the file too: it asks first and does not leave the table with keys that are gone. */
    @Test
    void theLabKeysAreAllDeleted() throws Exception {
        var lab = com.cryptocarver.crypto.hsm.SimulatedHsmProvider.getInstance();
        lab.resetForTest(temporaryDirectory.resolve("lab-keys.json"));
        fx(() -> {
            MenuItem delete = field("clearKeyCacheMenuItem");
            Menu laboratory = field("laboratoryMenu");
            opened(laboratory, true);
            assertTrue(delete.isDisable(), "There is nothing to delete");
            opened(laboratory, false);
            lab.importKey(new KeyMaterial("k1", "f1", KeyType.values()[0], "AES", 128, KeyFormat.values()[0], java.util.Set.of(),
                    KeyExportability.values()[0], new javax.crypto.spec.SecretKeySpec(new byte[16], "AES"), null));
            opened(laboratory, true);
            assertFalse(delete.isDisable());
            opened(laboratory, false);
            delete.fire();
            assertTrue(lab.listKeyIds(true).isEmpty());
            assertTrue(this.<Label>node("statusLabel").getText().contains("Claves del laboratorio borradas: 1"));
        });
    }

    /** In the menu bar of macOS there is no popup to reach the window from, and these entries did nothing. */
    @Test
    void editingActsOnTheFieldWithTheCursorWithoutAnOpenPopup() throws Exception {
        open("Hashing");
        fx(() -> {
            TextInputControl input = node("hashInputArea");
            input.requestFocus();
            input.setText("hola");
            input.deselect();
            Menu edit = field("editMenu");
            NativeTextEditMenuItem cut = editing(edit, NativeTextEditMenuItem.Operation.CUT);
            opened(edit, true);
            assertTrue(cut.isDisable(), "Nothing is selected");
            opened(edit, false);
            editing(edit, NativeTextEditMenuItem.Operation.SELECT_ALL).fire();
            assertEquals("hola", input.getSelectedText());
            opened(edit, true);
            assertFalse(cut.isDisable());
            opened(edit, false);
        });
    }

    private static NativeTextEditMenuItem editing(Menu menu, NativeTextEditMenuItem.Operation operation) {
        return menu.getItems().stream().filter(NativeTextEditMenuItem.class::isInstance).map(NativeTextEditMenuItem.class::cast)
                .filter(item -> item.getOperation() == operation).findFirst().orElseThrow();
    }

    private static void opened(Menu menu, boolean open) {
        Event.fireEvent(menu, new Event(open ? Menu.ON_SHOWING : Menu.ON_HIDDEN));
    }

    private static MenuItem entry(Menu menu, String text) {
        for (MenuItem item : menu.getItems()) {
            if (text.equals(item.getText()) && !(item instanceof Menu)) return item;
            MenuItem found = item instanceof Menu inner ? entry(inner, text) : null;
            if (found != null) return found;
        }
        return null;
    }

    private static void collect(Menu menu, List<String> texts) {
        for (MenuItem item : menu.getItems()) {
            if (item instanceof SeparatorMenuItem) continue;
            texts.add(item.getText());
            if (item instanceof Menu inner) collect(inner, texts);
        }
    }

    private List<String> texts() {
        List<String> texts = new ArrayList<>();
        for (Menu menu : bar().getMenus()) {
            texts.add(menu.getText());
            collect(menu, texts);
        }
        return texts;
    }

    private List<MenuItem> entries() {
        List<MenuItem> found = new ArrayList<>();
        bar().getMenus().forEach(menu -> addEntries(menu, found));
        return found;
    }

    private static void addEntries(Menu menu, List<MenuItem> found) {
        for (MenuItem item : menu.getItems()) {
            found.add(item);
            if (item instanceof Menu inner) addEntries(inner, found);
        }
    }

    private MenuBar bar() {
        try {
            return field("mainMenuBar");
        } catch (Exception failure) {
            throw new AssertionError(failure);
        }
    }

    private void open(String operation) throws Exception {
        fx(() -> controller.navigateTo(operation));
        settle();
    }

    @SuppressWarnings("unchecked")
    private <T extends Node> T node(String id) { return (T) root.lookup("#" + id); }

    @SuppressWarnings("unchecked")
    private <T> T field(String name) throws Exception {
        Field field = ModernMainController.class.getDeclaredField(name);
        field.setAccessible(true);
        return (T) field.get(controller);
    }

    /** Lets the work that the shell leaves for the next turns run, and draws the page. */
    private void settle() throws Exception {
        for (int i = 0; i < 4; i++) fx(() -> { root.applyCss(); root.layout(); });
        Thread.sleep(150);
        fx(() -> { root.applyCss(); root.layout(); });
    }

    private void fx(ThrowingRunnable action) throws Exception {
        UiTestLifecycleExtension.onFx(() -> {
            try {
                action.run();
            } catch (Exception failure) {
                throw new AssertionError(failure);
            }
        });
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
