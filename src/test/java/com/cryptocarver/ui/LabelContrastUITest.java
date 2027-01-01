package com.cryptocarver.ui;

import com.cryptocarver.model.ThemePreference;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Accordion;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TabPane;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.Background;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("ui")
@EnabledIfSystemProperty(named = "runUiTests", matches = "true")
class LabelContrastUITest {
    private static final List<ThemePreference> THEMES = java.util.Arrays.stream(ThemePreference.values())
            .filter(theme -> theme != ThemePreference.SYSTEM).toList();

    private record Finding(ThemePreference theme, String module, String label, double ratio) { }

    @BeforeAll static void startFx() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        try { Platform.startup(() -> { Platform.setImplicitExit(false); latch.countDown(); }); }
        catch (IllegalStateException alreadyStarted) { latch.countDown(); }
        assertTrue(latch.await(15, TimeUnit.SECONDS));
    }

    @Test void visibleLabelsHaveAccessibleContrast() throws Exception {
        List<Finding> findings = new ArrayList<>();
        fx(() -> {
            try {
                FXMLLoader loader = UiTestFxml.productionLoader("/fxml/main-view-modern.fxml");
                Parent root = loader.load();
                ModernMainController controller = loader.getController();
                Stage stage = new Stage();
                Scene scene = new Scene(root, 1400, 900);
                scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
                stage.setScene(scene);
                stage.show();
                for (ThemePreference theme : THEMES) {
                    useTheme(scene, theme);
                    measure(root, theme, "Shell", findings);
                    for (String module : List.of("Generic", "Symmetric Keys", "Symmetric Ciphers", "History", "Saved Sessions")) {
                        controller.navigateToModule(module);
                        root.applyCss(); root.layout();
                        measure(root, theme, module, findings);
                    }
                }
                stage.close();
            } catch (Exception e) { throw new RuntimeException(e); }
        });
        assertTrue(findings.isEmpty(), "Visible labels below 3:1: " + findings.stream().distinct().toList());
    }

    @Test void navigationTreeCaptionsAndDisclosureArrowsHaveContrastInEveryTheme() throws Exception {
        List<Finding> findings = new ArrayList<>();
        fx(() -> {
            SidePanel panel = new SidePanel();
            panel.updateContent(NavigationRail.Section.KEYS);
            Parent root = new javafx.scene.layout.VBox(panel);
            Scene scene = new Scene(root, 400, 700);
            Stage stage = new Stage();
            stage.setScene(scene);
            try {
                stage.show();
                for (ThemePreference theme : THEMES) {
                    useTheme(scene, theme);
                    root.applyCss(); root.layout();
                    var trees = panel.lookupAll(".navigation-tree");
                    assertTrue(!trees.isEmpty(), "Navigation tree must be measured");
                    javafx.scene.control.TreeView<?> tree = (javafx.scene.control.TreeView<?>) trees.iterator().next();
                    tree.getRoot().getChildren().forEach(item -> item.setExpanded(true));
                    root.applyCss(); root.layout();
                    for (boolean selected : List.of(false, true)) {
                        if (selected) tree.getSelectionModel().select(0);
                        else tree.getSelectionModel().clearSelection();
                        root.applyCss(); root.layout();
                        assertTrue(tree.lookupAll(".tree-cell").stream().anyMatch(node ->
                                node instanceof javafx.scene.control.TreeCell<?> cell && !cell.isEmpty()),
                                "Real navigation cells must be visible");
                        measure(root, theme, "Navigation tree selected=" + selected, findings);
                        for (Node arrow : tree.lookupAll(".tree-disclosure-node > .arrow")) {
                            if (!visible(arrow) || !(arrow instanceof javafx.scene.layout.Region region)) continue;
                            Color foreground = paintColor(region.getBackground().getFills().get(region.getBackground().getFills().size() - 1).getFill());
                            assertTrue(contrast(foreground, effectiveBackground(arrow.getParent())) >= 3.0,
                                    "Navigation disclosure arrow contrast: " + theme);
                        }
                    }
                }
            } finally { stage.close(); stage.setScene(null); }
        });
        assertTrue(findings.isEmpty(), "Navigation captions below 3:1: " + findings);
    }

    @Test void icsfLabelsAndTabCaptionsHaveContrastInEveryTheme() throws Exception {
        List<Finding> findings = new ArrayList<>();
        fx(() -> {
            for (String pane : List.of("icsf_token", "icsf_batch", "icsf_compare", "icsf_keywrap")) {
                measureIcsfPane(pane, findings);
            }
        });
        assertTrue(findings.isEmpty(), "ICSF text below its contrast threshold: " + findings.stream().distinct().toList());
    }

    /** A click leaves only the underline; the keyboard gets a ring round the name of the tab, never round the page. */
    @Test void onlyTheKeyboardDrawsARingAndItGoesRoundTheTab() throws Exception {
        fx(() -> {
            for (TabPane tabs : List.of(new TabPane(), new PageTabs())) {
                tabs.getTabs().addAll(new javafx.scene.control.Tab("One"), new javafx.scene.control.Tab("Two"));
                javafx.scene.layout.VBox card = new javafx.scene.layout.VBox(tabs);
                card.getStyleClass().add("result-card");
                Scene scene = new Scene(card, 400, 300);
                for (ThemePreference theme : THEMES) {
                    useTheme(scene, theme);
                    // The window only gets the focus if the system activates it, so the states are set by hand.
                    tabs.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("focused"), true);
                    card.applyCss(); card.layout();
                    javafx.scene.layout.Region ring = (javafx.scene.layout.Region) tabs.lookup(".tab:selected .focus-indicator");
                    assertTrue(tabs.getBorder() == null, theme + ": no ring round the page");
                    assertTrue(ring.getBorder() == null || ring.getBorder().getStrokes().stream()
                            .allMatch(stroke -> Color.TRANSPARENT.equals(stroke.getTopStroke())), theme + ": no ring after a click");

                    tabs.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("focus-visible"), true);
                    card.applyCss();
                    assertTrue(tabs.getBorder() == null, theme + ": no ring round the page");
                    Color seen = (Color) ring.getBorder().getStrokes().get(0).getTopStroke();
                    assertTrue(contrast(seen, effectiveBackground(ring)) >= 3.0, theme + ": the ring has to be seen");
                    tabs.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("focus-visible"), false);
                }
            }
        });
    }

    @Test void moduleTabCaptionsHaveContrastInEveryTheme() throws Exception {
        List<Finding> findings = new ArrayList<>();
        fx(() -> {
            for (String view : List.of("asn1", "certificates", "emv", "keys",
                    "main-view-modern")) {
                Parent root = view.equals("main-view-modern") ? loadPane(view) : asPages(loadPane(view));
                Scene scene = new Scene(root, 1400, 900);
                for (ThemePreference theme : THEMES) {
                    useTheme(scene, theme);
                    List<TabPane> checked = new ArrayList<>();
                    visitTabs(root, tabs -> {
                        if (view.equals("main-view-modern") && !"inspectorTabs".equals(tabs.getId())) return;
                        checked.add(tabs);
                        for (var selected : tabs.getTabs()) {
                            tabs.getSelectionModel().select(selected);
                            root.applyCss();
                            checkTabCaptions(tabs, theme, view + " / " + selected.getText(), findings);
                        }
                    });
                    int expected = switch (view) {
                        case "certificates" -> 2;
                        case "emv" -> 4;
                        case "keys" -> 8;
                        default -> 1;
                    };
                    assertTrue(checked.size() == expected, "Expected " + expected + " tab panes in " + view
                            + ", measured " + checked.size());
                }
            }
        });
        assertTrue(findings.isEmpty(), "Module tab captions below 4.5:1: " + findings);
    }

    @Test void dropdownsTablesAndPromptsHaveContrastInEveryTheme() throws Exception {
        fx(() -> {
            javafx.scene.control.ComboBox<String> combo = new javafx.scene.control.ComboBox<>();
            combo.getItems().add("AES-256");
            combo.setValue("AES-256");
            javafx.scene.control.TableView<String> table = new javafx.scene.control.TableView<>();
            javafx.scene.control.TableColumn<String, String> column = new javafx.scene.control.TableColumn<>("Name");
            column.setCellValueFactory(row -> new javafx.beans.property.SimpleStringProperty(row.getValue()));
            table.getColumns().add(column);
            table.getItems().addAll("first", "second");
            javafx.scene.control.TextField prompt = new javafx.scene.control.TextField();
            prompt.setPromptText("Hex key");
            Parent root = new javafx.scene.layout.VBox(new Label("focus"), combo, prompt, table);
            Scene scene = new Scene(root, 600, 400);
            Stage stage = new Stage();
            stage.setScene(scene);
            try {
                stage.show();
                for (ThemePreference theme : THEMES) {
                    useTheme(scene, theme);
                    table.getSelectionModel().select(0);
                    root.applyCss(); root.layout();
                    boolean dark = theme.isDark();
                    if (dark) assertTrue(luminance(effectiveBackground(table)) < .2, "White table in the dark theme");
                    int cells = 0;
                    for (Node node : descendants(root)) {
                        if (!(node instanceof javafx.scene.control.IndexedCell<?> cell)
                                || cell.getText() == null || cell.getText().isBlank()) continue;
                        cells++;
                        double ratio = contrast((Color) cell.getTextFill(), effectiveBackground(cell));
                        assertTrue(ratio >= 4.5, theme + " '" + cell.getText() + "' contrast " + ratio);
                    }
                    assertTrue(cells >= 3, "The dropdown value and both rows must be measured, got " + cells);
                    if (!dark) continue; // The light prompt is the JavaFX default, unchanged here.
                    Node text = descendants(prompt).stream().filter(node -> node instanceof javafx.scene.text.Text t
                            && "Hex key".equals(t.getText())).findFirst().orElseThrow();
                    double ratio = contrast((Color) ((javafx.scene.text.Text) text).getFill(), effectiveBackground(prompt));
                    assertTrue(ratio >= 4.5, theme + " prompt contrast " + ratio);
                }
            } finally { stage.close(); }
        });
    }

    @Test void menusFollowTheTheme() throws Exception {
        fx(() -> {
            var item = new javafx.scene.control.MenuItem("Copy");
            var menu = new javafx.scene.control.ContextMenu(item);
            Label owner = new Label("owner");
            owner.setContextMenu(menu);
            Parent root = new javafx.scene.layout.VBox(owner);
            Scene scene = new Scene(root, 400, 300);
            Stage stage = new Stage();
            stage.setScene(scene);
            try {
                stage.show();
                for (ThemePreference theme : THEMES) {
                    useTheme(scene, theme);
                    root.applyCss();
                    menu.show(owner, javafx.geometry.Side.BOTTOM, 0, 0);
                    Parent shown = menu.getScene().getRoot();
                    shown.applyCss(); shown.layout();
                    Label caption = (Label) descendants(shown).stream()
                            .filter(node -> node instanceof Label l && "Copy".equals(l.getText())).findFirst().orElseThrow();
                    Color background = effectiveBackground(caption);
                    double ratio = contrast((Color) caption.getTextFill(), background);
                    menu.hide();
                    assertTrue(ratio >= 4.5, theme + " menu contrast " + ratio);
                    assertTrue(luminance(background) < .2 == theme.isDark(), theme + " menu background " + background);
                }
            } finally { stage.close(); }
        });
    }

    private static void visitTabs(Node node, Consumer<TabPane> visit) {
        if (node instanceof TabPane tabs) {
            visit.accept(tabs);
        } else if (node instanceof Accordion accordion) {
            for (TitledPane pane : accordion.getPanes()) {
                pane.setAnimated(false);
                accordion.setExpandedPane(pane);
                visitTabs(pane, visit);
            }
        } else if (node instanceof TitledPane pane) {
            pane.setAnimated(false);
            pane.setExpanded(true);
            visitTabs(pane.getContent(), visit);
        } else if (node instanceof ScrollPane scroll) {
            visitTabs(scroll.getContent(), visit);
        } else if (node instanceof SplitPane split) {
            split.getItems().forEach(child -> visitTabs(child, visit));
        } else if (node instanceof Parent parent && !(parent instanceof Control)) {
            parent.getChildrenUnmodifiable().forEach(child -> visitTabs(child, visit));
        }
    }

    private void measureIcsfPane(String pane, List<Finding> findings) {
        TitledPane root = loadPane(pane);
        root.setAnimated(false);
        root.setExpanded(true);
        Scene scene = new Scene(root, 1000, 900);
        TabPane tabs = (TabPane) root.getContent().lookup(".tab-pane");
        assertTrue((tabs == null) == pane.equals("icsf_compare"),
                "Expected tab layout for " + pane);

        for (ThemePreference theme : THEMES) {
            useTheme(scene, theme);
            if (tabs == null) {
                measure(root, theme, pane, findings);
                continue;
            }
            for (var selected : tabs.getTabs()) {
                tabs.getSelectionModel().select(selected);
                String view = pane + " / " + selected.getText();
                measure(root, theme, view, findings);
                checkTabCaptions(tabs, theme, view, findings);
            }
        }
    }

    private static <T extends Parent> T loadPane(String view) {
        try {
            return UiTestFxml.productionLoader("/fxml/" + view + ".fxml").load();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** As the application shows them: one operation at a time, on the background of the window. */
    private static Parent asPages(Parent module) {
        OperationPages.install(module);
        Parent window = new javafx.scene.layout.VBox(module);
        window.getStyleClass().add("main-content-vbox");
        // ASN.1 is a page of another module.
        if (module instanceof TitledPane) window.getStyleClass().add(OperationPages.STYLE_CLASS);
        return window;
    }

    private void useTheme(Scene scene, ThemePreference theme) {
        List<String> sheets = new ArrayList<>(List.of("/css/styles.css"));
        sheets.addAll(theme.stylesheets());
        scene.getStylesheets().setAll(sheets.stream().map(sheet -> getClass().getResource(sheet).toExternalForm()).toList());
    }

    private static void checkTabCaptions(TabPane tabs, ThemePreference theme, String view, List<Finding> findings) {
        var captions = tabs.lookupAll(".tab-label");
        // A tab may hold tabs of its own, as the token detail of the ICSF batch does: those are measured too.
        int expected = tabs.lookupAll(".tab-pane").stream().mapToInt(pane -> ((TabPane) pane).getTabs().size()).sum();
        assertTrue(expected >= tabs.getTabs().size() && captions.size() == expected,
                "All tab captions must be measured: " + view + ", " + captions.size() + " of " + expected);
        for (Node node : captions) {
            Label caption = (Label) node;
            double ratio = contrast((Color) caption.getTextFill(), effectiveBackground(caption));
            if (ratio < 4.5) findings.add(new Finding(theme, view, caption.getText(), ratio));
        }
    }

    private static void measure(Parent root, ThemePreference theme, String module, List<Finding> findings) {
        root.applyCss(); root.layout();
        for (Node node : descendants(root)) {
            if (!(node instanceof Label || node instanceof javafx.scene.control.TreeCell<?>)) continue;
            javafx.scene.control.Labeled label = (javafx.scene.control.Labeled) node;
            if (label.getText() == null || label.getText().isBlank() || !visible(label)) continue;
            Color foreground = label.getTextFill() instanceof Color c ? c : null;
            Color background = effectiveBackground(label);
            if (foreground == null || background == null) continue;
            double ratio = contrast(foreground, background);
            if (ratio < 3.0) {
                String id = label.getId() == null ? "" : "#" + label.getId();
                StringBuilder ownerPath = new StringBuilder();
                for (Node p=label.getParent(); p!=null && p!=root; p=p.getParent()) {
                    if (!ownerPath.isEmpty()) ownerPath.append(" <- ");
                    ownerPath.append(p.getClass().getSimpleName());
                    if (p.getId()!=null) ownerPath.append('#').append(p.getId());
                    if (!p.getStyleClass().isEmpty()) ownerPath.append(p.getStyleClass());
                }
                String owner = ownerPath.toString();
                findings.add(new Finding(theme, module, id + label.getStyleClass() + " parent=" + owner
                        + " fg=" + foreground + " bg=" + background, ratio));
            }
        }
    }
    private static boolean visible(Node n) {
        for (Node p=n; p!=null; p=p.getParent()) if (!p.isVisible() || (p instanceof javafx.scene.layout.Region r && (r.getWidth() <= 0 || r.getHeight() <= 0))) return false;
        return true;
    }
    private static Color effectiveBackground(Node node) {
        for (Node p=node; p!=null; p=p.getParent()) if (p instanceof javafx.scene.layout.Region r) {
            Background bg=r.getBackground();
            // The last fill is painted on top; earlier ones are borders and shadows.
            if (bg!=null) for (int i=bg.getFills().size()-1; i>=0; i--) {
                Color c = paintColor(bg.getFills().get(i).getFill());
                if (c != null && c.getOpacity() >= 1) return c;
            }
        }
        return Color.WHITE;
    }
    /** A solid colour, or the average of a gradient's stops. */
    private static Color paintColor(javafx.scene.paint.Paint paint) {
        if (paint instanceof Color c) return c;
        List<javafx.scene.paint.Stop> stops = paint instanceof javafx.scene.paint.LinearGradient g ? g.getStops()
                : paint instanceof javafx.scene.paint.RadialGradient g ? g.getStops() : List.of();
        if (stops.isEmpty()) return null;
        double r=0, g=0, b=0, o=1;
        for (javafx.scene.paint.Stop stop : stops) {
            r+=stop.getColor().getRed(); g+=stop.getColor().getGreen(); b+=stop.getColor().getBlue();
            o=Math.min(o, stop.getColor().getOpacity());
        }
        return new Color(r/stops.size(), g/stops.size(), b/stops.size(), o);
    }
    private static double contrast(Color a, Color b) {
        double x=luminance(a), y=luminance(b); return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);
    }
    private static double luminance(Color c) {
        double r=linear(c.getRed()), g=linear(c.getGreen()), b=linear(c.getBlue()); return .2126*r+.7152*g+.0722*b;
    }
    private static double linear(double c) { return c <= .04045 ? c/12.92 : Math.pow((c+.055)/1.055,2.4); }
    private static List<Node> descendants(Node root) {
        List<Node> all=new ArrayList<>(); all.add(root); if(root instanceof Parent p) p.getChildrenUnmodifiable().forEach(n->all.addAll(descendants(n))); return all;
    }
    private static void fx(Runnable action) throws Exception {
        CountDownLatch latch=new CountDownLatch(1); java.util.concurrent.atomic.AtomicReference<Throwable> failure=new java.util.concurrent.atomic.AtomicReference<>();
        Platform.runLater(()->{try{action.run();}catch(Throwable t){failure.set(t);}finally{latch.countDown();}});
        assertTrue(latch.await(90,TimeUnit.SECONDS),"FX thread timed out"); if(failure.get()!=null) throw new AssertionError(failure.get());
    }
}
