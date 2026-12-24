package com.cryptocarver.service;

import com.cryptocarver.model.ClipboardEntry.Format;
import com.cryptocarver.model.OperationDetail.Classification;
import com.cryptocarver.model.OperationFact;
import com.cryptocarver.model.OperationTexts;
import com.cryptocarver.service.SessionExport.Datum;

import java.util.List;
import java.util.stream.Collectors;

/** The session for a spreadsheet: one datum in each row, with its step. */
final class SessionCsv {
    private static final List<String> COLUMNS = List.of("step", "time", "operation", "kind", "id", "name", "value", "encoding", "bytes", "secret",
            "from_step", "from_id");

    private SessionCsv() { }

    static String write(SessionExport session) {
        // Without the mark, Excel reads the accents wrong.
        StringBuilder csv = new StringBuilder("\uFEFF").append(row(COLUMNS));
        for (SessionExport.Step step : session.steps()) {
            for (Datum datum : step.data()) {
                // A report is many lines that repeat these same rows.
                if (datum.isReport()) continue;
                OperationFact fact = datum.fact();
                Integer bytes = fact.byteCount();
                csv.append(row(List.of(String.valueOf(step.number()), step.saved().getTimestamp(), OperationTexts.record(step.saved().getOperation()),
                        fact.kind().name().toLowerCase(java.util.Locale.ROOT), fact.id(), FactNames.shown(fact.name()),
                        datum.isHidden() ? I18nService.getInstance().text("sessionExport.hidden") : value(fact),
                        SessionExport.encoding(fact), bytes == null ? "" : bytes.toString(),
                        fact.classification() == Classification.SECRET ? "true" : "false",
                        datum.from() == null ? "" : String.valueOf(datum.from().step()), datum.from() == null ? "" : datum.from().fact().id())));
            }
        }
        return csv.toString();
    }

    private static String row(List<String> values) {
        return values.stream().map(value -> '"' + value.replace("\"", "\"\"") + '"').collect(Collectors.joining(",", "", "\r\n"));
    }

    /** A text that a spreadsheet would run as a formula is kept as text. Bytes are never touched: Base64 can begin with a plus. */
    private static String value(OperationFact fact) {
        String value = fact.value();
        boolean text = fact.encoding() != Format.HEX && fact.encoding() != Format.BASE64 && fact.encoding() != Format.BASE64URL && fact.encoding() != Format.PEM;
        return text && !value.isEmpty() && "=+-@".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
    }
}
