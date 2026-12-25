package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.ClipboardEntry;
import com.cryptocarver.model.ResultComparator;
import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.service.UiText;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.utils.ResultComparisonReportExporter;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class CompareResultsController {
    /** Held so the locale listener stays registered: I18nService keeps only a weak reference. */
    private java.util.function.Consumer<java.util.Locale> localeChangeListener;

    private final DialogService dialogService = new DialogService();

    @FXML private javafx.scene.layout.VBox compareResultsRoot;
    private ModuleI18n.Binding moduleI18n;

    @FXML private Label statusBadgeLabel;
    @FXML private Label summaryLabel;

    @FXML private Label item1HeaderLabel;
    @FXML private Label item2HeaderLabel;

    @FXML private Label item1Label;
    @FXML private Label item2Label;

    @FXML private Label item1Source;
    @FXML private Label item2Source;

    @FXML private Label item1Algorithm;
    @FXML private Label item2Algorithm;

    @FXML private Label item1Time;
    @FXML private Label item2Time;

    @FXML private Label item1FormatSize;
    @FXML private Label item2FormatSize;

    @FXML private Label item1Class;
    @FXML private Label item2Class;

    @FXML private Label item1Hash;
    @FXML private Label item2Hash;

    @FXML private TextArea diffDetailsArea;

    private ClipboardEntry entry1;
    private ClipboardEntry entry2;
    private SecretVisibilityProfile profile;

    private String t(String key, Object... args) {
        return I18nService.getInstance().text(key, args);
    }

    @FXML
    public void initialize() {
        moduleI18n = ModuleI18n.bind(compareResultsRoot, ModuleTextCatalog.compareResults());
        localeChangeListener = locale -> refresh();
        I18nService.getInstance().addLocaleChangeListener(localeChangeListener);
    }

    public void setEntries(ClipboardEntry entry1, ClipboardEntry entry2) {
        this.entry1 = entry1;
        this.entry2 = entry2;
        this.profile = AppSettings.getInstance().getSecretVisibilityProfile();
        refresh();
    }

    private void refresh() {
        if (entry1 == null || entry2 == null) {
            statusBadgeLabel.setText(t("module.compare.empty"));
            summaryLabel.setText(t("module.compare.emptyHelp"));
            diffDetailsArea.clear();
            return;
        }

        ResultComparator.ComparisonDetails details = ResultComparator.compare(entry1, entry2, profile);

        statusBadgeLabel.setText(UiText.localize(details.status().getLabel()));
        statusBadgeLabel.getStyleClass().removeAll("passed", "failed");
        if (details.status() == ResultComparator.Status.EQUAL) statusBadgeLabel.getStyleClass().add("passed");
        else if (details.status() == ResultComparator.Status.DIFFERENT) statusBadgeLabel.getStyleClass().add("failed");

        summaryLabel.setText(UiText.localize(details.summary()));

        item1HeaderLabel.setText(t("module.compare.itemHeader", t("module.compare.item1"), ClipboardShelfController.name(entry1)));
        item2HeaderLabel.setText(t("module.compare.itemHeader", t("module.compare.item2"), ClipboardShelfController.name(entry2)));

        item1Label.setText(ClipboardShelfController.name(entry1));
        item2Label.setText(ClipboardShelfController.name(entry2));

        item1Source.setText(entry1.getSourceOperation() != null ? com.cryptocarver.model.OperationTexts.record(entry1.getSourceOperation()) : "—");
        item2Source.setText(entry2.getSourceOperation() != null ? com.cryptocarver.model.OperationTexts.record(entry2.getSourceOperation()) : "—");

        item1Algorithm.setText(entry1.getAlgorithm() != null ? entry1.getAlgorithm() : "—");
        item2Algorithm.setText(entry2.getAlgorithm() != null ? entry2.getAlgorithm() : "—");

        item1Time.setText(ResultComparisonReportExporter.time(entry1));
        item2Time.setText(ResultComparisonReportExporter.time(entry2));

        item1FormatSize.setText(entry1.getFormat() + " · " + (entry1.getByteLength() != null ? entry1.getByteLength() + " bytes" : "—"));
        item2FormatSize.setText(entry2.getFormat() + " · " + (entry2.getByteLength() != null ? entry2.getByteLength() + " bytes" : "—"));

        item1Class.setText(t("module.history.class." + entry1.getClassification().name()));
        item2Class.setText(t("module.history.class." + entry2.getClassification().name()));

        item1Hash.setText(details.fingerprint1() != null ? details.fingerprint1() : "—");
        item2Hash.setText(details.fingerprint2() != null ? details.fingerprint2() : "—");

        String difference = details.textualDiff() != null ? details.textualDiff() : t("module.compare.noDiff");
        diffDetailsArea.setText(difference.lines().map(UiText::localize)
                .collect(java.util.stream.Collectors.joining("\n")));
    }

    public void clearComparison() {
        entry1 = null;
        entry2 = null;
        refresh();
    }

    @FXML
    private void handleExportReport() {
        if (entry1 == null || entry2 == null) return;

        FileChooser chooser = new FileChooser();
        chooser.setTitle(t("module.compare.exportTitle"));
        chooser.setInitialFileName("comparison-report.md");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(UiText.localize("Markdown (*.md)"), "*.md"),
                new FileChooser.ExtensionFilter(UiText.localize("JSON (*.json)"), "*.json")
        );

        Stage stage = (Stage) statusBadgeLabel.getScene().getWindow();
        File file = chooser.showSaveDialog(stage);
        if (file == null) return;

        try {
            String content;
            if (file.getName().endsWith(".json")) {
                content = ResultComparisonReportExporter.toJson(entry1, entry2, profile);
            } else {
                content = ResultComparisonReportExporter.toMarkdown(entry1, entry2, profile);
            }
            Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);

            dialogService.info(t("module.compare.exported"), t("module.compare.saved", file.getAbsolutePath()));
        } catch (Exception e) {
            dialogService.error(t("module.compare.exported"), t("module.compare.writeError", e.getMessage()));
        }
    }

    @FXML
    private void handleClose() {
        Stage stage = (Stage) statusBadgeLabel.getScene().getWindow();
        stage.close();
    }

    @FXML
    private void handleReset() {
        clearComparison();
    }
}
