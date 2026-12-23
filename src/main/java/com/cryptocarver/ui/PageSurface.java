package com.cryptocarver.ui;

import javafx.scene.Node;
import javafx.scene.layout.Pane;

/**
 * What a page in two columns shares with the shell: a place for the format of its data, its result, and
 * the strip with its recipe and its buttons, which the shell keeps in sight while the page scrolls.
 * A page can lack the first, when it chooses no format, and the last.
 */
record PageSurface(Pane inputFormat, ResultCard result, Node actions) { }
