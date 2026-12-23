package com.cryptocarver.ui;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LocalizedChoicesTest {
    /** A list that is renamed in its view would go back to English without anyone noticing. */
    @Test
    void everyTranslatedListIsInAView() throws Exception {
        StringBuilder views = new StringBuilder();
        try (Stream<Path> files = Files.list(Path.of("src/main/resources/fxml"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".fxml")).toList()) views.append(Files.readString(file));
        }
        Set<String> missing = new TreeSet<>();
        for (String id : LocalizedChoices.PHRASES) {
            if (!views.toString().contains("<ComboBox fx:id=\"" + id + "\"")) missing.add(id);
        }
        assertEquals(Set.of(), missing);
    }
}
