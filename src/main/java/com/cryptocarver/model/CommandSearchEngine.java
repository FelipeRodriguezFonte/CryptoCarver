package com.cryptocarver.model;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Pure search engine for filtering and ranking Command Palette items.
 */
public final class CommandSearchEngine {

    /** Linking words that carry no meaning on their own in a query. */
    private static final Set<String> IGNORED_WORDS = Set.of(
            "de", "del", "la", "el", "los", "las", "un", "una", "con", "para", "por", "y", "en",
            "a", "an", "the", "of", "with", "for", "and", "to");

    private CommandSearchEngine() {}

    private static final class ScoredCommand {
        final CommandItem item;
        final int score;
        final int originalIndex;

        ScoredCommand(CommandItem item, int score, int originalIndex) {
            this.item = item;
            this.score = score;
            this.originalIndex = originalIndex;
        }
    }

    /**
     * Filters and ranks commands based on search query.
     */
    public static List<CommandItem> search(List<CommandItem> commands, String query) {
        Objects.requireNonNull(commands, "commands must not be null");
        if (query == null || query.trim().isEmpty()) {
            return new ArrayList<>(commands);
        }

        String normalized = fold(query);
        List<ScoredCommand> scoredList = new ArrayList<>();

        for (int i = 0; i < commands.size(); i++) {
            CommandItem cmd = commands.get(i);
            int score = score(cmd, normalized);
            if (score > 0) {
                scoredList.add(new ScoredCommand(cmd, score, i));
            }
        }

        // Sort higher score first, tie-breaker: originalIndex (stable deterministic order)
        scoredList.sort(Comparator.comparingInt((ScoredCommand sc) -> -sc.score)
                .thenComparingInt(sc -> sc.originalIndex));

        return scoredList.stream().map(sc -> sc.item).collect(Collectors.toList());
    }

    /** Whether any of the fields answers the query, with the same rules as the palette. */
    static boolean matches(String query, String title, String category, String description, List<String> keywords) {
        String normalized = fold(query);
        return normalized.isEmpty()
                || score(new CommandItem("search", title, category, description, keywords, null, () -> true, () -> { }),
                        normalized) > 0;
    }

    /** The whole phrase first; then every word on its own, so "aes gcm" and "generar claves" work. */
    private static int score(CommandItem cmd, String query) {
        int phrase = computeScore(cmd, query);
        if (phrase > 0) return phrase;
        String[] words = query.split("\\s+");
        if (words.length == 1) return wordScore(cmd, query);
        int weakest = Integer.MAX_VALUE;
        for (String word : words) {
            if (IGNORED_WORDS.contains(word)) continue;
            int score = wordScore(cmd, word);
            if (score == 0) return 0;
            weakest = Math.min(weakest, score);
        }
        // Halved, so a match of the separate words never outranks one of the phrase.
        return weakest == Integer.MAX_VALUE ? 0 : Math.max(1, weakest / 2);
    }

    private static int wordScore(CommandItem cmd, String word) {
        int score = computeScore(cmd, word);
        if (score > 0) return score;
        String compact = compact(word);
        if (compact.length() >= 3) {
            int compactScore = compactScore(cmd, compact);
            if (compactScore > 0) return compactScore;
        }
        // Plurals: "claves" finds "clave", "certificates" finds "certificate".
        return word.length() > 4 && word.endsWith("s") ? computeScore(cmd, word.substring(0, word.length() - 1)) : 0;
    }

    /** Compares without punctuation, so "sha256" and "sha-256" are the same word; 0 when absent. */
    private static int compactScore(CommandItem cmd, String compactWord) {
        List<String> fields = new ArrayList<>(cmd.getKeywords());
        fields.add(cmd.getTitle());
        int best = 0;
        for (String field : fields) {
            for (String word : fold(field).split("\\s+")) {
                // A term that is that very word goes just below an exact alias.
                if (compact(word).equals(compactWord)) return 590;
                if (compact(word).startsWith(compactWord)) best = 500;
            }
        }
        return best;
    }

    private static String compact(String value) {
        return value.replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    /** Lower case and no accents: "simetrico" finds "simétrico". */
    private static String fold(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
    }

    private static int computeScore(CommandItem cmd, String q) {
        String title = fold(cmd.getTitle());
        String category = fold(cmd.getCategory());
        String description = fold(cmd.getDescription());

        // Exact title match
        if (title.equals(q)) {
            return 1000;
        }

        // Title starts with query
        if (title.startsWith(q)) {
            return 900;
        }

        // Title contains word starting with query
        String[] titleWords = title.split("\\s+");
        for (String word : titleWords) {
            if (word.startsWith(q)) {
                return 800;
            }
        }

        // Title contains query anywhere
        if (title.contains(q)) {
            return 700;
        }

        // Keywords are the command's aliases. They rank below title matches,
        // but above prose in the description (e.g. "mac" matches HMAC/CMAC).
        int best = 0;
        for (String kw : cmd.getKeywords()) {
            String kwLower = fold(kw);
            if (kwLower.equals(q)) {
                return 600;
            }
            if (kwLower.startsWith(q) || containsWordStartingWith(kwLower, q)) {
                best = 550;
            } else if (kwLower.contains(q)) {
                best = Math.max(best, 250);
            }
        }
        if (best > 0) {
            return best;
        }

        // Description is deliberately the lowest-priority searchable field.
        if (description.contains(q) || containsWordStartingWith(description, q)) {
            return 200;
        }

        // Keep category search as a backwards-compatible, lowest-priority
        // fallback for commands built by older callers.
        if (category.contains(q)) {
            return 100;
        }

        return 0;
    }

    private static boolean containsWordStartingWith(String value, String query) {
        for (String word : value.split("[^\\p{L}\\p{N}]+")) {
            if (word.startsWith(query)) return true;
        }
        return false;
    }
}
