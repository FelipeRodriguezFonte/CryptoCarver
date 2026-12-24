package com.cryptocarver.ui;

import com.cryptocarver.model.ClipboardEntry;
import com.cryptocarver.model.ClipboardEntry.Format;
import com.cryptocarver.model.OperationFact;
import com.cryptocarver.model.OperationFact.Kind;
import com.cryptocarver.model.OperationFacts;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Turns an operation into what the Shelf keeps of it: the result and what is needed to use it again. */
final class ShelfCapture {
    /** More than this is the contents of a report and not what an operation works with. */
    private static final int COMPANIONS = 12;
    private static final int LONGEST = 20_000;

    private ShelfCapture() { }

    /** How the value is called on the page it comes from. */
    static String nameOf(String value, List<OperationFact> facts, String operation) {
        OperationFact sought = OperationFact.of("Result", value, Kind.OUTPUT, null);
        return facts.stream().filter(fact -> fact.kind() == Kind.OUTPUT && fact.sameValueAs(sought)).map(OperationFact::name).findFirst()
                .orElseGet(() -> value.strip().indexOf('\n') > 0 && Format.inferFormat(value) == Format.TEXT ? "Report" : OperationFacts.resultName(operation));
    }

    /** The key, the IV, the tag and the rest of what goes with {@code main}, in its same group. */
    static List<ClipboardEntry> companions(ClipboardEntry main, List<OperationFact> facts) {
        OperationFact result = OperationFact.of("Result", main.getValue(), Kind.OUTPUT, null);
        List<ClipboardEntry> companions = new ArrayList<>();
        for (OperationFact fact : facts) {
            if (fact.sameValueAs(result) || !isReusable(fact)) continue;
            companions.add(new ClipboardEntry(fact.name(), fact.value(), fact.encoding(), fact.classification(),
                    main.getSourceOperation(), main.getAlgorithm()).beside(main));
        }
        return companions.size() > COMPANIONS ? companions.subList(0, COMPANIONS) : companions;
    }

    static String newGroup() { return UUID.randomUUID().toString(); }

    private static boolean isReusable(OperationFact fact) {
        if (fact.kind() == Kind.SETTING || fact.value().length() > LONGEST || OperationFacts.isPassword(fact)
                || PrivateKeyMaterialDetector.containsPrivateMaterial(fact.value(), 0)) return false;
        // What was typed can be needed again whatever it is; of what came out, only what is data.
        return fact.kind() == Kind.INPUT || fact.encoding() != Format.TEXT && fact.encoding() != Format.JSON;
    }
}
