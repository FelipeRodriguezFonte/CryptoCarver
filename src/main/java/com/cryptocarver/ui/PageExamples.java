package com.cryptocarver.ui;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextInputControl;
import javafx.util.StringConverter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A complete example for each page, so that anybody can see what an operation does without having to
 * find data for it first. The values are in {@code /examples/page-examples.conf}; what has to be made
 * on the spot, such as keys and signed messages, comes from {@link ExampleMaterial}.
 */
final class PageExamples {
    private static final Logger LOG = LoggerFactory.getLogger(PageExamples.class);
    private static final Pattern MATERIAL = Pattern.compile("\\$\\{([^}]+)}");
    private static final String OWN_PART = "cryptocarver.examplePart";
    private static PageExamples shared;

    /** What one page gets: the values of its fields, by id, and the buttons to press afterwards. */
    record Example(Map<String, String> values, List<String> presses, boolean allTabs) {
        Example() { this(new LinkedHashMap<>(), new ArrayList<>(), false); }
    }

    private final Map<String, Example> examples;
    private final ExampleMaterial material = new ExampleMaterial();
    private final ExecutorService maker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "example-material");
        thread.setDaemon(true);
        return thread;
    });

    PageExamples(Map<String, Example> examples) {
        this.examples = examples;
    }

    /** For what an example needs and is not written in a field: {@code part} runs when {@code node} is on screen. */
    static void addPart(Node node, Runnable part) {
        if (node != null) node.getProperties().put(OWN_PART, part);
    }

    /** The material is slow to make and the same for the whole program. */
    static synchronized PageExamples shared() {
        if (shared == null) {
            try {
                shared = new PageExamples(parse(ExampleMaterial.resource("page-examples.conf")));
            } catch (IOException missing) {
                LOG.error("The examples of the pages could not be read", missing);
                shared = new PageExamples(Map.of());
            }
        }
        return shared;
    }

    static Map<String, Example> parse(String text) {
        Map<String, Example> examples = new LinkedHashMap<>();
        Example open = null;
        for (String line : text.lines().map(String::strip).toList()) {
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (line.startsWith("[")) {
                String name = line.substring(1, line.indexOf(']'));
                boolean allTabs = name.endsWith(" +");
                open = new Example(new LinkedHashMap<>(), new ArrayList<>(), allTabs);
                if (examples.put(allTabs ? name.substring(0, name.length() - 2) : name, open) != null) {
                    throw new IllegalArgumentException("Two examples for " + name);
                }
            } else if (open == null) {
                throw new IllegalArgumentException("Outside any page: " + line);
            } else if (line.startsWith(">")) {
                open.presses().add(line.substring(1).strip());
            } else {
                int equals = line.indexOf(" = ");
                if (equals < 0) throw new IllegalArgumentException("Neither a value nor a button: " + line);
                open.values().put(line.substring(0, equals), line.substring(equals + 3).replace("\\n", "\n"));
            }
        }
        return examples;
    }

    Map<String, Example> all() {
        return examples;
    }

    /** Whether what is on screen in {@code place} has an example, written here or made by the page itself. */
    boolean offers(Node place, String operationId) {
        return on(place, operationId) != null
                || ShownNodes.first(place, node -> node.getProperties().get(OWN_PART) instanceof Runnable) != null;
    }

    /** The example of what is on screen: a tab can be of another operation than the one its page was opened with. */
    private Example on(Node place, String operationId) {
        Example own = examples.get(operationId);
        if (own != null && (own.allTabs() || fields(place, own) > 0)) return own;
        Example best = null;
        int most = 0;
        for (Example one : examples.values()) {
            int found = fields(place, one);
            if (found > most) {
                most = found;
                best = one;
            }
        }
        return best;
    }

    private static int fields(Node place, Example example) {
        int[] found = {0};
        ShownNodes.visit(place, node -> {
            if (node.getId() != null && !SHARED.contains(node.getId()) && example.values().containsKey(node.getId())) found[0]++;
        });
        return found[0];
    }

    /** The formats that several pages ask for in the same place say nothing of which one is open. */
    private static final java.util.Set<String> SHARED = java.util.Set.of("inputFormatCombo", "outputFormatCombo");

    /** The operation on screen in {@code place} among those whose id starts like {@code prefix}, or null. */
    String offered(Node place, String prefix) {
        return examples.keySet().stream().filter(id -> id.startsWith(prefix) && fields(place, examples.get(id)) > 0).findFirst().orElse(null);
    }

    /** Fills the page; {@code done} and {@code failed} are called on the JavaFX thread. */
    void load(Node place, String operationId, Runnable done, Consumer<Throwable> failed) {
        Example shown = on(place, operationId);
        Example example = shown == null ? new Example() : shown;
        List<Node> fields = new ArrayList<>();
        Consumer<Node> collect = node -> {
            if (example.values().containsKey(node.getId())) fields.add(node);
        };
        if (example.allTabs()) {
            ShownNodes.visit(place, node -> {
                if (node instanceof javafx.scene.control.TitledPane page) MainAction.visit(page.getContent(), collect);
            });
        }
        if (fields.isEmpty()) ShownNodes.visit(place, collect);
        List<String> wanted = fields.stream().map(node -> example.values().get(node.getId())).toList();
        if (wanted.stream().noneMatch(value -> MATERIAL.matcher(value).find())) {
            write(place, example, fields, wanted);
            done.run();
            return;
        }
        maker.submit(() -> {
            try {
                List<String> values = new ArrayList<>();
                for (String value : wanted) values.add(filled(value));
                Platform.runLater(() -> {
                    write(place, example, fields, values);
                    done.run();
                });
            } catch (Exception | LinkageError problem) {
                LOG.warn("The example of {} could not be made", operationId, problem);
                Platform.runLater(() -> failed.accept(problem));
            }
        });
    }

    String filled(String value) throws Exception {
        Matcher names = MATERIAL.matcher(value);
        StringBuilder text = new StringBuilder();
        while (names.find()) names.appendReplacement(text, Matcher.quoteReplacement(material.text(names.group(1))));
        return names.appendTail(text).toString();
    }

    private static void write(Node place, Example example, List<Node> fields, List<String> values) {
        // The lists first: choosing in some of them changes what the other fields say or accept.
        for (boolean lists : new boolean[]{true, false}) {
            for (int at = 0; at < fields.size(); at++) {
                if (fields.get(at) instanceof ComboBox<?> == lists) write(fields.get(at), values.get(at));
            }
        }
        ShownNodes.visit(place, node -> {
            if (node.getProperties().get(OWN_PART) instanceof Runnable part) part.run();
        });
        for (String id : example.presses()) {
            if (ShownNodes.first(place, node -> id.equals(node.getId())) instanceof Button button) button.fire();
        }
    }

    private static void write(Node field, String value) {
        if (field instanceof TextInputControl text) text.setText(value);
        else if (field instanceof CheckBox check) check.setSelected(Boolean.parseBoolean(value));
        else if (field instanceof ComboBox<?> list) choose(list, value);
    }

    private static <T> void choose(ComboBox<T> list, String value) {
        StringConverter<T> words = list.getConverter();
        for (T item : list.getItems()) {
            if (item != null && (value.equals(item.toString()) || words != null && value.equals(words.toString(item)))) {
                list.setValue(item);
                return;
            }
        }
        LOG.warn("The list {} has no {}", list.getId(), value);
    }
}
