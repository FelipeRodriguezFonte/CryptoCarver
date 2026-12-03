package com.cryptocarver.crypto.icsf.diff;

import com.cryptocarver.crypto.icsf.IcsfText;
import com.cryptocarver.crypto.icsf.InventoryColumn;
import com.cryptocarver.crypto.icsf.diff.InventoryDiff.DiffEntry;
import com.cryptocarver.crypto.icsf.diff.InventoryDiff.FieldChange;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Compares two inventory snapshots.
 *
 * <p><b>Matching.</b> Entries are paired by {@code id} and by nothing else: never by token
 * bytes, by a hash of the token, or by how alike two rows look. Ids are compared exactly after
 * {@code strip()}, and they are case-sensitive: {@code INV.KEY.01} and {@code inv.key.01} are
 * two different entries. Guessing that they are the same would be the comparator deciding on
 * its own that a key was renamed, which is exactly what a before/after audit has to report
 * rather than assume.</p>
 *
 * <p><b>What is not decided.</b> An empty id cannot be matched. An id that appears more than
 * once on either side does not identify a single entry, so every entry that carries it, on
 * both sides, is {@link DiffKind#AMBIGUOUS}: reporting one of them as removed and another as
 * added would be an invention. An entry that could not be read on either side is
 * {@link DiffKind#UNREADABLE}: not being able to read it says nothing about whether the key
 * is still there.</p>
 *
 * <p>The result does not depend on the order of the rows of either snapshot.</p>
 */
public final class IcsfInventoryComparator {

    private IcsfInventoryComparator() { }

    /** Columns whose change is worth looking at first. A finding appearing or going is too. */
    public static final Set<InventoryColumn> PRIORITY_COLUMNS = EnumSet.of(
            InventoryColumn.ALGORITHM, InventoryColumn.KEY_TYPE, InventoryColumn.EXPORTABLE);

    public static InventoryDiff compare(IcsfInventorySnapshot before, IcsfInventorySnapshot after) {
        return compare(before, after, List.of());
    }

    /**
     * @param inherited warnings raised while reading the snapshots, kept at the head of the result
     */
    public static InventoryDiff compare(IcsfInventorySnapshot before, IcsfInventorySnapshot after,
                                        List<IcsfText> inherited) {
        List<DiffEntry> out = new ArrayList<>();
        List<IcsfText> warnings = new ArrayList<>(inherited);

        Map<String, List<IcsfInventorySnapshot.Entry>> beforeById = new TreeMap<>();
        Map<String, List<IcsfInventorySnapshot.Entry>> afterById = new TreeMap<>();
        int emptyBefore = split(before, beforeById, out, true);
        int emptyAfter = split(after, afterById, out, false);
        if (emptyBefore + emptyAfter > 0) {
            warnings.add(IcsfText.of("icsf.diff.warn.emptyId", emptyBefore, emptyAfter));
        }

        Set<String> ids = new TreeSet<>(beforeById.keySet());
        ids.addAll(afterById.keySet());
        for (String id : ids) {
            List<IcsfInventorySnapshot.Entry> left = beforeById.getOrDefault(id, List.of());
            List<IcsfInventorySnapshot.Entry> right = afterById.getOrDefault(id, List.of());

            if (left.size() > 1 || right.size() > 1) {
                warnings.add(IcsfText.of("icsf.diff.warn.duplicateId", id, left.size(), right.size()));
                IcsfText note = IcsfText.of("icsf.diff.note.duplicateId", left.size(), right.size());
                for (IcsfInventorySnapshot.Entry entry : left) out.add(ambiguous(id, entry, null, note));
                for (IcsfInventorySnapshot.Entry entry : right) out.add(ambiguous(id, null, entry, note));
                continue;
            }

            IcsfInventorySnapshot.Entry was = left.isEmpty() ? null : left.get(0);
            IcsfInventorySnapshot.Entry is = right.isEmpty() ? null : right.get(0);
            if ((was != null && !was.ok()) || (is != null && !is.ok())) {
                out.add(entry(DiffKind.UNREADABLE, id, was, is, List.of(), List.of(), List.of(), false,
                        List.of(IcsfText.of(was != null && !was.ok() && is != null && !is.ok()
                                ? "icsf.diff.note.unreadableBoth"
                                : was != null && !was.ok() ? "icsf.diff.note.unreadableBefore"
                                : "icsf.diff.note.unreadableAfter"))));
            } else if (was == null) {
                out.add(entry(DiffKind.ADDED, id, null, is, List.of(), List.of(), List.of(), false, List.of()));
            } else if (is == null) {
                out.add(entry(DiffKind.REMOVED, id, was, null, List.of(), List.of(), List.of(), false, List.of()));
            } else {
                out.add(pair(id, was, is));
            }
        }

        out.sort(ORDER);
        return new InventoryDiff(out, warnings, before.entries().size(), after.entries().size());
    }

    /** Groups the entries with an id; each one without an id goes straight to the result. */
    private static int split(IcsfInventorySnapshot snapshot,
                             Map<String, List<IcsfInventorySnapshot.Entry>> byId,
                             List<DiffEntry> out, boolean isBefore) {
        int empty = 0;
        for (IcsfInventorySnapshot.Entry entry : snapshot.entries()) {
            if (entry.id().isEmpty()) {
                empty++;
                out.add(ambiguous("", isBefore ? entry : null, isBefore ? null : entry,
                        IcsfText.of("icsf.diff.note.emptyId")));
            } else {
                byId.computeIfAbsent(entry.id(), key -> new ArrayList<>()).add(entry);
            }
        }
        return empty;
    }

    private static DiffEntry ambiguous(String id, IcsfInventorySnapshot.Entry before,
                                       IcsfInventorySnapshot.Entry after, IcsfText note) {
        return entry(DiffKind.AMBIGUOUS, id, before, after, List.of(), List.of(), List.of(), false,
                List.of(note));
    }

    private static DiffEntry pair(String id, IcsfInventorySnapshot.Entry before,
                                  IcsfInventorySnapshot.Entry after) {
        List<FieldChange> changes = new ArrayList<>();
        List<String> added = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        boolean priority = false;
        for (InventoryColumn column : IcsfInventorySnapshot.COLUMNS) {
            if (column == InventoryColumn.FINDINGS) {
                // By set: the order in which the detector raised the codes means nothing.
                Set<String> was = new TreeSet<>(before.findings());
                Set<String> is = new TreeSet<>(after.findings());
                for (String code : is) if (!was.contains(code)) added.add(code);
                for (String code : was) if (!is.contains(code)) removed.add(code);
                if (!added.isEmpty() || !removed.isEmpty()) {
                    changes.add(new FieldChange(column, IcsfInventorySnapshot.joinFindings(was),
                            IcsfInventorySnapshot.joinFindings(is)));
                    priority = true;
                }
                continue;
            }
            String was = before.field(column);
            String is = after.field(column);
            if (!was.equals(is)) {
                changes.add(new FieldChange(column, was, is));
                if (PRIORITY_COLUMNS.contains(column)) priority = true;
            }
        }
        return entry(changes.isEmpty() ? DiffKind.UNCHANGED : DiffKind.CHANGED, id, before, after,
                changes, added, removed, priority, List.of());
    }

    private static DiffEntry entry(DiffKind kind, String id, IcsfInventorySnapshot.Entry before,
                                   IcsfInventorySnapshot.Entry after, List<FieldChange> changes,
                                   List<String> added, List<String> removed, boolean priority,
                                   List<IcsfText> notes) {
        return new DiffEntry(kind, id, before, after, changes, added, removed, priority, notes);
    }

    /**
     * (kind, id), then a tie-break that only looks at content, never at position: entries
     * without an id, or sharing one, would otherwise come out in input order.
     */
    private static final Comparator<DiffEntry> ORDER = Comparator
            .comparing(DiffEntry::kind)
            .thenComparing(DiffEntry::id)
            .thenComparing(entry -> entry.before() == null ? 1 : 0)
            .thenComparing(IcsfInventoryComparator::content);

    private static String content(DiffEntry entry) {
        return describe(entry.before()) + "|" + describe(entry.after());
    }

    private static String describe(IcsfInventorySnapshot.Entry entry) {
        return entry == null ? "" : entry.status() + entry.fields();
    }
}
