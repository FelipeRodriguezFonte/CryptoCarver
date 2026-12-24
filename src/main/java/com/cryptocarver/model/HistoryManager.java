package com.cryptocarver.model;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class HistoryManager {

    private static final Logger LOG = LoggerFactory.getLogger(HistoryManager.class);
    private static final String HISTORY_FILE = "history.json";
    private static final int MAX_HISTORY_SIZE = 50;
    private final Gson gson;
    private final Path historyPath;
    private final List<HistoryCommand> historyItems;

    public HistoryManager() {
        this(resolveDefaultPath());
    }

    /** Explicit path constructor for isolated tools and tests. */
    public HistoryManager(Path historyPath) {
        this.gson = new GsonBuilder().setPrettyPrinting().create();
        this.historyPath = historyPath.toAbsolutePath().normalize();
        ensureParentDirectory(this.historyPath);
        this.historyItems = loadHistory();
    }

    public List<HistoryCommand> getHistoryItems() {
        return new ArrayList<>(historyItems);
    }

    /**
     * The last run of each operation, most recent first. An old history can name operations that no
     * longer exist: those are left out.
     */
    public List<HistoryCommand> latestPerOperation(int limit) {
        java.util.Map<String, HistoryCommand> latest = new java.util.LinkedHashMap<>();
        for (HistoryCommand item : historyItems) {
            if (latest.size() == limit) break;
            operationOf(item).ifPresent(operation -> latest.putIfAbsent(operation.getId(), item));
        }
        return List.copyOf(latest.values());
    }

    /** The operations run lately, most recent first and without repeating any. */
    public List<OperationDescriptor> recentOperations(int limit) {
        return latestPerOperation(limit).stream().flatMap(item -> operationOf(item).stream()).toList();
    }

    private static java.util.Optional<OperationDescriptor> operationOf(HistoryCommand item) {
        String navigation = item.getNavigationOperation();
        return navigation == null || navigation.isBlank() ? java.util.Optional.empty()
                : OperationRegistry.getInstance().resolveNavigation(navigation);
    }

    public void addHistoryItem(HistoryCommand item) {
        historyItems.add(0, item);
        if (historyItems.size() > MAX_HISTORY_SIZE) {
            historyItems.remove(historyItems.size() - 1);
        }
        saveHistory();
    }

    /** Keeps with an entry its data with names, which are known once the page has written its result. */
    public void describe(String id, List<OperationFact> facts) {
        if (facts == null || facts.isEmpty()) return;
        for (HistoryCommand item : historyItems) {
            if (!item.getId().equals(id)) continue;
            item.setFacts(facts);
            saveHistory();
            return;
        }
    }

    /** Renames one entry and saves; false when no entry has that id. */
    public boolean relabel(String id, String label) {
        for (HistoryCommand item : historyItems) {
            if (item.getId().equals(id)) {
                item.relabel(label);
                saveHistory();
                return true;
            }
        }
        return false;
    }

    /** Removes the entries with these ids and saves; returns how many were removed. */
    public int removeItems(java.util.Collection<String> ids) {
        if (ids == null || ids.isEmpty()) return 0;
        java.util.Set<String> wanted = new java.util.HashSet<>(ids);
        int before = historyItems.size();
        historyItems.removeIf(item -> wanted.contains(item.getId()));
        int removed = before - historyItems.size();
        if (removed > 0) saveHistory();
        return removed;
    }

    public void clearHistory() {
        historyItems.clear();
        saveHistory();
    }

    private List<HistoryCommand> loadHistory() {
        if (!Files.exists(historyPath)) {
            return new ArrayList<>();
        }
        try (Reader reader = Files.newBufferedReader(historyPath)) {
            List<HistoryCommand> loaded = gson.fromJson(reader, new TypeToken<List<HistoryCommand>>() {
            }.getType());
            return loaded != null ? loaded : new ArrayList<>();
        } catch (IOException | RuntimeException e) {
            LOG.warn("Unable to load history from {}; preserving the unreadable file: {}", historyPath, e.getMessage());
            LOG.debug("History parse failure", e);
            preserveCorruptHistory();
            return new ArrayList<>();
        }
    }

    private void saveHistory() {
        ensureParentDirectory(historyPath);
        Path parent = historyPath.getParent();
        Path temporary = null;
        try {
            temporary = Files.createTempFile(parent, ".history-", ".tmp");
            try (Writer writer = Files.newBufferedWriter(temporary)) {
                gson.toJson(historyItems, writer);
            }
            try {
                Files.move(temporary, historyPath, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, historyPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOG.error("Unable to save history atomically to {}", historyPath, e);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    // Best effort cleanup; the history file itself is already safe.
                }
            }
        }
    }

    private void preserveCorruptHistory() {
        if (!Files.exists(historyPath)) return;
        String timestamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").format(LocalDateTime.now());
        Path recovery = historyPath.resolveSibling("history.corrupt-" + timestamp + ".json");
        try {
            Files.move(historyPath, recovery, StandardCopyOption.REPLACE_EXISTING);
            LOG.warn("Unreadable history preserved at {}", recovery);
        } catch (IOException moveError) {
            LOG.error("Unable to preserve corrupt history {}", historyPath, moveError);
        }
    }

    private static Path resolveDefaultPath() {
        Path modernDirectory = com.cryptocarver.utils.AppPaths.dataDirectory();
        Path modernHistory = modernDirectory.resolve(HISTORY_FILE);
        ensureParentDirectory(modernHistory);
        // A trial profile starts empty: the old history belongs to the installed application.
        if (!Files.exists(modernHistory) && com.cryptocarver.utils.AppPaths.profile().isEmpty()) {
            Path userHome = com.cryptocarver.utils.AppPaths.home();
            migrateLegacyHistory(modernHistory,
                    userHome.resolve(".cryptocalc").resolve(HISTORY_FILE),
                    userHome.resolve(".crypto-calculator").resolve(HISTORY_FILE));
        }
        return modernHistory;
    }

    private static void migrateLegacyHistory(Path destination, Path... legacyCandidates) {
        for (Path legacy : legacyCandidates) {
            if (!Files.exists(legacy)) continue;
            try {
                Files.copy(legacy, destination);
                LOG.info("Migrated operation history from {} to {}", legacy, destination);
                return;
            } catch (IOException e) {
                LOG.warn("Unable to migrate operation history from {}", legacy, e);
            }
        }
    }

    private static void ensureParentDirectory(Path file) {
        Path parent = file == null ? null : file.getParent();
        if (parent == null) return;
        try {
            Files.createDirectories(parent);
        } catch (IOException e) {
            LOG.warn("Unable to create history directory {}", parent, e);
        }
    }
}
