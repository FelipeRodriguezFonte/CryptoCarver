package com.cryptocarver.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** What the start page and the search list as recent. */
class HistoryRecentOperationsTest {
    @TempDir
    Path folder;

    @Test
    void eachOperationIsListedOnceFromTheLastRunToTheFirst() {
        HistoryManager history = new HistoryManager(folder.resolve("history.json"));
        for (String operation : List.of("Hashing", "MAC", "An operation that is gone", "Symmetric Ciphers", "Hashing")) {
            history.addHistoryItem(new HistoryCommand(operation, "", Map.of()));
        }
        assertEquals(List.of("Hashing", "Symmetric Ciphers", "Message Authentication Codes"),
                history.recentOperations(5).stream().map(OperationDescriptor::getNavigationPath).toList());
        assertEquals(2, history.recentOperations(2).size());
        assertEquals(history.getHistoryItems().get(0).getId(), history.latestPerOperation(5).get(0).getId());
    }
}
