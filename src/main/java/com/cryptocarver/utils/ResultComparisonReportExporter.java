package com.cryptocarver.utils;

import com.cryptocarver.model.ClipboardEntry;
import com.cryptocarver.model.OperationTexts;
import com.cryptocarver.model.ResultComparator;
import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.service.FactNames;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.UiText;
import com.google.gson.GsonBuilder;

import java.util.LinkedHashMap;
import java.util.Map;

public class ResultComparisonReportExporter {

    public static String toMarkdown(ClipboardEntry entry1, ClipboardEntry entry2, SecretVisibilityProfile profile) {
        ResultComparator.ComparisonDetails details = ResultComparator.compare(entry1, entry2, profile);

        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(t("title")).append("\n\n**").append(UiText.localize(details.status().getLabel())).append("** · ")
                .append(UiText.localize(details.summary())).append("\n\n");
        sb.append("| ").append(t("property")).append(" | ").append(t("item1")).append(" | ").append(t("item2")).append(" |\n|---|---|---|\n");
        row(sb, t("label"), FactNames.shown(entry1.getLabel()), FactNames.shown(entry2.getLabel()));
        row(sb, t("source"), OperationTexts.record(entry1.getSourceOperation()), OperationTexts.record(entry2.getSourceOperation()));
        row(sb, t("algorithm"), entry1.getAlgorithm(), entry2.getAlgorithm());
        row(sb, t("timestamp"), time(entry1), time(entry2));
        row(sb, t("formatSize"), formatAndSize(entry1), formatAndSize(entry2));
        row(sb, t("classification"), shown(entry1), shown(entry2));
        row(sb, t("sha256"), details.fingerprint1(), details.fingerprint2());
        row(sb, I18nService.getInstance().text("module.shelf.tags"), projectAnnotation(String.join(", ", entry1.getTags()), entry1, profile),
                projectAnnotation(String.join(", ", entry2.getTags()), entry2, profile));
        row(sb, t("note"), projectAnnotation(entry1.getNote(), entry1, profile), projectAnnotation(entry2.getNote(), entry2, profile));
        String difference = details.textualDiff() == null ? t("noDiff") : details.textualDiff();
        sb.append("\n**").append(t("diffDetails")).append("**\n\n```text\n");
        difference.lines().forEach(line -> sb.append(UiText.localize(line)).append('\n'));
        return sb.append("```\n").toString();
    }

    private static void row(StringBuilder sb, String name, String first, String second) {
        if (isBlank(first) && isBlank(second)) return;
        sb.append("| ").append(name).append(" | ").append(cell(first)).append(" | ").append(cell(second)).append(" |\n");
    }

    private static boolean isBlank(String value) { return value == null || value.isBlank(); }

    private static String cell(String value) { return isBlank(value) ? "—" : value.strip().replace("|", "\\|").replaceAll("\\s*\\R\\s*", " "); }

    private static String formatAndSize(ClipboardEntry entry) {
        return entry.getFormat() + (entry.getByteLength() == null ? "" : " · " + I18nService.getInstance().text(
                entry.getByteLength() == 1 ? "sessionExport.byte" : "sessionExport.bytes", String.valueOf(entry.getByteLength())));
    }

    private static String shown(ClipboardEntry entry) { return I18nService.getInstance().text("module.history.class." + entry.getClassification().name()); }

    /** When it was saved, as the rest of the application writes it. */
    public static String time(ClipboardEntry entry) {
        return entry.getCreatedAt().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    private static String t(String key) { return I18nService.getInstance().text("module.compare." + key); }

    private static String projectAnnotation(String value, ClipboardEntry entry, SecretVisibilityProfile profile) {
        boolean sensitive = entry.getClassification() == com.cryptocarver.model.OperationDetail.Classification.SECRET
                || entry.getClassification() == com.cryptocarver.model.OperationDetail.Classification.SENSITIVE;
        if (!sensitive || profile == SecretVisibilityProfile.FULL_LAB) return value;
        return profile == SecretVisibilityProfile.REDACTED ? "[REDACTED]" : "[MASKED]";
    }

    public static String toJson(ClipboardEntry entry1, ClipboardEntry entry2, SecretVisibilityProfile profile) {
        ResultComparator.ComparisonDetails details = ResultComparator.compare(entry1, entry2, profile);

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("reportType", "LaboratoryResultComparison");
        root.put("securityProfile", profile.name());
        root.put("status", details.status().name());
        root.put("summary", details.summary());
        root.put("matchPercentage", details.matchPercentage());
        root.put("firstDifferenceOffset", details.firstDifferenceOffset());

        root.put("item1", buildItemMap(entry1, details.fingerprint1(), profile));
        root.put("item2", buildItemMap(entry2, details.fingerprint2(), profile));

        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    private static Map<String, Object> buildItemMap(ClipboardEntry entry, String fingerprint,
                                                    SecretVisibilityProfile profile) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", entry.getId().toString());
        map.put("label", entry.getLabel());
        map.put("sourceOperation", entry.getSourceOperation());
        map.put("algorithm", entry.getAlgorithm());
        map.put("timestamp", entry.getCreatedAt().toString());
        map.put("format", entry.getFormat().name());
        map.put("classification", entry.getClassification().name());
        map.put("byteLength", entry.getByteLength());
        map.put("fingerprint", fingerprint);
        map.put("tags", projectAnnotation(String.join(", ", entry.getTags()), entry, profile));
        map.put("note", projectAnnotation(entry.getNote(), entry, profile));
        map.put("pinned", entry.isPinned());
        return map;
    }
}
