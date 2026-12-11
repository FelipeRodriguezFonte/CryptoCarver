package com.cryptocarver.ui;

import com.cryptocarver.crypto.icsf.Diagnostic;
import com.cryptocarver.crypto.icsf.IcsfHex;
import com.cryptocarver.crypto.icsf.IcsfMessages;
import com.cryptocarver.crypto.icsf.IcsfText;
import com.cryptocarver.crypto.icsf.IcsfTokenReport;
import com.cryptocarver.crypto.icsf.Origin;
import com.cryptocarver.crypto.icsf.ParseResult;
import com.cryptocarver.crypto.icsf.SummaryKey;
import com.cryptocarver.model.HistoryCommandPolicy;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.OperationResult;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The result an ICSF token analysis publishes, so it can join a session trail and be graded.
 *
 * <p>The first details carry canonical codes, never localized text, so a rubric reads the same
 * in any language. After them comes everything the pane showed — the summary card, row by row,
 * and the field-by-field report — so History keeps the whole analysis and two tokens can be
 * compared there. None of that public part holds token bytes: the report is rendered without
 * its hexadecimal, and the token itself travels only as a sensitive detail, which the secret
 * visibility profile masks or removes.</p>
 */
final class IcsfTokenPublication {
    static final String OPERATION = "ICSF Token Analysis";
    static final String FINGERPRINT = "Token SHA-256";
    static final String TOKEN_HEX = "Token (hex)";
    static final String REPORT = "Analysis report";

    private IcsfTokenPublication() { }

    /** Only for a successful parse; a failed one is not an analysis to record. */
    static OperationResult build(byte[] token, Origin origin, ParseResult result, String status) {
        return build(token, origin, result, status, null, IcsfMessages.DEFAULT_LOCALE);
    }

    /**
     * Only for a successful parse. A blank {@code label} is replaced by {@link #autoLabel}, so
     * every entry can be told apart in History.
     */
    static OperationResult build(byte[] token, Origin origin, ParseResult result, String status,
                                 String label, Locale locale) {
        List<OperationDetail> details = new ArrayList<>();
        details.add(OperationDetail.publicDetail(HistoryCommandPolicy.LABEL_DETAIL,
                effectiveLabel(label, token, result)));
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

        details.add(OperationDetail.publicDetail(FINGERPRINT, sha256(token)));
        details.add(OperationDetail.publicDetail("Token bytes", Integer.toString(token.length)));
        details.addAll(summaryCard(result, locale, details));
        details.add(OperationDetail.publicDetail(REPORT,
                IcsfTokenReport.renderTextWithoutHex(result, origin, token, locale), true, "text"));
        details.add(OperationDetail.sensitiveDetail(TOKEN_HEX, IcsfHex.hex(token)));
        return OperationResult.forOperation(OPERATION).input(token).details(details).status(status).build();
    }

    /** The label the user typed or, when blank, {@code FAMILY · KEY_TYPE · first 8 hex of SHA-256}. */
    static String effectiveLabel(String label, byte[] token, ParseResult result) {
        return label == null || label.isBlank() ? autoLabel(token, result) : label.strip();
    }

    static String autoLabel(byte[] token, ParseResult result) {
        return result.tokenFamily().code() + " · " + result.code(SummaryKey.KEY_TYPE, "-")
                + " · " + sha256(token).substring(0, 8);
    }

    /**
     * The summary card as on screen. History compares entries by detail name, so a name already
     * taken — by a canonical detail above, or by an earlier warning row — gets a number.
     */
    private static List<OperationDetail> summaryCard(ParseResult result, Locale locale,
                                                     List<OperationDetail> before) {
        List<OperationDetail> card = new ArrayList<>();
        Map<String, Integer> seen = new HashMap<>();
        for (OperationDetail detail : before) seen.put(detail.name(), 1);
        for (IcsfTokenController.SummaryRow row : IcsfSummaryRows.build(result, locale)) {
            int count = seen.merge(row.field(), 1, Integer::sum);
            String name = count == 1 ? row.field() : row.field() + " " + count;
            String value = row.detail() == null || row.detail().isBlank()
                    ? row.value() : row.value() + " — " + row.detail();
            card.add(OperationDetail.publicDetail(name, value));
        }
        return card;
    }

    static String sha256(byte[] token) {
        try {
            return IcsfHex.hex(MessageDigest.getInstance("SHA-256").digest(token));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is mandatory in every JRE", impossible);
        }
    }
}
