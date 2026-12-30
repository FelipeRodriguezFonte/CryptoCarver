package com.cryptocarver.ui;

import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.UiText;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Insets;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Ties each field that has no name of its own to the label written before it, which is what a screen reader says. */
final class FieldLabels {
    /** Those whose label is of another field, or that have none on screen. */
    private static final Map<String, String> NAMES = Map.ofEntries(
            Map.entry("symmetricKeyField", "Manual key"),
            Map.entry("symHsmKeyCombo", "Key Lab key"),
            Map.entry("authMacKeyField", "Key"),
            Map.entry("macHsmKeyCombo", "Key of Key Lab or the token"),
            Map.entry("asymmetricInputFormatCombo", "Input format"),
            Map.entry("asymmetricOutputFormatCombo", "Output format"),
            Map.entry("dukptSchemeCombo", "DUKPT scheme"),
            Map.entry("dukptAesKeyTypeCombo", "AES key type"),
            Map.entry("ebcdicDirectionCombo", "EBCDIC conversion"),
            Map.entry("keyLabStatusFilterCombo", "Status of the key"),
            Map.entry("keyLabTable", "Keys"),
            Map.entry("keystoreTable", "Entries of the keystore"),
            Map.entry("pkcs11UnwrapTypeCombo", "Type of the recovered key"),
            Map.entry("atallaMeaningArea", "What the header says"),
            Map.entry("icsfBatchStatisticsTable", "Statistics"),
            Map.entry("icsfBatchDetailArea", "Token detail"),
            Map.entry("wssDecryptKeyStorePathField", "Keystore with the private key"),
            Map.entry("wssVerifyTrustStorePathField", "Truststore"),
            Map.entry("wssEncryptCertificatePathField", "Certificate of the recipient"));
    private static final String LANGUAGE = "cryptocarver.fieldNameLanguage";

    private FieldLabels() { }

    static void install(Node module) {
        MainAction.visit(module, node -> {
            if (node instanceof GridPane grid) startWithTheBox(grid);
        });
        Set<Node> named = new HashSet<>();
        MainAction.visit(module, node -> {
            if (node instanceof Label label && label.getLabelFor() != null) named.add(label.getLabelFor());
        });
        // Those to write in first: a value and its format share the label, and it is the name of the value.
        MainAction.visit(module, node -> {
            if (!(node instanceof ComboBoxBase)) name(node, named);
            if (node instanceof TabPane tabs) tabs.getTabs().stream().filter(tab -> isNameless(tab.getContent(), named))
                    .forEach(tab -> follow(tab.getContent(), tab.textProperty()));
        });
        MainAction.visit(module, node -> {
            if (node instanceof ComboBoxBase) name(node, named);
        });
    }

    /** The name of a field several lines high goes at its first line, not halfway down. */
    private static void startWithTheBox(GridPane grid) {
        for (Node node : grid.getChildren()) {
            if (!(node instanceof Label label) || GridPane.getValignment(label) != null || GridPane.getMargin(label) != null) continue;
            boolean beside = grid.getChildren().stream().anyMatch(other -> other != label && !(other instanceof Label)
                    && place(GridPane.getRowIndex(other)) == place(GridPane.getRowIndex(label))
                    && place(GridPane.getColumnIndex(other)) == place(GridPane.getColumnIndex(label)) + 1
                    && isTall(other));
            if (!beside) continue;
            GridPane.setValignment(label, VPos.TOP);
            GridPane.setMargin(label, new Insets(7, 0, 0, 0));
        }
    }

    private static int place(Integer index) { return index == null ? 0 : index; }

    private static boolean isTall(Node field) {
        return field instanceof TextArea || field instanceof VBox || field instanceof FlowPane
                || field instanceof HBox row && row.getChildren().stream().anyMatch(FieldLabels::isTall);
    }

    private static void name(Node field, Set<Node> named) {
        if (!isNameless(field, named)) return;
        if (field.getId() != null && NAMES.containsKey(field.getId())) {
            Runnable say = () -> field.setAccessibleText(UiText.localize(NAMES.get(field.getId())));
            // Held by the field because the service only keeps a weak reference.
            Consumer<Locale> language = locale -> say.run();
            field.getProperties().put(LANGUAGE, language);
            I18nService.getInstance().addLocaleChangeListener(language);
            say.run();
            return;
        }
        Label label = MissingInput.labelOf(field);
        if (label != null && label.getLabelFor() == null) {
            label.setLabelFor(field);
            named.add(field);
        } else if (label != null) {
            follow(field, label.textProperty());
        } else if (field instanceof TextInputControl text) {
            follow(field, text.promptTextProperty());
        } else if (field instanceof ComboBoxBase<?> list) {
            follow(field, list.promptTextProperty());
        }
    }

    /** In the language of the interface, also after it changes. */
    private static void follow(Node field, ObservableValue<String> name) {
        if (name.getValue() != null && !name.getValue().isBlank()) field.setAccessibleText(name.getValue());
        name.addListener((observable, before, text) -> field.setAccessibleText(text));
    }

    private static boolean isNameless(Node node, Set<Node> named) {
        return isField(node) && !named.contains(node) && (node.getAccessibleText() == null || node.getAccessibleText().isBlank());
    }

    private static boolean isField(Node node) {
        return node instanceof TextInputControl || node instanceof ComboBoxBase || node instanceof Spinner || node instanceof TableView;
    }
}
