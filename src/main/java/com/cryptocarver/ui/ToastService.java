package com.cryptocarver.ui;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;
import java.util.Objects;

/** Non-blocking, short-lived feedback surface for reversible shell actions. */
public final class ToastService {
    private static final double ABOVE_THE_STATUS = 40, WIDEST = 520;

    private ToastService() { }

    public static ToastHandle show(Node owner, String message) { return show(owner, message, null); }

    public static ToastHandle show(Node owner, String message, Runnable undo) { return show(owner, message, undo, () -> { }); }

    /** {@code gone} runs when the notice leaves, for what is only kept while it can be undone. */
    static ToastHandle show(Node owner, String message, Runnable undo, Runnable gone) {
        Objects.requireNonNull(owner, "owner");
        if (!(owner.getScene() != null && owner.getScene().getRoot() instanceof Pane root)) {
            gone.run();
            return ToastHandle.empty();
        }
        Label text = new Label(message == null ? "" : message);
        text.setMaxWidth(WIDEST);
        HBox box = new HBox(10, text);
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("cc-toast");
        if (undo != null) {
            Button action = new Button(com.cryptocarver.service.I18nService.getInstance().text("toast.undo"));
            action.getStyleClass().add("cc-toast-action");
            action.setOnAction(event -> { undo.run(); remove(root, box); gone.run(); });
            box.getChildren().add(action);
        }
        // As big as what it says: stretched over the window it would take every click until it went away.
        box.setMaxSize(javafx.scene.layout.Region.USE_PREF_SIZE, javafx.scene.layout.Region.USE_PREF_SIZE);
        StackPane.setAlignment(box, Pos.BOTTOM_CENTER);
        StackPane.setMargin(box, new javafx.geometry.Insets(0, 18, ABOVE_THE_STATUS, 18));
        root.getChildren().add(box);
        FadeTransition in = new FadeTransition(Duration.millis(140), box);
        in.setFromValue(0); in.setToValue(1); in.play();
        PauseTransition pause = new PauseTransition(Duration.seconds(undo == null ? 4 : 8));
        pause.setOnFinished(event -> { remove(root, box); gone.run(); });
        pause.play();
        return new ToastHandle(() -> { pause.stop(); remove(root, box); gone.run(); });
    }

    private static void remove(Pane root, Node node) {
        if (!root.getChildren().contains(node)) return;
        FadeTransition out = new FadeTransition(Duration.millis(120), node);
        out.setToValue(0);
        out.setOnFinished(event -> root.getChildren().remove(node));
        out.play();
    }

    public record ToastHandle(Runnable dismissAction) {
        static ToastHandle empty() { return new ToastHandle(() -> { }); }
        public void dismiss() { if (dismissAction != null) dismissAction.run(); }
    }
}
