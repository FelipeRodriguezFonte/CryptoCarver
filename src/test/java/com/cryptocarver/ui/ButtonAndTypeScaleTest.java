package com.cryptocarver.ui;

import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The visual system in the sources: a few kinds of button and four sizes of text. */
class ButtonAndTypeScaleTest {
    private static final Path FXML = Path.of("src/main/resources/fxml");
    private static final Set<String> KINDS = Set.of("primary-button", "secondary-button", "quiet-button", "danger-button");
    /** Parts of the frame of the application, each with one place and one look. */
    private static final Set<String> FRAME = Set.of("breadcrumb-button", "favorite-toggle-button",
            "error-banner-btn-secondary", "error-banner-btn-close", "status-context-button", "async-cancel-button");
    private static final Set<String> MODIFIERS = Set.of("compact-button", "on-chrome", "use-in-button", "more-button", "page-clear", "page-example", "gives-way");
    /** Small, base, section and title. */
    private static final Set<String> SIZES = Set.of("12", "13", "15", "18");

    @Test
    void everyButtonOfAViewIsOfOneKind() throws Exception {
        List<String> wrong = new ArrayList<>();
        for (Path view : files(FXML, ".fxml")) {
            var document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(view.toFile());
            for (String type : List.of("Button", "MenuButton")) {
                NodeList buttons = document.getElementsByTagName(type);
                for (int i = 0; i < buttons.getLength(); i++) {
                    Element button = (Element) buttons.item(i);
                    List<String> classes = Arrays.stream(button.getAttribute("styleClass").split(",")).map(String::trim).toList();
                    long kinds = classes.stream().filter(name -> KINDS.contains(name) || FRAME.contains(name)).count();
                    boolean known = classes.stream().allMatch(name -> KINDS.contains(name) || FRAME.contains(name) || MODIFIERS.contains(name));
                    if (kinds != 1 || !known) wrong.add(view.getFileName() + ": " + button.getAttribute("text") + " " + classes);
                }
            }
        }
        assertEquals(List.of(), wrong);
    }

    @Test
    void textHasFourSizes() throws Exception {
        List<String> wrong = new ArrayList<>();
        List<Path> sources = new ArrayList<>(files(Path.of("src/main/resources/css"), ".css"));
        sources.addAll(files(Path.of("src/main/java"), ".java"));
        Pattern size = Pattern.compile("-fx-font-size:\\s*(\\d+)px");
        for (Path source : sources) {
            Matcher matcher = size.matcher(Files.readString(source));
            while (matcher.find()) if (!SIZES.contains(matcher.group(1))) wrong.add(source.getFileName() + ": " + matcher.group());
        }
        assertEquals(List.of(), wrong);
    }

    private static List<Path> files(Path folder, String extension) throws IOException {
        try (Stream<Path> paths = Files.walk(folder)) {
            return paths.filter(path -> path.toString().endsWith(extension)).sorted().toList();
        }
    }
}
