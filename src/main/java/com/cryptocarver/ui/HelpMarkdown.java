package com.cryptocarver.ui;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/** Draws the small part of Markdown that the local help uses: headings, lists, tables and paragraphs. */
final class HelpMarkdown {
    private HelpMarkdown() { }

    /** One label per block. A first-level heading is left out: the caller already shows the title. */
    static List<Node> render(String markdown) {
        List<Node> blocks = new ArrayList<>();
        StringBuilder paragraph = new StringBuilder();
        for (String line : markdown.strip().split("\\R")) {
            String text = line.strip();
            if (text.isEmpty() || text.startsWith("#") || text.startsWith("- ") || text.startsWith("|")) {
                flush(paragraph, blocks);
            }
            if (text.isEmpty() || text.startsWith("# ")) continue;
            if (text.startsWith("#")) {
                blocks.add(block(plain(text.replaceFirst("^#+\\s*", "")), "help-heading"));
            } else if (text.startsWith("- ")) {
                paragraph.append("• ").append(text.substring(2));
            } else if (text.startsWith("|")) {
                String row = tableRow(text);
                if (!row.isEmpty()) blocks.add(block(plain(row), "help-paragraph"));
            } else {
                if (!paragraph.isEmpty()) paragraph.append(' ');
                paragraph.append(text);
            }
        }
        flush(paragraph, blocks);
        return blocks;
    }

    private static void flush(StringBuilder paragraph, List<Node> blocks) {
        if (paragraph.isEmpty()) return;
        blocks.add(block(plain(paragraph.toString()), "help-paragraph"));
        paragraph.setLength(0);
    }

    /** The cells of a row in one line; empty for the row of dashes under the header. */
    private static String tableRow(String line) {
        if (line.matches("[|:\\-\\s]+")) return "";
        return Arrays.stream(line.split("\\|")).map(String::strip).filter(cell -> !cell.isEmpty())
                .collect(Collectors.joining(" · "));
    }

    /** The text without its marks; a link keeps its address, which cannot be opened from here. */
    static String plain(String text) {
        return text.replaceAll("\\[([^\\]]+)]\\((https?://[^)]+)\\)", "$1 ($2)")
                .replaceAll("\\*\\*(.+?)\\*\\*", "$1")
                .replaceAll("`([^`]*)`", "$1");
    }

    private static Label block(String text, String styleClass) {
        Label label = new Label(text);
        label.setWrapText(true);
        // A long wrapped text must keep its full height; the scroll pane scrolls instead of eliding it.
        label.setMinHeight(Region.USE_PREF_SIZE);
        label.getStyleClass().add(styleClass);
        return label;
    }
}
