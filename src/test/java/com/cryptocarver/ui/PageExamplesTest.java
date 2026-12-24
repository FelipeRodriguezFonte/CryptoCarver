package com.cryptocarver.ui;

import com.cryptocarver.model.OperationRegistry;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What "Load example" writes: each example is of a page there is, in fields it has, with material that can be made. */
class PageExamplesTest {
    private static final Pattern MATERIAL = Pattern.compile("\\$\\{([^}]+)}");

    @Test
    void everyExampleIsOfAPageAndWritesInItsFields() throws IOException {
        String views = read(Path.of("src/main/resources/fxml"), ".fxml") + read(Path.of("src/main/java/com/cryptocarver/ui"), ".java");
        Set<String> wrong = new TreeSet<>();
        PageExamples.shared().all().forEach((page, example) -> {
            if (OperationRegistry.getInstance().getById(page).isEmpty()) wrong.add(page);
            for (String field : example.values().keySet()) if (!isNamed(views, field)) wrong.add(page + ": " + field);
            for (String button : example.presses()) if (!isNamed(views, button)) wrong.add(page + ": > " + button);
        });
        assertFalse(PageExamples.shared().all().isEmpty());
        assertEquals(Set.of(), wrong);
    }

    @Test
    void theMaterialOfEveryExampleCanBeMade() throws Exception {
        Set<String> names = new TreeSet<>();
        PageExamples.shared().all().values().forEach(example -> example.values().values().forEach(value -> {
            Matcher material = MATERIAL.matcher(value);
            while (material.find()) names.add(material.group(1));
        }));
        ExampleMaterial material = new ExampleMaterial();
        for (String name : names) assertFalse(material.text(name).isBlank(), name);
        assertTrue(names.size() > 20, names::toString);
    }

    @Test
    void anExampleIsReadLineByLine() {
        PageExamples.Example example = PageExamples.parse("# note\n[op_x +]\nfield = one\\ntwo = 2\n> press\n").get("op_x");
        assertEquals("one\ntwo = 2", example.values().get("field"));
        assertEquals(List.of("press"), example.presses());
        assertTrue(example.allTabs());
        assertThrows(IllegalArgumentException.class, () -> PageExamples.parse("[a]\nx = 1\n[a]\nx = 2"));
        assertThrows(IllegalArgumentException.class, () -> PageExamples.parse("x = 1"));
        assertThrows(IllegalArgumentException.class, () -> PageExamples.parse("[a]\nnothing"));
    }

    /** Given in a view, or with setId by the code that builds the control. */
    private static boolean isNamed(String sources, String id) { return sources.contains("d=\"" + id + "\"") || sources.contains("\"" + id + "\""); }

    private static String read(Path folder, String extension) throws IOException {
        StringBuilder text = new StringBuilder();
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.filter(path -> path.toString().endsWith(extension)).toList()) text.append(Files.readString(file));
        }
        return text.toString();
    }
}
