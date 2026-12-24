package com.cryptocarver.service;

import com.cryptocarver.model.OperationFact.Kind;
import com.cryptocarver.model.OperationTexts;
import com.cryptocarver.service.SessionExport.Datum;

import java.util.List;

/** Some operations to be pasted in an issue or in a wiki. */
final class SessionMarkdown {
    private SessionMarkdown() { }

    static String write(SessionExport session) {
        StringBuilder report = new StringBuilder();
        for (SessionExport.Step step : session.steps()) {
            SessionExport.Run run = step.run();
            String operation = OperationTexts.record(run.operation());
            boolean named = run.title() != null && !run.title().isBlank() && !run.title().equals(run.operation());
            if (!report.isEmpty()) report.append('\n');
            report.append("## ").append(line(named ? run.title() : operation)).append("\n\n").append(run.time());
            if (named) report.append(" · ").append(line(operation));
            report.append("\n");
            List<Datum> settings = step.of(Kind.SETTING);
            if (!settings.isEmpty()) report.append('\n');
            for (Datum datum : settings) {
                report.append("- **").append(line(FactNames.shown(datum.fact().name()))).append(":** ")
                        .append(line(SessionHtml.choice(datum))).append('\n');
            }
            StringBuilder blocks = new StringBuilder();
            table(report, blocks, t("inputs"), step.of(Kind.INPUT));
            table(report, blocks, t("outputs"), step.of(Kind.OUTPUT));
            Datum told = step.report();
            if (told != null) block(blocks, t("report"), told.isHidden() ? t("reportHidden") : told.value());
            report.append(blocks);
        }
        return report.toString();
    }

    private static void table(StringBuilder report, StringBuilder blocks, String title, List<Datum> data) {
        if (data.isEmpty()) return;
        report.append("\n| ").append(title).append(" | ").append(t("value")).append(" | ").append(t("size")).append(" |\n|---|---|---|\n");
        for (Datum datum : data) {
            String name = FactNames.shown(datum.fact().name());
            // A PEM squeezed into a cell cannot be read, nor copied.
            boolean apart = !datum.isHidden() && datum.value().strip().indexOf('\n') >= 0;
            if (apart) block(blocks, name, datum.value());
            report.append("| ").append(line(name)).append(" | ")
                    .append(datum.isHidden() ? t("hidden") : apart ? t("below") : code(datum.value()))
                    .append(" | ").append(datum.bytes() == null ? "" : t(datum.bytes() == 1 ? "byte" : "bytes", datum.bytes().toString())).append(" |\n");
        }
    }

    private static void block(StringBuilder blocks, String name, String value) {
        String fence = value.contains("```") ? "~~~~" : "```";
        blocks.append("\n**").append(line(name)).append("**\n\n").append(fence).append("text\n").append(value.strip()).append('\n').append(fence).append('\n');
    }

    /** As code, a value is copied as it is and nothing in it is taken for Markdown. */
    private static String code(String value) {
        String text = value.strip().replace("|", "\\|");
        return text.indexOf('`') >= 0 ? line(value) : "`" + text + "`";
    }

    private static String line(String value) {
        return value.strip().replace("\\", "\\\\").replace("|", "\\|").replace("*", "\\*").replace("`", "\\`").replace("<", "&lt;").replaceAll("\\s*\\R\\s*", " ");
    }

    private static String t(String key, Object... values) { return I18nService.getInstance().text("sessionExport." + key, values); }
}
