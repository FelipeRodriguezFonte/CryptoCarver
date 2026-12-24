package com.cryptocarver.ui;

import com.cryptocarver.service.UiText;
import com.cryptocarver.crypto.AsymmetricKeyOperations;
import com.cryptocarver.model.MaterialDetectionResult;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.TextArea;
import javafx.stage.Window;

import java.security.Key;
import java.security.interfaces.ECKey;
import java.security.interfaces.RSAKey;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Loads and selects Authentication signature keys into the shared key cache. */
final class AuthenticationKeyCoordinator {
    record View(Supplier<ComboBox<String>> algorithm,
                Supplier<TextArea> privateKeyArea,
                Supplier<TextArea> publicKeyArea,
                Supplier<MenuButton> privateKeyShelf,
                Supplier<MenuButton> publicKeyShelf,
                Supplier<Label> keyStatus,
                Supplier<AuthenticationKeyState> keys) { }

    private final View view;
    private final Supplier<StatusReporter> reporter;

    AuthenticationKeyCoordinator(View view, Supplier<StatusReporter> reporter) {
        this.view = view;
        this.reporter = reporter;
    }

    private StatusReporter reporter() { return reporter.get(); }

    void handleLoadPrivateKey() {
        TextArea privateKeyArea = view.privateKeyArea().get();
        IngestionUIHelper.loadFile(resolveWindow(privateKeyArea), privateKeyArea,
                view.keyStatus().get(), () -> loadPrivateKey(privateKeyArea.getText()),
                MaterialDetectionResult.MaterialType.PEM_PRIVATE_KEY);
    }

    void handleLoadPublicKey() {
        TextArea publicKeyArea = view.publicKeyArea().get();
        IngestionUIHelper.loadFile(resolveWindow(publicKeyArea), publicKeyArea,
                view.keyStatus().get(), () -> loadPublicKey(publicKeyArea.getText()),
                MaterialDetectionResult.MaterialType.PEM_PUBLIC_KEY,
                MaterialDetectionResult.MaterialType.PEM_CERTIFICATE);
    }

    void handlePastePrivateKey() {
        TextArea privateKeyArea = view.privateKeyArea().get();
        IngestionUIHelper.pasteFromClipboard(privateKeyArea, view.keyStatus().get(),
                () -> loadPrivateKey(privateKeyArea.getText()),
                MaterialDetectionResult.MaterialType.PEM_PRIVATE_KEY);
    }

    void handlePastePublicKey() {
        TextArea publicKeyArea = view.publicKeyArea().get();
        IngestionUIHelper.pasteFromClipboard(publicKeyArea, view.keyStatus().get(),
                () -> loadPublicKey(publicKeyArea.getText()),
                MaterialDetectionResult.MaterialType.PEM_PUBLIC_KEY,
                MaterialDetectionResult.MaterialType.PEM_CERTIFICATE);
    }

    void handlePopulatePrivateKeyShelf() {
        TextArea privateKeyArea = view.privateKeyArea().get();
        IngestionUIHelper.populateShelfMenu(view.privateKeyShelf().get(), privateKeyArea,
                view.keyStatus().get(), () -> loadPrivateKey(privateKeyArea.getText()),
                MaterialDetectionResult.MaterialType.PEM_PRIVATE_KEY);
    }

    void handlePopulatePublicKeyShelf() {
        TextArea publicKeyArea = view.publicKeyArea().get();
        IngestionUIHelper.populateShelfMenu(view.publicKeyShelf().get(), publicKeyArea,
                view.keyStatus().get(), () -> loadPublicKey(publicKeyArea.getText()),
                MaterialDetectionResult.MaterialType.PEM_PUBLIC_KEY,
                MaterialDetectionResult.MaterialType.PEM_CERTIFICATE);
    }

    void loadGeneratedKeyPair(java.security.KeyPair keyPair, String publicPem, String privatePem) {
        if (keyPair == null || keyPair.getPublic() == null || keyPair.getPrivate() == null) {
            throw new IllegalArgumentException("A complete generated key pair is required");
        }
        AuthenticationKeyState keys = view.keys().get();
        keys.setPublicKey(keyPair.getPublic());
        keys.setPrivateKey(keyPair.getPrivate());
        TextArea publicKeyArea = view.publicKeyArea().get();
        TextArea privateKeyArea = view.privateKeyArea().get();
        if (publicKeyArea != null) publicKeyArea.setText(publicPem == null ? "" : publicPem);
        if (privateKeyArea != null) privateKeyArea.setText(privatePem == null ? "" : privatePem);
        Label keyStatus = view.keyStatus().get();
        if (keyStatus != null) {
            keyStatus.setText(UiText.localize("Generated " + keyPair.getPublic().getAlgorithm() + " key pair loaded"));
            keyStatus.setStyle("-fx-text-fill: -cc-success; -fx-font-size: 12px;");
        }
    }

    private void loadPrivateKey(String pem) {
        AuthenticationKeyState keys = view.keys().get();
        Label keyStatus = view.keyStatus().get();
        ComboBox<String> algorithm = view.algorithm().get();
        try {
            String selectedAlgo = algorithm.getValue();
            if (selectedAlgo == null) selectedAlgo = "RSA";

            if (selectedAlgo.contains("Ed25519")) {
                keys.setPrivateKey(AsymmetricKeyOperations.importEd25519PrivateKeyPEM(pem));
            } else if (selectedAlgo.contains("ECDSA")) {
                keys.setPrivateKey(AsymmetricKeyOperations.importECPrivateKeyPEM(pem));
            } else {
                keys.setPrivateKey(AsymmetricKeyOperations.importPrivateKeyPEM(pem));
            }

            String keyType = keys.privateKey().getAlgorithm();
            keyStatus.setText(loadedKeys(keys));
            keyStatus.setStyle("-fx-text-fill: -cc-success; -fx-font-size: 12px;");
            reporter().updateStatus("Private key loaded: " + keyType);

        } catch (Exception e) {
            keys.setPrivateKey(null);
            keyStatus.setText(UiText.localize("Error loading private key"));
            keyStatus.setStyle("-fx-text-fill: -cc-danger; -fx-font-size: 12px;");

            // Not the reason the library gives: it changes with the Java version and names no field.
            reporter().showError("The private key cannot be read",
                    "Check that it is complete, in PEM and of the kind {0} uses.".replace("{0}", String.valueOf(algorithm.getValue())));
        }
    }

    private void loadPublicKey(String pem) {
        AuthenticationKeyState keys = view.keys().get();
        Label keyStatus = view.keyStatus().get();
        ComboBox<String> algorithm = view.algorithm().get();
        try {
            String selectedAlgo = algorithm.getValue();
            if (selectedAlgo == null) selectedAlgo = "RSA";

            if (selectedAlgo.contains("Ed25519")) {
                keys.setPublicKey(AsymmetricKeyOperations.importEd25519PublicKeyPEM(pem));
            } else if (selectedAlgo.contains("ECDSA")) {
                keys.setPublicKey(AsymmetricKeyOperations.importECPublicKeyPEM(pem));
            } else {
                keys.setPublicKey(AsymmetricKeyOperations.importPublicKeyPEM(pem));
            }

            String keyType = keys.publicKey().getAlgorithm();
            keyStatus.setText(loadedKeys(keys));
            keyStatus.setStyle("-fx-text-fill: -cc-success; -fx-font-size: 12px;");
            reporter().updateStatus("Public key loaded: " + keyType);

        } catch (Exception e) {
            keys.setPublicKey(null);
            keyStatus.setText(UiText.localize("Error loading public key"));
            keyStatus.setStyle("-fx-text-fill: -cc-danger; -fx-font-size: 12px;");

            // Not the reason the library gives: it changes with the Java version and names no field.
            reporter().showError("The public key cannot be read",
                    "Check that it is complete, in PEM and of the kind {0} uses.".replace("{0}", String.valueOf(algorithm.getValue())));
        }
    }

    /** Both keys, whichever was loaded last. */
    private String loadedKeys(AuthenticationKeyState keys) {
        List<String> loaded = new ArrayList<>();
        if (keys.privateKey() != null) loaded.add(describe("Private", keys.privateKey()));
        if (keys.publicKey() != null) loaded.add(describe("Public", keys.publicKey()));
        return String.join(" | ", loaded);
    }

    private String describe(String half, Key key) {
        int bits = getKeySize(key);
        return UiText.localize(half + ": " + key.getAlgorithm() + (bits > 0 ? " " + bits + " bits" : ""));
    }

    private int getKeySize(Object key) {
        try {
            if (key instanceof RSAKey rsaKey) return rsaKey.getModulus().bitLength();
            if (key instanceof ECKey ecKey) return ecKey.getParams().getOrder().bitLength();
            return 0;
        } catch (Exception e) {
            return 0;
        }
    }

    private static Window resolveWindow(Control control) {
        return control != null && control.getScene() != null ? control.getScene().getWindow() : null;
    }
}
