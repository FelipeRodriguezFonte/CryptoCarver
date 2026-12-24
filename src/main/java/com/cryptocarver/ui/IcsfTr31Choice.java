package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.IcsfMessages;
import com.cryptocarver.crypto.icsf.Tr31Usage;
import com.cryptocarver.service.I18nService;
import javafx.scene.control.ComboBox;

/**
 * One entry of a "which TR-31 usage" list: a usage, or any of them.
 *
 * @param usage {@code null} for "any usage"
 */
record IcsfTr31Choice(Tr31Usage usage) {

    static final IcsfTr31Choice ANY = new IcsfTr31Choice(null);

    /** Fills the list and writes it in the language of the moment. */
    static void setUp(ComboBox<IcsfTr31Choice> combo, boolean withAny) {
        if (withAny) combo.getItems().add(ANY);
        for (Tr31Usage usage : Tr31Usage.values()) combo.getItems().add(new IcsfTr31Choice(usage));
        combo.setVisibleRowCount(14);
        combo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(IcsfTr31Choice choice) {
                return choice == null ? "" : choice.label();
            }
            @Override public IcsfTr31Choice fromString(String value) {
                return null;
            }
        });
        if (withAny) combo.setValue(ANY);
    }

    /** Runs the converter again after the language changed. */
    static void refresh(ComboBox<IcsfTr31Choice> combo) {
        IcsfTr31Choice choice = combo.getValue();
        combo.setValue(null);
        combo.setValue(choice);
    }

    private String label() {
        if (usage != null) {
            return usage.code() + " · " + IcsfMessages.resolve(usage.description(),
                    I18nService.getInstance().getLocale());
        }
        return IcsfMessages.resolve(com.cryptocarver.crypto.icsf.IcsfText.of("icsf.batch.tr31Any"),
                I18nService.getInstance().getLocale());
    }
}
