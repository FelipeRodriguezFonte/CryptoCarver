package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import com.cryptocarver.model.ClipboardEntry;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

public class EditNoteTagsDialog {

    public static class Result {
        public final List<String> tags;
        public final String note;

        public Result(List<String> tags, String note) {
            this.tags = tags;
            this.note = note;
        }
    }

    public static Optional<Result> show(Window owner, ClipboardEntry entry) {
        Dialog<Result> dialog = new Dialog<>();
        dialog.setTitle(UiText.localize("Edit Tags & Note"));
        dialog.setHeaderText(UiText.localize("Annotate context for: " + ClipboardShelfController.name(entry)));
        if (owner != null) dialog.initOwner(owner);

        ButtonType saveButtonType = new ButtonType(com.cryptocarver.service.I18nService.getInstance().text("dialog.save"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveButtonType, ButtonType.CANCEL);

        TextField tagsField = new TextField();
        tagsField.setPromptText(UiText.localize("e.g. key, prod, v1 (comma separated, max 12)"));
        tagsField.setText(String.join(", ", entry.getTags()));

        Label tagsHintLabel = new Label(UiText.localize("Max 12 tags. Separate tags with commas."));
        tagsHintLabel.getStyleClass().add("helper-text");

        TextArea noteArea = new TextArea();
        noteArea.setPromptText(UiText.localize("Optional notes or laboratory context (max 1000 characters)..."));
        noteArea.setWrapText(true);
        noteArea.setPrefRowCount(5);
        noteArea.setText(entry.getNote());

        Label charCountLabel = new Label();
        charCountLabel.getStyleClass().add("helper-text");

        Runnable updateCharCount = () -> {
            int len = noteArea.getText() == null ? 0 : noteArea.getText().length();
            charCountLabel.setText(UiText.localize(len + " / 1000 chars"));
            charCountLabel.getStyleClass().remove("text-danger");
            if (len > 1000) charCountLabel.getStyleClass().add("text-danger");
        };
        updateCharCount.run();

        noteArea.textProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null && newVal.length() > 1000) {
                noteArea.setText(newVal.substring(0, 1000));
            }
            updateCharCount.run();
        });

        VBox content = new VBox(8,
                new Label(UiText.localize("Tags:")),
                tagsField,
                tagsHintLabel,
                new Label(UiText.localize("Note:")),
                noteArea,
                charCountLabel
        );
        content.setPadding(new Insets(10));
        content.setPrefWidth(450);

        dialog.getDialogPane().setContent(content);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == saveButtonType) {
                String rawTagsStr = tagsField.getText();
                List<String> rawTagsList = rawTagsStr == null || rawTagsStr.isBlank()
                        ? java.util.Collections.emptyList()
                        : Arrays.asList(rawTagsStr.split("[,;]+"));
                List<String> cleanTags = ClipboardEntry.sanitizeTags(rawTagsList);
                String cleanNote = ClipboardEntry.sanitizeNote(noteArea.getText());
                return new Result(cleanTags, cleanNote);
            }
            return null;
        });

        return dialog.showAndWait();
    }
}
