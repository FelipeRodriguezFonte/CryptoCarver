package com.cryptocarver.crypto.icsf.diff;

import com.cryptocarver.crypto.icsf.ExportProfile;
import com.cryptocarver.crypto.icsf.InventoryColumn;
import com.cryptocarver.crypto.icsf.diff.InventoryDiff.DiffEntry;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IcsfInventoryComparatorTest {

    private static final String P = InventoryFixtures.PREFIX;

    private static InventoryDiff diff() {
        return IcsfInventoryComparator.compare(InventoryFixtures.before(P), InventoryFixtures.after(P));
    }

    private static DiffEntry find(InventoryDiff diff, DiffKind kind, String id) {
        return diff.of(kind).stream().filter(entry -> entry.id().equals(id)).findFirst()
                .orElseThrow(() -> new AssertionError(kind + " " + id + " not found in " + diff.counts()));
    }

    @Test
    void theProposalExampleIsReportedAsExpected() {
        IcsfInventorySnapshot before = InventoryFixtures.before(P);
        IcsfInventorySnapshot after = InventoryFixtures.after(P);
        assertEquals(23, before.entries().size());
        assertEquals(24, after.entries().size());

        InventoryDiff diff = IcsfInventoryComparator.compare(before, after);
        assertEquals(1, diff.count(DiffKind.ADDED));
        assertEquals(1, diff.count(DiffKind.REMOVED));
        assertEquals(3, diff.count(DiffKind.CHANGED));
        assertEquals(3, diff.count(DiffKind.AMBIGUOUS), "one before and two after share INV.KEY.13");
        assertEquals(1, diff.count(DiffKind.UNREADABLE));
        assertEquals(17, diff.count(DiffKind.UNCHANGED));

        assertEquals(P + "24", find(diff, DiffKind.ADDED, P + "24").id());
        assertEquals(P + "05", find(diff, DiffKind.REMOVED, P + "05").id());

        DiffEntry keyType = find(diff, DiffKind.CHANGED, P + "07");
        assertTrue(keyType.priority(), "a key type change is a priority");
        assertTrue(keyType.changes().stream().anyMatch(c -> c.column() == InventoryColumn.KEY_TYPE));

        DiffEntry finding = find(diff, DiffKind.CHANGED, P + "09");
        assertTrue(finding.priority());
        assertFalse(finding.addedFindings().isEmpty(), "a finding appeared");
        assertTrue(finding.removedFindings().isEmpty());

        DiffEntry exportable = find(diff, DiffKind.CHANGED, P + "11");
        assertTrue(exportable.priority());
        assertTrue(exportable.changes().stream().anyMatch(c -> c.column() == InventoryColumn.EXPORTABLE));

        assertTrue(diff.changesByColumn().get(InventoryColumn.KEY_TYPE) >= 1);
        assertFalse(diff.appearedFindings().isEmpty());
        assertTrue(diff.disappearedFindings().isEmpty());
    }

    @Test
    void aDuplicatedIdIsAmbiguousOnBothSidesAndNeverARemovalOrAnAddition() {
        InventoryDiff diff = diff();
        List<DiffEntry> ambiguous = diff.of(DiffKind.AMBIGUOUS);
        assertTrue(ambiguous.stream().allMatch(entry -> entry.id().equals(P + "13")));
        assertEquals(1, ambiguous.stream().filter(e -> e.before() != null).count());
        assertEquals(2, ambiguous.stream().filter(e -> e.after() != null).count());
        assertTrue(diff.of(DiffKind.REMOVED).stream().noneMatch(e -> e.id().equals(P + "13")));
        assertTrue(diff.of(DiffKind.ADDED).stream().noneMatch(e -> e.id().equals(P + "13")));
        assertTrue(diff.warnings().stream().anyMatch(w -> "icsf.diff.warn.duplicateId".equals(w.key())));
    }

    @Test
    void anUnreadableEntryIsNotAComparisonResultAboutTheKey() {
        InventoryDiff diff = diff();
        DiffEntry unreadable = find(diff, DiffKind.UNREADABLE, P + "15");
        assertNotNull(unreadable.before());
        assertNotNull(unreadable.after());
        assertTrue(diff.of(DiffKind.REMOVED).stream().noneMatch(e -> e.id().equals(P + "15")));
        assertTrue(diff.of(DiffKind.CHANGED).stream().noneMatch(e -> e.id().equals(P + "15")));
    }

    @Test
    void anEntryThatIsOnlyPresentAsAnErrorIsUnreadableNotAnAddition() {
        IcsfInventorySnapshot before = InventoryFixtures.before(P);
        List<IcsfInventorySnapshot.Entry> entries = new ArrayList<>(before.entries());
        entries.add(new IcsfInventorySnapshot.Entry("ONLY.AFTER", 1, "ERROR", Map.of()));
        IcsfInventorySnapshot after = new IcsfInventorySnapshot(before.schema(), 1, "", "", entries);
        InventoryDiff diff = IcsfInventoryComparator.compare(before, after);
        assertEquals(1, diff.count(DiffKind.UNREADABLE));
        assertEquals(0, diff.count(DiffKind.ADDED));
    }

    @Test
    void anEmptyIdCannotBeMatched() {
        IcsfInventorySnapshot.Entry anonymous = new IcsfInventorySnapshot.Entry("  ", 1, "OK",
                Map.of("ALGORITHM", "DES"));
        IcsfInventorySnapshot side = new IcsfInventorySnapshot(IcsfInventorySnapshot.SCHEMA, 1, "", "",
                List.of(anonymous));
        InventoryDiff diff = IcsfInventoryComparator.compare(side, side);
        assertEquals(2, diff.count(DiffKind.AMBIGUOUS));
        assertEquals(0, diff.count(DiffKind.UNCHANGED));
        assertTrue(diff.warnings().stream().anyMatch(w -> "icsf.diff.warn.emptyId".equals(w.key())));
    }

    @Test
    void idsAreCaseSensitiveAndStripped() {
        IcsfInventorySnapshot.Entry lower = new IcsfInventorySnapshot.Entry("inv.key.01", 1, "OK",
                Map.of("ALGORITHM", "DES"));
        IcsfInventorySnapshot.Entry upper = new IcsfInventorySnapshot.Entry("INV.KEY.01", 1, "OK",
                Map.of("ALGORITHM", "DES"));
        IcsfInventorySnapshot.Entry padded = new IcsfInventorySnapshot.Entry("  INV.KEY.01 ", 1, "OK",
                Map.of("ALGORITHM", "DES"));
        InventoryDiff different = IcsfInventoryComparator.compare(snapshot(lower), snapshot(upper));
        assertEquals(1, different.count(DiffKind.ADDED));
        assertEquals(1, different.count(DiffKind.REMOVED));
        InventoryDiff same = IcsfInventoryComparator.compare(snapshot(padded), snapshot(upper));
        assertEquals(1, same.count(DiffKind.UNCHANGED));
    }

    @Test
    void findingsAreComparedAsSetsNotAsLists() {
        IcsfInventorySnapshot.Entry first = new IcsfInventorySnapshot.Entry("K", 1, "OK",
                Map.of("FINDINGS", "A;B"));
        IcsfInventorySnapshot.Entry reordered = new IcsfInventorySnapshot.Entry("K", 1, "OK",
                Map.of("FINDINGS", "B; A"));
        assertEquals(1, IcsfInventoryComparator.compare(snapshot(first), snapshot(reordered))
                .count(DiffKind.UNCHANGED));
        IcsfInventorySnapshot.Entry narrower = new IcsfInventorySnapshot.Entry("K", 1, "OK",
                Map.of("FINDINGS", "A"));
        InventoryDiff diff = IcsfInventoryComparator.compare(snapshot(first), snapshot(narrower));
        DiffEntry changed = diff.of(DiffKind.CHANGED).get(0);
        assertEquals(List.of("B"), changed.removedFindings());
        assertTrue(changed.priority(), "a finding going away is worth a look too");
        assertEquals(Map.of("B", 1), diff.disappearedFindings());
    }

    @Test
    void reorderingTheRowsOfEitherSideDoesNotChangeTheResult() {
        List<String> beforeLines = InventoryFixtures.beforeLines(P);
        List<String> afterLines = InventoryFixtures.afterLines(P);
        InventoryDiff reference = IcsfInventoryComparator.compare(
                InventoryFixtures.before(P), InventoryFixtures.after(P));
        String referenceText = IcsfInventoryDiffRenderer.renderText(reference, Locale.ENGLISH,
                ExportProfile.LOCAL_DETAIL);
        byte[] referenceCsv = IcsfInventoryDiffRenderer.toCsvBytes(reference, ExportProfile.LOCAL_DETAIL);

        Random random = new Random(7);
        for (int round = 0; round < 5; round++) {
            List<String> shuffledBefore = new ArrayList<>(beforeLines);
            List<String> shuffledAfter = new ArrayList<>(afterLines);
            Collections.shuffle(shuffledBefore, random);
            Collections.shuffle(shuffledAfter, random);
            InventoryDiff shuffled = IcsfInventoryComparator.compare(
                    IcsfInventorySnapshots.fromReport(InventoryFixtures.analyse(shuffledBefore)),
                    IcsfInventorySnapshots.fromReport(InventoryFixtures.analyse(shuffledAfter)));
            assertEquals(referenceText, IcsfInventoryDiffRenderer.renderText(shuffled, Locale.ENGLISH,
                    ExportProfile.LOCAL_DETAIL), "round " + round);
            assertEquals(new String(referenceCsv, StandardCharsets.UTF_8), new String(
                    IcsfInventoryDiffRenderer.toCsvBytes(shuffled, ExportProfile.LOCAL_DETAIL),
                    StandardCharsets.UTF_8), "round " + round);
            assertEquals(reference.counts(), shuffled.counts());
        }
    }

    @Test
    void theResultDoesNotDependOnTheLanguageTheSnapshotsWereTakenIn() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("es", "ES"));
            InventoryDiff spanish = diff();
            Locale.setDefault(Locale.ENGLISH);
            InventoryDiff english = diff();
            assertEquals(english, spanish);
        } finally {
            Locale.setDefault(previous);
        }
    }

    private static IcsfInventorySnapshot snapshot(IcsfInventorySnapshot.Entry... entries) {
        return new IcsfInventorySnapshot(IcsfInventorySnapshot.SCHEMA, 1, "", "", List.of(entries));
    }
}
