package com.cryptocarver.ui;

import javafx.beans.value.ChangeListener;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Presenter for the inline actionable error banner.
 * Manages banner visibility, field highlighting, field focusing, and redacted technical details clipboard copying.
 */
public class InlineErrorPresenter {

    @FunctionalInterface
    private interface ListenerUnregisterer {
        void unregister();
    }

    private static final PseudoClass MISSING = PseudoClass.getPseudoClass("missing");

    private final HBox errorBanner;
    private final Label errorBannerTitle;
    private final Label errorBannerRemedy;
    private final Button errorBannerGoToFieldBtn;
    private final Button errorBannerCopyDetailsBtn;
    private final Button errorBannerCloseBtn;

    /**
     * What follows the name of a parameter is hidden, unless it is the reason of the error: "token: The library was not
     * found". A value is a single word or has no word that only sentences have.
     */
    private static final String VALUE = "\\s*(?!\\[REDACTED)\\S+";
    private static final String VALUE_NOT_REASON = "\\s*(?!\\[REDACTED)(?!(?<=: )(?![0-9a-fA-F]+\\s)(?iu:\\p{L}+\\s+(?:\\p{L}+\\s+){0,3}?"
            + "(?:is|are|was|were|not|must|could|cannot|the|a|an|to|of|for|no|se|el|la|los|las|un|una|de|del|que|debe|deben|es|son|está|en)\\s+\\p{L}))\\S+";
    /** What is never the start of a reason, so whatever follows is hidden. */
    private static final String SECRETS = "secret|secretkey|privatekey|iv|nonce|aad|password|passphrase|pass|pin|payload|plaintext";
    private static final Pattern NAMED_SECRET = Pattern.compile("(?i)(" + SECRETS + ")[:=]" + VALUE);
    private static final Pattern NAMED_VALUE = Pattern.compile("(?i)(key|publickey|tag|token|signature|cert|certificate|ciphertext)[:=]" + VALUE_NOT_REASON);
    /** The same parameters in a translated message, where adjectives follow the noun ("clave privada RSA: ..."). */
    private static final String ADJECTIVES = "(?:\\s+[\\p{L}\\p{N}()-]+){0,3}";
    private static final Pattern SPANISH_SECRET = Pattern.compile("(?iu)\\b((?:secreto|contraseña|frase de paso|texto en claro)" + ADJECTIVES + ")\\s*[:=]" + VALUE);
    private static final Pattern SPANISH_VALUE = Pattern.compile("(?iu)\\b((?:clave|etiqueta|firma|certificado|datos|texto cifrado)" + ADJECTIVES + ")\\s*[:=]" + VALUE_NOT_REASON);
    /** 40 characters or more, unless they are the path of a file. */
    private static final Pattern BASE64 = Pattern.compile("(?<!/(?=(?:Users|home|var|opt|usr|tmp|private|Library|Applications|Volumes|mnt|media|etc)/))\\b[A-Za-z0-9+/]{40,}={0,2}\\b");

    private UserFacingError currentError;
    private Node focusBeforeError;
    private Node currentErrorTarget;
    private final List<Node> highlightedNodes = new ArrayList<>();
    private final List<ListenerUnregisterer> activeUnregisterers = new ArrayList<>();

    public InlineErrorPresenter(
            HBox errorBanner,
            Label errorBannerTitle,
            Label errorBannerRemedy,
            Button errorBannerGoToFieldBtn,
            Button errorBannerCopyDetailsBtn,
            Button errorBannerCloseBtn
    ) {
        this.errorBanner = errorBanner;
        this.errorBannerTitle = errorBannerTitle;
        this.errorBannerRemedy = errorBannerRemedy;
        this.errorBannerGoToFieldBtn = errorBannerGoToFieldBtn;
        this.errorBannerCopyDetailsBtn = errorBannerCopyDetailsBtn;
        this.errorBannerCloseBtn = errorBannerCloseBtn;
        installKeyboardActivation(errorBannerGoToFieldBtn);
        installKeyboardActivation(errorBannerCopyDetailsBtn);
        installKeyboardActivation(errorBannerCloseBtn);
        hideBanner();
    }

    private static void installKeyboardActivation(Button button) {
        if (button == null) return;
        button.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
                event.consume();
            }
        });
        button.addEventFilter(KeyEvent.KEY_RELEASED, event -> {
            if (event.getCode() == KeyCode.ENTER || event.getCode() == KeyCode.SPACE) {
                button.fire();
                event.consume();
            }
        });
    }

    public void showError(UserFacingError error, Node activeSceneRoot) {
        if (error == null) {
            hideBanner();
            return;
        }
        clearFieldErrors();
        Node previousFocus = activeSceneRoot != null && activeSceneRoot.getScene() != null
                ? activeSceneRoot.getScene().getFocusOwner() : null;
        if (previousFocus != null && !isDescendantOf(errorBanner, previousFocus)) {
            focusBeforeError = previousFocus;
        }
        this.currentError = error;

        if (errorBanner == null) {
            System.err.println("SHOW_ERROR: " + safeAccessibleText(error.title()) + " - "
                    + safeAccessibleText(error.remedy()));
            return;
        }

        String request = MissingInput.request(error);
        Wording words = Wording.of(error, request);
        show(errorBannerTitle, words.headline(), "a11y.errorTitle");
        show(errorBannerRemedy, words.explanation(), "a11y.errorRemedy");
        errorBanner.pseudoClassStateChanged(MISSING, request != null);
        // An empty field needs neither an explanation nor a technical report.
        for (Node extra : new Node[] {errorBannerCopyDetailsBtn, errorBanner.lookup("#errorBannerHelpBtn")}) {
            if (extra == null) continue;
            extra.setVisible(request == null);
            extra.setManaged(request == null);
        }

        currentErrorTarget = target(activeSceneRoot, error.fieldKey(), request);
        discardWithItsTab(activeSceneRoot);
        if (currentErrorTarget != null) highlightNode(currentErrorTarget);
        if (errorBannerGoToFieldBtn != null) {
            errorBannerGoToFieldBtn.setVisible(currentErrorTarget != null);
            errorBannerGoToFieldBtn.setManaged(currentErrorTarget != null);
        }

        errorBanner.setManaged(true);
        errorBanner.setVisible(true);

        // The banner is actionable but must not steal focus from a valid target.
        // ModernMainController also calls goToField for controller-level errors;
        // doing this here keeps the presenter safe for direct use and tests.
        if (isFocusableTarget(currentErrorTarget)) {
            currentErrorTarget.requestFocus();
            // A newly expanded TitledPane can claim focus during its layout
            // pulse. Reassert the target afterwards so the advertised
            // automatic focus is reliable in real JavaFX scenes.
            Platform.runLater(() -> Platform.runLater(() -> {
                if (isFocusableTarget(currentErrorTarget)) {
                    currentErrorTarget.requestFocus();
                }
            }));
        }
    }

    public void goToField(Node activeSceneRoot) {
        if (currentError == null || activeSceneRoot == null) return;
        if (!isFocusableTarget(currentErrorTarget)) {
            currentErrorTarget = target(activeSceneRoot, currentError.fieldKey(), MissingInput.request(currentError));
        }
        if (currentErrorTarget != null) currentErrorTarget.requestFocus();
    }

    /** The field the error names or, when it names none, the empty one its message talks about. */
    private Node target(Node root, String fieldKey, String request) {
        if (root == null) return null;
        Node named = findNodeByFieldKey(root, fieldKey);
        if (isFocusableTarget(named)) return named;
        Node found = request != null ? MissingInput.field(page(root), request) : MissingInput.named(page(root), currentError.detail());
        return isFocusableTarget(found) ? found : null;
    }

    /** An error belongs to the tab of the page it came from, and goes when another one is opened. */
    private void discardWithItsTab(Node root) {
        if (root == null) return;
        ShownNodes.visit(page(root), node -> {
            if (!(node instanceof TabPane tabs)) return;
            ChangeListener<Tab> listener = (selected, before, now) -> discard();
            tabs.getSelectionModel().selectedItemProperty().addListener(listener);
            activeUnregisterers.add(() -> tabs.getSelectionModel().selectedItemProperty().removeListener(listener));
        });
    }

    /** Where the operation is, without the menu, the search box or the inspector. */
    private static Node page(Node root) {
        Node content = root.lookup("#contentContainer");
        return content == null ? root : content;
    }

    /** What the banner says: the reason first, and a title only when it adds something to it. */
    record Wording(String headline, String explanation) {
        private static final List<String> SAYS_NOTHING = List.of("error.failed", "error.wrap.fallback.title", "preflight.title",
                "error.title.validation", "error.title.input");
        private static final int ONE_LINE = 160;

        static Wording of(UserFacingError error, String request) {
            String title = error.title() == null ? "" : error.title().strip();
            String detail = error.detail() == null ? "" : error.detail().strip();
            String remedy = error.remedy() == null ? "" : error.remedy().strip();
            if (request != null) return new Wording(closed(request), "");
            if (remedy.equals(detail)) remedy = "";
            var texts = com.cryptocarver.service.I18nService.getInstance();
            boolean empty = title.isEmpty() || title.equals("Operation Error")
                    || SAYS_NOTHING.stream().anyMatch(key -> title.equalsIgnoreCase(texts.text(key)));
            if (!detail.isEmpty() && empty && detail.length() <= ONE_LINE && !detail.contains("\n")) return new Wording(closed(detail), remedy);
            String explanation = detail.isEmpty() || remedy.isEmpty() ? detail + remedy : closed(detail) + " " + remedy;
            return new Wording(title.isEmpty() ? texts.text("error.failed") : title, explanation);
        }

        private static String closed(String sentence) {
            return sentence.matches("(?s).*[\\p{L}\\p{N})»\"'\\]]") ? sentence + "." : sentence;
        }
    }

    private static void show(Label label, String text, String help) {
        if (label == null) return;
        String safe = safeAccessibleText(text);
        label.setText(safe);
        label.setAccessibleText(safe);
        label.setAccessibleHelp(com.cryptocarver.service.I18nService.getInstance().text(help));
        label.setVisible(!safe.isEmpty());
        label.setManaged(!safe.isEmpty());
    }

    public void copyTechnicalDetails(StatusReporter reporter) {
        if (currentError == null) return;

        String redactedReport = formatRedactedTechnicalDetails(currentError);
        ClipboardContent content = new ClipboardContent();
        content.putString(redactedReport);
        Clipboard.getSystemClipboard().setContent(content);

        if (reporter != null) {
            reporter.updateStatus(com.cryptocarver.service.I18nService.getInstance().text("error.detailsCopied"));
        }
    }

    public void hideBanner() {
        hideBanner(true);
    }

    /** Drops an error that belongs to the operation being left, without pulling the focus back to it. */
    public void discard() {
        hideBanner(false);
    }

    private void hideBanner(boolean restoreFocus) {
        Node focusToRestore = isFocusableTarget(currentErrorTarget) ? currentErrorTarget : focusBeforeError;
        clearFieldErrors();
        currentError = null;
        currentErrorTarget = null;
        focusBeforeError = null;

        if (errorBanner != null) {
            errorBanner.setVisible(false);
            errorBanner.setManaged(false);
        }
        if (restoreFocus && isFocusableTarget(focusToRestore)) {
            focusToRestore.requestFocus();
        }
    }

    public boolean isVisible() {
        return errorBanner != null && errorBanner.isVisible();
    }

    public UserFacingError getCurrentError() {
        return currentError;
    }

    /** Shared redaction boundary for visible and accessible error text. */
    static String safeAccessibleText(String text) {
        return redactSecrets(text);
    }

    private static boolean isFocusableTarget(Node node) {
        return node != null && node.isVisible() && !node.isDisabled() && node.isFocusTraversable();
    }

    /** What the status bar says of an error: the same as the banner. */
    static String headline(UserFacingError error) {
        return Wording.of(error, MissingInput.request(error)).headline();
    }

    private static boolean isDescendantOf(Node ancestor, Node candidate) {
        if (ancestor == null || candidate == null) return false;
        Node current = candidate;
        while (current != null) {
            if (current == ancestor) return true;
            current = current.getParent();
        }
        return false;
    }

    private void highlightNode(Node node) {
        if (!node.getStyleClass().contains("field-error")) {
            node.getStyleClass().add("field-error");
            highlightedNodes.add(node);
        }

        if (node instanceof TextInputControl textControl) {
            ChangeListener<String> listener = (obs, oldVal, newVal) -> {
                if (newVal != null && !newVal.equals(oldVal)) {
                    node.getStyleClass().remove("field-error");
                }
            };
            textControl.textProperty().addListener(listener);
            activeUnregisterers.add(() -> textControl.textProperty().removeListener(listener));
        } else if (node instanceof ComboBox<?> comboBox) {
            ChangeListener<Object> listener = (obs, oldVal, newVal) -> {
                node.getStyleClass().remove("field-error");
            };
            comboBox.valueProperty().addListener(listener);
            activeUnregisterers.add(() -> comboBox.valueProperty().removeListener(listener));
        }
    }

    private void clearFieldErrors() {
        for (Node node : highlightedNodes) {
            if (node != null) {
                node.getStyleClass().remove("field-error");
            }
        }
        highlightedNodes.clear();

        for (ListenerUnregisterer unregisterer : activeUnregisterers) {
            try {
                unregisterer.unregister();
            } catch (Exception ignored) {}
        }
        activeUnregisterers.clear();
    }

    public static Node findNodeByFieldKey(Node root, String fieldKey) {
        if (root == null || fieldKey == null || fieldKey.isBlank()) return null;
        String cleanKey = fieldKey.trim().toLowerCase();

        // Complete the exact fx:id search before considering semantic aliases.
        // A recursive alias fallback can otherwise select an earlier "input" field
        // and prevent a later exact match from being reached.
        // Two pages can have a field with the same id, and the one on screen is the one that failed.
        Node shown = ShownNodes.first(root, node -> fieldKey.equals(node.getId()));
        if (shown != null) return shown;
        Node exact = findNodeByExactId(root, fieldKey);
        if (exact != null) return exact;

        // Fallback semantic alias search across scene graph.
        return findNodeByAlias(root, cleanKey);
    }

    private static Node findNodeByExactId(Node root, String fieldKey) {
        if (Objects.equals(root.getId(), fieldKey)) return root;
        if (root instanceof javafx.scene.Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Node found = findNodeByExactId(child, fieldKey);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static Node findNodeByAlias(Node root, String alias) {
        if (root == null || !root.isVisible()) return null;
        String id = root.getId() == null ? "" : root.getId().toLowerCase();

        if ((alias.contains("input") || alias.contains("data")) && (id.contains("input") || id.contains("data") || id.contains("message"))) {
            if (root instanceof TextInputControl) return root;
        }
        if (alias.contains("key") && (id.contains("key") || id.contains("priv") || id.contains("pub"))) {
            if (root instanceof TextInputControl) return root;
        }
        if ((alias.contains("iv") || alias.contains("nonce")) && (id.contains("iv") || id.contains("nonce"))) {
            if (root instanceof TextInputControl) return root;
        }
        if ((alias.contains("tag") || alias.contains("mac")) && (id.contains("tag") || id.contains("verify") || id.contains("mac"))) {
            if (root instanceof TextInputControl) return root;
        }
        if (alias.contains("cert") && (id.contains("cert") || id.contains("csr"))) {
            if (root instanceof TextInputControl) return root;
        }

        if (root instanceof javafx.scene.Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Node found = findNodeByAlias(child, alias);
                if (found != null) return found;
            }
        }
        return null;
    }

    public static String formatRedactedTechnicalDetails(UserFacingError error) {
        if (error == null) return "";

        StringBuilder sb = new StringBuilder();
        sb.append("[CryptoCarver Error Technical Report]\n");
        sb.append("Title: ").append(redactSecrets(error.title())).append("\n");
        if (error.detail() != null) {
            sb.append("Detail: ").append(redactSecrets(error.detail())).append("\n");
        }
        if (error.remedy() != null) {
            sb.append("Remedy: ").append(redactSecrets(error.remedy())).append("\n");
        }
        if (error.fieldKey() != null) {
            sb.append("Field: ").append(error.fieldKey()).append("\n");
        }
        if (error.cause() != null) {
            Throwable cause = error.cause();
            sb.append("Exception Class: ").append(cause.getClass().getName()).append("\n");
            if (cause.getMessage() != null) {
                sb.append("Exception Message: ").append(redactSecrets(cause.getMessage())).append("\n");
            }
            sb.append("Stack Trace:\n");
            StackTraceElement[] stack = cause.getStackTrace();
            int limit = Math.min(stack.length, 15);
            for (int i = 0; i < limit; i++) {
                sb.append("  at ").append(stack[i].toString()).append("\n");
            }
            if (stack.length > limit) {
                sb.append("  ... ").append(stack.length - limit).append(" more frames\n");
            }
        }
        return sb.toString();
    }

    public static String redactSecrets(String text) {
        if (text == null) return "";
        // Redact PEM blocks: -----BEGIN ... -----END ...
        String redacted = text.replaceAll("-----BEGIN[^-]+-----[\\s\\S]*?-----END[^-]+-----", "[REDACTED_PEM_BLOCK]");
        for (Pattern named : new Pattern[] {NAMED_SECRET, NAMED_VALUE, SPANISH_SECRET, SPANISH_VALUE}) {
            redacted = named.matcher(redacted).replaceAll("$1=[REDACTED]");
        }
        redacted = BASE64.matcher(redacted).replaceAll("[REDACTED_BASE64]");
        // Redact long hexadecimal strings (32+ chars)
        redacted = redacted.replaceAll("\\b[0-9a-fA-F]{32,}\\b", "[REDACTED_HEX]");
        return redacted;
    }
}
