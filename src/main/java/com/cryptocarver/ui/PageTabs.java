package com.cryptocarver.ui;

import javafx.beans.value.ChangeListener;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.Region;

import java.util.Optional;

/**
 * Tabs that ask for the height the open one needs at the width it gets. A plain {@link TabPane} measures them
 * as if every text fitted in one line, and what a longer text takes is then missing at the bottom; it also keeps
 * the height of the tallest tab, and a short one is then followed by blank space to scroll through.
 */
public final class PageTabs extends TabPane {
    public PageTabs() {
        getSelectionModel().selectedItemProperty().addListener((selected, before, tab) -> {
            if (before != null && before.getContent() instanceof Parent closed) closed.needsLayoutProperty().removeListener(changed);
            if (tab != null && tab.getContent() instanceof Parent content) content.needsLayoutProperty().addListener(changed);
            requestLayout();
        });
    }

    /** The plain control keeps to itself that what is inside has another height, and a long result was cut. */
    private final ChangeListener<Boolean> changed = (needs, before, now) -> {
        if (now) requestLayout();
    };

    @Override
    public Orientation getContentBias() {
        return Orientation.HORIZONTAL;
    }

    /** Counted from the parts: what the plain control remembers of its contents may be from before they had a width. */
    @Override
    protected double computePrefHeight(double width) {
        Tab open = getSelectionModel().getSelectedItem();
        Optional<Node> header = getChildrenUnmodifiable().stream()
                .filter(part -> part.getStyleClass().contains("tab-header-area")).findFirst();
        if (open == null || open.getContent() == null || header.isEmpty()) return super.computePrefHeight(width);
        Node content = open.getContent();
        double around = snappedTopInset() + snappedBottomInset();
        if (content.getParent() instanceof Region area) around += area.snappedTopInset() + area.snappedBottomInset();
        return around + snapSizeY(header.get().prefHeight(-1)) + snapSizeY(content.prefHeight(width));
    }
}
