package com.cryptocarver.model.practice;

import java.util.Locale;

/** One checkable statement about the trail of a practice. */
public final class Criterion {
    private String id;
    private LocalizedText description;
    private String type;
    private String detail;
    private String expected;
    private boolean ignoreCase;
    private String outputForm;

    private Criterion() {
        // Gson constructor.
    }

    public String id() { return id; }
    public LocalizedText description() { return description; }
    /** Name of the public detail checked by DETAIL_* criteria. */
    public String detail() { return detail; }
    public String expected() { return expected == null ? "" : expected.trim(); }
    public boolean ignoreCase() { return ignoreCase; }

    /** Parsed type, or null when the manifest holds an unknown one (validation reports it). */
    public CriterionType type() {
        try { return CriterionType.valueOf(type == null ? "" : type); }
        catch (IllegalArgumentException unknown) { return null; }
    }

    /** TEXT unless the criterion asks for HEX. */
    public String outputForm() { return outputForm == null ? "TEXT" : outputForm.toUpperCase(Locale.ROOT); }

    /** Null when the criterion is well formed, otherwise why it is not. */
    String problem() {
        if (id == null || id.isBlank()) return "criterion without id";
        if (description == null || !description.complete()) return "criterion " + id + ": description needs es and en";
        CriterionType parsed = type();
        if (parsed == null) return "criterion " + id + ": unknown type " + type;
        if (parsed.needsDetail() && (detail == null || detail.isBlank())) return "criterion " + id + ": detail name is required";
        if (parsed.needsExpected() && (expected == null || expected.isBlank())) return "criterion " + id + ": expected is required";
        if (parsed == CriterionType.OUTPUT_EQUALS && !outputForm().equals("TEXT") && !outputForm().equals("HEX")) {
            return "criterion " + id + ": outputForm must be TEXT or HEX";
        }
        return null;
    }
}
