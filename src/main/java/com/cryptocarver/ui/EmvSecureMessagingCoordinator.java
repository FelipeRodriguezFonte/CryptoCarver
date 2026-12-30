package com.cryptocarver.ui;

import com.cryptocarver.crypto.EmvSecureMessaging;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.OperationResult;
import javafx.scene.control.*;
import java.util.function.Supplier;

/** Coordinates the extracted EMV actions using the controller's existing controls. */
final class EmvSecureMessagingCoordinator {
    record View(Supplier<TextInputControl> smMkSmiField,
            Supplier<TextInputControl> smMkSmcField,
            Supplier<TextInputControl> smPanSeqField,
            Supplier<TextInputControl> smUdkSmiField,
            Supplier<TextInputControl> smUdkSmcField,
            Supplier<TextInputControl> smAcField,
            Supplier<TextInputControl> smCommandNumberField,
            Supplier<TextInputControl> smAtcField,
            Supplier<TextInputControl> smUdkAField,
            Supplier<TextInputControl> smHeaderField,
            Supplier<TextInputControl> smPinField,
            Supplier<TextInputControl> smSkMacField,
            Supplier<TextInputControl> smSkEncField,
            Supplier<TextInputControl> smDataField,
            Supplier<ComboBox<String>> smSchemeCombo,
            Supplier<TextArea> smResultArea) { }
    private final View view;
    private final Supplier<StatusReporter> reporter;
    EmvSecureMessagingCoordinator(View view, Supplier<StatusReporter> reporter) {
        this.view = view;
        this.reporter = reporter;
    }
    private String t(String key, Object... args) {
        return com.cryptocarver.service.I18nService.getInstance().text(key, args);
    }

    void handleSmLoadExample() {
        if (smVisa()) {
            view.smMkSmiField().get().clear(); view.smMkSmcField().get().clear(); view.smPanSeqField().get().clear();
            view.smUdkSmiField().get().setText("94E3194C02105E3B153438D562D5A49D");
            view.smUdkSmcField().get().setText("94E3194C02105E3B153438D562D5A49D");
            view.smAcField().get().setText("EFB5340A1BF07421");
            view.smCommandNumberField().get().clear();
            view.smAtcField().get().setText("0003");
            view.smUdkAField().get().setText("64C8621A76A2EA9EF23D5749FE1A64F1");
            view.smHeaderField().get().setText("8424000218");
        } else {
            view.smMkSmiField().get().setText("862F13DF807A13B9D9AEAEC885FE7CA4");
            view.smMkSmcField().get().setText("BF89B32308CDADDC04B952C7DF0715E0");
            view.smPanSeqField().get().setText("7430100000157500");
            view.smUdkSmiField().get().clear(); view.smUdkSmcField().get().clear();
            view.smAcField().get().setText("51DB71A5DCC47F8A");
            view.smCommandNumberField().get().setText("1");
            view.smAtcField().get().setText("0010");
            view.smUdkAField().get().clear();
            view.smHeaderField().get().setText("8424000210");
        }
        view.smPinField().get().setText("4222");
        // Every step can be tried on its own: what the one before works out is already in it.
        String udkMac = smText(view.smUdkSmiField().get()), udkEnc = smText(view.smUdkSmcField().get());
        String panSeq = smText(view.smPanSeqField().get()), ac = smText(view.smAcField().get()), atc = smText(view.smAtcField().get());
        String skMac = smVisa() ? EmvSecureMessaging.visaSessionKey(udkMac, atc)
                : EmvSecureMessaging.mastercardSessionKey(EmvSecureMessaging.mastercardUdk(smText(view.smMkSmiField().get()), panSeq), ac, 1);
        String skEnc = smVisa() ? EmvSecureMessaging.visaSessionKey(udkEnc, atc)
                : EmvSecureMessaging.mastercardSessionKey(EmvSecureMessaging.mastercardUdk(smText(view.smMkSmcField().get()), panSeq), ac, 1);
        view.smSkMacField().get().setText(skMac);
        view.smSkEncField().get().setText(skEnc);
        view.smDataField().get().setText(enciphered(skEnc, "4222"));
    }

    /** Fills the third step, the MAC; what the other two had belongs to other data. */
    void loadProfile(com.cryptocarver.model.payments.PaymentProfile profile) {
        view.smSchemeCombo().get().setValue(profile.getParameter("scheme"));
        for (Supplier<TextInputControl> field : java.util.List.of(view.smMkSmiField(), view.smMkSmcField(), view.smPanSeqField(),
                view.smCommandNumberField(), view.smUdkSmiField(), view.smUdkSmcField(), view.smSkEncField(), view.smPinField(),
                view.smUdkAField())) field.get().clear();
        view.smAcField().get().setText(profile.getInput("ac"));
        view.smAtcField().get().setText(profile.getInput("atc"));
        view.smSkMacField().get().setText(profile.getInput("sessionKey"));
        view.smHeaderField().get().setText(profile.getInput("header"));
        view.smDataField().get().setText(profile.getInput("data"));
        reporter.get().updateStatus(t("module.payments.status.profileLoaded", LaboratoryMenuCoordinator.nameOf(profile)));
    }

    void handleSmEncipherPin() {
        if (smVisa() ? InlineValidationSupport.incomplete(reporter.get(), view.smResultArea().get(), view.smSkEncField().get(), view.smPinField().get(), view.smUdkAField().get())
                : InlineValidationSupport.incomplete(reporter.get(), view.smResultArea().get(), view.smSkEncField().get(), view.smPinField().get())) return;
        try {
            String pin = view.smPinField().get().getText() == null ? "" : view.smPinField().get().getText().trim();
            if (!pin.matches("\\d{4,12}")) throw new IllegalArgumentException(t("module.emv.sm.pinInvalid"));
            String encrypted = enciphered(smText(view.smSkEncField().get()), pin);
            view.smDataField().get().setText(encrypted);
            String report = (smVisa() ? "Visa PIN data (08 || PIN block XOR UDK A || 80..), TDES ECB\n"
                    : "Mastercard ISO format 2 PIN block, TDES ECB\n") + "➜ Enciphered PIN: " + encrypted + '\n';
            smShow(report);
            // The PIN itself is never published.
            smPublish("Secure Messaging PIN", "module.emv.sm.pinStatus", report, java.util.List.of(
                    com.cryptocarver.model.OperationDetail.publicDetail("Scheme", view.smSchemeCombo().get().getValue()),
                    com.cryptocarver.model.OperationDetail.publicDetail("Enciphered PIN", encrypted)));
        } catch (Exception e) {
            InlineValidationSupport.noResult(reporter.get(), view.smResultArea().get(), t("module.emv.sm.error", e.getMessage()), null, e);
        }
    }

    void handleSmGenerateMac() {
        if (InlineValidationSupport.incomplete(reporter.get(), view.smResultArea().get(), view.smAcField().get(), view.smAtcField().get(), view.smSkMacField().get(), view.smHeaderField().get(), view.smDataField().get())) return;
        try {
            String mac = EmvSecureMessaging.commandMac(smText(view.smSkMacField().get()), smText(view.smHeaderField().get()), smText(view.smAtcField().get()),
                    smText(view.smAcField().get()), smText(view.smDataField().get()));
            String command = smText(view.smHeaderField().get()) + smText(view.smDataField().get()) + mac.substring(0, 8);
            String report = "➜ MAC (ISO 9797-1 alg. 3): " + mac + '\n' + "Command with 4-byte MAC: " + command + '\n';
            smShow(report);
            smPublish("Secure Messaging MAC", "module.emv.sm.macStatus", report, java.util.List.of(
                    com.cryptocarver.model.OperationDetail.publicDetail("Scheme", view.smSchemeCombo().get().getValue()),
                    com.cryptocarver.model.OperationDetail.publicDetail("MAC", mac)));
        } catch (Exception e) {
            InlineValidationSupport.noResult(reporter.get(), view.smResultArea().get(), t("module.emv.sm.error", e.getMessage()), null, e);
        }
    }

    private String enciphered(String sessionKey, String pin) {
        return smVisa() ? EmvSecureMessaging.visaEncryptedPin(sessionKey, smText(view.smUdkAField().get()), pin)
                : EmvSecureMessaging.mastercardEncryptedPin(sessionKey, pin);
    }

    private boolean smVisa() {
        return view.smSchemeCombo().get() != null && "Visa".equals(view.smSchemeCombo().get().getValue());
    }

    private void smShow(String text) {
        view.smResultArea().get().setText(text);
        view.smResultArea().get().setVisible(true);
        view.smResultArea().get().setManaged(true);
    }

    private void smPublish(String operation, String statusKey, String report, java.util.List<com.cryptocarver.model.OperationDetail> details) {
        if (reporter.get() == null) return;
        reporter.get().publish(OperationResult.forOperation(operation)
                .output(report.getBytes(java.nio.charset.StandardCharsets.UTF_8)).details(details)
                .status(t(statusKey)).build());
    }

    private static String smText(TextInputControl field) {
        return field == null || field.getText() == null ? "" : field.getText().replaceAll("\\s+", "").toUpperCase(java.util.Locale.ROOT);
    }
}
