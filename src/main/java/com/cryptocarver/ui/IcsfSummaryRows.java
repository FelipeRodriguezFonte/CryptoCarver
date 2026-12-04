package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.Diagnostic;
import com.cryptocarver.crypto.icsf.IcsfMessages;
import com.cryptocarver.crypto.icsf.ParseResult;
import com.cryptocarver.crypto.icsf.SummaryKey;
import com.cryptocarver.crypto.icsf.SummaryValue;
import com.cryptocarver.service.I18nService;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Turns a {@link ParseResult} into the Field / Value / Detail rows of the summary card.
 * Shared by the single-token pane and the batch token-detail tab so both read alike.
 */
final class IcsfSummaryRows {
    private IcsfSummaryRows() { }

    static List<IcsfTokenController.SummaryRow> build(ParseResult result, Locale locale) {
        List<IcsfTokenController.SummaryRow> rows = new ArrayList<>();
        if (result == null) return rows;
        for (Map.Entry<SummaryKey, SummaryValue> entry : result.summary().entrySet()) {
            SummaryKey key = entry.getKey();
            SummaryValue value = entry.getValue();
            rows.add(new IcsfTokenController.SummaryRow(IcsfTextResolver.dimension(key),
                    IcsfTextResolver.value(key, value.code()),
                    IcsfMessages.resolve(value.detail(), locale)));
        }
        String warningLabel = warningLabel();
        for (Diagnostic warning : result.warnings()) {
            rows.add(new IcsfTokenController.SummaryRow(warningLabel, warning.code().name(),
                    IcsfMessages.resolve(warning.message(), locale)));
        }
        return rows;
    }

    private static String warningLabel() {
        try {
            I18nService i18n = I18nService.getInstance();
            if (i18n.getBundle() != null && i18n.getBundle().containsKey("icsf.token.warning")) {
                return i18n.text("icsf.token.warning");
            }
        } catch (RuntimeException ignored) {
            // No bundle yet (headless tests, early startup).
        }
        return "Warning";
    }
}
