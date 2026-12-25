package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.LanguagePreference;
import com.cryptocarver.model.OperationRegistry;
import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.model.ThemePreference;
import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.*;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.transform.Transform;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Makes the pictures of the tutorials by driving the application through the scripts of {@code tutoriales/capturas}.
 * A script uses the names that the reader sees, so that one that the interface no longer has stops it, and checks the
 * values that the text gives.
 *
 * <p>Not a regression test: it only runs when {@code -DtutorialShots=<scripts>} says which ones ({@code all}, or the
 * start of their names separated by commas). JavaFX draws the pictures itself, so nothing outside the window is taken.
 *
 * <pre>
 * mvn test -Dtest=TutorialCaptureTool -DtutorialShots=02,03 [-DtutorialShotsOut=target/capturas]
 * </pre>
 *
 * <p>One order in each line. A name is the one of a field or a button on the screen, or {@code #id}:
 * <pre>
 * page Hash y CRC32               opens a page
 * tab Clave pública               opens a tab of it
 * size 1100 900                   the size of the window from here on
 * set Algoritmo = SHA-256         a field, a list or a box (sí / no); ${name} is a kept value and @path the text of a file
 * copy tutoriales/datos/a.bin      puts a copy of a file in target/capturas, for what writes beside it
 * run                             the main button
 * press Generar clave             any other button or menu option
 * expect texto                    waits until it is somewhere on the page
 * keep name = #outputArea         keeps what a field has, or with « ~ regex» the part of it that matches
 * shot 02-sha256                  a picture of the page: tutoriales/imagenes/cryptocarver-02-sha256.jpeg
 * full 02-genericas               a picture of the whole window
 * front                           the orders that follow are for the last window opened, until its picture
 * window 23-inspector             a picture of the last window opened, which then closes
 * open Parámetros de cabecera     unfolds a group of fields; close folds it
 * look AAD                        the frames that follow scroll to this field
 * frame jwe-a | Lo que se ve      a step of the video of the tutorial: the window in target/capturas/NN and its caption in pasos.tsv
 * step jwe-a | Lo que se ve       the same, and a picture of the page: tutoriales/imagenes/cryptocarver-NN-jwe-a.jpeg
 * dump                            prints the fields and the buttons of the page
 * </pre>
 */
@EnabledIfSystemProperty(named = "tutorialShots", matches = ".+")
class TutorialCaptureTool {
    private static final Path SCRIPTS = Path.of(System.getProperty("tutorialShotsScripts", "tutoriales/capturas"));
    /** Where the scripts leave the files that the operations write. */
    private static final Path WORK = Path.of("target/capturas");
    private static final double SCALE = 2;
    private static final int MARGIN = 14;
    private static final int MINIMUM = 420;
    /** What scripts/build_tutorial_25_video.py leaves above the caption, 1920 x 948. */
    private static final int FRAME_WIDTH = 1520, FRAME_HEIGHT = 750;

    private final List<String> problems = new ArrayList<>();
    private Path out;
    private Parent root;
    private ModernMainController shell;
    private Scene scene;
    /** The other window that the orders are for, if any. */
    private Parent front;
    private String looked;
    private final List<String> steps = new ArrayList<>();

    @Test
    void capture() throws Exception {
        System.setProperty("test.mode", "true");
        Locale.setDefault(Locale.forLanguageTag("es-ES"));
        out = Path.of(System.getProperty("tutorialShotsOut", "tutoriales/imagenes"));
        Files.createDirectories(out);
        Files.createDirectories(WORK);
        try { Platform.startup(() -> Platform.setImplicitExit(false)); }
        catch (IllegalStateException alreadyStarted) { Platform.setImplicitExit(false); }
        List<String> chosen = List.of(System.getProperty("tutorialShots").split(","));
        List<Path> scripts;
        try (Stream<Path> all = Files.list(SCRIPTS)) {
            scripts = all.filter(file -> file.toString().endsWith(".txt")).filter(file -> chosen.contains("all")
                    || chosen.stream().anyMatch(name -> file.getFileName().toString().startsWith(name))).sorted().toList();
        }
        for (Path script : scripts) run(script);
        assertTrue(problems.isEmpty(), "\n" + String.join("\n", problems));
    }

    /** Each script starts with an application that has just been opened. */
    private void run(Path script) throws Exception {
        fx(() -> {
            AppSettings.getInstance().setSecretVisibilityProfile(SecretVisibilityProfile.FULL_LAB);
            AppSettings.getInstance().setThemePreference(ThemePreference.LIGHT);
            I18nService.getInstance().setPreference(LanguagePreference.ES);
            com.cryptocarver.model.ClipboardShelfManager.getInstance().clear();
            FXMLLoader loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
            root = loader.load();
            shell = loader.getController();
            shell.getHistoryManager().clearHistory();
            return null;
        });
        front = null;
        looked = null;
        steps.clear();
        String tutorial = script.getFileName().toString().substring(0, 2);
        size(1100, 1500);
        settle();
        Map<String, String> kept = new HashMap<>();
        int number = 0;
        for (String line : Files.readAllLines(script)) {
            number++;
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] parts = line.strip().split("\\s+", 2);
            String argument = parts.length > 1 ? parts[1] : "";
            for (Map.Entry<String, String> value : kept.entrySet()) argument = argument.replace("${" + value.getKey() + "}", value.getValue());
            try {
                order(parts[0], argument, kept, tutorial);
            } catch (Throwable failure) {
                Throwable cause = failure instanceof java.util.concurrent.ExecutionException wrapped ? wrapped.getCause() : failure;
                problems.add(script.getFileName() + ":" + number + " " + line + "\n    " + cause + "\n    en pantalla: " + said());
                picture(root, out.resolve(script.getFileName().toString().replace(".txt", "-error.jpeg")), false);
                break;
            }
        }
        fx(() -> { shell.shutdown(); scene.setRoot(new Group()); return null; });
    }

    private void order(String name, String argument, Map<String, String> kept, String tutorial) throws Exception {
        switch (name) {
            case "page" -> page(argument);
            case "tab" -> tab(argument);
            case "size" -> { String[] sizes = argument.split("\\s+"); size(Integer.parseInt(sizes[0]), Integer.parseInt(sizes[1])); }
            case "set" -> set(argument.split("\\s*=\\s*", 2));
            case "run" -> { fire(fx(() -> MainAction.find(root.lookup("#cipherActionDock"), root.lookup("#contentContainer")).orElseThrow())); }
            case "press" -> press(argument);
            case "expect" -> expect(argument);
            case "copy" -> Files.copy(Path.of(argument), WORK.resolve(Path.of(argument).getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            case "keep" -> {
                String[] pair = argument.split("\\s*=\\s*", 2), source = pair[1].split(" ~ ", 2);
                String value = fx(() -> text(field(source[0])));
                Matcher part = Pattern.compile(source.length < 2 ? "(?s).*" : "(?s)" + source[1]).matcher(value);
                if (value.isBlank() || !part.find()) throw new IllegalStateException("There is nothing to keep in " + value);
                kept.put(pair[0], part.group());
            }
            case "shot" -> { double height = fit(); picture(root, target(argument), true); size((int) scene.getWidth(), (int) height); }
            case "full" -> picture(root, target(argument), false);
            case "front" -> front = fx(() -> lastWindow().getScene().getRoot());
            case "window" -> {
                Window last = fx(this::lastWindow);
                picture(fx(() -> last.getScene().getRoot()), target(argument), false);
                fx(() -> { last.hide(); return null; });
                front = null;
            }
            case "open" -> fold(argument, true);
            case "close" -> fold(argument, false);
            case "look" -> looked = argument.isBlank() ? null : argument;
            case "frame", "step" -> {
                String[] pair = argument.split(" \\| ", 2);
                if (name.equals("step")) order("shot", tutorial + "-" + pair[0], kept, tutorial);
                frame(tutorial, pair[0], pair[1]);
            }
            case "wait" -> Thread.sleep(Long.parseLong(argument));
            case "pages" -> { for (var operation : OperationRegistry.getInstance().getAll()) { page(operation.getTitle()); System.out.println("PAGE " + operation.getCategory() + " | " + operation.getTitle() + " | " + StartPage.operationTitle(operation.getTitle())); fx(() -> { dump(); return null; }); } }
            case "dump" -> fx(() -> { dump(); return null; });
            default -> throw new IllegalArgumentException("Unknown order " + name);
        }
        settle();
    }

    /** With the look of the main window, which here has no stage to give it. */
    private Window lastWindow() {
        Window last = Window.getWindows().stream().filter(window -> window instanceof Stage).reduce((one, other) -> other).orElseThrow();
        if (last.getScene().getStylesheets().isEmpty()) last.getScene().getStylesheets().setAll(scene.getStylesheets());
        return last;
    }

    private Path target(String name) { return out.resolve("cryptocarver-" + name + ".jpeg"); }

    // ---- Orders ------------------------------------------------------------------------------

    private void page(String name) throws Exception {
        String title = OperationRegistry.getInstance().getAll().stream()
                .filter(operation -> same(StartPage.operationTitle(operation.getTitle()), name) || same(operation.getTitle(), name))
                .map(operation -> operation.getTitle()).findFirst().orElseThrow(() -> new IllegalArgumentException("No page is called so"));
        fx(() -> { shell.navigateToModule(title); return null; });
        settle();
    }

    private void tab(String name) throws Exception {
        fx(() -> {
            for (Node node : nodes(TabPane.class::isInstance)) {
                for (Tab tab : ((TabPane) node).getTabs()) {
                    if (same(tab.getText(), name)) { ((TabPane) node).getSelectionModel().select(tab); return null; }
                }
            }
            throw new IllegalArgumentException("No tab is called so: "
                    + nodes(TabPane.class::isInstance).stream().flatMap(pane -> ((TabPane) pane).getTabs().stream()).map(Tab::getText).toList());
        });
    }

    private void fold(String name, boolean open) throws Exception {
        fx(() -> {
            List<Node> found = new ArrayList<>();
            MainAction.visit(root.lookup("#contentContainer"), node -> { if (node instanceof TitledPane pane && same(pane.getText(), name)) found.add(node); });
            if (found.size() != 1) throw new IllegalArgumentException(found.size() + " groups are called so");
            ((TitledPane) found.get(0)).setAnimated(false);
            ((TitledPane) found.get(0)).setExpanded(open);
            return null;
        });
    }

    /** The window as the video shows it, with the field looked at in sight. */
    private void frame(String tutorial, String id, String caption) throws Exception {
        int width = (int) scene.getWidth(), height = (int) scene.getHeight();
        size(FRAME_WIDTH, FRAME_HEIGHT);
        settle();
        fx(() -> {
            nodes(ScrollPane.class::isInstance).forEach(pane -> ((ScrollPane) pane).setVvalue(0));
            for (Node place = root.lookup("#contentContainer"); place != null; place = place.getParent()) if (place instanceof ScrollPane scroll) scroll.setVvalue(0);
            Node wanted = looked == null ? null : field(looked);
            for (Node place = wanted; place != null; place = place.getParent()) {
                if (!(place instanceof ScrollPane scroll) || scroll.getContent() == null) continue;
                Node content = scroll.getContent();
                double top = content.sceneToLocal(wanted.localToScene(wanted.getBoundsInLocal())).getMinY() - 60;
                double range = content.getBoundsInLocal().getHeight() - scroll.getViewportBounds().getHeight();
                scroll.setVvalue(range <= 0 ? 0 : Math.max(0, Math.min(1, top / range)));
            }
            return null;
        });
        settle();
        Path folder = Files.createDirectories(WORK.resolve(tutorial));
        String file = String.format("%02d-%s.png", steps.size() + 1, id);
        ImageIO.write(drawn(root, false), "png", folder.resolve(file).toFile());
        steps.add(file + "\t" + id + "\t" + caption);
        Files.write(folder.resolve("pasos.tsv"), steps);
        size(width, height);
    }

    private void size(int width, int height) throws Exception {
        fx(() -> {
            List<String> sheets = scene == null || scene.getRoot() != root ? null : List.copyOf(scene.getStylesheets());
            if (scene != null) scene.setRoot(new Group());
            scene = new Scene(root, width, height);
            if (sheets != null) scene.getStylesheets().setAll(sheets);
            else {
                scene.getStylesheets().setAll(getClass().getResource("/css/styles.css").toExternalForm());
                Monospace.install(scene.getStylesheets());
                scene.getStylesheets().addAll(Themes.current());
            }
            return null;
        });
    }

    private void set(String[] pair) throws Exception {
        String value = pair.length < 2 ? "" : pair[1].startsWith("@") ? Files.readString(Path.of(pair[1].substring(1))) : pair[1].replace("\\n", "\n");
        fx(() -> {
            Node node = field(pair[0]);
            if (node.isDisabled()) throw new IllegalStateException("It cannot be changed now");
            if (node instanceof TextInputControl input) input.setText(value);
            else if (node instanceof CheckBox box) { if (box.isSelected() != value.equalsIgnoreCase("sí")) box.fire(); }
            else if (node instanceof RadioButton option) option.fire();
            else if (node instanceof Spinner<?> spinner) spinner.getEditor().setText(value);
            else if (node instanceof ComboBoxBase<?> list) choose(list, value);
            else throw new IllegalArgumentException("Not a field: " + node);
            return null;
        });
    }

    @SuppressWarnings("unchecked")
    private static void choose(ComboBoxBase<?> list, String value) {
        if (!(list instanceof ComboBox<?>)) throw new IllegalArgumentException("Not a list: " + list);
        ComboBox<Object> box = (ComboBox<Object>) list;
        for (Object item : box.getItems()) {
            String shown = box.getConverter() == null ? String.valueOf(item) : box.getConverter().toString(item);
            // «D0 *» is the choice that starts so
            boolean starts = value.endsWith(" *") && String.valueOf(item).startsWith(value.substring(0, value.length() - 1));
            if (starts || same(shown, value) || same(String.valueOf(item), value) || same(LocalizedChoices.words(String.valueOf(item)), value)) {
                box.setValue(item);
                return;
            }
        }
        if (box.isEditable()) { box.getEditor().setText(value); return; }
        throw new IllegalArgumentException("Not in the list: " + box.getItems());
    }

    private void press(String name) throws Exception {
        Object target = fx(() -> {
            List<Object> found = new ArrayList<>();
            for (Node node : nodes(ButtonBase.class::isInstance)) {
                if (same(((ButtonBase) node).getText(), name) || name.equals("#" + node.getId())) found.add(node);
                else if (node instanceof MenuButton menu) menu.getItems().stream().filter(item -> same(item.getText(), name)).forEach(found::add);
            }
            if (found.isEmpty() && root.lookup(".menu-bar") instanceof MenuBar bar) bar.getMenus().forEach(menu -> options(menu, name, found));
            if (found.size() != 1) throw new IllegalArgumentException(found.size() + " buttons are called so: " + nodes(ButtonBase.class::isInstance).stream()
                    .map(node -> ((ButtonBase) node).getText()).toList());
            return found.get(0);
        });
        fire(target);
    }

    private static void options(Menu menu, String name, List<Object> found) {
        for (MenuItem item : menu.getItems()) {
            if (item instanceof Menu inner) options(inner, name, found);
            else if (same(item.getText(), name) || name.equals("#" + item.getId())) found.add(item);
        }
    }

    private void fire(Object target) throws Exception {
        Platform.runLater(() -> {
            if (target instanceof ButtonBase button) {
                if (button.isDisabled()) problems.add("Disabled: " + button.getText());
                button.fire();
            } else ((MenuItem) target).fire();
        });
        settle();
        for (int wait = 0; wait < 600 && fx(() -> shown(root.lookup("#asyncProgressBox"))); wait++) Thread.sleep(50);
        settle();
    }

    private void expect(String text) throws Exception {
        for (int wait = 0; wait < 200; wait++) {
            if (fx(() -> squeeze(said()).contains(squeeze(text)))) return;
            Thread.sleep(100);
        }
        throw new AssertionError("It is not on the page");
    }

    // ---- What there is on the page -----------------------------------------------------------

    private List<Node> nodes(java.util.function.Predicate<Node> wanted) {
        if (front != null) return ShownNodes.matching(front, wanted.and(TutorialCaptureTool::shown));
        List<Node> found = new ArrayList<>();
        for (String place : List.of("#cipherActionDock", "#pageToolsDock", "#contentContainer")) {
            Node node = root.lookup(place);
            if (node != null && node.isVisible()) found.addAll(ShownNodes.matching(node, wanted.and(TutorialCaptureTool::shown)));
        }
        return found;
    }

    private static boolean isField(Node node) {
        return node instanceof TextInputControl && !(node.getParent() instanceof Spinner<?>) && !(node.getParent() instanceof ComboBoxBase<?>)
                || node instanceof ComboBoxBase<?> || node instanceof CheckBox || node instanceof RadioButton || node instanceof Spinner<?>;
    }

    /** What a reader calls the field, the surest name first. */
    private static List<String> names(Node node) {
        List<String> names = new ArrayList<>();
        names.add(node instanceof ButtonBase button ? button.getText() : node.getAccessibleText());
        Label label = MissingInput.labelOf(node);
        names.add(label == null ? null : label.getText());
        names.add(MissingInput.name(node));
        return names;
    }

    private Node field(String name) {
        Matcher ordinal = Pattern.compile("(.*)\\[(\\d)]").matcher(name);
        String wanted = ordinal.matches() ? ordinal.group(1) : name;
        int place = ordinal.matches() ? Integer.parseInt(ordinal.group(2)) - 1 : 0;
        List<Node> fields = nodes(TutorialCaptureTool::isField);
        for (int kind = 0; kind < 3; kind++) {
            int which = kind;
            List<Node> found = fields.stream().filter(node -> wanted.startsWith("#")
                    // The one with private keys takes the place of the usual one
                    ? wanted.substring(1).equals(node.getId()) || (wanted.substring(1) + "Secret").equals(node.getId())
                    : same(names(node).get(which), wanted)).toList();
            if (found.size() > place && (found.size() == 1 || ordinal.matches())) return found.get(place);
            if (found.size() > 1) throw new IllegalArgumentException(found.size() + " fields are called «" + name + "»");
        }
        if (name.startsWith("#") && root.lookup(name) != null) return root.lookup(name);
        throw new IllegalArgumentException("No field is called «" + name + "»: " + fields.stream().map(node -> "#" + node.getId() + " " + names(node)).toList());
    }

    private static String text(Node node) {
        return node instanceof TextInputControl input ? input.getText() : node instanceof Labeled label ? label.getText()
                : node instanceof ComboBoxBase<?> list ? String.valueOf(list.getValue()) : "";
    }

    /** Everything that can be read in the page, its messages included. */
    private String said() {
        StringBuilder said = new StringBuilder();
        List<Node> places = front != null ? List.of(front) : Stream.of("#breadcrumbContainer", "#cipherActionDock", "#errorBanner",
                "#contentContainer", "#statusLabel").map(root::lookup).filter(TutorialCaptureTool::shown).toList();
        for (Node place : places) {
            MainAction.visit(place, inside -> {
                if (shown(inside) && (inside instanceof Labeled || inside instanceof TextInputControl)) said.append(text(inside)).append(" ¦ ");
            });
        }
        return said.toString();
    }

    private void dump() {
        System.out.println("== " + text(root.lookup("#breadcrumbOperationLabel")));
        for (Node node : nodes(TabPane.class::isInstance)) {
            TabPane tabs = (TabPane) node;
            System.out.println("  TABS " + tabs.getTabs().stream().map(Tab::getText).toList() + " → " + tabs.getSelectionModel().getSelectedItem().getText());
        }
        for (Node node : nodes(TutorialCaptureTool::isField)) {
            String value = text(node).replace('\n', '⏎');
            String options = node instanceof ComboBox<?> box ? " " + box.getItems().stream().map(String::valueOf).toList() : node instanceof CheckBox box ? " " + box.isSelected() : "";
            System.out.println("  " + node.getClass().getSimpleName() + " #" + node.getId() + " «" + MissingInput.name(node) + "»"
                    + (node instanceof ButtonBase button ? " " + button.getText() : "") + " = " + value.substring(0, Math.min(60, value.length())) + options.substring(0, Math.min(400, options.length())));
        }
        for (Node node : nodes(ButtonBase.class::isInstance)) {
            if (isField(node)) continue;
            String options = node instanceof MenuButton menu ? " " + menu.getItems().stream().map(MenuItem::getText).toList() : "";
            System.out.println("  BOTÓN «" + ((ButtonBase) node).getText() + "» #" + node.getId() + (node.getStyleClass().contains("primary-button") ? " (principal)" : "") + options);
        }
    }

    private static boolean shown(Node node) {
        if (node == null) return false;
        for (Node place = node; place != null; place = place.getParent()) if (!place.isVisible()) return false;
        return true;
    }

    private static boolean same(String one, String other) { return one != null && plain(one).equals(plain(other)); }

    private static String plain(String text) { return text.strip().replaceAll("[\\s…:.]+$", "").replaceAll("\\s+", " ").toLowerCase(Locale.ROOT); }

    private static String squeeze(String text) { return text.replaceAll("\\s+", "").toLowerCase(Locale.ROOT); }

    // ---- Pictures ----------------------------------------------------------------------------

    /** Takes off the window the height that the page leaves empty, also above a bar at its foot. */
    private double fit() throws Exception {
        double height = scene.getHeight();
        for (int turn = 0; turn < 2; turn++) {
            BufferedImage image = drawn(root, true);
            int longest = 0, run = 0;
            for (int row = 0; row < image.getHeight(); row++) {
                run = isPlain(image, row, (int) (4 * SCALE), image.getWidth() - (int) (24 * SCALE)) ? run + 1 : 0;
                longest = Math.max(longest, run);
            }
            int spare = (int) (longest / SCALE) - 2 * MARGIN;
            if (spare < 20) break;
            size((int) scene.getWidth(), Math.max(MINIMUM, (int) scene.getHeight() - spare));
            settle();
        }
        return height;
    }

    private void picture(Parent whole, Path file, boolean onlyPage) throws Exception {
        BufferedImage image = drawn(whole, onlyPage);
        write(onlyPage ? withoutTheEmptyEnd(image) : image, file);
    }

    private BufferedImage drawn(Parent whole, boolean onlyPage) throws Exception {
        return fx(() -> {
            whole.requestFocus();
            root.lookupAll(".cc-toast").forEach(toast -> toast.setVisible(false));
            withoutTheReader(whole);
            whole.applyCss();
            whole.layout();
            Node taken = onlyPage ? root.lookup("#mainContentArea") : whole;
            SnapshotParameters parameters = new SnapshotParameters();
            parameters.setTransform(Transform.scale(SCALE, SCALE));
            if (!onlyPage) parameters.setFill(javafx.scene.paint.Color.WHITE);
            WritableImage drawn = taken.snapshot(parameters, null);
            int width = (int) drawn.getWidth(), height = (int) drawn.getHeight();
            int[] pixels = new int[width * height];
            drawn.getPixelReader().getPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
            BufferedImage copy = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            copy.setRGB(0, 0, width, height, pixels, 0, width);
            return copy;
        });
    }

    /** The pictures are public: a path in them starts at the project, and none may say who made it. */
    private static void withoutTheReader(Parent whole) {
        String project = Path.of("").toAbsolutePath() + "/", name = System.getProperty("user.name");
        MainAction.visit(whole, node -> {
            if (node instanceof TextInputControl input) {
                if (input.getText() != null && input.getText().contains(project)) input.setText(input.getText().replace(project, ""));
            } else if (node instanceof Labeled label && label.getText() != null && label.getText().contains(project) && !label.textProperty().isBound()) {
                label.setText(label.getText().replace(project, ""));
            } else if (node instanceof javafx.scene.text.Text text && text.getText().contains(project) && !text.textProperty().isBound()) {
                text.setText(text.getText().replace(project, ""));
            }
        });
        MainAction.visit(whole, node -> {
            String text = node instanceof javafx.scene.text.Text words ? words.getText() : text(node);
            if (text != null && text.contains(name)) throw new IllegalStateException("The picture would say who made it: " + text);
        });
    }

    /** The page ends where its last row with something on it does. */
    private static BufferedImage withoutTheEmptyEnd(BufferedImage image) {
        int last = image.getHeight() - 1;
        // The scroll bar and the edge of the window are not the page.
        int right = image.getWidth() - (int) (24 * SCALE);
        int left = (int) (4 * SCALE);
        while (last > 100 && isPlain(image, last, left, right)) last--;
        return image.getSubimage(0, 0, image.getWidth(), Math.min(image.getHeight(), last + (int) (MARGIN * SCALE)));
    }

    private static boolean isPlain(BufferedImage image, int row, int left, int right) {
        int colour = image.getRGB(left, row);
        for (int x = left; x < right; x++) if (image.getRGB(x, row) != colour) return false;
        return true;
    }

    private static void write(BufferedImage image, Path file) throws Exception {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ImageWriteParam quality = writer.getDefaultWriteParam();
        quality.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        quality.setCompressionQuality(0.88f);
        Files.deleteIfExists(file);
        try (var stream = ImageIO.createImageOutputStream(file.toFile())) {
            writer.setOutput(stream);
            writer.write(null, new IIOImage(image, null, null), quality);
        } finally { writer.dispose(); }
        System.out.println("captura " + file.getFileName() + " " + image.getWidth() + "x" + image.getHeight());
    }

    // ---- The JavaFX thread -------------------------------------------------------------------

    private void settle() throws Exception {
        for (int turn = 0; turn < 4; turn++) {
            fx(() -> { root.applyCss(); root.layout(); return null; });
            Thread.sleep(30);
        }
    }

    private static <T> T fx(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(60, TimeUnit.SECONDS);
    }
}
