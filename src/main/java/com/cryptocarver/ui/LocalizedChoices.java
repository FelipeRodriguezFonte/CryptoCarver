package com.cryptocarver.ui;

import com.cryptocarver.service.ReportWords;
import com.cryptocarver.service.UiText;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.util.StringConverter;

import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shows the options of a list in the user's language while its values stay in English for the code. */
final class LocalizedChoices {
    /**
     * The lists whose options are phrases. Lists of algorithms and formats read the same in every language, and
     * lists of keys or profiles hold names the user chose, which must be shown as they are.
     */
    static final Set<String> PHRASES = Set.of("fpeOperationCombo", "modOperationCombo", "cborViewCombo",
            "dukptSchemeCombo", "dukptTdesUsageCombo", "dukptAesUsageCombo", "dukptAesPinOperationCombo",
            "cvvTypeCombo", "arqcPaddingMethodCombo", "asn1TypeCombo", "asn1EncodeTypeCombo", "authMacTruncationCombo",
            "ebcdicDirectionCombo", "batchOperationCombo", "endianWordSizeCombo", "asn1EncodeInputFormatCombo",
            "crlRevokeReasonCombo", "certKeyTypeCombo", "certIssueProfileCombo", "fpeAlphabetPresetCombo",
            "fileInputFormatCombo", "fileOutputFormatCombo", "manualInputFormatCombo", "manualOutputFormatCombo",
            "storeTypeCombo", "keyStoreTypeCombo", "convertToCombo", "keyWrapModeCombo", "pinBlockFormatCombo",
            "pinBlockFormatDecodeCombo", "encPinBlockFormatCombo", "iso8583BitmapEncodingCombo", "wssEncryptKeyTransportCombo",
            "xmlSignTsaAuthTypeCombo", "xmlSignPackagingCombo", "tr31VersionCombo", "tr31UsageCombo", "tr31AlgorithmCombo",
            "tr31ModeCombo", "tr31ExportabilityCombo", "tr31OptionalBlockCombo", "pqcAlgorithmCombo", "randomFormatCombo",
            "keyLabNewSizeCombo");

    /** Those that also hold names the user chose: only what the program brought is translated. */
    static final Set<String> TEMPLATES = Set.of("signatureTemplateCombo", "certTemplateCombo", "hashTemplateCombo",
            "manualTemplateCombo", "jwtTemplateCombo", "cipherTemplateCombo");

    /** A code and what it stands for: "B0 - Base Derivation Key (BDK)". */
    private static final Pattern CODED = Pattern.compile("(\\w{1,3} - )(.+)");

    private LocalizedChoices() { }

    @SuppressWarnings("unchecked")
    static void installIn(Node module) {
        MainAction.visit(module, node -> {
            if (!(node instanceof ComboBox<?> combo) || combo.getId() == null) return;
            if (PHRASES.contains(combo.getId())) install((ComboBox<String>) combo);
            if (TEMPLATES.contains(combo.getId())) install((ComboBox<String>) combo, LocalizedChoices::template);
        });
    }

    static void install(ComboBox<String> combo) {
        if (combo == null) return;
        combo.setConverter(new StringConverter<>() {
            @Override
            public String toString(String value) {
                return words(value);
            }

            @Override
            public String fromString(String text) {
                return text;
            }
        });
    }

    static String words(String value) {
        if (value == null) return null;
        String found = UiText.localize(value);
        Matcher coded = CODED.matcher(value);
        return found.equals(value) && coded.matches() ? coded.group(1) + ReportWords.value("", coded.group(2)) : found;
    }

    private static String template(String name) {
        return UiText.keysByEnglishText().containsKey(name) ? UiText.localize(name) : name;
    }

    /** For a list that is only chosen from and whose options are not plain text. */
    static <T> void install(ComboBox<T> combo, Function<T, String> words) {
        if (combo == null) return;
        combo.setConverter(new StringConverter<>() {
            @Override
            public String toString(T value) { return value == null ? "" : words.apply(value); }

            @Override
            public T fromString(String text) { return combo.getValue(); }
        });
    }
}
