package com.cryptocarver.ui;

import javafx.collections.ObservableList;
import javafx.scene.text.Font;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The typeface of the data. JavaFX styles take only the first name of a list of families, and its own
 * "Monospaced" is Courier New, so the best family installed here is written in the style sheet.
 */
public final class Monospace {
    private static final String STYLES = "/css/monospace.css";
    private static final String GENERIC = "Monospaced";
    private static final List<String> PREFERRED = List.of("Menlo", "Cascadia Mono", "Consolas", "DejaVu Sans Mono",
            "Liberation Mono");
    private static String stylesheet;

    private Monospace() { }

    /** Has to come after the application styles, which it refines. */
    public static void install(ObservableList<String> stylesheets) {
        if (!stylesheets.contains(stylesheet())) stylesheets.add(stylesheet());
    }

    private static synchronized String stylesheet() {
        if (stylesheet == null) {
            try (InputStream source = Monospace.class.getResourceAsStream(STYLES)) {
                String css = new String(source.readAllBytes(), StandardCharsets.UTF_8)
                        .replace(GENERIC, family(new HashSet<>(Font.getFamilies())));
                stylesheet = "data:text/css;base64," + Base64.getEncoder().encodeToString(css.getBytes(StandardCharsets.UTF_8));
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
        return stylesheet;
    }

    static String family(Set<String> installed) {
        return PREFERRED.stream().filter(installed::contains).findFirst().orElse(GENERIC);
    }
}
