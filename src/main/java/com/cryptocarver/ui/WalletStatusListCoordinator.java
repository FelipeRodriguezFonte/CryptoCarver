package com.cryptocarver.ui;

import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Supplier;
import com.cryptocarver.crypto.JOSEService;
import com.nimbusds.jose.JWSAlgorithm;
import com.cryptocarver.crypto.StatusListOperations;
import java.time.Instant;

/** Coordinates Wallet operations over the controller-owned FXML controls. */
final class WalletStatusListCoordinator extends WalletCoordinatorBase {
    record View(Supplier<ComboBox<String>> statusListBitsCombo,
            Supplier<TextArea> statusListStatusesArea,
            Supplier<TextField> statusListUriField,
            Supplier<ComboBox<String>> statusListAlgoCombo,
            Supplier<TextArea> statusListKeyArea,
            Supplier<TextArea> statusListOutputArea,
            Supplier<TextArea> statusListTokenArea,
            Supplier<TextField> statusListIndexField,
            Supplier<TextArea> statusListVerifyKeyArea,
            Supplier<TextArea> statusListResolveOutputArea) { }
    private final View view;

    WalletStatusListCoordinator(View view, Supplier<StatusReporter> reporter) {
        super(reporter);
        this.view = view;
    }

    void handleStatusListIssue() {
        start(view.statusListOutputArea().get());
        try {
            String statuses = textOf(view.statusListStatusesArea().get());
            String uri = textOf(view.statusListUriField().get());
            String key = textOf(view.statusListKeyArea().get());
            if (isBlank(statuses)) { showValidation(t("module.wallet.statusesRequired"), "statusListStatusesArea"); return; }
            if (isBlank(uri)) { showValidation(t("module.wallet.uriRequired"), "statusListUriField"); return; }
            if (isBlank(key)) { showValidation(t("module.wallet.keyRequired"), "statusListKeyArea"); return; }

            JWSAlgorithm algorithm = JWSAlgorithm.parse(valueOf(view.statusListAlgoCombo().get(), "ES256"));
            String token = StatusListOperations.issueStatusListToken(
                    parseStatuses(statuses), parseInt(valueOf(view.statusListBitsCombo().get(), "1"), 1), uri,
                    Instant.now(), null, -1, algorithm, JOSEService.createSigner(algorithm, key));

            view.statusListOutputArea().get().setText(token);
            updateStatus(t("module.wallet.status.issued"));
            publish("Status List Issue", token, "URI", uri);
        } catch (Exception e) {
            fail(e, "statusListStatusesArea", "status list issue");
        }
    }

    void handleStatusListResolve() {
        start(view.statusListResolveOutputArea().get());
        try {
            String token = textOf(view.statusListTokenArea().get());
            String index = textOf(view.statusListIndexField().get());
            if (isBlank(token)) { showValidation(t("module.wallet.tokenRequired"), "statusListTokenArea"); return; }
            if (isBlank(index)) { showValidation(t("module.wallet.indexRequired"), "statusListIndexField"); return; }

            // The subject check inside resolve() needs the URI the credential
            // points at; here the list's own subject is used, because a lone
            // index has no credential to take it from.
            String uri = subjectOf(token);
            String verifyKey = textOf(view.statusListVerifyKeyArea().get());
            JWSAlgorithm algorithm = JWSAlgorithm.parse(valueOf(view.statusListAlgoCombo().get(), "ES256"));

            StatusListOperations.StatusLookup lookup = StatusListOperations.resolve(
                    StatusListOperations.statusClaim(uri, parseInt(index, 0)), token,
                    isBlank(verifyKey) ? null : JOSEService.createVerifier(algorithm, verifyKey));

            String report = "status: " + lookup.description()
                    + "\nindex : " + lookup.index() + "\ncode  : " + lookup.status() + "\n"
                    + (isBlank(verifyKey)
                            ? "[WARN] The token's signature was not verified: no key was supplied.\n"
                            : "");
            view.statusListResolveOutputArea().get().setText(report);
            updateStatus(t("module.wallet.status.resolved"));
            publish("Status List Resolve", report, "Index", index);
        } catch (Exception e) {
            fail(e, "statusListTokenArea", "status list resolve");
        }
    }

    void handleStatusListDescribe() {
        start(view.statusListResolveOutputArea().get());
        try {
            String token = textOf(view.statusListTokenArea().get());
            if (isBlank(token)) { showValidation(t("module.wallet.tokenRequired"), "statusListTokenArea"); return; }
            String report = StatusListOperations.describe(token);
            if (!com.cryptocarver.model.AppSettings.isFullLab()
                    && (PrivateKeyMaterialDetector.containsPrivateMaterial(token, 0)
                        || PrivateKeyMaterialDetector.containsPrivateMaterial(report, 0))) {
                report = t("module.wallet.privateJwkHidden");
            }
            view.statusListResolveOutputArea().get().setText(report);
            updateStatus(t("module.wallet.status.inspected"));
            publish("Status List Describe", report);
        } catch (Exception e) {
            fail(e, "statusListTokenArea", "status list describe");
        }
    }

    private static int[] parseStatuses(String raw) {
        List<String> values = lines(raw.replace(" ", "\n"));
        int[] statuses = new int[values.size()];
        for (int i = 0; i < statuses.length; i++) {
            statuses[i] = Integer.parseInt(values.get(i));
        }
        return statuses;
    }

    /** Reads the {@code sub} of a Status List Token without verifying it: the
     *  resolve path needs the URI the list claims, and at this point there is no
     *  credential to take it from. */
    private static String subjectOf(String token) {
        String payload = token.split("\\.")[1];
        String json = new String(java.util.Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8);
        return com.google.gson.JsonParser.parseString(json).getAsJsonObject().get("sub").getAsString();
    }
}
