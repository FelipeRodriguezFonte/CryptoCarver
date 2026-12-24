package com.cryptocarver.ui;

import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Accordion;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.cryptocarver.model.AppSettings;
import com.cryptocarver.model.SecretVisibilityProfile;
import com.cryptocarver.model.TsaUrlSanitizer;
import com.cryptocarver.service.I18nService;

/** Captures and restores serializable JavaFX state across nested FXML controllers. */
public final class UiStateSnapshot {

    /**
     * Read-only controls that contain reusable key material rather than a derived report.
     * Explicit screen exports must preserve these artifacts so importing a key-generation
     * screen can recover the generated key pair/material exactly.
     */
    private static final Set<String> PORTABLE_READ_ONLY_ARTIFACTS = Set.of(
            "KeysController.generatedKeyField",
            "KeysController.rsaPublicKeyArea",
            "KeysController.rsaPrivateKeyArea",
            "KeysController.ecdsaPublicKeyArea",
            "KeysController.ecdsaPrivateKeyArea",
            "KeysController.dsaPublicKeyArea",
            "KeysController.dsaPrivateKeyArea",
            "KeysController.eddsaPublicKeyArea",
            "KeysController.eddsaPrivateKeyArea"
    );

    private static final Set<String> HISTORY_SENSITIVE_TOKENS = Set.of(
        "kbpk", "cvk", "pvk", "pin", "pan", "cvv",
            "key", "imk", "mk", "udk", "luk", "sk", "arqc", "arpc", "password", "secret", "private", "certificate", "cert",
            "iv", "nonce", "aad", "salt", "token", "mac", "signature",
            // EMV issuer/master-key abbreviations and existing input controls
            // whose contents are secret despite a generic or abbreviated id.
            "input", "payload", "info", "verify", "tag"
    );
    /** Lower-case field names: the subject field id is spelled certCNField. */
    private static final Set<String> PUBLIC_CERTIFICATE_PARAMETERS = Set.of(
            "certcnfield", "certvalidityfield", "certissuevalidityfield",
            "certissuesignaturefield", "certissuepathlengthfield"
    );
    private static final Set<String> LEGACY_SENSITIVE_TEXT_NAMES = Set.of(
            "smAcField", "derivePvvTargetPvvField", "derivePvvResultArea", "tr34ReceiveResultArea",
            "verify1MessageArea", "verify1ResultArea", "mac0OutputArea", "asicEPayloadsField"
    );
    /** Previous controller field names kept readable for sessions saved before selector IDs were normalized. */
    private static final Map<String, String> LEGACY_FIELD_ALIASES = Map.of(
            "keyLabStatusFilter", "keyLabStatusFilterCombo",
            "jwtAlgoCombo2", "jwtAlgo2Combo",
            "xmlSignTsaUrlCombo", "xmlSignTsaUrlText",
            "jwksArea", "jwksSecretArea",
            "discretionaryDataField", "track2DiscretionaryInputField",
            "icsfBatchLabels", "icsfBatchLabelsCheck"
    );

    private UiStateSnapshot() {
    }

    public static Map<String, Object> capture(Object rootController) {
        return capture(rootController, CaptureMode.FULL);
    }

    public static Map<String, Object> capture(Object rootController, CaptureMode mode) {
        return capture(rootController, mode, null, null);
    }

    /** Captures only selectors and toggles, suitable for automatic history records. */
    static Map<String, Object> captureConfiguration(Object rootController) {
        return capture(rootController, CaptureMode.NON_TEXT);
    }

    public static Map<String, Object> capturePortableConfiguration(Object rootController) {
        return capture(rootController, CaptureMode.EDITABLE_INPUTS);
    }

    /**
     * Captures editable inputs and selectors for history storage.
     *
     * <p>Whether secret fields are kept in the clear follows the Security menu's
     * {@link SecretVisibilityProfile}, the same switch that governs whether the rest of the
     * application shows secrets on screen. Under FULL_LAB, the profile a laboratory user
     * selects deliberately, a reopened history entry rebuilds the operation exactly as it
     * ran; MASKED and REDACTED keep replacing secrets with a placeholder.</p>
     *
     * <p>History is written to {@code ~/.cryptocarver/history.json} as plain text (owner-only
     * permissions, no encryption), so FULL_LAB does put that material on disk.</p>
     */
    public static Map<String, Object> captureHistoryRecipe(Object rootController) {
        return capture(rootController, CaptureMode.HISTORY_RECIPE);
    }

    /** True unless the user has selected the FULL_LAB profile in the Security menu. */
    private static boolean redactsHistorySecrets() {
        return !AppSettings.isFullLab();
    }

    /**
     * Restores a History recipe without rehydrating result panes or retaining
     * secrets that may have been left in the live screen. FULL_LAB recipes restore
     * their stored inputs; masked profiles keep sensitive inputs empty.
     */
    static List<Node> restoreHistoryRecipe(Object rootController, Map<String, Object> state) {
        clearHistorySensitiveControls(rootController);
        if (state == null || state.isEmpty()) return List.of();
        Map<String, Object> canonicalState = withRestorationAliases(state);
        Map<String, Object> safe = new LinkedHashMap<>();
        List<Node> redacted = new ArrayList<>();
        boolean restoreSensitive = AppSettings.isFullLab();
        visitControllers(rootController, (owner, field, value) -> {
            String qualifiedKey = key(owner, field);
            Object stored = canonicalState.containsKey(qualifiedKey)
                    ? canonicalState.get(qualifiedKey) : canonicalState.get(field.getName());
            if (value instanceof Node node && ("[REDACTED_SECRET]".equals(stored)
                    || (!restoreSensitive && holdsSecretValue(key(owner, field), stored)))) {
                redacted.add(node);
            }
        });
        canonicalState.forEach((key, value) -> {
            String field = key == null ? "" : key.substring(key.lastIndexOf('.') + 1);
            if ("[REDACTED_SECRET]".equals(value)) return;
            if (!isResultField(field) && (!isHistorySensitiveField(field) || restoreSensitive)) {
                safe.put(key, value);
            }
        });
        restore(rootController, safe);
        return List.copyOf(redacted);
    }

    /**
     * The controls a module can take back from a file, and whether each one is an input (true) or shows
     * a result (false). It does not depend on the page having been drawn or on the control having a value.
     */
    static Map<String, Boolean> ownedControls(Object rootController) {
        Map<String, Boolean> owned = new LinkedHashMap<>();
        visitControllers(rootController, (owner, field, value) -> owned.put(key(owner, field),
                !(value instanceof TextInputControl text) || text.isEditable()
                        || PORTABLE_READ_ONLY_ARTIFACTS.contains(key(owner, field))));
        return owned;
    }

    /** Captures the controls belonging to one visible operation pane. */
    static Map<String, Object> capturePortableConfiguration(
            Object rootController, Parent screenRoot, String section) {
        if (section == null || section.isBlank()) return capturePortableConfiguration(rootController);
        Node sectionRoot = findSectionRoot(screenRoot, section);
        if (sectionRoot == null) {
            throw new IllegalStateException("Unable to locate configuration section: " + section);
        }
        return capture(rootController, CaptureMode.EDITABLE_INPUTS, sectionRoot, screenRoot);
    }

    private static Map<String, Object> capture(
            Object rootController, CaptureMode mode, Node scopeRoot, Parent screenRoot) {
        Map<String, Object> state = new LinkedHashMap<>();
        // Resolved once so a single capture cannot straddle a profile change mid-traversal.
        boolean redactSecrets = mode == CaptureMode.HISTORY_RECIPE && redactsHistorySecrets();
        visitControllers(rootController, (owner, field, value) -> {
            if (scopeRoot != null && value instanceof Node node
                    && !isDescendantOf(node, scopeRoot) && !isSharedScreenControl(node, screenRoot)) return;
            if (mode == CaptureMode.NON_TEXT && value instanceof TextInputControl) return;
            // Result/report/read-only panes are execution output, never a
            // reusable History configuration. This also prevents a PEM, XML,
            // JWT or TR-31 block from being copied into a later reopen.
            if (mode == CaptureMode.HISTORY_RECIPE
                    && (isResultField(field.getName())
                    || (value instanceof TextInputControl && !((TextInputControl) value).isEditable()))) return;
            if (mode == CaptureMode.EDITABLE_INPUTS && value instanceof TextInputControl text
                    && !text.isEditable() && !PORTABLE_READ_ONLY_ARTIFACTS.contains(key(owner, field))) return;

            Object captured = readControlValue(value);
            if (captured != null) {
                if (redactSecrets && captured instanceof String text) {
                    captured = withoutHttpUserInfo(text);
                }
                // Blank secret fields hold nothing to redact; marking them would flag the
                // recipe as needing secrets and send the reopen focus to empty, hidden fields.
                if (redactSecrets && (isHistorySensitiveField(field.getName(), value)
                        || (captured instanceof String content
                            && PrivateKeyMaterialDetector.containsPrivateMaterial(content, 0)))
                        && !(captured instanceof String text && text.isBlank())) {
                    state.put(key(owner, field), "[REDACTED_SECRET]");
                } else {
                    state.put(key(owner, field), captured);
                }
            }
        });
        return state;
    }

    /** History keeps a restorable HTTP endpoint while excluding its embedded credentials. */
    private static String withoutHttpUserInfo(String value) {
        try {
            java.net.URI uri = new java.net.URI(value);
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                    || uri.getRawUserInfo() == null) return value;
            return TsaUrlSanitizer.withoutUserInfo(value);
        } catch (java.net.URISyntaxException ignored) {
            return value;
        }
    }

    /** Single History policy shared by capture, restore filtering and clearing. */
    /**
     * True when a captured entry is a sensitive field that actually holds a
     * value: blank text and the redaction marker do not count.
     */
    public static boolean holdsSecretValue(String key, Object value) {
        if (value == null || "[REDACTED_SECRET]".equals(value)) return false;
        if (value instanceof String text && text.isBlank()) return false;
        String field = key == null ? "" : key.substring(key.lastIndexOf('.') + 1);
        return isHistorySensitiveField(field);
    }

    public static boolean isHistorySensitiveField(String fieldName) {
        return isHistorySensitiveField(fieldName, null);
    }

    public static boolean isHistorySensitiveField(String fieldName, Object control) {
        if (isHistorySelector(fieldName, control)) return false;
        // Certificate subject, validity, signature algorithm and path length
        // are public metadata, unlike certificate PEM inputs and key material.
        if (fieldName != null && PUBLIC_CERTIFICATE_PARAMETERS.contains(fieldName.toLowerCase(java.util.Locale.ROOT))) return false;
        List<String> words = nameWords(fieldName);
        return HISTORY_SENSITIVE_TOKENS.stream().anyMatch(words::contains)
                || LEGACY_SENSITIVE_TEXT_NAMES.contains(fieldName);
    }

    private static boolean isHistorySelector(String fieldName, Object control) {
        if (control instanceof ComboBox<?> combo && combo.isEditable()) return false;
        if (control instanceof ComboBox<?> || control instanceof ChoiceBox<?> || control instanceof CheckBox
                || control instanceof Spinner<?> || control instanceof ToggleButton) return true;
        if (LEGACY_FIELD_ALIASES.containsKey(fieldName)) return fieldName.equals("keyLabStatusFilter");
        String lower = fieldName == null ? "" : fieldName.toLowerCase(java.util.Locale.ROOT);
        return lower.endsWith("combo") || lower.endsWith("choice") || lower.endsWith("check")
                || lower.endsWith("spinner") || lower.endsWith("radio") || lower.endsWith("toggle");
    }

    private static List<String> nameWords(String name) {
        if (name == null || name.isEmpty()) return List.of();
        return java.util.Arrays.stream(name.replaceAll("([a-z0-9])([A-Z])", "$1 $2")
                        .replaceAll("([A-Z])([A-Z][a-z])", "$1 $2")
                        .toLowerCase(java.util.Locale.ROOT).split("[^a-z0-9]+"))
                .filter(word -> !word.isEmpty()).toList();
    }

    private static boolean isResultField(String fieldName) {
        String lower = fieldName == null ? "" : fieldName.toLowerCase(java.util.Locale.ROOT);
        // These are input settings despite containing "output" in their FXML
        // id. They are needed to reproduce a history recipe and contain no
        // derived data or secret material.
        if (lower.contains("outputlength") || lower.contains("outputpath")
                || lower.contains("outputcolumn") || lower.contains("outputformat")
                || lower.contains("outputfile")) {
            return false;
        }
        return lower.contains("output") || lower.contains("result") || lower.contains("report")
                || lower.contains("diagnostic") || lower.contains("fingerprint")
                || lower.contains("kcv") || lower.contains("summary");
    }

    private static void clearHistorySensitiveControls(Object rootController) {
        if (rootController == null) return;
        visitControllers(rootController, (owner, field, value) -> {
            if (value instanceof TextInputControl input
                    && (isHistorySensitiveField(field.getName(), value) || isResultField(field.getName()))) {
                input.clear();
            }
        });
    }

    private static boolean isSharedScreenControl(Node node, Parent screenRoot) {
        return screenRoot != null && isDescendantOf(node, screenRoot)
                && !isInsideAnyTitledPane(node, screenRoot);
    }

    private static boolean isInsideAnyTitledPane(Node node, Parent root) {
        if (root instanceof TitledPane pane) {
            Node content = pane.getContent();
            if (content != null && isDescendantOf(node, content)) return true;
            return content instanceof Parent parent && isInsideAnyTitledPane(node, parent);
        }
        if (root instanceof Accordion accordion) {
            for (TitledPane pane : accordion.getPanes()) {
                Node content = pane.getContent();
                if (content != null && isDescendantOf(node, content)) return true;
                if (content instanceof Parent parent && isInsideAnyTitledPane(node, parent)) return true;
            }
        }
        for (Node child : root.getChildrenUnmodifiable()) {
            if (child instanceof Parent parent && isInsideAnyTitledPane(node, parent)) return true;
        }
        return false;
    }

    private static final Object SCREEN = new Object();

    /** For a control shown out of the screen it belongs to: saving that screen still counts it, and no other does. */
    static void keepInScreen(Node shown, Parent screen) { shown.getProperties().put(SCREEN, screen); }

    static void followsItsParent(Node shown) { shown.getProperties().remove(SCREEN); }

    private static Parent screenParent(Node node) {
        return node.hasProperties() && node.getProperties().get(SCREEN) instanceof Parent screen ? screen : node.getParent();
    }

    /** The closest title wins: "RSA Key Generation" is not the pane called "Key Generation" that comes before it. */
    private static Node findSectionRoot(Parent root, String section) {
        Set<String> own = sectionTexts(section, false);
        Set<String> related = sectionTexts(section, true);
        List<Predicate<String>> closeness = List.of(
                own::contains,
                pane -> own.stream().anyMatch(wanted -> holdsWords(pane, wanted)),
                related::contains,
                pane -> related.stream().anyMatch(wanted -> holdsWords(pane, wanted)),
                pane -> related.stream().anyMatch(wanted -> holdsWords(wanted, pane)));
        for (Predicate<String> close : closeness) {
            // An untitled pane normalizes to "", which every candidate trivially contains;
            // without this guard the first such pane would swallow the lookup.
            Node found = findSectionRoot(root, pane -> !pane.isEmpty() && close.test(pane));
            if (found != null) return found;
        }
        return null;
    }

    private static Node findSectionRoot(Parent root, Predicate<String> accepted) {
        if (root == null) return null;
        if (root instanceof TitledPane pane && accepted.test(normalizeSection(pane.getText()))) {
            return pane.getContent();
        }
        if (root instanceof Accordion accordion) {
            for (TitledPane pane : accordion.getPanes()) {
                if (accepted.test(normalizeSection(pane.getText()))) return pane.getContent();
                if (pane.getContent() instanceof Parent content) {
                    Node nested = findSectionRoot(content, accepted);
                    if (nested != null) return nested;
                }
            }
        }
        for (Node child : root.getChildrenUnmodifiable()) {
            if (child instanceof TitledPane pane
                    && accepted.test(normalizeSection(pane.getText()))) {
                return pane.getContent();
            }
            if (child instanceof Parent parent) {
                Node match = findSectionRoot(parent, accepted);
                if (match != null) return match;
            }
        }
        return null;
    }

    /**
     * Routes address a section by its canonical English name, but the pane on screen shows
     * whatever the active language renders. Matching the canonical name alone therefore finds
     * nothing on a translated UI, which surfaced as "Unable to locate configuration section"
     * for every section that actually has a translation.
     *
     * @param related also the titles that hold the section name among other words
     */
    private static Set<String> sectionTexts(String section, boolean related) {
        Set<String> accepted = new LinkedHashSet<>();
        String canonical = normalizeSection(section);
        if (canonical.isEmpty()) return accepted;
        accepted.add(canonical);
        for (Map<String, String> module : ModuleTextCatalog.allModules()) {
            module.forEach((source, bundleKey) -> {
                // Containment one way only: a pane title may carry more than the section
                // name ("Key Sharing" lives in "Key Sharing (XOR Split/Combine)"), but the
                // reverse would let a short generic entry such as "Inspect" drag in the
                // translation of an unrelated control.
                String title = normalizeSection(source);
                if (title.equals(canonical) || related && title.contains(canonical)) {
                    accepted.add(normalizeSection(I18nService.getInstance().text(bundleKey)));
                }
            });
        }
        accepted.remove("");
        return accepted;
    }

    /** Whole words only: "descifrar cuerpo" does not hold "cifrar cuerpo". */
    private static boolean holdsWords(String text, String words) {
        return (" " + text + " ").contains(" " + words + " ");
    }

    private static String normalizeSection(String value) {
        return value == null ? "" : value.replaceAll("[^\\p{L}\\p{N}]+", " ")
                .trim().toLowerCase(java.util.Locale.ROOT);
    }

    private static boolean isDescendantOf(Node node, Node ancestor) {
        for (Node current = node; current != null; current = screenParent(current)) {
            if (current == ancestor) return true;
        }
        return false;
    }

    static List<Node> restore(Object rootController, Map<String, Object> state) {
        List<Node> redactedNodes = new ArrayList<>();
        if (rootController == null || state == null || state.isEmpty()) return redactedNodes;

        Map<String, Object> canonicalState = withRestorationAliases(state);
        List<RestorationTask> tasks = new ArrayList<>();
        visitControllers(rootController, (owner, field, value) -> {
            String qualifiedKey = key(owner, field);
            boolean hasQualified = canonicalState.containsKey(qualifiedKey);
            if (hasQualified || canonicalState.containsKey(field.getName())) {
                Object saved = hasQualified ? canonicalState.get(qualifiedKey) : canonicalState.get(field.getName());
                tasks.add(new RestorationTask(owner, field, value, saved));
            }
        });

        // Sort tasks: ComboBox/ChoiceBox first
        tasks.sort((t1, t2) -> {
            boolean isCombo1 = t1.value instanceof ComboBox<?> || t1.value instanceof ChoiceBox<?>;
            boolean isCombo2 = t2.value instanceof ComboBox<?> || t2.value instanceof ChoiceBox<?>;
            if (isCombo1 && !isCombo2) return -1;
            if (!isCombo1 && isCombo2) return 1;
            return 0;
        });

        for (RestorationTask task : tasks) {
            Object value = task.value;
            Object saved = task.saved;
            if ("[REDACTED_SECRET]".equals(saved)) {
                // Old snapshots may have redacted a selector by name. Keep its
                // initialized default instead of clearing it or selecting the marker.
                if (!isHistorySelector(task.field.getName(), value)) writeControlValue(value, "");
                if (value instanceof Node node) {
                    redactedNodes.add(node);
                }
            } else {
                writeControlValue(value, saved);
            }
        }
        return redactedNodes;
    }

    /** Read aliases only; canonical keys (including null) always take precedence. */
    static Map<String, Object> withRestorationAliases(Map<String, Object> state) {
        Map<String, Object> canonical = new LinkedHashMap<>(state);
        state.forEach((savedKey, savedValue) -> {
            if (savedKey == null) return;
            int fieldStart = savedKey.lastIndexOf('.') + 1;
            String currentName = LEGACY_FIELD_ALIASES.get(savedKey.substring(fieldStart));
            if (currentName == null) return;
            canonical.remove(savedKey);
            String currentKey = savedKey.substring(0, fieldStart) + currentName;
            // A bare current key also wins over a qualified legacy key. Conversely,
            // restore already gives qualified current keys precedence over bare aliases.
            if (!state.containsKey(currentKey) && !state.containsKey(currentName)) {
                canonical.put(currentKey, savedValue);
            }
        });
        return canonical;
    }

    private static class RestorationTask {
        final Object owner;
        final Field field;
        final Object value;
        final Object saved;
        RestorationTask(Object owner, Field field, Object value, Object saved) {
            this.owner = owner;
            this.field = field;
            this.value = value;
            this.saved = saved;
        }
    }

    private static void visitControllers(Object rootController, FieldVisitor visitor) {
        if (rootController == null) return;
        Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        visitController(rootController, visitor, visited);
    }

    private static void visitController(Object controller, FieldVisitor visitor, Set<Object> visited) {
        if (controller == null || !visited.add(controller)) return;
        for (Field field : allFields(controller.getClass())) {
            if (!field.isAnnotationPresent(FXML.class)) continue;
            if ("keyLabImportBytesField".equals(field.getName())) continue;
            try {
                field.setAccessible(true);
                Object value = field.get(controller);
                if (value == null) continue;
                if (isSupportedControl(value)) {
                    visitor.accept(controller, field, value);
                } else if (isUiController(value)) {
                    visitController(value, visitor, visited);
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // A missing or inaccessible optional field must not make a session unusable.
            }
        }
    }

    private static List<Field> allFields(Class<?> type) {
        List<Field> fields = new ArrayList<>();
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            Collections.addAll(fields, current.getDeclaredFields());
        }
        return fields;
    }

    private static boolean isUiController(Object value) {
        Package ownerPackage = value.getClass().getPackage();
        return ownerPackage != null
                && ownerPackage.getName().equals(UiStateSnapshot.class.getPackageName())
                && value.getClass().getSimpleName().endsWith("Controller");
    }

    private static boolean isSupportedControl(Object value) {
        return value instanceof TextInputControl
                || value instanceof ComboBox<?>
                || value instanceof ChoiceBox<?>
                || value instanceof Spinner<?>
                || value instanceof CheckBox
                || value instanceof ToggleButton;
    }

    private static Object readControlValue(Object control) {
        if (control instanceof TextInputControl text) return text.getText();
        if (control instanceof ComboBox<?> combo) return storable(combo.getValue());
        if (control instanceof ChoiceBox<?> choice) return storable(choice.getValue());
        if (control instanceof Spinner<?> spinner) return spinner.getEditor().getText();
        if (control instanceof CheckBox checkBox) return checkBox.isSelected();
        if (control instanceof ToggleButton toggle) return toggle.isSelected();
        return null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void writeControlValue(Object control, Object saved) {
        if (control instanceof TextInputControl text) {
            text.setText(saved == null ? "" : String.valueOf(saved));
        } else if (control instanceof ComboBox combo) {
            combo.setValue(listed(combo.getItems(), saved, combo.getValue()));
        } else if (control instanceof ChoiceBox choice) {
            choice.setValue(listed(choice.getItems(), saved, choice.getValue()));
        } else if (control instanceof Spinner<?> spinner) {
            spinner.getEditor().setText(saved == null ? "" : String.valueOf(saved));
            if (spinner.isEditable()) spinner.commitValue();
        } else if (control instanceof CheckBox checkBox) {
            checkBox.setSelected(saved instanceof Boolean value
                    ? value : Boolean.parseBoolean(String.valueOf(saved)));
        } else if (control instanceof ToggleButton toggle) {
            toggle.setSelected(saved instanceof Boolean value
                    ? value : Boolean.parseBoolean(String.valueOf(saved)));
        }
    }

    /** An entry that is not plain text is saved by its name: the object itself does not survive a file. */
    private static Object storable(Object value) {
        if (value == null || value instanceof String || value instanceof Number || value instanceof Boolean) return value;
        return value instanceof Enum<?> constant ? constant.name() : String.valueOf(value);
    }

    /** The entry of a list that a saved value stands for; {@code current} when the list has no such entry. */
    private static Object listed(List<?> items, Object saved, Object current) {
        if (saved == null || items.contains(saved)) return saved;
        for (Object item : items) {
            Object stored = storable(item);
            // A session file reads every number back as a decimal one, and a page file as text.
            if (stored instanceof Number number && saved instanceof Number other
                    ? number.doubleValue() == other.doubleValue()
                    : saved.equals(String.valueOf(stored))) return item;
        }
        // Lists of text also take values they do not offer, as they did when the value was typed or renamed.
        boolean text = items.stream().allMatch(String.class::isInstance);
        return text && saved instanceof String ? saved : current;
    }

    private static String key(Object owner, Field field) {
        return owner.getClass().getSimpleName() + "." + field.getName();
    }

    @FunctionalInterface
    private interface FieldVisitor {
        void accept(Object owner, Field field, Object value);
    }

    public enum CaptureMode {
        FULL,
        NON_TEXT,
        EDITABLE_INPUTS,
        HISTORY_RECIPE
    }
}
