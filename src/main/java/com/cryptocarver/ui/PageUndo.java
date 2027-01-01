package com.cryptocarver.ui;

import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * What the pages held before something replaced it, to put it back. Results are not put back, they are
 * blanked: part of what a result needs is not in its text, and one that stays has to be of the data
 * that is beside it. The keys that a page generated are the exception, since no data gives them again.
 */
final class PageUndo {
    private static final String OWN_DATA = "cryptocarver.ownData";

    private interface Held {
        boolean changed();

        /** Whether losing it is losing something that somebody gave. */
        boolean mattered();

        void putBack();
    }

    private final List<Held> controls = new ArrayList<>();
    private final List<Held> results = new ArrayList<>();
    private final List<Held> ownData = new ArrayList<>();

    /**
     * For the data of a page that no field holds, such as a file that was read or a key: without it, the
     * fields would say one thing and the operation would use another. Called with the page just made.
     */
    static <T> void remember(Node node, Supplier<T> read, Consumer<T> write) {
        if (node != null) node.getProperties().put(OWN_DATA, new OwnData<>(read, write, read.get()));
    }

    static PageUndo of(Node place) {
        PageUndo now = new PageUndo();
        MainAction.visit(place, now::keep);
        return now;
    }

    private void keep(Node node) {
        if (node.getProperties().get(OWN_DATA) instanceof OwnData<?> data) ownData.add(data.now());
        if (node instanceof TextInputControl field) {
            // What is inside a list follows its value, and the value in groups follows its area.
            if (field.textProperty().isBound() || field instanceof GroupedHexArea
                    || field.getParent() instanceof ComboBoxBase<?> || field.getParent() instanceof Spinner<?>) return;
            if (isResult(field)) results.add(new Result(field, textOf(field)));
            else controls.add(new Text(field, textOf(field)));
        } else if (insideCard(node)) {
            return;
        } else if (node instanceof CheckBox check) {
            if (!check.selectedProperty().isBound()) controls.add(new Check(check, check.isSelected(), check.isIndeterminate()));
        } else if (node instanceof RadioButton radio) {
            if (!radio.selectedProperty().isBound()) controls.add(new Radio(radio, radio.isSelected()));
        } else if (node instanceof ComboBox<?> list) {
            controls.add(Choice.of(list));
        }
    }

    /** Whether something that was given is no longer there. */
    boolean lostData() {
        return java.util.stream.Stream.of(controls, ownData).flatMap(List::stream).anyMatch(held -> held.changed() && held.mattered());
    }

    void putBack() {
        // Choosing in a list can write in the fields, and writing in a field can choose in a list.
        for (int pass = 0; pass < 4 && controls.stream().anyMatch(Held::changed); pass++) {
            for (boolean texts : new boolean[] {false, true}) {
                for (Held held : controls) if (held instanceof Text == texts && held.changed()) held.putBack();
            }
        }
        for (Held held : results) if (held.changed()) held.putBack();
        for (Held held : ownData) if (held.changed()) held.putBack();
    }

    private static boolean isResult(TextInputControl field) {
        return !field.isEditable() && (ResultAreaTracker.isNamedAsOutput(field) || insideCard(field)) && !isGeneratedKey(field);
    }

    private static boolean isGeneratedKey(TextInputControl field) {
        return field instanceof TextArea area && (ResultAreaTracker.isKeyPairResultArea(area) || "generatedKeyField".equals(area.getId()));
    }

    private static boolean insideCard(Node node) {
        for (Node up = node; up != null; up = up.getParent()) if (up instanceof ResultCard) return true;
        return false;
    }

    private static String textOf(TextInputControl field) { return field.getText() == null ? "" : field.getText(); }

    private record Text(TextInputControl field, String text) implements Held {
        @Override public boolean changed() { return !text.equals(textOf(field)); }

        @Override public boolean mattered() { return !text.isBlank() && !text.equals(PageTools.initialText(field)); }

        @Override public void putBack() { field.setText(text); }
    }

    private record Result(TextInputControl field, String text) implements Held {
        @Override public boolean changed() { return !text.equals(textOf(field)); }

        @Override public boolean mattered() { return false; }

        @Override public void putBack() { field.clear(); }
    }

    private record Check(CheckBox check, boolean selected, boolean indeterminate) implements Held {
        @Override public boolean changed() { return check.isSelected() != selected || check.isIndeterminate() != indeterminate; }

        @Override public boolean mattered() { return false; }

        @Override public void putBack() {
            check.setIndeterminate(indeterminate);
            check.setSelected(selected);
        }
    }

    private record Radio(ToggleButton radio, boolean selected) implements Held {
        @Override public boolean changed() { return radio.isSelected() != selected; }

        @Override public boolean mattered() { return false; }

        @Override public void putBack() { radio.setSelected(selected); }
    }

    private record Choice<T>(ComboBox<T> list, List<T> items, T value) implements Held {
        static <T> Choice<T> of(ComboBox<T> list) { return new Choice<>(list, itemsOf(list), list.getValue()); }

        private static <T> List<T> itemsOf(ComboBox<T> list) {
            return list.getItems() == null ? List.of() : new ArrayList<>(list.getItems());
        }

        @Override public boolean changed() { return !Objects.equals(value, list.getValue()) || !items.equals(itemsOf(list)); }

        @Override public boolean mattered() { return false; }

        @Override public void putBack() {
            if (!items.equals(itemsOf(list))) list.getItems().setAll(items);
            if (!list.valueProperty().isBound()) list.setValue(value);
        }
    }

    private record OwnData<T>(Supplier<T> read, Consumer<T> write, T atFirst) {
        Held now() {
            T value = read.get();
            return new Held() {
                @Override public boolean changed() { return !Objects.equals(value, read.get()); }

                @Override public boolean mattered() { return !Objects.equals(value, atFirst); }

                @Override public void putBack() { write.accept(value); }
            };
        }
    }
}
