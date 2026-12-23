package com.cryptocarver.ui;

import com.cryptocarver.model.KeyboardShortcutEntry;
import com.cryptocarver.model.KeyboardShortcutRegistry;
import com.cryptocarver.model.PlatformShortcuts;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.UiText;
import javafx.animation.PauseTransition;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.transform.Scale;
import javafx.util.Duration;

import java.util.List;
import java.util.Map;

/**
 * The whole interface larger, for a projector or a recording, with the shortcuts that are pressed
 * written at the bottom. What is typed without a modifier key is never shown.
 */
final class PresentationMode {
    /** The interface is drawn as if the window had this width, whatever its real one. */
    private static final double REFERENCE_WIDTH = 1100;
    private static final double SMALLEST_SCALE = 1.25;
    private static final double LARGEST_SCALE = 2;
    private static final String STYLES = "/css/presentation.css";
    /** The editing keys belong to the system, so they are not in the registry. */
    private static final Map<KeyCode, String> EDITING = Map.of(KeyCode.C, "menu.copy", KeyCode.V, "menu.paste",
            KeyCode.X, "menu.cut", KeyCode.Z, "menu.undo", KeyCode.A, "menu.selectAll");

    private final StackPane root;
    private final List<Region> layers;
    private final Scale scale = new Scale(1, 1, 0, 0);
    private final Label keys = new Label();
    private final PauseTransition keysTime = new PauseTransition(Duration.seconds(2));
    private final EventHandler<KeyEvent> keyFilter = this::showKeys;
    private Scene scene;

    PresentationMode(StackPane root, Region... layers) {
        this.root = root;
        this.layers = List.of(layers);
        keys.getStyleClass().add("presentation-keys");
        keys.setMouseTransparent(true);
        keys.setVisible(false);
        keys.setManaged(false);
        keysTime.setOnFinished(event -> hideKeys());
    }

    boolean isOn() { return scene != null; }

    double factor() { return scale.getX(); }

    void enter() {
        if (isOn() || root.getScene() == null) return;
        scene = root.getScene();
        scene.getStylesheets().add(stylesheet());
        scene.addEventFilter(KeyEvent.KEY_PRESSED, keyFilter);
        scale.xProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
                () -> scaleFor(root.getWidth()), root.widthProperty()));
        scale.yProperty().bind(scale.xProperty());
        for (Region layer : layers) {
            StackPane.setAlignment(layer, Pos.TOP_LEFT);
            layer.setMinSize(0, 0);
            layer.maxWidthProperty().bind(root.widthProperty().divide(scale.xProperty()));
            layer.maxHeightProperty().bind(root.heightProperty().divide(scale.yProperty()));
            layer.getTransforms().add(scale);
        }
        if (!root.getChildren().contains(keys)) root.getChildren().add(keys);
        StackPane.setAlignment(keys, Pos.BOTTOM_CENTER);
        StackPane.setMargin(keys, new Insets(0, 0, 90, 0));
    }

    void leave() {
        if (!isOn()) return;
        scene.removeEventFilter(KeyEvent.KEY_PRESSED, keyFilter);
        scene.getStylesheets().remove(stylesheet());
        scene = null;
        for (Region layer : layers) {
            layer.getTransforms().remove(scale);
            layer.maxWidthProperty().unbind();
            layer.maxHeightProperty().unbind();
            layer.setMaxSize(Region.USE_COMPUTED_SIZE, Region.USE_COMPUTED_SIZE);
            layer.setMinSize(Region.USE_COMPUTED_SIZE, Region.USE_COMPUTED_SIZE);
            StackPane.setAlignment(layer, null);
        }
        scale.xProperty().unbind();
        scale.yProperty().unbind();
        scale.setX(1);
        scale.setY(1);
        hideKeys();
        root.getChildren().remove(keys);
        // The panels fold and unfold with the width, so it has to be the real one before they are restored.
        root.layout();
    }

    static double scaleFor(double width) {
        return Math.max(SMALLEST_SCALE, Math.min(LARGEST_SCALE, width / REFERENCE_WIDTH));
    }

    private void showKeys(KeyEvent event) {
        String text = describe(event);
        if (text.isEmpty()) return;
        keys.setText(text);
        keys.setVisible(true);
        keys.setManaged(true);
        keys.toFront();
        keysTime.playFromStart();
    }

    private void hideKeys() {
        keysTime.stop();
        keys.setVisible(false);
        keys.setManaged(false);
    }

    /** The shortcut with the name of what it does; empty for ordinary typing. */
    static String describe(KeyEvent event) {
        KeyCode code = event.getCode();
        if (code == null || code.isModifierKey() || code == KeyCode.UNDEFINED) return "";
        for (KeyboardShortcutEntry shortcut : KeyboardShortcutRegistry.getShortcuts()) {
            if (javafx.scene.input.KeyCombination.valueOf(shortcut.getKeyCombination()).match(event)) {
                return shortcut.getDisplayCombination() + "   " + UiText.localize(shortcut.getActionName());
            }
        }
        String action = EDITING.get(code);
        if (action == null || !event.isShortcutDown() || event.isShiftDown() || event.isAltDown()) return "";
        return PlatformShortcuts.display("Shortcut+" + code.getName()) + "   " + I18nService.getInstance().text(action);
    }

    private static String stylesheet() { return PresentationMode.class.getResource(STYLES).toExternalForm(); }
}
