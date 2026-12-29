package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.IcsfMessages;
import com.cryptocarver.crypto.icsf.Tr31Usage;
import com.cryptocarver.service.I18nService;
import javafx.scene.control.ComboBox;

/**
 * One entry of a "which TR-31 usage" list: a usage, or the one that chooses none.
 *
 * @param usage     {@code null} when none is chosen
 * @param otherwise key of what the list says then
 */
record IcsfTr31Choice(Tr31Usage usage, String otherwise) {

    /** To filter a batch: whatever the usage. */
    static final IcsfTr31Choice ANY = new IcsfTr31Choice(null, "icsf.batch.tr31Any");
    /** To ask about a token: nothing to ask. */
    static final IcsfTr31Choice NONE = new IcsfTr31Choice(null, "icsf.token.tr31None");

    IcsfTr31Choice(Tr31Usage usage) { this(usage, ""); }

    /** Fills the list, which starts at the entry without a usage, in the language of the moment. */
    static void setUp(ComboBox<IcsfTr31Choice> combo, IcsfTr31Choice first) {
        combo.getItems().add(first);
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
        combo.setValue(first);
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
        return IcsfMessages.resolve(com.cryptocarver.crypto.icsf.IcsfText.of(otherwise),
                I18nService.getInstance().getLocale());
    }
}
