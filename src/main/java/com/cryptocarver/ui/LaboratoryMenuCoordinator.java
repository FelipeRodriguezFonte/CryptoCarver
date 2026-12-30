package com.cryptocarver.ui;

import com.cryptocarver.crypto.PaymentProfileVerifier;
import com.cryptocarver.crypto.VerificationResult;
import com.cryptocarver.model.payments.PaymentProfile;
import com.cryptocarver.model.payments.PaymentProfileManager;
import com.cryptocarver.service.ErrorWords;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.UiText;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The test profiles of the Laboratory menu: each one fills in its page or checks what it should give. */
public final class LaboratoryMenuCoordinator {
    private static final String PROFILE = "laboratory.profile";

    private final Menu menu;
    private final Consumer<String> navigate;
    private final Supplier<Node> page;
    private final Runnable clearPage;
    private final Consumer<String> status;
    private final Supplier<KeysController> keysController;
    private final Supplier<EMVController> emvController;
    private final Supplier<PaymentsController> paymentsController;
    private final DialogService dialogs;
    private final Supplier<Window> owner;

    /**
     * @param page where the operations are shown
     * @param clearPage leaves the page on screen as it is opened for the first time
     */
    LaboratoryMenuCoordinator(Menu menu, Consumer<String> navigate, Supplier<Node> page, Runnable clearPage,
            Consumer<String> status, Supplier<KeysController> keysController, Supplier<EMVController> emvController,
            Supplier<PaymentsController> paymentsController, DialogService dialogs, Supplier<Window> owner) {
        this.menu = menu;
        this.navigate = navigate;
        this.page = page;
        this.clearPage = clearPage;
        this.status = status;
        this.keysController = keysController;
        this.emvController = emvController;
        this.paymentsController = paymentsController;
        this.dialogs = dialogs;
        this.owner = owner;
    }

    /** Lists the profiles before the last block of the menu; called again, it puts them in the current language. */
    public void setup() {
        if (menu == null) return;
        menu.getItems().removeIf(item -> item.getProperties().containsKey(PROFILE));
        List<MenuItem> added = new ArrayList<>();
        PaymentProfile.ProfileType kind = null;
        for (PaymentProfile profile : PaymentProfileManager.getAllProfiles()) {
            if (profile.getType() != kind) added.add(new SeparatorMenuItem());
            kind = profile.getType();
            added.add(createProfileMenu(profile));
        }
        added.forEach(item -> item.getProperties().put(PROFILE, Boolean.TRUE));
        int end = menu.getItems().size();
        for (int place = 0; place < menu.getItems().size(); place++) {
            if (menu.getItems().get(place) instanceof SeparatorMenuItem) end = place;
        }
        menu.getItems().addAll(end, added);
    }

    static String nameOf(PaymentProfile profile) { return UiText.localize(profile.getName()); }

    private Menu createProfileMenu(PaymentProfile profile) {
        Menu profileMenu = new Menu();
        // The native menu bar reads "_" as a mnemonic marker.
        profileMenu.setMnemonicParsing(false);
        profileMenu.setText(nameOf(profile));
        MenuItem loadItem = new MenuItem(I18nService.getInstance().text("menu.loadData"));
        loadItem.setOnAction(event -> loadProfile(profile));
        MenuItem verifyItem = new MenuItem(I18nService.getInstance().text("menu.runVerify"));
        verifyItem.setOnAction(event -> verifyProfile(profile));
        profileMenu.getItems().addAll(loadItem, verifyItem);
        return profileMenu;
    }

    /** The page of a profile, a field of the tab that has its data and, when it is not the main one, the button to press. */
    record Place(String route, String field, String button) {
        /** The side menu has one entry for them all; the field says which of its tabs. */
        private static final String EMV_ROUTE = "EMV Operations";

        static Place of(PaymentProfile profile) {
            return switch (profile.getType()) {
                case TR31 -> new Place("TR-31 Key Blocks", "tr31KbpkExportField", null);
                case DUKPT_TDES, DUKPT_AES -> new Place("DUKPT TDES / AES", "dukptBdkField", null);
                case PIN -> ofPin(profile);
                case EMV -> ofEmv(profile);
                case SECURE_MESSAGING -> new Place(EMV_ROUTE, "smSkMacField", null);
            };
        }

        private static Place ofPin(PaymentProfile profile) {
            boolean encodes = !profile.getInputs().containsKey("pinBlock");
            if (!profile.getInputs().containsKey("key")) {
                return new Place("Clear PIN Blocks", encodes ? "pinField" : "pinBlockField", encodes ? null : "decodePinBlockButton");
            }
            return new Place("Encrypted PIN Blocks", encodes ? "encPinField" : "encPinBlockFieldDecode",
                    encodes ? null : "decodeEncryptedPinBlockButton");
        }

        /** Without a session key there is nothing to do in the pages of the cryptograms: what is wrong shows where it is derived. */
        private static Place ofEmv(PaymentProfile profile) {
            boolean derived = !EmvSessionKeyCoordinator.deriveLaboratorySessionKey(profile).isEmpty();
            return new Place(EMV_ROUTE, !derived ? "imkField" : profile.getInputs().containsKey("arqc") ? "skARPCField" : "skARQCField", null);
        }
    }

    private void loadProfile(PaymentProfile profile) {
        Place place = Place.of(profile);
        navigate.accept(place.route());
        SuggestionOpener.open(page.get(), place.field());
        // What the page had, its result included, is not of this profile.
        clearPage.run();
        switch (profile.getType()) {
            case TR31 -> keysController.get().loadProfile(profile);
            case EMV, SECURE_MESSAGING -> emvController.get().loadProfile(profile);
            default -> paymentsController.get().loadProfile(profile);
        }
        Node button = ShownNodes.first(page.get(), node -> node instanceof Button
                && (place.button() == null ? node.getStyleClass().contains("primary-button") : place.button().equals(node.getId())));
        if (button == null) return;
        status.accept(I18nService.getInstance()
                .text("module.payments.status.profileLoaded.press", nameOf(profile), ((Button) button).getText()));
        // After the navigation, which leaves the focus on the page it opened first.
        Platform.runLater(() -> focus(page.get(), button));
    }

    /**
     * A module that opens for the first time is not drawn yet: what goes inside its pages is in no scene, and asking
     * for the focus did nothing. When it was drawn, the focus went to the first thing that could have it, a tab.
     */
    static void focus(Node page, Node button) {
        if (button.getScene() == null) page.applyCss();
        button.requestFocus();
    }

    private void verifyProfile(PaymentProfile profile) {
        VerificationResult result = PaymentProfileVerifier.verify(profile);
        if (Boolean.getBoolean("java.awt.headless") || Boolean.getBoolean("test.mode")) {
            System.out.println("TEST MODE: Alert suppressed. Result: " + result.isSuccess() + ", Message: " + result.getMessage());
            return;
        }
        ScrollPane scroll = new ScrollPane(report(profile, result));
        scroll.setFitToWidth(true);
        scroll.setPrefViewportWidth(620);
        scroll.setPrefViewportHeight(360);
        scroll.getStyleClass().add("transparent-scroll");
        dialogs.show(result.isSuccess() ? Alert.AlertType.INFORMATION : Alert.AlertType.ERROR, owner.get(),
                "Laboratory Verification", nameOf(profile), scroll, ButtonType.OK);
    }

    /** What the profile is, what it should give and whether it does. */
    static Node report(PaymentProfile profile, VerificationResult result) {
        boolean failureExpected = profile.getExpectedResult() == PaymentProfile.ExpectedResult.FAILURE;
        I18nService i18n = I18nService.getInstance();
        Label verdict = new Label((result.isSuccess() ? "✓ " : "× ") + i18n.text(!result.isSuccess() ? "labProfile.failed"
                : failureExpected ? "labProfile.verifiedError" : "labProfile.verified"));
        verdict.getStyleClass().add("heading-text");
        GridPane rows = new GridPane();
        rows.setHgap(14);
        rows.setVgap(6);
        // The verifier closes its message with the reason: what the calculation answered.
        int reason = result.getMessage() == null ? -1 : result.getMessage().indexOf(": ");
        if (reason >= 0) row(rows, i18n.text("labProfile.reason"), ErrorWords.localize(result.getMessage().substring(reason + 2)));
        block(rows, i18n.text("labProfile.parameters"), profile.getParameters());
        block(rows, i18n.text("labProfile.inputs"), profile.getInputs());
        block(rows, i18n.text("labProfile.outputs"), profile.getOutputs());
        return new VBox(12, verdict, rows);
    }

    private static void block(GridPane rows, String title, Map<String, String> values) {
        if (values == null || values.isEmpty()) return;
        Label heading = new Label(title);
        heading.getStyleClass().add("heading-text");
        rows.add(heading, 0, rows.getRowCount(), 2, 1);
        values.forEach((name, value) -> row(rows, fieldName(name), UiText.localize(value)));
    }

    private static String fieldName(String name) {
        I18nService i18n = I18nService.getInstance();
        String key = "labProfile.field." + name;
        return i18n.getBundle().containsKey(key) ? i18n.text(key) : name;
    }

    private static void row(GridPane rows, String name, String value) {
        Label label = new Label(name);
        label.getStyleClass().add("quick-start-description");
        label.setMinWidth(Region.USE_PREF_SIZE);
        Label content = new Label(value == null ? "" : value);
        content.setWrapText(true);
        content.setMinHeight(Region.USE_PREF_SIZE);
        GridPane.setHgrow(content, Priority.ALWAYS);
        GridPane.setValignment(label, javafx.geometry.VPos.TOP);
        int place = rows.getRowCount();
        rows.add(label, 0, place);
        rows.add(content, 1, place);
    }
}
