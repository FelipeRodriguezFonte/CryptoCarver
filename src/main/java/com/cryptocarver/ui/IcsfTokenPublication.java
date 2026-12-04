package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.Diagnostic;
import com.cryptocarver.crypto.icsf.IcsfText;
import com.cryptocarver.crypto.icsf.Origin;
import com.cryptocarver.crypto.icsf.ParseResult;
import com.cryptocarver.crypto.icsf.SummaryKey;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.OperationResult;

import java.util.ArrayList;
import java.util.List;

/**
 * The result an ICSF token analysis publishes, so it can join a session trail and be graded.
 *
 * <p>Details carry canonical codes, never localized text, so a rubric reads the same in any
 * language. The token itself is the input: evidence redacts inputs unless the student opts in.</p>
 */
final class IcsfTokenPublication {
    static final String OPERATION = "ICSF Token Analysis";

    private IcsfTokenPublication() { }

    /** Only for a successful parse; a failed one is not an analysis to record. */
    static OperationResult build(byte[] token, Origin origin, ParseResult result, String status) {
        List<OperationDetail> details = new ArrayList<>();
        details.add(OperationDetail.publicDetail("Token family", result.tokenFamily().code()));
        details.add(OperationDetail.publicDetail("Key type", result.code(SummaryKey.KEY_TYPE, "-")));
        details.add(OperationDetail.publicDetail("Key length", result.code(SummaryKey.KEY_LENGTH, "-")));
        details.add(OperationDetail.publicDetail("Origin", origin.name()));
        List<String> notes = new ArrayList<>();
        for (IcsfText note : result.provenanceNotes()) if (note.key() != null) notes.add(note.key());
        details.add(OperationDetail.publicDetail("Provenance notes", String.join(",", notes)));
        details.add(OperationDetail.publicDetail("Warnings", Integer.toString(result.warnings().size())));
        List<String> codes = new ArrayList<>();
        for (Diagnostic warning : result.warnings()) codes.add(warning.code().name());
        details.add(OperationDetail.publicDetail("Warning codes", String.join(",", codes)));
        return OperationResult.forOperation(OPERATION).input(token).details(details).status(status).build();
    }
}
