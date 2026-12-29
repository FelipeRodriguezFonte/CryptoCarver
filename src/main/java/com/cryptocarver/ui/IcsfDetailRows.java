package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.Diagnostic;
import com.cryptocarver.crypto.icsf.IcsfHex;
import com.cryptocarver.crypto.icsf.IcsfMessages;
import com.cryptocarver.crypto.icsf.IcsfProvenance;
import com.cryptocarver.crypto.icsf.IcsfSection;
import com.cryptocarver.crypto.icsf.IcsfText;
import com.cryptocarver.crypto.icsf.Origin;
import com.cryptocarver.crypto.icsf.ParseResult;
import com.cryptocarver.crypto.icsf.Tr31Export;
import com.cryptocarver.crypto.icsf.Tr31Usage;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Turns a {@link ParseResult} into the rows of the field-by-field detail.
 * Shared by the single-token pane and the batch token-detail tab so both read alike.
 *
 * <p>It says what {@link com.cryptocarver.crypto.icsf.IcsfTokenReport} writes, in the same order,
 * without the summary: both pages already have it in a table of its own.</p>
 */
final class IcsfDetailRows {
    private static final String TR31_SECTION = "icsf.section.tr31Export";

    private IcsfDetailRows() { }

    /** Every field of the token; none when it could not be read, and then the text says why. */
    static List<ReportText.Block> build(ParseResult result, Origin origin, byte[] token, Locale locale) {
        List<ReportText.Block> rows = new ArrayList<>();
        if (result == null || !result.isOk()) return rows;
        rows.add(field(m("icsf.report.provenance", locale), IcsfMessages.resolve(IcsfProvenance.label(origin, result.tokenFamily()), locale)));
        rows.add(field(m("icsf.report.tokenLength", locale),
                IcsfMessages.resolve(IcsfText.of("icsf.value.bytes", token.length), locale)));
        rows.add(new ReportText.Row(m("icsf.report.tokenHex", locale), IcsfHex.hex(token), ReportText.Tone.PLAIN));
        for (IcsfSection section : result.sections()) {
            rows.add(new ReportText.Heading(IcsfMessages.resolve(section.title(), locale)));
            if (TR31_SECTION.equals(section.title().key())) rows.addAll(tr31(result, locale));
            else add(section, rows, locale);
        }
        rows.add(new ReportText.Heading(sentence(m("icsf.report.provenanceSection", locale))));
        if (result.provenanceNotes().isEmpty()) rows.add(note(sentence(m("icsf.report.noNotes", locale)), ReportText.Tone.PLAIN));
        for (IcsfText text : result.provenanceNotes()) {
            rows.add(note(IcsfMessages.resolve(text, locale).strip(), ReportText.Tone.PLAIN));
        }
        rows.add(new ReportText.Heading(sentence(m("icsf.report.warnings", locale))));
        if (result.warnings().isEmpty()) rows.add(note(sentence(m("icsf.report.none", locale)), ReportText.Tone.PLAIN));
        for (Diagnostic warning : result.warnings()) {
            rows.add(note(IcsfMessages.resolve(warning.message(), locale), ReportText.Tone.WARNING));
        }
        return rows;
    }

    /** Whether the key can leave in a TR-31 block, and then each block it can leave in, or why it cannot. */
    static List<ReportText.Block> tr31(ParseResult result, Locale locale) {
        List<ReportText.Block> rows = new ArrayList<>();
        if (result == null || !result.isOk()) return rows;
        Tr31Export.Analysis export = result.tr31Export();
        if (export.routes().isEmpty()) {
            String key = export.verdict() == Tr31Export.Verdict.NOT_DETERMINABLE ? "icsf.token.tr31Unknown" : "icsf.token.tr31Cannot";
            rows.add(note(m(key, locale), ReportText.Tone.WARNING));
            rows.add(note(IcsfMessages.resolve(export.reason(), locale), ReportText.Tone.PLAIN));
            return rows;
        }
        rows.add(note(IcsfMessages.resolve(IcsfText.of("icsf.token.tr31Can", export.code().replace(" ", ", ")), locale),
                ReportText.Tone.GOOD));
        // What holds for every block is said once, before them.
        Set<Tr31Export.Note> shared = EnumSet.allOf(Tr31Export.Note.class);
        for (Tr31Export.Route route : export.routes()) shared.retainAll(route.notes());
        for (Tr31Export.Note note : shared) rows.add(note(IcsfMessages.resolve(note.text(), locale), ReportText.Tone.PLAIN));
        for (Tr31Usage usage : export.usages()) {
            rows.add(new ReportText.Heading(usage.code() + " - " + IcsfMessages.resolve(usage.description(), locale)));
            for (Tr31Export.Route route : export.routes(usage)) rows.add(block(export, route, shared, locale));
        }
        boolean aes = export.routes().stream().anyMatch(route -> route.versions().contains("D"));
        boolean des = export.routes().stream().anyMatch(route -> !route.versions().equals("D"));
        rows.add(new ReportText.Heading(m("icsf.tr31.common", locale)));
        rows.add(field(m("icsf.tr31.algorithm", locale), m("icsf.tr31.algorithm."
                + (export.algorithm() == Tr31Export.UNKNOWN ? "UNKNOWN" : export.algorithm()), locale)));
        rows.add(field(m("icsf.tr31.exportability", locale), m("icsf.tr31.exportability.values", locale)));
        rows.add(field(m("icsf.tr31.wrapping", locale), m("icsf.tr31.wrapping." + (aes && des ? "BOTH" : aes ? "AES" : "DES"), locale)));
        rows.add(field(m("icsf.tr31.unknown", locale), m("icsf.tr31.unknown.values", locale)));
        rows.add(new ReportText.Heading(m("icsf.tr31.field.others", locale)));
        rows.add(note(m("icsf.tr31.field.othersText", locale), ReportText.Tone.PLAIN));
        return rows;
    }

    private static ReportText.Call block(Tr31Export.Analysis export, Tr31Export.Route route,
                                         Set<Tr31Export.Note> shared, Locale locale) {
        String name = resolve(locale, "icsf.tr31.modeName", route.mode(), IcsfText.of("icsf.tr31.mode." + route.mode()));
        List<String> detail = new ArrayList<>();
        detail.add(resolve(locale, "icsf.tr31.control", "X'" + String.join("' + X'", route.accessControls()) + "'"));
        if (!route.otherVersions().isEmpty()) {
            detail.add(resolve(locale, "icsf.tr31.otherVersions", route.otherVersions().chars()
                    .mapToObj(version -> (char) version + " (" + Tr31Export.versionKeyword((char) version) + ")")
                    .collect(Collectors.joining(", "))));
        }
        route.notes().stream().filter(note -> !shared.contains(note)).sorted().forEach(note -> detail.add(IcsfMessages.resolve(note.text(), locale)));
        return new ReportText.Call(name, export.header(route), "rule_array", export.ruleArray(route), String.join("\n", detail));
    }

    private static void add(IcsfSection section, List<ReportText.Block> rows, Locale locale) {
        for (IcsfSection.Field field : section.fields()) {
            rows.add(new ReportText.Field(place(field), IcsfMessages.resolve(field.name(), locale), field.rawHex(),
                    meaning(field.rawHex(), IcsfMessages.resolve(field.value(), locale))));
        }
        for (IcsfSection.Flag flag : section.flags()) {
            rows.add(new ReportText.Bit(IcsfMessages.resolve(flag.name(), locale), flag.on(),
                    IcsfMessages.resolve(flag.detail(), locale)));
        }
    }

    /** "X'01' = internal", said beside the 01 itself, is "internal". */
    private static String meaning(String hex, String reading) {
        String same = "X'" + hex + "'";
        if (hex.isEmpty() || !reading.startsWith(same)) return reading;
        String rest = reading.substring(same.length());
        return rest.isEmpty() ? "" : rest.startsWith(" = ") ? rest.substring(3) : reading;
    }

    /** What is deduced from several bytes has no place of its own. */
    private static String place(IcsfSection.Field field) {
        if (field.length() == 0) return "";
        int last = field.offset() + field.length() - 1;
        return field.length() == 1 ? String.valueOf(last) : field.offset() + "-" + last;
    }

    private static ReportText.Field field(String name, String said) {
        return new ReportText.Field("", name, "", said);
    }

    private static ReportText.Note note(String text, ReportText.Tone tone) { return new ReportText.Note(text, tone); }

    private static String resolve(Locale locale, String key, Object... arguments) {
        return IcsfMessages.resolve(IcsfText.of(key, arguments), locale);
    }

    private static String m(String key, Locale locale) { return IcsfMessages.resolve(IcsfText.of(key), locale); }

    /** The headings of the text report are in capitals because it has no other way to stand out. */
    private static String sentence(String text) {
        return text.substring(0, 1).toUpperCase(Locale.ROOT) + text.substring(1).toLowerCase(Locale.ROOT);
    }
}
