package com.cryptocarver.crypto.icsf.diff;

import com.cryptocarver.crypto.icsf.ExportProfile;
import com.cryptocarver.crypto.icsf.IcsfMessages;
import com.cryptocarver.crypto.icsf.IcsfText;
import com.cryptocarver.crypto.icsf.InventoryColumn;
import com.cryptocarver.crypto.icsf.diff.InventoryDiff.DiffEntry;
import com.cryptocarver.crypto.icsf.diff.InventoryDiff.FieldChange;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The comparison as text and as CSV.
 *
 * <p>{@link ExportProfile#SHAREABLE_SUMMARY} carries aggregates only: counts per category,
 * changes per column, finding codes that appeared or went. No id, no field value, no free text.
 * It is not an anonymisation. {@link ExportProfile#LOCAL_DETAIL} adds the ids, what each
 * verdict was and became, and the warnings.</p>
 */
public final class IcsfInventoryDiffRenderer {

    private IcsfInventoryDiffRenderer() { }

    private static final int WIDTH = 78;
    private static final char SEPARATOR = ';';

    // =====================================================================
    // Text
    // =====================================================================
    public static String renderText(InventoryDiff diff, Locale locale, ExportProfile profile) {
        boolean local = profile == ExportProfile.LOCAL_DETAIL;
        String eol = System.lineSeparator();
        List<String> lines = new ArrayList<>();
        lines.add("=".repeat(WIDTH));
        lines.add("  " + m("icsf.diff.report.title", locale));
        lines.add("=".repeat(WIDTH));
        lines.add("");
        lines.add(m(local ? "icsf.diff.profile.local" : "icsf.diff.profile.shareable", locale));
        lines.add("");
        lines.addAll(wrap(m("icsf.diff.report.note", locale)));
        lines.add("");
        lines.add(IcsfMessages.resolve(IcsfText.of("icsf.diff.report.totals",
                diff.beforeTotal(), diff.afterTotal()), locale));
        lines.add("");

        lines.addAll(section("1.  " + m("icsf.diff.report.categories", locale)));
        for (DiffKind kind : DiffKind.values()) {
            lines.add(String.format(Locale.ROOT, "  %-40s %6d", kindLabel(kind, locale),
                    diff.count(kind)));
        }
        lines.add("");

        lines.addAll(section("2.  " + m("icsf.diff.report.byColumn", locale)));
        if (diff.changesByColumn().isEmpty()) lines.add("  (" + m("icsf.diff.report.none", locale) + ")");
        for (Map.Entry<InventoryColumn, Integer> change : diff.changesByColumn().entrySet()) {
            lines.add(String.format(Locale.ROOT, "  %-40s %6d", columnLabel(change.getKey(), locale),
                    change.getValue()));
        }
        lines.add("");

        lines.addAll(section("3.  " + m("icsf.diff.report.findings", locale)));
        lines.add("  " + m("icsf.diff.report.appeared", locale));
        counts(lines, diff.appearedFindings(), locale);
        lines.add("  " + m("icsf.diff.report.disappeared", locale));
        counts(lines, diff.disappearedFindings(), locale);
        lines.add("");

        lines.addAll(section("4.  " + m("icsf.diff.report.warnings", locale)));
        if (!local) {
            lines.add(String.format(Locale.ROOT, "  %-40s %6d", m("icsf.diff.report.warningCount", locale),
                    diff.warnings().size()));
        } else if (diff.warnings().isEmpty()) {
            lines.add("  (" + m("icsf.diff.report.none", locale) + ")");
        } else {
            for (IcsfText warning : diff.warnings()) {
                lines.add("  - " + IcsfMessages.resolve(warning, locale));
            }
        }
        lines.add("");

        if (local) {
            lines.addAll(section("5.  " + m("icsf.diff.report.detail", locale)));
            for (DiffKind kind : DiffKind.values()) {
                List<DiffEntry> entries = diff.of(kind);
                if (entries.isEmpty()) continue;
                lines.add("");
                lines.add("  ### " + kindLabel(kind, locale) + " (" + entries.size() + ")");
                for (DiffEntry entry : entries) detail(lines, entry, locale);
            }
            lines.add("");
        }
        return String.join(eol, lines);
    }

    private static void detail(List<String> lines, DiffEntry entry, Locale locale) {
        String id = entry.id().isEmpty() ? "(" + m("icsf.diff.report.noId", locale) + ")" : entry.id();
        String side = entry.kind() == DiffKind.AMBIGUOUS
                ? "  [" + m(entry.before() != null ? "icsf.diff.report.sideBefore"
                        : "icsf.diff.report.sideAfter", locale) + "]" : "";
        lines.add("    " + id + (entry.priority() ? "  [" + m("icsf.diff.report.priority", locale) + "]" : "")
                + side);
        for (FieldChange change : entry.changes()) {
            lines.add("        " + columnLabel(change.column(), locale) + ": " + change.before()
                    + " -> " + change.after());
        }
        for (IcsfText note : entry.notes()) {
            lines.add("        " + IcsfMessages.resolve(note, locale));
        }
    }

    private static void counts(List<String> lines, Map<String, Integer> counts, Locale locale) {
        if (counts.isEmpty()) lines.add("    (" + m("icsf.diff.report.none", locale) + ")");
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            lines.add(String.format(Locale.ROOT, "    %-40s %6d", entry.getKey(), entry.getValue()));
        }
    }

    // =====================================================================
    // CSV
    // =====================================================================
    /**
     * UTF-8 with a byte-order mark and {@code ;} as separator, like the batch CSV.
     * Codes and headers are canonical, so the file reads the same in either language.
     */
    public static byte[] toCsvBytes(InventoryDiff diff, ExportProfile profile) {
        StringBuilder out = new StringBuilder();
        if (profile == ExportProfile.LOCAL_DETAIL) {
            out.append(line(List.of("Kind", "Id", "Priority", "Column", "Before", "After", "Detail",
                    "Profile")));
            String name = ExportProfile.LOCAL_DETAIL.name();
            for (DiffEntry entry : diff.entries()) {
                String detail = notes(entry);
                if (entry.changes().isEmpty()) {
                    out.append(line(List.of(entry.kind().name(), entry.id(), flag(entry), "", "", "",
                            detail, name)));
                }
                for (FieldChange change : entry.changes()) {
                    out.append(line(List.of(entry.kind().name(), entry.id(), flag(entry),
                            change.column().name(), change.before(), change.after(), detail, name)));
                }
            }
            for (IcsfText warning : diff.warnings()) {
                out.append(line(List.of("WARNING", "", "", "", "", "",
                        IcsfMessages.resolve(warning, IcsfMessages.DEFAULT_LOCALE), name)));
            }
        } else {
            String name = ExportProfile.SHAREABLE_SUMMARY.name();
            out.append(line(List.of("Section", "Item", "Count", "Profile")));
            out.append(line(List.of("TOTAL", "BEFORE", String.valueOf(diff.beforeTotal()), name)));
            out.append(line(List.of("TOTAL", "AFTER", String.valueOf(diff.afterTotal()), name)));
            for (DiffKind kind : DiffKind.values()) {
                out.append(line(List.of("CATEGORY", kind.name(), String.valueOf(diff.count(kind)), name)));
            }
            for (Map.Entry<InventoryColumn, Integer> change : diff.changesByColumn().entrySet()) {
                out.append(line(List.of("COLUMN_CHANGES", change.getKey().name(),
                        String.valueOf(change.getValue()), name)));
            }
            for (Map.Entry<String, Integer> finding : diff.appearedFindings().entrySet()) {
                out.append(line(List.of("FINDING_APPEARED", finding.getKey(),
                        String.valueOf(finding.getValue()), name)));
            }
            for (Map.Entry<String, Integer> finding : diff.disappearedFindings().entrySet()) {
                out.append(line(List.of("FINDING_DISAPPEARED", finding.getKey(),
                        String.valueOf(finding.getValue()), name)));
            }
            out.append(line(List.of("WARNINGS", "", String.valueOf(diff.warnings().size()), name)));
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.writeBytes(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
        bytes.writeBytes(out.toString().getBytes(StandardCharsets.UTF_8));
        return bytes.toByteArray();
    }

    private static String flag(DiffEntry entry) {
        return entry.priority() ? "PRIORITY" : "";
    }

    private static String notes(DiffEntry entry) {
        List<String> pieces = new ArrayList<>();
        for (IcsfText note : entry.notes()) {
            pieces.add(IcsfMessages.resolve(note, IcsfMessages.DEFAULT_LOCALE));
        }
        return String.join(" ", pieces);
    }

    private static String line(List<String> cells) {
        StringBuilder line = new StringBuilder();
        for (int index = 0; index < cells.size(); index++) {
            if (index > 0) line.append(SEPARATOR);
            line.append(cell(cells.get(index)));
        }
        return line.append('\n').toString();
    }

    private static String cell(String value) {
        boolean quote = value.indexOf(SEPARATOR) >= 0 || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0;
        return quote ? '"' + value.replace("\"", "\"\"") + '"' : value;
    }

    // =====================================================================
    // Labels
    // =====================================================================
    /** The category as a word, in the given language. */
    public static String kindLabel(DiffKind kind, Locale locale) {
        return m("icsf.diff.kind." + kind.name(), locale);
    }

    private static String columnLabel(InventoryColumn column, Locale locale) {
        return IcsfMessages.resolve(IcsfText.of(column.headerKey()), locale);
    }

    private static String m(String key, Locale locale) {
        return IcsfMessages.resolve(IcsfText.of(key), locale);
    }

    private static List<String> section(String title) {
        return List.of("-".repeat(WIDTH), title, "-".repeat(WIDTH));
    }

    private static List<String> wrap(String text) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split("\\s+")) {
            if (line.length() > 0 && line.length() + 1 + word.length() > WIDTH - 2) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else {
                if (line.length() > 0) line.append(' ');
                line.append(word);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }
}
