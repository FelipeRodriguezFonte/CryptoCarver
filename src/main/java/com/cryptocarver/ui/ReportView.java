package com.cryptocarver.ui;

import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.ReportWords;
import javafx.application.Platform;
import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** A report drawn as what it is: sections with names and values, each value ready to be copied. */
final class ReportView extends VBox {
    /** From here on a value goes under its name, with all the width for itself. */
    private static final int FITS_BESIDE = 38;
    private static final int LONGEST = 4000;
    /** Bytes that nobody reads one by one: the first ones are enough to know them by. */
    private static final int MANY = 260;
    /** The same for what comes in lines: a PEM block is all alike, another text is worth a longer look. */
    private static final int PEM_LINES = 4;
    private static final int LINES = 24;
    private static final double NAME_WIDTH = 170;

    private boolean waiting;
    /** Held here because the service only keeps a weak reference. */
    private Consumer<Locale> localeListener;

    ReportView() {
        getStyleClass().add("report-view");
        setMinWidth(0);
    }

    /** The text somebody else writes, drawn here whenever it changes. */
    void follow(TextFlow flow) {
        Runnable draw = () -> {
            String text = flow.getChildren().stream().filter(Text.class::isInstance)
                    .map(part -> ((Text) part).getText()).collect(Collectors.joining());
            List<ReportText.Block> read = ReportText.parse(text);
            show(!read.isEmpty() ? ReportText.localize(read)
                    : text.isBlank() ? List.of() : List.of(new ReportText.Note(text.strip(), ReportText.Tone.PLAIN)));
        };
        // It is written piece by piece: drawn once, with the last one.
        flow.getChildren().addListener((InvalidationListener) change -> {
            if (waiting) return;
            waiting = true;
            Platform.runLater(() -> {
                waiting = false;
                draw.run();
            });
        });
        localeListener = locale -> draw.run();
        I18nService.getInstance().addLocaleChangeListener(localeListener);
    }

    void show(List<ReportText.Block> blocks) {
        getChildren().setAll(blocks.stream().map(ReportView::draw).toList());
    }

    private static Node draw(ReportText.Block block) {
        if (block instanceof ReportText.Heading heading) return heading(heading.text());
        if (block instanceof ReportText.Row row) return row(row);
        if (block instanceof ReportText.Claim claim) return row(new ReportText.Row(claim.name(), claim.value(), ReportText.Tone.PLAIN));
        if (block instanceof ReportText.Note note) return note(note);
        if (block instanceof ReportText.Field field) return field(field);
        if (block instanceof ReportText.Bit bit) return bit(bit);
        if (block instanceof ReportText.Call call) return call(call);
        List<ReportText.Field> fields = ReportText.fields((ReportText.Layout) block);
        if (!fields.isEmpty()) return new VBox(fields.stream().map(ReportView::field).toArray(Node[]::new));
        String text = ((ReportText.Layout) block).text();
        return withCopy(value(text, "report-layout"), text);
    }

    /** "3. server-key" opens one of several alike, and has to be found at a glance while going down the page. */
    private static Node heading(String text) {
        Label heading = text(text, "report-heading");
        if (!text.matches("\\d+\\. \\S.*")) return heading;
        heading.getStyleClass().add("report-entry");
        VBox.setMargin(heading, new Insets(18, 0, 2, 0));
        return heading;
    }

    private static Node row(ReportText.Row row) {
        Label name = text(row.name(), "report-name");
        Label value = value(row.value(), "report-value");
        boolean material = isMaterial(row.value()) || row.value().matches("(?s)[{\\[]\n.*");
        if (material) value.getStyleClass().add("monospace-field");
        paint(value, row.tone());
        Node shown = material ? withCopy(value, row.value()) : value;
        return new Named(name, shown, row.value().length() <= FITS_BESIDE && !row.value().contains("\n"));
    }

    /** A row like the others, with its place in the block at the end of the line. */
    private static Node field(ReportText.Field field) {
        Label name = text(field.name(), "report-name");
        if (field.place().isEmpty()) return new Named(name, value(field.said(), "report-value"), true, true);
        Label place = text(field.place(), "report-place");
        place.setWrapText(false);
        place.setMinWidth(Region.USE_PREF_SIZE);
        String offset = ReportWords.name("Offset") + " " + field.place();
        place.setAccessibleText(offset);
        place.setTooltip(new Tooltip(offset));
        if (!isMaterial(field.value())) return new Named(name, placed(value(field.said(), "report-value"), place), true, true);
        Label value = value(field.value(), "report-value");
        value.getStyleClass().add("monospace-field");
        return new Named(name, new VBox(2, withCopy(value, field.value()), placed(text(field.meaning(), "report-name"), place)), false);
    }

    /** The ones that are off are told apart at a glance, and what each one means goes under it. */
    private static Node bit(ReportText.Bit bit) {
        Label state = text(bit.state(), bit.on() ? "report-value" : "report-name");
        Node shown = bit.help().isEmpty() ? state : new VBox(1, state, text(bit.help(), "report-name"));
        return new Named(text(bit.name(), "report-name"), shown, true, true);
    }

    /** What is copied are the keywords, which go as they are into the program that calls the service. */
    private static Node call(ReportText.Call call) {
        Label made = value(call.made(), "report-value");
        Label asked = value(call.parameter() + ": " + call.asked(), "report-name");
        made.getStyleClass().add("monospace-field");
        asked.getStyleClass().add("monospace-field");
        return new Named(text(call.name(), "report-name"),
                new VBox(2, made, withCopy(asked, call.asked()), text(call.detail(), "report-name")), true, true);
    }

    private static Node placed(Label shown, Label place) {
        HBox line = new HBox(8, shown, place);
        HBox.setHgrow(shown, Priority.ALWAYS);
        line.setAlignment(Pos.BASELINE_LEFT);
        return line;
    }

    /** A name with its value beside it or, when that has no room for one line, under it. */
    private static final class Named extends Region {
        private static final double GAP = 10;
        private final Label name;
        private final Node value;
        private final boolean brief;
        /** Rows of one table keep their columns: what does not fit in its own goes on in the next line of it. */
        private final boolean column;

        Named(Label name, Node value, boolean brief) { this(name, value, brief, false); }

        Named(Label name, Node value, boolean brief, boolean column) {
            this.name = name;
            this.value = value;
            this.brief = brief;
            this.column = column;
            getStyleClass().add("report-row");
            getChildren().addAll(name, value);
        }

        @Override
        public Orientation getContentBias() { return Orientation.HORIZONTAL; }

        private double room(double width) { return width - snappedLeftInset() - snappedRightInset(); }

        private boolean beside(double width) {
            return brief && (width < 0 || column && valueWidth(width) >= NAME_WIDTH || value.prefWidth(-1) <= room(width) - NAME_WIDTH - GAP);
        }

        private double valueWidth(double width) { return Math.max(0, room(width) - NAME_WIDTH - GAP); }

        private double baseline() { return Math.max(name.getBaselineOffset(), value.getBaselineOffset()); }

        @Override
        protected double computeMinWidth(double height) { return 0; }

        @Override
        protected double computePrefWidth(double height) {
            double wide = value.prefWidth(-1);
            return snappedLeftInset() + snappedRightInset() + (brief ? NAME_WIDTH + GAP + wide : Math.max(name.prefWidth(-1), wide));
        }

        @Override
        protected double computeMinHeight(double width) { return computePrefHeight(width); }

        @Override
        protected double computePrefHeight(double asked) {
            double width = asked < 0 && getWidth() > 0 ? getWidth() : asked;
            double around = snappedTopInset() + snappedBottomInset();
            if (!beside(width)) {
                double inside = width < 0 ? -1 : room(width);
                return snapSizeY(around + name.prefHeight(inside) + 1 + value.prefHeight(inside));
            }
            double line = baseline();
            return snapSizeY(around + Math.max(line - name.getBaselineOffset() + name.prefHeight(NAME_WIDTH),
                    line - value.getBaselineOffset() + value.prefHeight(width < 0 ? -1 : valueWidth(width))));
        }

        @Override
        protected void layoutChildren() {
            double left = snappedLeftInset();
            double top = snappedTopInset();
            double width = room(getWidth());
            if (beside(getWidth())) {
                double line = baseline();
                name.resizeRelocate(left, snapPositionY(top + line - name.getBaselineOffset()), NAME_WIDTH, name.prefHeight(NAME_WIDTH));
                double wide = valueWidth(getWidth());
                value.resizeRelocate(left + NAME_WIDTH + GAP, snapPositionY(top + line - value.getBaselineOffset()), wide, value.prefHeight(wide));
                return;
            }
            double tall = name.prefHeight(width);
            name.resizeRelocate(left, top, width, tall);
            value.resizeRelocate(left, snapPositionY(top + tall + 1), width, value.prefHeight(width));
        }
    }

    private static Node note(ReportText.Note note) {
        Label label = text(note.text(), "report-note");
        paint(label, note.tone());
        return label;
    }

    private static void paint(Label label, ReportText.Tone tone) {
        String style = switch (tone) {
            case GOOD -> "report-good";
            case BAD -> "report-bad";
            case WARNING -> "report-warning";
            case INFO, PLAIN -> null;
        };
        if (style == null) return;
        label.getStyleClass().add(style);
        // Not only with a colour.
        label.setText((tone == ReportText.Tone.GOOD ? "✓ " : tone == ReportText.Tone.BAD ? "✗ " : "⚠ ") + label.getText());
    }

    /** What is worth copying by itself: keys, blocks, digests, long numbers. */
    static boolean isMaterial(String value) {
        if (value.matches("\\d{4}-\\d{2}-\\d{2}T[\\d:.]+Z?")) return false;
        return value.matches("[0-9A-Fa-f]{6,}") || value.matches("[A-Za-z0-9+/=_\\-.:]{16,}") && value.matches(".*\\d.*") || value.contains("\n");
    }

    private static Node withCopy(Label shown, String value) {
        Button copy = new Button(I18nService.getInstance().text("resultPanel.action.copy"));
        copy.getStyleClass().addAll("quiet-button", "compact-button");
        copy.setMinWidth(Region.USE_PREF_SIZE);
        copy.setOnAction(event -> copy(value));
        HBox line = new HBox(8, shown, copy);
        String beginning = beginning(value);
        if (!beginning.equals(value)) {
            ToggleButton whole = wholeButton();
            Runnable draw = () -> {
                shown.setText(whole.isSelected() ? value : beginning);
                nameWhole(whole);
            };
            whole.setOnAction(event -> draw.run());
            draw.run();
            line.getChildren().add(1, whole);
        }
        HBox.setHgrow(shown, Priority.ALWAYS);
        line.setAlignment(Pos.BASELINE_LEFT);
        return line;
    }

    /** What is shown of a value until the reader asks for all of it; the value itself when it is short enough. */
    static String beginning(String value) {
        List<String> lines = value.lines().toList();
        int most = value.startsWith("-----BEGIN ") ? PEM_LINES : LINES;
        // One or two more lines take less than the button that would show them.
        if (lines.size() > most + 2) return String.join("\n", lines.subList(0, most)) + "\n…";
        return lines.size() == 1 && isMaterial(value) && value.length() > MANY ? value.substring(0, MANY) + "…" : value;
    }

    static ToggleButton wholeButton() {
        ToggleButton whole = new ToggleButton();
        whole.getStyleClass().addAll("quiet-button", "compact-button");
        whole.setMinWidth(Region.USE_PREF_SIZE);
        return whole;
    }

    static void nameWhole(ToggleButton whole) {
        whole.setText(I18nService.getInstance().text(whole.isSelected() ? "resultCard.less" : "resultCard.whole"));
    }

    private static Label value(String value, String style) {
        Label label = text(value.length() > LONGEST ? value.substring(0, LONGEST) + "…" : value, style);
        MenuItem copy = new MenuItem(I18nService.getInstance().text("resultPanel.action.copy"));
        copy.setOnAction(event -> copy(value));
        label.setContextMenu(new ContextMenu(copy));
        return label;
    }

    static void copy(String value) {
        ClipboardContent content = new ClipboardContent();
        content.putString(value);
        Clipboard.getSystemClipboard().setContent(content);
    }

    private static Label text(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        label.setMaxWidth(Double.MAX_VALUE);
        return label;
    }
}
