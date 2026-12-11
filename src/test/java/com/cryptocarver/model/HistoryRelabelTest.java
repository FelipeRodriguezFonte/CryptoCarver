package com.cryptocarver.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class HistoryRelabelTest {
    @TempDir Path tempDir;

    private static HistoryCommand entry(OperationDetail... details) {
        return HistoryCommandPolicy.create("ICSF Token Analysis", List.of(details), Map.of(),
                null, null, null, ignored -> false);
    }

    private static List<OperationDetail> named(HistoryCommand item, String name) {
        return item.getStructuredDetails().stream().filter(d -> d.name().equals(name)).toList();
    }

    @Test
    void renamingReplacesTheLabelDetailAndSurvivesAReload() {
        Path file = tempDir.resolve("history.json");
        HistoryManager manager = new HistoryManager(file);
        HistoryCommand item = entry(
                OperationDetail.publicDetail(HistoryCommandPolicy.LABEL_DETAIL, "SYM_FIXED_AES · DATA · 3F2A9C11"),
                OperationDetail.publicDetail("Token family", "SYM_FIXED_AES"));
        manager.addHistoryItem(item);

        assertTrue(manager.relabel(item.getId(), "  CKDS PROD ZPK  "));
        assertEquals("CKDS PROD ZPK", item.getLabel());
        List<OperationDetail> labels = named(item, HistoryCommandPolicy.LABEL_DETAIL);
        assertEquals(1, labels.size());
        assertEquals("CKDS PROD ZPK", labels.get(0).value());
        assertEquals("SYM_FIXED_AES", named(item, "Token family").get(0).value());

        HistoryCommand reloaded = new HistoryManager(file).getHistoryItems().get(0);
        assertEquals("CKDS PROD ZPK", reloaded.getLabel());
        assertEquals("ICSF Token Analysis — CKDS PROD ZPK", reloaded.getDisplayName());
        assertEquals("CKDS PROD ZPK", named(reloaded, HistoryCommandPolicy.LABEL_DETAIL).get(0).value());
    }

    @Test
    void anEntryWithoutALabelGetsOneAndABlankLabelRemovesIt() {
        HistoryManager manager = new HistoryManager(tempDir.resolve("history.json"));
        HistoryCommand item = entry(OperationDetail.publicDetail("Marker", "X"));
        manager.addHistoryItem(item);

        manager.relabel(item.getId(), "First");
        assertEquals(HistoryCommandPolicy.LABEL_DETAIL, item.getStructuredDetails().get(0).name());

        manager.relabel(item.getId(), "   ");
        assertNull(item.getLabel());
        assertEquals("ICSF Token Analysis", item.getDisplayName());
        assertTrue(named(item, HistoryCommandPolicy.LABEL_DETAIL).isEmpty());
        assertEquals(1, item.getStructuredDetails().size());
    }

    @Test
    void aSecretDetailNamedLabelIsNeverOverwrittenOrExposed() {
        HistoryCommand item = entry(OperationDetail.secretDetail(HistoryCommandPolicy.LABEL_DETAIL, "hidden"));
        item.relabel("Visible");
        assertEquals(OperationDetail.Classification.SECRET,
                item.getStructuredDetails().stream().filter(d -> "hidden".equals(d.value()))
                        .findFirst().orElseThrow().classification());
        assertEquals("Visible", item.getLabel());
    }

    @Test
    void anUnknownIdChangesNothing() {
        HistoryManager manager = new HistoryManager(tempDir.resolve("history.json"));
        assertFalse(manager.relabel("missing", "X"));
    }

    @Test
    void removingByIdKeepsTheRestAndIgnoresUnknownIds() {
        Path file = tempDir.resolve("history.json");
        HistoryManager manager = new HistoryManager(file);
        HistoryCommand a = entry(OperationDetail.publicDetail("Marker", "A"));
        HistoryCommand b = entry(OperationDetail.publicDetail("Marker", "B"));
        manager.addHistoryItem(a);
        manager.addHistoryItem(b);

        assertEquals(1, manager.removeItems(List.of(a.getId(), "missing")));
        assertEquals(List.of(b.getId()), new HistoryManager(file).getHistoryItems().stream()
                .map(HistoryCommand::getId).toList());
        assertEquals(0, manager.removeItems(List.of()));
    }
}
