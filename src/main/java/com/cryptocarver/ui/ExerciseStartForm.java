package com.cryptocarver.ui;

import com.cryptocarver.model.practice.PracticeCatalog;
import com.cryptocarver.model.practice.PracticeManifest;
import com.cryptocarver.service.I18nService;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Body of the Start exercise session dialog: student, optional practice and exercise code.
 * Picking a practice fixes the code to {@code id@version} and shows the practice card;
 * "Free exercise" keeps the plain, editable code field.
 */
final class ExerciseStartForm extends VBox {
    /** One entry of the practice combo; a null practice is the free exercise. */
    record Choice(PracticeManifest practice) { }

    private final I18nService i18n;
    private final TextField student = new TextField();
    private final TextField exercise = new TextField();
    private final ComboBox<Choice> practiceCombo = new ComboBox<>();
    private final VBox card = new VBox(6);
    private final Label cardTitle = new Label();
    private final Label cardInstructions = new Label();
    private final Label cardOperation = new Label();
    private final Label cardTutorial = new Label();
    private final TextArea fixture = new TextArea();
    private final Label copied = new Label();
    private final Choice free = new Choice(null);

    ExerciseStartForm(I18nService i18n, PracticeCatalog catalog, String studentName) {
        super(10);
        this.i18n = i18n;
        student.setText(studentName == null ? "" : studentName);
        exercise.setPromptText(i18n.text("evidence.exercisePrompt"));
        practiceCombo.setId("practiceCombo");
        List<Choice> choices = new ArrayList<>();
        choices.add(free);
        catalog.practices().forEach(practice -> choices.add(new Choice(practice)));
        practiceCombo.getItems().setAll(choices);
        practiceCombo.setConverter(new StringConverter<>() {
            @Override public String toString(Choice choice) {
                if (choice == null || choice.practice() == null) return i18n.text("practice.free");
                return choice.practice().exerciseCode() + " - " + choice.practice().title().get(locale());
            }
            @Override public Choice fromString(String text) { return free; }
        });
        practiceCombo.setMaxWidth(Double.MAX_VALUE);
        practiceCombo.getSelectionModel().selectedItemProperty().addListener((observable, previous, choice) -> apply(choice));

        GridPane form = new GridPane(); form.setHgap(10); form.setVgap(10);
        form.add(new Label(i18n.text("evidence.student")), 0, 0); form.add(student, 1, 0);
        form.add(new Label(i18n.text("practice.label")), 0, 1); form.add(practiceCombo, 1, 1);
        form.add(new Label(i18n.text("evidence.exercise")), 0, 2); form.add(exercise, 1, 2);
        GridPane.setHgrow(student, Priority.ALWAYS); GridPane.setHgrow(practiceCombo, Priority.ALWAYS);
        GridPane.setHgrow(exercise, Priority.ALWAYS);

        cardTitle.setStyle("-fx-font-weight: bold;");
        cardInstructions.setWrapText(true);
        cardOperation.getStyleClass().add("helper-text");
        cardTutorial.getStyleClass().add("helper-text");
        fixture.setEditable(false); fixture.setWrapText(true); fixture.setPrefRowCount(4);
        Button copy = new Button(i18n.text("practice.copyFixture"));
        copy.setId("copyFixtureButton");
        copy.setOnAction(event -> copyFixture());
        copied.getStyleClass().add("helper-text");
        card.getChildren().addAll(cardTitle, cardInstructions, cardOperation, cardTutorial,
                new Label(i18n.text("practice.fixture")), fixture, new VBox(6, copy, copied));
        card.setVisible(false); card.setManaged(false);

        getChildren().addAll(form, card);
        List<PracticeCatalog.Problem> problems = catalog.problems();
        if (!problems.isEmpty()) {
            Label warning = new Label(i18n.text("practice.catalogProblems", problems.size()));
            warning.setWrapText(true); warning.getStyleClass().add("helper-text");
            getChildren().add(warning);
        }
        practiceCombo.getSelectionModel().select(free);
    }

    private Locale locale() { return i18n.getLocale(); }

    private void apply(Choice choice) {
        PracticeManifest practice = choice == null ? null : choice.practice();
        copied.setText("");
        if (practice == null) {
            exercise.setEditable(true);
            exercise.setText("");
            exercise.setPromptText(i18n.text("evidence.exercisePrompt"));
            card.setVisible(false); card.setManaged(false);
            return;
        }
        exercise.setText(practice.exerciseCode());
        exercise.setEditable(false);
        exercise.setPromptText(i18n.text("practice.exerciseLocked"));
        cardTitle.setText(practice.title().get(locale()));
        cardInstructions.setText(practice.instructions().get(locale()));
        cardOperation.setText(i18n.text("practice.operation", practice.operation()));
        cardTutorial.setText(practice.tutorial().isBlank() ? i18n.text("practice.noTutorial")
                : i18n.text("practice.tutorial", practice.tutorial()));
        fixture.setText(practice.fixture());
        card.setVisible(true); card.setManaged(true);
    }

    void copyFixture() {
        PracticeManifest practice = selectedPractice().orElse(null);
        if (practice == null) return;
        ClipboardContent content = new ClipboardContent();
        content.putString(practice.fixture());
        Clipboard.getSystemClipboard().setContent(content);
        copied.setText(i18n.text("practice.fixtureCopied"));
    }

    Optional<PracticeManifest> selectedPractice() {
        Choice choice = practiceCombo.getValue();
        return choice == null ? Optional.empty() : Optional.ofNullable(choice.practice());
    }

    TextField studentField() { return student; }
    TextField exerciseField() { return exercise; }
    ComboBox<Choice> practiceCombo() { return practiceCombo; }
    TextArea fixtureArea() { return fixture; }
    boolean cardVisible() { return card.isVisible(); }
}
