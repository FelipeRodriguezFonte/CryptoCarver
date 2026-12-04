package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.IcsfMessages;
import com.cryptocarver.crypto.icsf.IcsfText;
import com.cryptocarver.model.practice.Criterion;
import com.cryptocarver.model.practice.PracticeManifest;
import com.cryptocarver.model.practice.RubricCause;
import com.cryptocarver.model.practice.RubricReport;
import com.cryptocarver.model.practice.RubricVerdict;
import com.cryptocarver.service.I18nService;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Words for a rubric report, resolved against the current language at display time. */
final class PracticeRubricText {
    private PracticeRubricText() { }

    static String verdict(RubricVerdict verdict, Locale locale) {
        return IcsfMessages.resolve(IcsfText.of("practice.verdict." + verdict.name()), locale);
    }

    static String cause(RubricCause cause, Locale locale) {
        if (cause == null || cause == RubricCause.NONE || "none".equals(cause.code())) return "";
        return IcsfMessages.resolve(IcsfText.of(cause.bundleKey(), cause.args().toArray()), locale);
    }

    /** Header plus one line per criterion, for the review detail pane. */
    static String render(PracticeManifest manifest, RubricReport report, I18nService i18n) {
        Locale locale = i18n.getLocale();
        List<String> lines = new ArrayList<>();
        lines.add(i18n.text("practice.rubricHeader", report.manifestId(), report.rubricVersion()));
        lines.add(i18n.text("practice.rubricOverall", verdict(report.overall(), locale)));
        for (int index = 0; index < report.results().size(); index++) {
            RubricReport.CriterionResult result = report.results().get(index);
            String description = result.criterionId();
            for (Criterion criterion : manifest.criteria()) {
                if (criterion.id().equals(result.criterionId())) description = criterion.description().get(locale);
            }
            String why = cause(result.cause(), locale);
            lines.add(why.isEmpty()
                    ? i18n.text("practice.rubricLine", description, verdict(result.verdict(), locale))
                    : i18n.text("practice.rubricLineCause", description, verdict(result.verdict(), locale), why));
        }
        return String.join("\n", lines);
    }
}
