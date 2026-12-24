package com.cryptocarver.ui;

import com.cryptocarver.model.OperationFact;
import com.cryptocarver.model.OperationFact.Kind;
import com.cryptocarver.model.OperationFacts;
import com.cryptocarver.model.OperationResult;
import javafx.scene.Node;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * The data of the last result. What was typed is read when the operation ends, because the fields can change
 * afterwards; what the page shows of the result, once the page has finished writing it.
 */
final class PublishedFacts {
    private final Supplier<ResultCard> card;
    private OperationResult result;
    private List<OperationFact> typed = List.of();
    private List<OperationFact> settled;
    private Node pressed;
    private List<OperationFact> before;

    PublishedFacts(Supplier<ResultCard> card) { this.card = card; }

    /** Whoever starts something on the page. A button of the result does not run anything; Enter in a field, only itself. */
    void started(Node by, Node page) {
        if (by instanceof javafx.scene.control.TextInputControl) pressed = null;
        if (!(by instanceof javafx.scene.control.Button)) return;
        for (Node node = by; node != null; node = node.getParent()) if (node instanceof ResultCard) return;
        pressed = by;
        before = ScreenFacts.typed(page, by);
    }

    void published(OperationResult now, Node page) {
        result = now;
        settled = null;
        typed = page == null ? List.of() : pressed == null ? ScreenFacts.typed(page) : sinceStarted(ScreenFacts.typed(page, pressed));
        pressed = null;
        javafx.application.Platform.runLater(() -> {
            if (result == now && now != null) settled = read();
        });
    }

    /** What the operation wrote in the fields, like an IV it chose, came out of it. */
    private List<OperationFact> sinceStarted(List<OperationFact> now) {
        List<OperationFact> facts = new ArrayList<>();
        for (OperationFact fact : now) {
            OperationFact then = before.stream().filter(other -> other.id().equals(fact.id())).findFirst().orElse(null);
            facts.add(fact.kind() == Kind.SETTING || fact.sameValueAs(then) ? fact
                    : new OperationFact(fact.id(), fact.name(), fact.value(), Kind.OUTPUT, fact.classification(), fact.encoding()));
        }
        // And what it emptied when it finished, like a password, was there.
        before.stream().filter(fact -> now.stream().noneMatch(other -> other.id().equals(fact.id()))).forEach(facts::add);
        return facts;
    }

    void left() { pressed = null; }

    void cleared() {
        result = null;
        settled = null;
        typed = List.of();
    }

    /** Empty when that is not the last result. */
    List<OperationFact> of(OperationResult asked) {
        if (asked == null || asked != result) return List.of();
        return settled != null ? settled : read();
    }

    private List<OperationFact> read() { return OperationFacts.of(typed, result, ScreenFacts.shown(card.get(), result)); }
}
