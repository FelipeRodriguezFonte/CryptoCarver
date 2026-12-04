package com.cryptocarver.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cryptocarver.model.practice.PracticeCatalog;
import com.cryptocarver.model.practice.PracticeManifest;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.scene.input.Clipboard;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** The practice picker of the Start exercise session dialog. */
@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class ExerciseStartFormUITest {
    @BeforeAll static void start() {
        try { Platform.startup(() -> Platform.setImplicitExit(false)); }
        catch (IllegalStateException alreadyStarted) { Platform.setImplicitExit(false); }
    }

    @Test void pickingAPracticeFixesTheCodeAndShowsTheCardAndFreeRestoresTheField() throws Exception {
        UiTestLifecycleExtension.onFx(() -> {
            ExerciseStartForm form = new ExerciseStartForm(I18nService.getInstance(), PracticeCatalog.bundled(), "Ana");
            assertEquals("practiceCombo", form.practiceCombo().getId());
            assertEquals(3, form.practiceCombo().getItems().size(), "free exercise plus both pilots");
            assertTrue(form.exerciseField().isEditable());
            assertFalse(form.cardVisible());
            form.exerciseField().setText("LAB-7");

            PracticeManifest tr31 = PracticeCatalog.bundled().find("tr31-parse").orElseThrow();
            form.practiceCombo().getItems().stream().filter(c -> c.practice() == tr31).findFirst()
                    .ifPresent(form.practiceCombo().getSelectionModel()::select);
            assertEquals("tr31-parse@1", form.exerciseField().getText());
            assertFalse(form.exerciseField().isEditable());
            assertTrue(form.cardVisible());
            assertEquals(tr31.fixture(), form.fixtureArea().getText());
            assertFalse(form.fixtureArea().isEditable());
            assertEquals("Ana", form.studentField().getText());

            form.copyFixture();
            assertEquals(tr31.fixture(), Clipboard.getSystemClipboard().getString());

            form.practiceCombo().getSelectionModel().select(0);
            assertTrue(form.exerciseField().isEditable());
            assertEquals("", form.exerciseField().getText());
            assertFalse(form.cardVisible());
        });
    }
}
