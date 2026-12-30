package com.cryptocarver.ui;

import com.cryptocarver.service.I18nService;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.Priority;
import java.util.function.Consumer;

/**
 * The sections, one per row, with the operations of the open one listed right under it.
 * Hiding the operations leaves only the icons.
 * Search lives in the command palette. The SEARCH enum value remains for route compatibility.
 */
public class NavigationRail extends VBox {

    private final ToggleGroup toggleGroup;
    private SidePanel sidePanel;
    private ScrollPane viewport;
    /** Whether the section was opened after the menu was last put in its place. */
    private boolean justOpened;
    private Consumer<Section> onSectionSelected;
    private boolean syncingSelection;
    /** Not a section: it opens the start page, which belongs to none. */
    private final Button homeButton;
    private static final javafx.css.PseudoClass SELECTED = javafx.css.PseudoClass.getPseudoClass("selected");
    private Runnable onHome;
    private static final double ROW_HEIGHT = 28;
    private static final double COMPACT_WIDTH = 34;
    /** Only the icons are shown, because the operations are hidden. */
    private final javafx.beans.property.ReadOnlyBooleanWrapper compact = new javafx.beans.property.ReadOnlyBooleanWrapper(false);

    // Navigation sections
    public enum Section {
        SEARCH("search", "Search"),
        PROCESS_DESIGNER("processDesigner", "Process Designer"),
        GENERIC("generic", "Generic"),
        CIPHER("cipher", "Cipher"),
        AUTHENTICATION("authentication", "Authentication"),
        KEYS("keys", "Keys"),
        POST_QUANTUM("postQuantum", "Post-Quantum"),
        // Declaration order is the rail's visual order and nothing else: routes resolve by
        // name and no caller depends on ordinal(), so grouping drives the order here.
        // Formats and standards, per docs/HANDOFF_UX_PROFESIONAL.md UXP-21.
        CERTIFICATES("certificates", "Certificates"),
        JOSE("jose", "JOSE"),
        COSE("cose", "COSE"),
        WALLET("wallet", "Wallet / eIDAS"),
        XML_SECURITY("xmlSecurity", "XML Security"),
        ASN1("asn1", "ASN.1"),
        // Domain.
        PAYMENTS("payments", "Payments"),
        HISTORY("history", "History");

        private final String icon;
        private final String label;

        Section(String icon, String label) {
            this.icon = icon;
            this.label = label;
        }

        public String getIcon() {
            return icon;
        }

        public String getLabel() {
            return label;
        }

        /** The key of its name in the texts of the interface, the same that {@code MenuPlace} gives. */
        public String textKey() {
            return "nav." + switch (this) {
                case POST_QUANTUM -> "postQuantum";
                case XML_SECURITY -> "xmlSecurity";
                case PROCESS_DESIGNER -> "processDesigner";
                default -> name().toLowerCase(java.util.Locale.ROOT);
            };
        }
    }

    public NavigationRail() {
        toggleGroup = new ToggleGroup();

        // Rail styling via CSS
        getStyleClass().add("navigation-rail");
        setFillWidth(true);

        homeButton = homeButton();
        getChildren().add(homeButton);
        toggleGroup.selectedToggleProperty().addListener((observable, before, section) -> {
            if (section != null) homeButton.pseudoClassStateChanged(SELECTED, false);
            justOpened = true;
            placeSidePanel();
        });

        // Create buttons for main sections
        for (Section section : Section.values()) {
            if (section == Section.SEARCH) continue;
            // Group boundaries are drawn as their own hairline node, never as a border on the
            // button: a border shared the edges with the active-section indicator, so a selected
            // group head repainted its separator in the accent colour.
            if (isGroupStart(section) && !getChildren().isEmpty()) {
                addGroupSeparator();
            }
            addButton(section);
        }

        // Select Keys by default
        selectSection(Section.KEYS);
    }

    private Button homeButton() {
        Button button = new Button();
        button.setId("railHomeButton");
        button.getStyleClass().setAll("rail-button");
        asRow(button, "home");
        describeHome(button);
        button.setOnAction(event -> { if (onHome != null) onHome.run(); });
        return button;
    }

    private void asRow(javafx.scene.control.ButtonBase button, String iconName) {
        var icon = IconRegistry.icon(iconName);
        icon.setIconSize(16);
        button.setGraphic(icon);
        button.setMinHeight(ROW_HEIGHT);
        button.setPrefHeight(ROW_HEIGHT);
        button.setMaxHeight(ROW_HEIGHT);
        button.setMinWidth(COMPACT_WIDTH);
        button.setMaxWidth(Double.MAX_VALUE);
        button.contentDisplayProperty().bind(javafx.beans.binding.Bindings.when(compact)
                .then(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY).otherwise(javafx.scene.control.ContentDisplay.LEFT));
        button.alignmentProperty().bind(javafx.beans.binding.Bindings.when(compact).then(Pos.CENTER).otherwise(Pos.CENTER_LEFT));
    }

    private static void describeHome(Button button) {
        String label = I18nService.getInstance().text("nav.home");
        button.setText(label);
        button.setTooltip(new Tooltip(I18nService.getInstance().text("nav.home.help")));
        button.setAccessibleText(label);
        button.setAccessibleHelp(I18nService.getInstance().text("nav.home.help"));
    }

    void setOnHome(Runnable action) {
        this.onHome = action;
    }

    /** Marks the start page as the open one: no section is. */
    void selectHome() {
        syncingSelection = true;
        try {
            toggleGroup.selectToggle(null);
            homeButton.pseudoClassStateChanged(SELECTED, true);
        } finally {
            syncingSelection = false;
        }
    }

    private void addButton(Section section) {
        ToggleButton button = new ToggleButton(localizedLabel(section)) {
            /** The open section stays marked when it is pressed again. */
            @Override public void fire() { if (!isSelected()) super.fire(); }
        };
        button.setToggleGroup(toggleGroup);
        button.getStyleClass().add("rail-button");
        asRow(button, section.getIcon());
        button.setTooltip(new Tooltip(localizedLabel(section)));
        button.setAccessibleText(localizedLabel(section));
        button.setAccessibleHelp(localizedLabel(section));
        button.setFocusTraversable(true);

        // Selection handler
        button.selectedProperty().addListener((obs, wasSelected, isNowSelected) -> {
            if (isNowSelected) {
                handleSectionSelected(section);
            }
        });

        button.setUserData(section);
        getChildren().add(button);
    }

    private void addGroupSeparator() {
        Region separator = new Region();
        separator.getStyleClass().add("rail-separator");
        separator.setMinHeight(1);
        separator.setPrefHeight(1);
        separator.setMaxHeight(1);
        separator.setMaxWidth(Double.MAX_VALUE);
        separator.setMouseTransparent(true);
        separator.setFocusTraversable(false);
        VBox.setMargin(separator, new javafx.geometry.Insets(4, 8, 4, 8));
        getChildren().add(separator);
    }

    private boolean isGroupStart(Section section) {
        // Work | Cryptography | Formats and standards | Domain | History (UXP-21).
        return switch (section) {
            case PROCESS_DESIGNER, GENERIC, CERTIFICATES, PAYMENTS, HISTORY -> true;
            default -> false;
        };
    }

    private String localizedLabel(Section section) {
        return I18nService.getInstance().text(section.textKey());
    }

    /** Reapplies only user-visible rail labels; section identity and routes remain unchanged. */
    public void refreshLocalizedText() {
        describeHome(homeButton);
        for (var node : getChildren()) {
            if (node instanceof ToggleButton button && button.getUserData() instanceof Section section) {
                String label = localizedLabel(section);
                button.setText(label);
                button.setTooltip(new Tooltip(label));
                button.setAccessibleText(label);
                button.setAccessibleHelp(label);
            }
        }
    }

    private void handleSectionSelected(Section section) {
        System.out.println("Rail section selected: " + section.getLabel());

        if (syncingSelection) return;
        if (onSectionSelected != null) {
            onSectionSelected.accept(section);
            return;
        }
        // Fallback for isolated uses of the control.
        if (sidePanel != null) {
            sidePanel.setVisible(true);
            sidePanel.setManaged(true);
            sidePanel.updateContent(section);
            // Without this, switching sections only refreshed the tree: the content pane,
            // breadcrumb and toolbar kept showing whatever operation was active before the
            // click, out of sync with the newly selected section.
            sidePanel.selectFirstOperation();
        }
    }

    /** Lists the operations inside the rail, under the section they belong to. */
    public void setSidePanel(SidePanel panel) {
        this.sidePanel = panel;
        if (panel == null) return;
        VBox.setVgrow(panel, Priority.ALWAYS);
        panel.visibleProperty().addListener((observable, before, visible) -> compact.set(!visible));
        compact.set(!panel.isVisible());
        panel.setOnReveal(this::keepOpenInSight);
        placeSidePanel();
    }

    /** The menu goes in a place that scrolls when the window is too low for it. */
    void setViewport(ScrollPane place) {
        viewport = place;
        place.viewportBoundsProperty().addListener((observable, before, bounds) -> {
            if (sidePanel == null || before.getHeight() == bounds.getHeight()) return;
            double sections = getChildren().stream().filter(node -> node != sidePanel && node.isManaged())
                    .mapToDouble(node -> node.prefHeight(-1) + getSpacing()).sum();
            sidePanel.setRoom(bounds.getHeight() - sections);
            Platform.runLater(this::keepOpenInSight);
        });
    }

    /** The section that is open, with what it lists; when there is no room for all of it, at least the operation on screen. */
    private void keepOpenInSight() {
        Node open = (Node) toggleGroup.getSelectedToggle();
        if (open == null || viewport == null) return;
        boolean fromItsStart = justOpened;
        justOpened = false;
        viewport.layout();
        double shown = viewport.getViewportBounds().getHeight();
        double hidden = getHeight() - shown;
        if (hidden <= 0) return;
        double from = viewport.getVvalue() * hidden;
        double top = open.getBoundsInParent().getMinY();
        boolean lists = sidePanel.isManaged() && sidePanel.getParent() == this;
        double bottom = (lists ? sidePanel : open).getBoundsInParent().getMaxY();
        if (bottom - top <= shown) {
            if (bottom > from + shown) from = bottom - shown;
            if (top < from) from = top;
        } else {
            double row = sidePanel.getBoundsInParent().getMinY() + Math.max(0, sidePanel.selectedRowTop());
            double rowEnd = row + sidePanel.rowHeight();
            if (!fromItsStart && row >= from && rowEnd <= from + shown) return;
            from = rowEnd - top <= shown ? top : row - shown / 2;
        }
        viewport.setVvalue(Math.min(hidden, from) / hidden);
    }

    /** The start page belongs to no section, so it lists none. */
    private void placeSidePanel() {
        if (sidePanel == null) return;
        int row = getChildren().indexOf(toggleGroup.getSelectedToggle());
        if (row >= 0 && getChildren().indexOf(sidePanel) == row + 1) return;
        getChildren().remove(sidePanel);
        row = getChildren().indexOf(toggleGroup.getSelectedToggle());
        if (row >= 0) getChildren().add(row + 1, sidePanel);
    }

    void showSidePanel(boolean show) {
        if (sidePanel == null) return;
        sidePanel.setVisible(show);
        sidePanel.setManaged(show);
    }

    javafx.beans.property.ReadOnlyBooleanProperty compactProperty() { return compact.getReadOnlyProperty(); }

    boolean isCompact() { return compact.get(); }

    public void setOnSectionSelected(Consumer<Section> handler) {
        this.onSectionSelected = handler;
    }

    /** Updates active affordance without treating a programmatic route sync as a rail click. */
    public void selectSectionSilently(Section section) {
        syncingSelection = true;
        try {
            for (var node : getChildren()) {
                if (node instanceof ToggleButton button && button.getUserData() == section) {
                    button.setSelected(true);
                    return;
                }
            }
        } finally {
            syncingSelection = false;
        }
    }

    public void selectSection(Section section) {
        for (var node : getChildren()) {
            if (node instanceof ToggleButton button && button.getUserData() == section) {
                button.setSelected(true);
                break;
            }
        }
    }
}
