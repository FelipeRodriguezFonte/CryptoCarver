package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.BatchItem;
import com.cryptocarver.crypto.icsf.ExportProfile;
import com.cryptocarver.crypto.icsf.IcsfBatchReport;
import com.cryptocarver.model.HistoryCommand;
import com.cryptocarver.model.HistoryCommandPolicy;
import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.utils.HistoryRecordExporter;

import java.util.ArrayList;
import java.util.Locale;

/** Exports only this batch, without adding entries to the session history. */
final class IcsfBatchHistory {
    private IcsfBatchHistory() { }

    static String render(IcsfBatchReport report, ExportProfile profile, Locale locale) {
        var records = new ArrayList<HistoryCommand>();
        for (BatchItem item : report.analysed()) {
            var analysis = IcsfTokenPublication.build(item.entry().data(), report.origin(),
                    item.result(), "", item.entry().label(), locale);
            records.add(HistoryCommandPolicy.create(IcsfTokenPublication.OPERATION,
                    analysis.getDetails(), null, "HEX", "TEXT", null, ignored -> false));
        }
        return HistoryRecordExporter.toJson(records, profile == ExportProfile.LOCAL_DETAIL
                ? SecretVisibilityProfile.FULL_LAB : SecretVisibilityProfile.REDACTED);
    }
}
