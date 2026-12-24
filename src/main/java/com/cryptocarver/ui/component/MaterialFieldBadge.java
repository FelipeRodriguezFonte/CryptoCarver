package com.cryptocarver.ui.component;

import com.cryptocarver.crypto.CertificateGenerator;
import com.cryptocarver.crypto.SharedMaterialParser;
import com.cryptocarver.model.MaterialDetectionResult;
import com.cryptocarver.service.CryptoMaterialDetector;
import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.UiText;
import javafx.application.Platform;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;

import java.nio.charset.StandardCharsets;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Reusable material field status badge and validator indicator.
 * Displays purpose label, format in use, byte count, and validity status
 * without exposing secret values.
 */
public class MaterialFieldBadge extends Label {
    private static final String BADGE = "cryptocarver.sizeBadge";

    public enum Status {
        EMPTY,
        VALID,
        INVALID,
        INCOMPLETE,
        NOT_APPLICABLE
    }

    private String purpose;
    private String fixedFormat;
    private ComboBox<String> formatCombo;
    private TextInputControl targetInput;
    private Integer expectedBytes;
    private Set<Integer> acceptedByteLengths;
    private final Consumer<Locale> localeListener = locale -> {
        try {
            // At once when possible: a waiting task would hold the window even after it is closed.
            if (Platform.isFxApplicationThread()) leaveOrEnterField();
            else Platform.runLater(this::leaveOrEnterField);
        } catch (IllegalStateException noToolkit) {
            // Nothing is on screen; the next change of the field writes it in the new language.
        }
    };
    private Status currentStatus = Status.EMPTY;
    private int currentByteCount = 0;
    private boolean aboutText = true;
    private String currentFormatName = "UTF-8";

    public MaterialFieldBadge() {
        getStyleClass().add("material-field-badge");
        setVisible(true);
        setManaged(true);
    }

    public MaterialFieldBadge(String purpose) {
        this();
        this.purpose = purpose;
    }

    public void attach(TextInputControl input, String defaultFormat) {
        this.targetInput = input;
        if (input != null) input.getProperties().put(BADGE, this);
        this.fixedFormat = defaultFormat;
        if (input != null) {
            input.textProperty().addListener((obs, oldVal, newVal) -> updateState());
            input.focusedProperty().addListener((obs, oldVal, newVal) -> leaveOrEnterField());
            I18nService.getInstance().addLocaleChangeListener(localeListener);
            visibleProperty().bind(input.visibleProperty());
            managedProperty().bind(input.managedProperty());
        }
        updateState();
    }

    public void attach(TextInputControl input, ComboBox<String> formatCombo) {
        this.targetInput = input;
        if (input != null) input.getProperties().put(BADGE, this);
        this.formatCombo = formatCombo;
        if (input != null) {
            input.textProperty().addListener((obs, oldVal, newVal) -> updateState());
            input.focusedProperty().addListener((obs, oldVal, newVal) -> leaveOrEnterField());
            I18nService.getInstance().addLocaleChangeListener(localeListener);
            visibleProperty().bind(input.visibleProperty());
            managedProperty().bind(input.managedProperty());
        }
        if (formatCombo != null) {
            formatCombo.valueProperty().addListener((obs, oldVal, newVal) -> updateState());
        }
        updateState();
    }

    /** A key reference or a missing choice is not about the text of the field, so it stays. */
    private void leaveOrEnterField() {
        if (aboutText) updateState();
    }

    public void setPurpose(String purpose) {
        this.purpose = purpose;
        updateState();
    }

    public String getPurpose() {
        return purpose;
    }

    public void setExpectedBytes(Integer expectedBytes) {
        this.expectedBytes = expectedBytes;
        this.acceptedByteLengths = null;
        updateState();
    }

    public void setAcceptedByteLengths(int... acceptedByteLengths) {
        this.expectedBytes = null;
        this.acceptedByteLengths = acceptedByteLengths == null
                ? null
                : IntStream.of(acceptedByteLengths).boxed().collect(Collectors.toUnmodifiableSet());
        updateState();
    }

    /** Whether a value of that size is what the field asks for now; true when it does not ask for any. */
    public static boolean takes(TextInputControl input, int bytes) {
        if (!(input.getProperties().get(BADGE) instanceof MaterialFieldBadge badge)) return true;
        return badge.expectedBytes == null ? badge.acceptedByteLengths == null || badge.acceptedByteLengths.contains(bytes) : badge.expectedBytes == bytes;
    }

    public Integer getExpectedBytes() {
        return expectedBytes;
    }

    public void setFixedFormat(String format) {
        this.fixedFormat = format;
        updateState();
    }

    public Status getCurrentStatus() {
        return currentStatus;
    }

    public int getCurrentByteCount() {
        return currentByteCount;
    }

    public String getCurrentFormatName() {
        return currentFormatName;
    }

    public void updateState() {
        this.aboutText = true;
        String format = fixedFormat;
        if (formatCombo != null && formatCombo.getValue() != null) {
            format = formatCombo.getValue();
        }
        if (format == null || format.trim().isEmpty()) {
            format = "UTF-8";
        }
        this.currentFormatName = format;

        String rawText = targetInput != null ? targetInput.getText() : null;
        if (rawText == null || rawText.trim().isEmpty()) {
            this.currentStatus = Status.EMPTY;
            this.currentByteCount = 0;
            setText("");
            applyStyle(Status.EMPTY);
            if (targetInput != null) {
                targetInput.getStyleClass().remove("input-field-error");
            }
            return;
        }

        // Apply uniform space normalization (trim)
        String trimmed = rawText.trim();
        boolean valid = true;
        int byteCount = 0;
        ByteReading reading = null;
        String detectedFormatLabel = format;

        String fmtUpper = format.toUpperCase();

        if (fmtUpper.contains("HEX") && fmtUpper.contains("BASE64")) {
            // Dual Hex / Base64 format: delegate to SharedMaterialParser
            String clean = trimmed.replaceAll("\\s+", "");
            if (clean.matches("^[0-9a-fA-F]*$") && clean.length() % 2 == 0) {
                try {
                    byte[] decoded = SharedMaterialParser.parseBytesByFormat(trimmed, "HEX");
                    byteCount = decoded.length;
                    detectedFormatLabel = "HEX";
                } catch (Exception e) {
                    valid = false;
                }
            } else {
                try {
                    byte[] decoded = SharedMaterialParser.parseBytesByFormat(trimmed, "BASE64");
                    byteCount = decoded.length;
                    detectedFormatLabel = "BASE64";
                } catch (Exception e) {
                    valid = false;
                }
            }
        } else if (fmtUpper.contains("HEX") && fmtUpper.contains("ASCII")) {
            // AAD or dual Hex/ASCII input: evaluate as Hex if valid hex, else US-ASCII (matching CipherController)
            String hexClean = trimmed.replaceAll("\\s+", "");
            if (hexClean.matches("^[0-9a-fA-F]*$") && hexClean.length() % 2 == 0) {
                byteCount = hexClean.length() / 2;
                detectedFormatLabel = "Hex";
            } else {
                byteCount = trimmed.getBytes(StandardCharsets.US_ASCII).length;
                detectedFormatLabel = "ASCII";
            }
        } else if (fmtUpper.contains("PEM") && fmtUpper.contains("DER")) {
            // Dual PEM / DER certificate or key input using SharedMaterialParser
            if (trimmed.contains("-----BEGIN")) {
                try {
                    if (trimmed.contains("PRIVATE KEY")) {
                        SharedMaterialParser.parsePrivateKeyPem(trimmed);
                        detectedFormatLabel = "PEM";
                    } else if (trimmed.contains("PUBLIC KEY")) {
                        SharedMaterialParser.parsePublicKeyPem(trimmed);
                        detectedFormatLabel = "PEM";
                    } else {
                        X509Certificate cert = SharedMaterialParser.parseCertificate(trimmed);
                        byteCount = cert.getEncoded().length;
                        detectedFormatLabel = "PEM";
                    }
                } catch (Exception e) {
                    valid = false;
                }
            } else {
                try {
                    X509Certificate cert = SharedMaterialParser.parseCertificate(trimmed);
                    byteCount = cert.getEncoded().length;
                    detectedFormatLabel = "DER";
                } catch (Exception e) {
                    valid = false;
                }
            }
        } else if (fmtUpper.contains("HEX")) {
            reading = ByteReading.hex(trimmed, ByteReading.Separators.SPACES, lengths());
            valid = reading.state() == ByteReading.State.READY;
            byteCount = reading.bytes();
        } else if (fmtUpper.contains("BASE64")) {
            String b64Clean = trimmed.replaceAll("\\s+", "");
            try {
                byte[] decoded = Base64.getDecoder().decode(b64Clean);
                byteCount = decoded.length;
            } catch (Exception e) {
                valid = false;
            }
        } else if (fmtUpper.contains("PEM")) {
            try {
                if (trimmed.contains("PRIVATE KEY")) {
                    SharedMaterialParser.parsePrivateKeyPem(trimmed);
                    detectedFormatLabel = "PEM";
                } else if (trimmed.contains("PUBLIC KEY")) {
                    SharedMaterialParser.parsePublicKeyPem(trimmed);
                    detectedFormatLabel = "PEM";
                } else if (trimmed.contains("CERTIFICATE")) {
                    X509Certificate cert = SharedMaterialParser.parseCertificate(trimmed);
                    byteCount = cert.getEncoded().length;
                    detectedFormatLabel = "PEM";
                } else {
                    try {
                        SharedMaterialParser.parsePrivateKeyPem(trimmed);
                    } catch (Exception e1) {
                        SharedMaterialParser.parsePublicKeyPem(trimmed);
                    }
                    detectedFormatLabel = "PEM";
                }
            } catch (Exception e) {
                valid = false;
            }
        } else if (fmtUpper.contains("DER")) {
            try {
                X509Certificate cert = CertificateGenerator.parseCertificate(trimmed);
                byteCount = cert.getEncoded().length;
                detectedFormatLabel = "DER";
            } catch (Exception e) {
                valid = false;
            }
        } else {
            // Default UTF-8 / Text — byte count of trimmed input to match handlers
            byteCount = trimmed.getBytes(StandardCharsets.UTF_8).length;
        }

        this.currentByteCount = byteCount;
        if (valid) {
            this.currentStatus = Status.VALID;
            setText(reading != null ? reading.message()
                    : describe(detectedFormatLabel, trimmed, byteCount));
            applyStyle(Status.VALID);
            if (targetInput != null) {
                targetInput.getStyleClass().remove("input-field-error");
            }
        } else {
            this.currentStatus = Status.INVALID;
            setText(reading != null ? reading.message() : ByteReading.invalid(format).message());
            // Half a key is not a mistake while its digits are still being typed.
            boolean typing = reading != null && reading.state() == ByteReading.State.UNFINISHED
                    && targetInput != null && targetInput.isFocused();
            applyStyle(typing ? Status.EMPTY : Status.INVALID);
            if (targetInput != null) {
                targetInput.getStyleClass().remove("input-field-error");
                if (!typing) targetInput.getStyleClass().add("input-field-error");
            }
        }
    }

    public void updateStateNotApplicable() {
        this.aboutText = false;
        this.currentStatus = Status.NOT_APPLICABLE;
        this.currentByteCount = 0;
        setText("");
        applyStyle(Status.NOT_APPLICABLE);
        if (targetInput != null) {
            targetInput.getStyleClass().remove("input-field-error");
        }
    }

    public void updateStateIncomplete(String reason) {
        this.aboutText = false;
        this.currentStatus = Status.INCOMPLETE;
        this.currentByteCount = 0;
        setText(reason == null ? "" : reason);
        applyStyle(Status.INCOMPLETE);
        if (targetInput != null && !targetInput.getStyleClass().contains("input-field-error")) {
            targetInput.getStyleClass().add("input-field-error");
        }
    }

    public void updateStateKeyReference(String keyName, String algorithm, String kcv, boolean available) {
        this.aboutText = false;
        this.currentStatus = available ? Status.VALID : Status.INVALID;
        this.currentByteCount = 0;
        StringBuilder sb = new StringBuilder(keyName != null ? keyName : "");
        if (algorithm != null) sb.append(" (").append(algorithm).append(")");
        if (kcv != null && !kcv.isEmpty()) sb.append(" · KCV ").append(kcv);
        if (!available) sb.append(" · ").append(I18nService.getInstance().text("bytes.info.metadataOnly"));
        setText(sb.toString());
        applyStyle(available ? Status.VALID : Status.INVALID);
        if (targetInput != null) {
            if (!available) {
                if (!targetInput.getStyleClass().contains("input-field-error")) targetInput.getStyleClass().add("input-field-error");
            } else {
                targetInput.getStyleClass().remove("input-field-error");
            }
        }
    }

    /** Certificates and keys say what they are; anything else, its format and size. */
    private static String describe(String format, String text, int bytes) {
        if ("PEM".equals(format) || "DER".equals(format)) {
            MaterialDetectionResult found = CryptoMaterialDetector.detect(text);
            if (found.getType().isPem()) return found.describe(UiText.localize(found.getStatusLabelText()));
            return bytes > 0 ? ByteReading.ready(format, bytes).message() : format;
        }
        return ByteReading.ready("HEX".equals(format) ? "Hexadecimal" : "BASE64".equals(format) ? "Base64" : format,
                bytes).message();
    }

    private int[] lengths() {
        if (acceptedByteLengths != null) return acceptedByteLengths.stream().mapToInt(Integer::intValue).toArray();
        return expectedBytes != null && expectedBytes > 0 ? new int[]{expectedBytes} : new int[0];
    }

    /** Shows this state in a label of the form, which takes no room while there is nothing to say. */
    public void showIn(Label target) {
        Runnable update = () -> {
            target.setText(getText());
            target.getStyleClass().setAll(getStyleClass());
            boolean show = !getText().isEmpty() && isVisible() && isManaged();
            target.setVisible(show);
            target.setManaged(show);
        };
        textProperty().addListener(observable -> update.run());
        visibleProperty().addListener(observable -> update.run());
        managedProperty().addListener(observable -> update.run());
        getStyleClass().addListener((javafx.beans.InvalidationListener) observable -> update.run());
        update.run();
    }

    private void applyStyle(Status status) {
        getStyleClass().removeAll("material-badge-valid", "material-badge-invalid", "material-badge-empty", "material-badge-info");
        switch (status) {
            case VALID:
                getStyleClass().add("material-badge-valid");
                break;
            case INVALID:
            case INCOMPLETE:
                getStyleClass().add("material-badge-invalid");
                break;
            case NOT_APPLICABLE:
                getStyleClass().add("material-badge-info");
                break;
            case EMPTY:
            default:
                getStyleClass().add("material-badge-empty");
                break;
        }
    }
}
