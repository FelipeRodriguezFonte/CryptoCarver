package com.cryptocarver.ui;

import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Window;

/** The scene of a secondary window, which looks like the window it was opened from: same theme, same typefaces. */
final class OwnedScene {
    private OwnedScene() { }

    static Scene of(Parent root, double width, double height, Window owner) {
        root.getStyleClass().add("secondary-window");
        Scene scene = new Scene(root, width, height);
        if (owner != null && owner.getScene() != null) {
            scene.getStylesheets().addAll(owner.getScene().getStylesheets());
        }
        return scene;
    }
}
