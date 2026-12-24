package com.cryptocarver.service;

import com.cryptocarver.model.OperationDetail.Classification;
import com.cryptocarver.model.OperationFact;
import com.cryptocarver.model.OperationFact.Kind;
import com.cryptocarver.model.OperationTexts;
import com.cryptocarver.model.SessionOperationStep;
import com.cryptocarver.service.SessionExport.Datum;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** The session to be read and printed: a page that needs nothing else to be seen. */
final class SessionHtml {
    private static final int SHORT = 64;

    private SessionHtml() { }

    static String write(SessionExport session) {
        StringBuilder page = new StringBuilder(16_384);
        String title = t("reportTitle");
        page.append("<!DOCTYPE html>\n<html lang=\"").append(I18nService.getInstance().getLocale().getLanguage()).append("\">\n<head>\n<meta charset=\"utf-8\">\n")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n<title>").append(text(title)).append("</title>\n<style>\n")
                .append(style()).append("</style>\n</head>\n<body>\n<main>\n<header>\n<h1>").append(text(title)).append("</h1>\n<p>")
                .append(text(t("summary", String.valueOf(session.steps().size()), session.exported()))).append("</p>\n");
        if (session.hasKeys()) page.append("<p class=\"notice\">").append(text(t("hasKeys"))).append("</p>\n");
        if (session.redacted()) page.append("<p class=\"notice\">").append(text(I18nService.getInstance().text("sessionTrail.redacted"))).append("</p>\n");
        else if (session.hidesSomething()) page.append("<p class=\"notice\">").append(text(t("hides"))).append("</p>\n");
        page.append("</header>\n");
        overview(page, session);
        for (SessionExport.Step step : session.steps()) step(page, step);
        integrity(page, session);
        page.append("</main>\n<script>\n").append(script()).append("</script>\n</body>\n</html>\n");
        return page.toString();
    }

    private static void overview(StringBuilder page, SessionExport session) {
        page.append("<nav>\n<table>\n<thead><tr><th scope=\"col\">").append(text(t("step"))).append("</th><th scope=\"col\">").append(text(t("operation")))
                .append("</th><th scope=\"col\">").append(text(t("result"))).append("</th></tr></thead>\n<tbody>\n");
        for (SessionExport.Step step : session.steps()) {
            Datum main = step.main();
            page.append("<tr><td>").append(step.number()).append("</td><td><a href=\"#").append(anchor(step.number())).append("\">")
                    .append(text(title(step.saved()))).append("</a>");
            if (!step.algorithm().isEmpty()) page.append(" <span class=\"quiet\">").append(text(step.algorithm())).append("</span>");
            page.append("</td><td>");
            if (main != null) page.append("<span class=\"quiet\">").append(text(FactNames.shown(main.fact().name()))).append("</span> ").append(abridged(main));
            page.append("</td></tr>\n");
        }
        page.append("</tbody>\n</table>\n</nav>\n");
    }

    private static void step(StringBuilder page, SessionExport.Step step) {
        SessionOperationStep saved = step.saved();
        page.append("<section id=\"").append(anchor(step.number())).append("\">\n<h2><span class=\"number\">").append(step.number()).append("</span> ")
                .append(text(title(saved))).append("</h2>\n<p class=\"quiet\">").append(text(about(saved))).append("</p>\n");
        List<Datum> settings = step.of(Kind.SETTING);
        if (!settings.isEmpty()) {
            page.append("<dl class=\"settings\">\n");
            for (Datum datum : settings) {
                page.append("<div><dt>").append(text(FactNames.shown(datum.fact().name()))).append("</dt><dd>").append(text(choice(datum))).append("</dd></div>\n");
            }
            page.append("</dl>\n");
        }
        table(page, step, Kind.INPUT, t("inputs"));
        table(page, step, Kind.OUTPUT, t("outputs"));
        Datum report = step.report();
        if (report != null) {
            page.append("<details><summary>").append(text(t("report"))).append("</summary>\n");
            page.append(report.isHidden() ? "<p class=\"hidden\">" + text(t("reportHidden")) + "</p>" : "<pre>" + text(report.value()) + "</pre>");
            page.append("</details>\n");
        }
        page.append("</section>\n");
    }

    private static void table(StringBuilder page, SessionExport.Step step, Kind kind, String title) {
        List<Datum> data = step.of(kind);
        if (data.isEmpty()) return;
        page.append("<table class=\"data\">\n<caption>").append(text(title)).append("</caption>\n<tbody>\n");
        for (Datum datum : data) {
            OperationFact fact = datum.fact();
            page.append("<tr id=\"").append(anchor(step.number())).append('-').append(attribute(fact.id())).append("\"");
            if (datum == step.main()) page.append(" class=\"main\"");
            page.append("><th scope=\"row\">").append(text(FactNames.shown(fact.name())));
            if (fact.classification() == Classification.SECRET) page.append(" <span class=\"secret\">").append(text(t("secret"))).append("</span>");
            page.append("</th><td>");
            if (datum.isHidden()) page.append("<span class=\"hidden\">").append(text(t("hidden"))).append("</span>");
            else page.append("<code>").append(text(datum.value())).append("</code>");
            if (datum.from() != null) {
                page.append("<a class=\"from\" href=\"#").append(anchor(datum.from().step())).append('-').append(attribute(datum.from().fact().id())).append("\">")
                        .append(text(t("from", String.valueOf(datum.from().step()), FactNames.shown(datum.from().fact().name())))).append("</a>");
            }
            page.append("</td><td class=\"size\">").append(text(size(fact))).append("</td><td class=\"copy\">");
            if (!datum.isHidden()) page.append("<button type=\"button\">").append(text(t("copy"))).append("</button>");
            page.append("</td></tr>\n");
        }
        page.append("</tbody>\n</table>\n");
    }

    /** At the end and apart: it proves that nothing has changed, and nobody reads it to know what was done. */
    private static void integrity(StringBuilder page, SessionExport session) {
        page.append("<section class=\"annex\">\n<h2>").append(text(t("integrity"))).append("</h2>\n<p>").append(text(t(session.intact() ? "intact" : "changed")))
                .append("</p>\n<table>\n<thead><tr><th scope=\"col\">").append(text(t("step"))).append("</th><th scope=\"col\">").append(text(t("hash")))
                .append("</th></tr></thead>\n<tbody>\n");
        for (SessionExport.Step step : session.steps()) {
            page.append("<tr><td>").append(step.number()).append("</td><td><code>").append(text(step.saved().getEntryHash())).append("</code></td></tr>\n");
        }
        page.append("</tbody>\n</table>\n<p class=\"quiet\">").append(text(t("session", session.id()))).append("</p>\n</section>\n");
    }

    // ---- Words -------------------------------------------------------------------------------

    /** The title that the user gave it, or the name of the operation when they left the one that was there. */
    private static String title(SessionOperationStep saved) {
        String operation = OperationTexts.record(saved.getOperation());
        return saved.getTitle() == null || saved.getTitle().isBlank() || saved.getTitle().equals(saved.getOperation()) ? operation : saved.getTitle();
    }

    private static String about(SessionOperationStep saved) {
        StringBuilder about = new StringBuilder(saved.getTimestamp());
        String operation = OperationTexts.record(saved.getOperation());
        if (!operation.equals(title(saved))) about.append(" · ").append(operation);
        if (!saved.getTags().isEmpty()) about.append(" · ").append(String.join(", ", saved.getTags()));
        return about.toString();
    }

    private static String choice(Datum datum) {
        if (datum.isHidden()) return t("hidden");
        return switch (datum.value()) {
            case "true" -> t("yes");
            case "false" -> t("no");
            default -> UiText.localize(datum.value());
        };
    }

    private static String size(OperationFact fact) {
        Integer bytes = fact.byteCount();
        String encoding = switch (fact.encoding()) {
            case HEX -> "hex";
            case BASE64 -> "Base64";
            case BASE64URL -> "Base64URL";
            case PEM -> "PEM";
            case JSON -> "JSON";
            default -> "";
        };
        String size = bytes == null ? "" : t(bytes == 1 ? "byte" : "bytes", bytes.toString());
        return size.isEmpty() || encoding.isEmpty() ? size + encoding : size + " · " + encoding;
    }

    private static String abridged(Datum datum) {
        if (datum.isHidden()) return "<span class=\"hidden\">" + text(t("hidden")) + "</span>";
        String line = datum.value().strip().replaceAll("\\s+", " ");
        return "<code>" + text(line.length() <= SHORT ? line : line.substring(0, 40) + "…" + line.substring(line.length() - 16)) + "</code>";
    }

    private static String anchor(int step) { return "s" + step; }

    private static String t(String key, Object... values) { return I18nService.getInstance().text("sessionExport." + key, values); }

    private static String text(String value) {
        return value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String attribute(String id) { return id.replaceAll("[^\\w-]", "_"); }

    private static String style() { return resource("session.css"); }

    private static String script() { return resource("session.js"); }

    private static String resource(String name) {
        try (InputStream file = SessionHtml.class.getResourceAsStream("/export/" + name)) {
            return new String(file.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }
}
