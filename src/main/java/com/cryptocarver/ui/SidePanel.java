package com.cryptocarver.ui;

import com.cryptocarver.model.OperationDescriptor;
import com.cryptocarver.model.OperationRegistry;
import com.cryptocarver.model.OperationTexts;
import com.cryptocarver.service.I18nService;
import javafx.scene.control.*;
import javafx.scene.control.skin.VirtualFlow;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** The operations of the open section, listed under its row in the {@link NavigationRail}. */
public class SidePanel extends VBox {

    /** The export buttons are on the page of recent operations: two rows for one page would be one too many. */
    private static final String EXPORT_HISTORY = "op_hist_export";
    private static final double ROW_HEIGHT = 26;
    private static final double SMALLEST_HEIGHT = 84;
    private final TreeView<OperationNode> navigationTree;
    private Consumer<String> onItemSelected;
    private TreeItem<OperationNode> rootItem;
    private NavigationRail.Section currentSection = NavigationRail.Section.KEYS;
    /** First navigable leaf of the current section, captured before Favorites/Recents are
     *  spliced in, so a bare section switch lands on that section's own content rather than
     *  an unrelated global favorite. Null for sections with nothing selectable (e.g. Search). */
    private TreeItem<OperationNode> firstPrimaryOperation;
    private boolean synchronizingSelection;
    /** Groups that every section repeats after its own operations. */
    private TreeItem<OperationNode> favouritesGroup;
    private TreeItem<OperationNode> recentsGroup;
    /** The operation on screen, marked again whenever the tree is rebuilt. */
    private String openOperation;

    private Consumer<com.cryptocarver.model.HistoryCommand> onHistoryItemSelected;

    // Helper wrapper for TreeView
    private static class OperationNode {
        String label;
        OperationDescriptor descriptor;
        com.cryptocarver.model.HistoryCommand historyCommand;

        OperationNode(String label) { this.label = label; }
        OperationNode(OperationDescriptor desc) { this.descriptor = desc; this.label = desc.getTitle(); }
        OperationNode(com.cryptocarver.model.HistoryCommand cmd) {
            this.historyCommand = cmd;
            // Navigation recents are intentionally compact: the timestamp is
            // useful context, but does not belong in the tree row label.
            this.label = OperationTexts.name(cmd.getNavigationOperation())
                    + (cmd.getLabel() == null ? "" : " — " + OperationTexts.name(cmd.getLabel()));
            this.descriptor = OperationRegistry.getInstance().resolveNavigation(cmd.getNavigationOperation()).orElse(null);
        }

        @Override
        public String toString() { return label; }
    }

    public SidePanel() {
        setMinWidth(0);
        setMinHeight(SMALLEST_HEIGHT);
        setMaxWidth(Double.MAX_VALUE);
        getStyleClass().add("side-panel");

        // Navigation TreeView
        navigationTree = new TreeView<>();
        navigationTree.setShowRoot(false);
        navigationTree.setAccessibleText(I18nService.getInstance().text("side.navigation"));
        navigationTree.getStyleClass().add("navigation-tree");
        navigationTree.setFixedCellSize(ROW_HEIGHT);
        navigationTree.setMinHeight(0);
        navigationTree.expandedItemCountProperty().addListener((observable, before, rows) -> fitToRows());
        navigationTree.heightProperty().addListener((observable, before, height) -> revealSelected());

        // Custom Cell Factory for visual states
        navigationTree.setCellFactory(tv -> new TreeCell<>() {
            {
                // A long name is cut with an ellipsis (the tooltip has it whole) instead of scrolling sideways.
                setPrefWidth(0);
                setContentDisplay(ContentDisplay.RIGHT);
            }

            @Override
            protected void updateItem(OperationNode item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(null);
                setTooltip(null);
                setAccessibleText(null);
                if (empty || item == null) {
                    setText(null);
                    return;
                }
                boolean recent = item.historyCommand != null;
                setText(item.descriptor == null || recent ? item.label : OperationTexts.title(item.descriptor));
                if (item.descriptor == null) return;
                if (recent) {
                    setTooltip(new Tooltip(item.label + "\n" + item.historyCommand.getTimestamp()));
                    return;
                }
                if (item.descriptor.getStatus() != OperationDescriptor.Status.STABLE) {
                    setGraphic(badge(item.descriptor.getStatus()));
                    setAccessibleText(getText() + ", " + I18nService.getInstance().text("side.status." + item.descriptor.getStatus().name()));
                }
                setTooltip(new Tooltip(describe(item.descriptor)));
            }
        });

        VBox.setVgrow(navigationTree, Priority.ALWAYS);

        // Item selection handler
        navigationTree.getSelectionModel().selectedItemProperty().addListener((obs, old, newVal) -> {
            if (synchronizingSelection) return;
            if (newVal != null && newVal.isLeaf()) {
                OperationNode selected = newVal.getValue();

                if (selected.historyCommand != null) {
                    if (onHistoryItemSelected != null) {
                        onHistoryItemSelected.accept(selected.historyCommand);
                    } else if (onItemSelected != null) {
                        onItemSelected.accept(selected.historyCommand.getOperation());
                    }
                    return;
                }

                // Do not navigate to PLANNED operations
                if (selected.descriptor != null && selected.descriptor.getStatus() == OperationDescriptor.Status.PLANNED) {
                    return;
                }

                String navigationPath = selected.descriptor != null ? selected.descriptor.getNavigationPath() : selected.label;
                System.out.println("TreeView item selected: " + navigationPath);
                if (onItemSelected != null) {
                    onItemSelected.accept(navigationPath);
                }
            }
        });

        getChildren().add(navigationTree);

        // Initialize with default content (Keys)
        updateContent(NavigationRail.Section.KEYS);
    }

    /** A dot, so that the name keeps the row; the tooltip and the header of the page say what it means. */
    private static Region badge(OperationDescriptor.Status status) {
        Region dot = new Region();
        dot.getStyleClass().addAll("navigation-dot", status.name().toLowerCase(java.util.Locale.ROOT));
        return dot;
    }

    /** Category and aliases stay at hand without making the tree wider. */
    private static String describe(OperationDescriptor operation) {
        I18nService i18n = I18nService.getInstance();
        String text = OperationTexts.title(operation) + "\n" + OperationTexts.summary(operation)
                + "\n" + i18n.text("side.category", OperationTexts.category(operation));
        if (!operation.getAliases().isEmpty()) text += "\n" + i18n.text("side.aliases", String.join(", ", operation.getAliases()));
        if (operation.getStatus() != OperationDescriptor.Status.STABLE) {
            text += " (" + i18n.text("side.status." + operation.getStatus().name()) + ")";
        }
        return text;
    }

    /** As tall as its rows, so the next section follows them; when they do not fit, the tree scrolls. */
    private void fitToRows() {
        double height = navigationTree.getExpandedItemCount() * ROW_HEIGHT + 6;
        navigationTree.setPrefHeight(height);
        setMaxHeight(height);
        setMinHeight(Math.min(height, SMALLEST_HEIGHT));
    }

    private com.cryptocarver.model.HistoryManager historyManager;

    public void setHistoryManager(com.cryptocarver.model.HistoryManager historyManager) {
        this.historyManager = historyManager;
    }

    public void setOnHistoryItemSelected(Consumer<com.cryptocarver.model.HistoryCommand> handler) {
        this.onHistoryItemSelected = handler;
    }

    public void updateContent(NavigationRail.Section section) {
        boolean sameSection = section == currentSection;
        favouritesGroup = null;
        recentsGroup = null;
        if (section != NavigationRail.Section.SEARCH) {
            this.currentSection = section;
        }

        rootItem = new TreeItem<>(new OperationNode(localizedSection(section)));

        switch (section) {
            case PROCESS_DESIGNER:
                buildProcessDesignerTree();
                break;
            case CIPHER:
                buildCategoryTree("Cipher");
                break;
            case GENERIC:
                buildCategoryTree("Generic");
                break;
            case AUTHENTICATION:
                buildCategoryTree("Authentication");
                break;
            case KEYS:
                buildKeysTree(); // Custom grouping for keys
                break;
            case POST_QUANTUM:
                buildCategoryTree("Post-Quantum");
                break;
            case XML_SECURITY:
                buildCategoryTree("XML Security");
                break;
            case CERTIFICATES:
                buildCategoryTree("Certificates");
                break;
            case JOSE:
                buildCategoryTree("JOSE");
                break;
            case COSE:
                buildCategoryTree("COSE");
                break;
            case WALLET:
                buildCategoryTree("Wallet");
                break;
            case PAYMENTS:
                buildCategoryTree("Payments");
                break;
            case ASN1:
                buildCategoryTree("ASN1");
                break;
            case HISTORY:
                buildHistoryTree();
                break;
            case SEARCH:
                rootItem.getChildren().add(new TreeItem<>(new OperationNode(I18nService.getInstance().text("side.quickSearch"))));
                break;
        }

        // Snapshot the first real leaf of this section's own tree before Favorites/Recents
        // (which are global, not section-scoped) get spliced in above/below it.
        firstPrimaryOperation = section == NavigationRail.Section.SEARCH ? null : findFirstSelectableLeaf(rootItem);

        if (section != NavigationRail.Section.SEARCH) {
            attachFavoritesIfAny();
            if (section != NavigationRail.Section.HISTORY) {
                attachRecentsIfAny();
            }
        }

        // Replacing the tree would otherwise choose or lose rows by itself.
        synchronizingSelection = true;
        try {
            navigationTree.setRoot(rootItem);
            expandAll(rootItem);
        } finally {
            synchronizingSelection = false;
        }
        fitToRows();
        if (sameSection && openOperation != null) selectOperation(openOperation);
    }

    /**
     * Selects the first navigable operation of the current section without rebuilding the
     * tree. Used when the user switches sections via the rail icon or the breadcrumb section
     * pill, so the content pane lands on a real screen that matches the tree instead of
     * leaving whatever module happened to be shown before the switch.
     */
    public void selectFirstOperation() {
        if (firstPrimaryOperation != null) {
            navigationTree.getSelectionModel().select(firstPrimaryOperation);
            revealSelected();
        }
    }

    /** Moves the rows only when the marked one is out of sight, and never when all of them fit. */
    private void revealSelected() {
        int row = navigationTree.getSelectionModel().getSelectedIndex();
        int fitting = (int) (navigationTree.getHeight() / ROW_HEIGHT);
        if (row < 0 || fitting == 0) return;
        if (navigationTree.getExpandedItemCount() <= fitting) {
            navigationTree.scrollTo(0);
        } else if (navigationTree.lookup(".virtual-flow") instanceof VirtualFlow<?> rows
                && (rows.getFirstVisibleCell() == null || row <= rows.getFirstVisibleCell().getIndex()
                || row >= rows.getLastVisibleCell().getIndex())) {
            navigationTree.scrollTo(Math.max(0, row - fitting / 2));
        }
    }

    /** Leaves no operation marked, for a page that belongs to none. */
    void clearSelection() {
        openOperation = null;
        synchronizingSelection = true;
        try {
            navigationTree.getSelectionModel().clearSelection();
        } finally {
            synchronizingSelection = false;
        }
    }

    /** Selects and reveals the leaf for an externally initiated operation without re-entering navigation. */
    public boolean selectOperation(String navigationPath) {
        openOperation = navigationPath;
        TreeItem<OperationNode> item = findOperation(rootItem, navigationPath);
        if (item == null && currentSection == NavigationRail.Section.HISTORY) item = firstPrimaryOperation;
        if (item == null) return false;
        synchronizingSelection = true;
        try {
            navigationTree.getSelectionModel().select(item);
            revealSelected();
            return true;
        } finally {
            synchronizingSelection = false;
        }
    }

    private TreeItem<OperationNode> findOperation(TreeItem<OperationNode> node, String navigationPath) {
        if (node == null) return null;
        OperationNode value = node.getValue();
        if (value != null && value.descriptor != null
                && (value.descriptor.getNavigationPath().equalsIgnoreCase(navigationPath)
                || value.descriptor.getTitle().equalsIgnoreCase(navigationPath))) {
            return node;
        }
        // Its own row comes before the ones that repeat it among the favourites and the recents.
        for (boolean repeated : new boolean[] {false, true}) {
            for (TreeItem<OperationNode> child : node.getChildren()) {
                if ((child == favouritesGroup || child == recentsGroup) != repeated) continue;
                TreeItem<OperationNode> found = findOperation(child, navigationPath);
                if (found != null) return found;
            }
        }
        return null;
    }

    private TreeItem<OperationNode> findFirstSelectableLeaf(TreeItem<OperationNode> node) {
        if (node == null) return null;
        for (TreeItem<OperationNode> child : node.getChildren()) {
            OperationNode value = child.getValue();
            if (child.isLeaf()) {
                if (value == null) continue;
                if (value.historyCommand != null) return child;
                if (value.descriptor != null
                        && value.descriptor.getStatus() != OperationDescriptor.Status.PLANNED) {
                    return child;
                }
            } else {
                TreeItem<OperationNode> found = findFirstSelectableLeaf(child);
                if (found != null) return found;
            }
        }
        return null;
    }

    public NavigationRail.Section getCurrentSection() {
        return currentSection != null ? currentSection : NavigationRail.Section.KEYS;
    }

    private void attachFavoritesIfAny() {
        List<String> favs = com.cryptocarver.model.AppSettings.getInstance().getFavorites();
        if (favs.isEmpty()) return;

        TreeItem<OperationNode> favsGroup = new TreeItem<>(new OperationNode(I18nService.getInstance().text("side.favorites")));
        for (String fav : favs.stream().limit(5).toList()) {
            OperationDescriptor desc = OperationRegistry.getInstance().resolveNavigation(fav).orElse(null);
            if (desc != null) {
                favsGroup.getChildren().add(new TreeItem<>(new OperationNode(desc)));
            } else {
                favsGroup.getChildren().add(new TreeItem<>(new OperationNode(fav)));
            }
        }
        favouritesGroup = favsGroup;
        rootItem.getChildren().add(favsGroup);
    }

    private void attachRecentsIfAny() {
        if (historyManager == null) return;
        List<com.cryptocarver.model.HistoryCommand> items = historyManager.getHistoryItems();
        if (items.isEmpty()) return;

        recentsGroup = new TreeItem<>(new OperationNode(I18nService.getInstance().text("side.recent")));
        Set<String> seenNavigation = new LinkedHashSet<>();
        for (com.cryptocarver.model.HistoryCommand item : items) {
            String navigation = item.getNavigationOperation();
            if (navigation == null || navigation.isBlank() || seenNavigation.contains(navigation)) continue;
            // Legacy history can contain a result label that is no longer a
            // registered navigation target; do not expose a dead tree row.
            if (OperationRegistry.getInstance().resolveNavigation(navigation).isEmpty()) continue;
            seenNavigation.add(navigation);
            if (seenNavigation.size() > 5) break;
            recentsGroup.getChildren().add(new TreeItem<>(new OperationNode(item)));
        }
        if (!recentsGroup.getChildren().isEmpty()) rootItem.getChildren().add(recentsGroup);
    }

    private void buildHistoryTree() {
        buildCategoryTree("History");
        if (historyManager == null || historyManager.getHistoryItems().isEmpty()) {
            rootItem.getChildren().add(new TreeItem<>(new OperationNode(I18nService.getInstance().text("side.emptyHistory"))));
        } else {
            attachRecentsIfAny();
        }
    }

    private void buildProcessDesignerTree() {
        OperationDescriptor desc = OperationRegistry.getInstance().resolveNavigation("Process Designer").orElse(null);
        if (desc != null) {
            rootItem.getChildren().add(new TreeItem<>(new OperationNode(desc)));
        } else {
            rootItem.getChildren().add(new TreeItem<>(new OperationNode(I18nService.getInstance().text("nav.processDesigner"))));
        }
    }

    private void buildCategoryTree(String category) {
        List<OperationDescriptor> ops = OperationRegistry.getInstance().getAll().stream()
                .filter(o -> category.equals(o.getCategory()) && !EXPORT_HISTORY.equals(o.getId()))
                .collect(Collectors.toList());
        for (OperationDescriptor op : ops) {
            rootItem.getChildren().add(new TreeItem<>(new OperationNode(op)));
        }
    }

    private void buildKeysTree() {
        TreeItem<OperationNode> symmetric = new TreeItem<>(new OperationNode(I18nService.getInstance().text("side.keys.symmetric")));
        TreeItem<OperationNode> asymmetric = new TreeItem<>(new OperationNode(I18nService.getInstance().text("side.keys.asymmetric")));
        TreeItem<OperationNode> tools = new TreeItem<>(new OperationNode(I18nService.getInstance().text("side.keys.tools")));

        List<OperationDescriptor> keysOps = OperationRegistry.getInstance().getAll().stream()
                .filter(o -> "Keys".equals(o.getCategory()))
                .collect(Collectors.toList());

        for (OperationDescriptor op : keysOps) {
            if ("op_keys_atalla_akb".equals(op.getId())) {
                continue;
            }
            if (op.getId().startsWith("op_keys_rsa") || op.getId().startsWith("op_keys_ecdsa") ||
                op.getId().startsWith("op_keys_dsa") || op.getId().startsWith("op_keys_eddsa") ||
                op.getId().startsWith("op_keys_compare")) {
                asymmetric.getChildren().add(new TreeItem<>(new OperationNode(op)));
            } else if (op.getId().startsWith("op_keys_material") || op.getId().startsWith("op_keys_store")
                    || op.getId().startsWith("op_keys_pkcs11") || op.getId().startsWith("op_keys_icsf")) {
                tools.getChildren().add(new TreeItem<>(new OperationNode(op)));
            } else {
                symmetric.getChildren().add(new TreeItem<>(new OperationNode(op)));
            }
        }

        // The Thales tools also appear under Payments. Reuse their descriptors here
        // so the symmetric-key sidebar links to the existing panes without duplicating
        // operation IDs or changing the Payments navigation.
        for (String id : List.of("op_pay_thales_lmk", "op_pay_thales_key_block")) {
            OperationRegistry.getInstance().getById(id)
                    .ifPresent(op -> symmetric.getChildren().add(new TreeItem<>(new OperationNode(op))));
        }
        OperationRegistry.getInstance().getById("op_keys_atalla_akb")
                .ifPresent(op -> symmetric.getChildren().add(new TreeItem<>(new OperationNode(op))));

        rootItem.getChildren().addAll(symmetric, asymmetric, tools);
    }

    private void expandAll(TreeItem<?> item) {
        if (item != null && !item.isLeaf()) {
            item.setExpanded(true);
            for (TreeItem<?> child : item.getChildren()) {
                expandAll(child);
            }
        }
    }

    public void setOnItemSelected(Consumer<String> handler) {
        this.onItemSelected = handler;
    }

    private String localizedSection(NavigationRail.Section section) {
        String key = switch (section) {
            case POST_QUANTUM -> "postQuantum";
            case XML_SECURITY -> "xmlSecurity";
            case PROCESS_DESIGNER -> "processDesigner";
            default -> section.name().toLowerCase(java.util.Locale.ROOT);
        };
        return I18nService.getInstance().text("nav." + key);
    }

    /** Refreshes labels and tooltips; the section and the marked operation stay. */
    public void refreshLocalizedText() {
        navigationTree.setAccessibleText(I18nService.getInstance().text("side.navigation"));
        updateContent(currentSection);
    }
}
