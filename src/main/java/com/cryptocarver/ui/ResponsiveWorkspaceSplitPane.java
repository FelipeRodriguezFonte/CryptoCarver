package com.cryptocarver.ui;

import com.cryptocarver.model.AppSettings;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.Region;

/**
 * Sidebar, page and Inspector, with the dividers remembered. In a narrow window the sidebar
 * keeps only its icons. It owns layout state and nothing else, so the main controller goes on
 * addressing its FXML fields directly.
 */
public final class ResponsiveWorkspaceSplitPane extends SplitPane {
    private static final double SIDEBAR_COLLAPSE_WIDTH = 1000.0;
    private static final double SIDEBAR_MIN_WIDTH = 200.0;
    private static final double SIDEBAR_MAX_WIDTH = 300.0;
    /** Enough for the names of the operations. */
    private static final double SIDEBAR_USUAL_WIDTH = 256.0;
    private static final double CONTENT_MIN_WIDTH = 560.0;
    private static final double INSPECTOR_MIN_WIDTH = 260.0;

    private NavigationRail rail;
    private boolean narrow;
    private boolean unfoldWhenWide;
    private boolean restoring;

    public ResponsiveWorkspaceSplitPane() {
        getStyleClass().add("workspace-split-pane");
        widthProperty().addListener((observable, oldWidth, newWidth) -> {
            foldSidebarWhenNarrow(newWidth.doubleValue());
            if (oldWidth.doubleValue() <= 0) Platform.runLater(this::restoreDividerPositions);
        });
        Platform.runLater(this::installWhenReady);
    }

    private void installWhenReady() {
        if (getItems().size() < 3) return;
        Node sidebar = getItems().get(0);
        Node inspector = getItems().get(2);
        if (getItems().get(1) instanceof Region content) content.setMinWidth(CONTENT_MIN_WIDTH);
        if (sidebar instanceof Parent parent) {
            rail = parent.getChildrenUnmodifiable().stream()
                    .map(child -> child instanceof ScrollPane place ? place.getContent() : child).filter(NavigationRail.class::isInstance)
                    .map(NavigationRail.class::cast).findFirst().orElse(null);
        }
        // The page takes what the window gains.
        setResizableWithParent(sidebar, false);

        // Only what the user drags is remembered: folding a panel or resizing the window moves them too.
        ChangeListener<Number> first = (observable, oldValue, newValue) -> {
            if (isPressed() && !restoring && sidebar.isVisible() && !folded())
                AppSettings.getInstance().setWorkspaceTreeDividerPosition(newValue.doubleValue());
        };
        ChangeListener<Number> second = (observable, oldValue, newValue) -> {
            if (isPressed() && !restoring && inspector.isVisible())
                AppSettings.getInstance().setWorkspaceInspectorDividerPosition(newValue.doubleValue());
        };
        // A hidden panel must give its width to the page, whoever hides it.
        sidebar.visibleProperty().addListener((observable, before, visible) -> sizeSidebar());
        if (rail != null) rail.compactProperty().addListener((observable, before, compact) -> sizeSidebar());
        inspector.visibleProperty().addListener((observable, before, visible) -> sizeInspector());
        sizeSidebar();
        sizeInspector();
        if (getDividers().size() >= 2) {
            getDividers().get(0).positionProperty().addListener(first);
            getDividers().get(1).positionProperty().addListener(second);
        }
    }

    private boolean folded() { return rail != null && rail.isCompact(); }

    private void sizeSidebar() {
        if (!(getItems().get(0) instanceof Region sidebar)) return;
        if (!sidebar.isVisible()) limitWidth(sidebar, 0, 0);
        else if (folded()) limitWidth(sidebar, Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        else limitWidth(sidebar, SIDEBAR_MIN_WIDTH, SIDEBAR_MAX_WIDTH);
    }

    private void sizeInspector() {
        if (!(getItems().get(2) instanceof Region inspector)) return;
        if (inspector.isVisible()) limitWidth(inspector, INSPECTOR_MIN_WIDTH, Region.USE_COMPUTED_SIZE);
        else limitWidth(inspector, 0, 0);
    }

    /** A hidden panel keeps no width, so its divider rests on the edge instead of leaving an empty band. */
    private void limitWidth(Region panel, double smallest, double largest) {
        panel.setMinWidth(smallest);
        panel.setMaxWidth(largest);
        Platform.runLater(this::restoreDividerPositions);
    }

    private double sidebarPosition() {
        double chosen = AppSettings.getInstance().getWorkspaceTreeDividerPosition();
        boolean untouched = chosen == AppSettings.USUAL_TREE_DIVIDER_POSITION;
        return untouched && getWidth() > 0 ? Math.max(chosen, SIDEBAR_USUAL_WIDTH / getWidth()) : chosen;
    }

    private void restoreDividerPositions() {
        if (getDividers().size() < 2) return;
        restoring = true;
        try {
            setDividerPositions(
                    getItems().get(0).isVisible() && !folded()
                            ? sidebarPosition() : 0.0,
                    getItems().get(2).isVisible() ? AppSettings.getInstance().getWorkspaceInspectorDividerPosition() : 1.0);
        } finally {
            restoring = false;
        }
        foldSidebarWhenNarrow(getWidth());
    }

    /** Only crossing the limit folds or unfolds: in between, the user decides. */
    private void foldSidebarWhenNarrow(double width) {
        if (rail == null || width <= 0 || narrow == width < SIDEBAR_COLLAPSE_WIDTH) return;
        narrow = !narrow;
        if (narrow) {
            unfoldWhenWide = !rail.isCompact();
            rail.showSidePanel(false);
        } else if (unfoldWhenWide) {
            rail.showSidePanel(true);
        }
    }
}
