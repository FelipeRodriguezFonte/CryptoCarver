package com.cryptocarver.crypto.icsf.diff;

import com.cryptocarver.crypto.icsf.IcsfText;
import com.cryptocarver.crypto.icsf.InventoryColumn;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The result of comparing two inventory snapshots. Everything in it is a canonical code or an
 * {@link IcsfText}: the language is chosen only when it is shown.
 *
 * @param entries      sorted by (kind, id), so the order of the input rows does not matter
 * @param warnings     what the comparison could not decide, and what the snapshots dropped
 * @param beforeTotal  entries in the first snapshot
 * @param afterTotal   entries in the second snapshot
 */
public record InventoryDiff(List<DiffEntry> entries, List<IcsfText> warnings,
                            int beforeTotal, int afterTotal) {

    /** One verdict that differs. For FINDINGS the values are the sorted code lists. */
    public record FieldChange(InventoryColumn column, String before, String after) { }

    /**
     * One line of the result.
     *
     * @param before          the entry on the first side, or {@code null}
     * @param after           the entry on the second side, or {@code null}
     * @param changes         the verdicts that differ; only for {@link DiffKind#CHANGED}
     * @param addedFindings   finding codes present only after
     * @param removedFindings finding codes present only before
     * @param priority        a change worth looking at first: algorithm, key type, exportability,
     *                        or a finding code that appeared or disappeared
     * @param notes           why it could not be matched, for AMBIGUOUS and UNREADABLE
     */
    public record DiffEntry(DiffKind kind, String id, IcsfInventorySnapshot.Entry before,
                            IcsfInventorySnapshot.Entry after, List<FieldChange> changes,
                            List<String> addedFindings, List<String> removedFindings,
                            boolean priority, List<IcsfText> notes) {
        public DiffEntry {
            changes = List.copyOf(changes);
            addedFindings = List.copyOf(addedFindings);
            removedFindings = List.copyOf(removedFindings);
            notes = List.copyOf(notes);
        }
    }

    public InventoryDiff {
        entries = List.copyOf(entries);
        warnings = List.copyOf(warnings);
    }

    /** Entries per category; every category is present, with zero when empty. */
    public Map<DiffKind, Integer> counts() {
        Map<DiffKind, Integer> counts = new EnumMap<>(DiffKind.class);
        for (DiffKind kind : DiffKind.values()) counts.put(kind, 0);
        for (DiffEntry entry : entries) counts.merge(entry.kind(), 1, Integer::sum);
        return Collections.unmodifiableMap(counts);
    }

    public int count(DiffKind kind) {
        return counts().get(kind);
    }

    /** How many CHANGED entries differ in each column. Only columns with a change appear. */
    public Map<InventoryColumn, Integer> changesByColumn() {
        Map<InventoryColumn, Integer> counts = new EnumMap<>(InventoryColumn.class);
        for (DiffEntry entry : entries) {
            for (FieldChange change : entry.changes()) counts.merge(change.column(), 1, Integer::sum);
        }
        return Collections.unmodifiableMap(counts);
    }

    /** Finding codes that appeared, with how many entries they appeared on. Sorted by code. */
    public Map<String, Integer> appearedFindings() {
        Map<String, Integer> counts = new TreeMap<>();
        for (DiffEntry entry : entries) {
            for (String code : entry.addedFindings()) counts.merge(code, 1, Integer::sum);
        }
        return Collections.unmodifiableMap(counts);
    }

    /** Finding codes that disappeared, with how many entries they disappeared from. */
    public Map<String, Integer> disappearedFindings() {
        Map<String, Integer> counts = new TreeMap<>();
        for (DiffEntry entry : entries) {
            for (String code : entry.removedFindings()) counts.merge(code, 1, Integer::sum);
        }
        return Collections.unmodifiableMap(counts);
    }

    /** The entries of one category, in result order. */
    public List<DiffEntry> of(DiffKind kind) {
        List<DiffEntry> out = new ArrayList<>();
        for (DiffEntry entry : entries) if (entry.kind() == kind) out.add(entry);
        return out;
    }
}
