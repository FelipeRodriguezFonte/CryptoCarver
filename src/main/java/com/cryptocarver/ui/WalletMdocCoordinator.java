package com.cryptocarver.ui;

import com.cryptocarver.util.DataConverter;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import java.util.List;
import java.util.function.Supplier;
import com.cryptocarver.crypto.AsymmetricKeyOperations;
import com.cryptocarver.crypto.CborInspector;
import com.cryptocarver.crypto.MdocOperations;
import com.cryptocarver.service.I18nService;
import java.security.PublicKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Coordinates Wallet operations over the controller-owned FXML controls. */
final class WalletMdocCoordinator extends WalletCoordinatorBase {
    record View(Supplier<TextField> mdocDocTypeField,
            Supplier<ComboBox<String>> mdocDigestCombo,
            Supplier<TextArea> mdocIssuerKeyArea,
            Supplier<TextArea> mdocSignerCertArea,
            Supplier<TextArea> mdocDeviceKeyArea,
            Supplier<TextArea> mdocClaimsArea,
            Supplier<TextField> mdocValidityField,
            Supplier<TextArea> mdocIssueOutputArea,
            Supplier<TextArea> mdocVerifyInputArea,
            Supplier<TextArea> mdocVerifyIssuerKeyArea,
            Supplier<TextArea> mdocVerifyOutputArea) { }
    private final View view;

    WalletMdocCoordinator(View view, Supplier<StatusReporter> reporter) {
        super(reporter);
        this.view = view;
    }

    void handleMdocIssue() {
        start(view.mdocIssueOutputArea().get());
        try {
            String claims = textOf(view.mdocClaimsArea().get());
            String key = textOf(view.mdocIssuerKeyArea().get());
            String certificatePem = textOf(view.mdocSignerCertArea().get());
            if (isBlank(claims)) { showValidation(t("module.wallet.claimsRequired"), "mdocClaimsArea"); return; }
            if (isBlank(key)) { showValidation(t("module.wallet.keyRequired"), "mdocIssuerKeyArea"); return; }
            if (isBlank(certificatePem)) { showValidation(t("module.wallet.certificateRequired"), "mdocSignerCertArea"); return; }

            Instant now = Instant.now();
            long days = parseInt(textOf(view.mdocValidityField().get()), 365);
            String deviceKeyPem = textOf(view.mdocDeviceKeyArea().get());

            byte[] mdoc = MdocOperations.issue(
                    textOf(view.mdocDocTypeField().get()),
                    claims,
                    valueOf(view.mdocDigestCombo().get(), "SHA-256"),
                    new MdocOperations.ValidityInfo(now, now, now.plus(days, ChronoUnit.DAYS), null),
                    AsymmetricKeyOperations.importPrivateKeyPEMAuto(key),
                    parseCertificate(certificatePem),
                    isBlank(deviceKeyPem) ? null : AsymmetricKeyOperations.importPublicKeyPEMAuto(deviceKeyPem));

            String hex = DataConverter.bytesToHex(mdoc).toUpperCase();
            view.mdocIssueOutputArea().get().setText(hex);
            updateStatus(t("module.wallet.status.issued"));
            publish("mdoc Issue", hex, "Document type", textOf(view.mdocDocTypeField().get()));
        } catch (Exception e) {
            fail(e, "mdocClaimsArea", "mdoc issue");
        }
    }

    void handleMdocVerify() {
        runMdocReport(true);
    }

    void handleMdocInspect() {
        runMdocReport(false);
    }

    /**
     * Both buttons produce the same report; they differ only in whether an
     * issuer key is required. Inspecting without one verifies against the
     * certificate the document carries, which the facade reports as a warning
     * rather than presenting as a pass.
     */
    private void runMdocReport(boolean requireIssuerKey) {
        start(view.mdocVerifyOutputArea().get());
        try {
            String hex = textOf(view.mdocVerifyInputArea().get());
            if (isBlank(hex)) { showValidation(t("module.wallet.mdocRequired"), "mdocVerifyInputArea"); return; }
            String issuerKey = textOf(view.mdocVerifyIssuerKeyArea().get());
            if (requireIssuerKey && isBlank(issuerKey)) {
                showValidation(t("module.wallet.keyRequired"), "mdocVerifyIssuerKeyArea");
                return;
            }
            PublicKey key = isBlank(issuerKey) ? null : AsymmetricKeyOperations.importPublicKeyPEMAuto(issuerKey);
            byte[] document = CborInspector.parseHex(hex);
            String report = MdocOperations.describe(document, key,
                    Instant.now(), I18nService.getInstance().getLocale());
            // Before the report may be hidden: what came out is said all the same.
            boolean problems = report.contains("\n  [ERROR] ");
            if (!com.cryptocarver.model.AppSettings.isFullLab()) {
                boolean privateMaterial = PrivateKeyMaterialDetector.containsPrivateMaterial(report, 0)
                        || MdocOperations.parse(document).namespaces().values().stream()
                                .flatMap(List::stream).anyMatch(item ->
                                        PrivateKeyMaterialDetector.containsPrivateMaterial(item.valueAsText(), 0));
                if (privateMaterial) report = t("module.wallet.privateJwkHidden");
            }
            view.mdocVerifyOutputArea().get().setText(report);
            updateStatus(t(!requireIssuerKey ? "module.wallet.status.inspected"
                    : problems ? "module.wallet.status.problems" : "module.wallet.status.verified"));
            publish(requireIssuerKey ? "mdoc Verify" : "mdoc Inspect", report);
        } catch (Exception e) {
            fail(e, "mdocVerifyInputArea", "mdoc verify");
        }
    }
}
