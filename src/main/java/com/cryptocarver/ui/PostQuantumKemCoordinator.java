package com.cryptocarver.ui;

import com.cryptocarver.crypto.PostQuantumOperations;
import com.cryptocarver.model.OperationDetail;
import com.cryptocarver.model.OperationResult;
import com.cryptocarver.util.DataConverter;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextArea;

import java.security.MessageDigest;
import java.util.List;
import java.util.function.Supplier;

/** Coordinates the PQC encapsulation and decapsulation flows against shared key state. */
final class PostQuantumKemCoordinator {
    record View(ComboBox<String> algorithm,
                TextArea ciphertext,
                TextArea secrets,
                PostQuantumKeyState keys) { }

    private final View view;
    private final Supplier<StatusReporter> reporter;

    PostQuantumKemCoordinator(View view, Supplier<StatusReporter> reporter) {
        this.view = view;
        this.reporter = reporter;
    }

    private StatusReporter reporter() { return reporter.get(); }

    private String t(String key, Object... args) {
        return com.cryptocarver.service.I18nService.getInstance().text(key, args);
    }

    void handlePQCEncapsulate() {
        StatusReporter statusReporter = reporter();
        PostQuantumKeyState keys = view.keys();
        try {
            requireKemKeyPair(keys);
            String selectedAlgorithm = view.algorithm().getValue();
            if (selectedAlgorithm == null || !PostQuantumOperations.areAlgorithmsCompatible(selectedAlgorithm, keys.publicKey().getAlgorithm())) {
                if (statusReporter != null) statusReporter.showError(
                        t("module.pqc.error.kemAlgorithmMismatchTitle"),
                        t("module.pqc.error.kemAlgorithmMismatch", selectedAlgorithm, PostQuantumOperations.standardName(keys.publicKey().getAlgorithm())));
                return;
            }
            PostQuantumOperations.KEMResult result = PostQuantumOperations.encapsulate(keys.publicKey(), selectedAlgorithm);
            view.ciphertext().setText(DataConverter.bytesToHex(result.encapsulation()));
            keys.setBobSecret(result.sharedSecret());
            view.secrets().setText(report(result.encapsulation(), result.sharedSecret(), null));
            List<OperationDetail> details = List.of(
                    OperationDetail.publicDetail("Algorithm", selectedAlgorithm),
                    OperationDetail.publicDetail("Ciphertext Size", result.encapsulation().length + " bytes"),
                    OperationDetail.secretDetail("Secret Size", result.sharedSecret().length + " bytes")
            );
            if (statusReporter != null) {
                statusReporter.publish(OperationResult.forOperation("ML-KEM Encapsulate")
                        .output(result.encapsulation()).details(details)
                        .status("ML-KEM encapsulation completed")
                        .build());
            }
        } catch (Exception e) {
            if (statusReporter != null) statusReporter.showError("KEM Error", "Unable to encapsulate: " + e.getMessage());
        }
    }

    void handlePQCDecapsulate() {
        StatusReporter statusReporter = reporter();
        PostQuantumKeyState keys = view.keys();
        try {
            requireKemKeyPair(keys);
            String ciphertextHex = view.ciphertext().getText().trim();
            if (ciphertextHex.isEmpty()) {
                if (statusReporter != null) statusReporter.showError("KEM Input Error", "Encapsulate first or paste an encapsulation in hexadecimal.");
                return;
            }
            String selectedAlgorithm = view.algorithm().getValue();
            byte[] secret = PostQuantumOperations.decapsulate(keys.privateKey(), DataConverter.hexToBytes(ciphertextHex), selectedAlgorithm);
            view.secrets().setText(report(null, keys.bobSecret(), secret));
            List<OperationDetail> details = List.of(
                    OperationDetail.publicDetail("Algorithm", view.algorithm().getValue()),
                    OperationDetail.publicDetail("Encapsulation Length", ciphertextHex.length() / 2 + " bytes"),
                    OperationDetail.secretDetail("Shared Secret", "Recovered (not displayed in history)")
            );
            if (statusReporter != null) {
                statusReporter.publish(OperationResult.forOperation("ML-KEM Decapsulate")
                        .input(DataConverter.hexToBytes(ciphertextHex))
                        .output(secret, OperationDetail.Classification.SECRET).details(details)
                        .status("ML-KEM decapsulation completed")
                        .build());
            }
            if (keys.bobSecret() != null) ResultCard.verdict(view.secrets(), ciphertextHex.length() / 2, MessageDigest.isEqual(keys.bobSecret(), secret));
        } catch (Exception e) {
            if (statusReporter != null) statusReporter.showError("KEM Error", "Unable to decapsulate: " + e.getMessage());
        }
    }

    /** What each of the two has: the page is about both ending up with the same. */
    private static String report(byte[] sent, byte[] bob, byte[] alice) {
        String text = sent == null ? "=== SHARED SECRET ===" : "=== ENCAPSULATION ===\n➜ Ciphertext sent to Alice: " + DataConverter.bytesToHex(sent);
        if (bob != null) text += "\nBob's shared secret: " + DataConverter.bytesToHex(bob);
        if (alice != null) text += "\nAlice's shared secret: " + DataConverter.bytesToHex(alice);
        if (alice == null) return text + "\n- Alice still has to decapsulate the ciphertext to get the same secret.";
        if (bob == null) return text + "\n- Alice recovered the secret, but Bob's is not known on this page.";
        return text + "\n- " + (MessageDigest.isEqual(bob, alice) ? "Alice and Bob share the same secret." : "The two secrets are different.");
    }

    private static void requireKemKeyPair(PostQuantumKeyState keys) {
        if (keys.publicKey() == null || keys.privateKey() == null || !PostQuantumKeyCoordinator.isKemAlgorithm(keys.publicKey().getAlgorithm())) {
            throw new IllegalStateException("Generate an ML-KEM/Kyber key pair first.");
        }
    }
}
