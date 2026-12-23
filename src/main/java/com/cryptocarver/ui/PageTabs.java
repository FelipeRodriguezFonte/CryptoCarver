package com.cryptocarver.ui;

import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;

import java.util.Objects;

/**
 * Tabs that ask for the height their texts need at the width they get. A plain {@link TabPane} measures them
 * as if every text fitted in one line, and what a longer text takes is then missing at the bottom.
 */
public final class PageTabs extends TabPane {
    @Override
    public Orientation getContentBias() {
        return Orientation.HORIZONTAL;
    }

    @Override
    protected double computePrefHeight(double width) {
        return super.computePrefHeight(width) + tallest(width) - tallest(-1);
    }

    private double tallest(double width) {
        return getTabs().stream().map(Tab::getContent).filter(Objects::nonNull)
                .mapToDouble((Node content) -> content.prefHeight(width)).max().orElse(0);
    }
}
