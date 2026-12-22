package com.cryptocarver.ui;

import com.cryptocarver.service.I18nService;
import javafx.scene.control.TitledPane;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Shared matching for canonical navigation names and live-localized pane titles. */
final class ModulePaneMatcher {
    /** The modules share most of their texts, so each one is kept once. */
    private static final List<Map.Entry<String, String>> EVERY_TEXT = ModuleTextCatalog.allModules().stream()
            .flatMap(module -> module.entrySet().stream())
            .map(Map.Entry::copyOf)
            .distinct()
            .toList();
    private static final Pattern DECORATIONS = Pattern.compile("[^\\p{L}\\p{N}\\p{P}\\p{Z}]");

    private ModulePaneMatcher() { }

    static boolean matches(TitledPane pane, String canonical, Map<String, String> catalog) {
        if (pane == null || canonical == null || canonical.isBlank()) return false;
        String visible = pane.getText() == null ? "" : pane.getText();
        if (containsEither(visible, canonical)) return true;
        if (matchesCatalog(visible, canonical, catalog)) return true;
        // A pane can be an included FXML that carries its own slice, so the caller's
        // module catalog does not necessarily hold that pane's title. Falling back to
        // every slice keeps navigation working across those boundaries instead of
        // silently degrading to English-only literal matching.
        return matchesAny(visible, canonical, EVERY_TEXT);
    }

    private static boolean matchesCatalog(String visible, String canonical, Map<String, String> catalog) {
        return catalog != null && matchesAny(visible, canonical, catalog.entrySet());
    }

    private static boolean matchesAny(String visible, String canonical,
                                      Collection<Map.Entry<String, String>> texts) {
        I18nService i18n = I18nService.getInstance();
        for (Map.Entry<String, String> entry : texts) {
            // The lookup is much cheaper than comparing the names, and few entries pass it.
            if (visible.equals(i18n.text(entry.getValue())) && containsEither(entry.getKey(), canonical)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsEither(String left, String right) {
        String normalizedLeft = stripDecorations(left);
        String normalizedRight = stripDecorations(right);
        return normalizedLeft.contains(normalizedRight) || normalizedRight.contains(normalizedLeft);
    }

    private static String stripDecorations(String value) {
        return DECORATIONS.matcher(value).replaceAll("").trim();
    }
}
