package com.cryptocarver.ui;

import com.cryptocarver.model.process.NodeCatalog;
import com.cryptocarver.model.process.NodeDescriptor;
import com.cryptocarver.model.process.ProcessDefinition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.DataFormat;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Builds and filters the searchable process node palette. */
final class ProcessPaletteCoordinator {
    private static final DataFormat BLOCK_TYPE = blockType();

    private static DataFormat blockType() {
        String name = "application/x-cryptocarver-process-block";
        DataFormat known = DataFormat.lookupMimeType(name);
        return known == null ? new DataFormat(name) : known;
    }

    record View(Supplier<VBox> paletteItemsContainer,
                Function<String, String> text,
                Supplier<Integer> nodeCount,
                NodeAdder addNode,
                NodeAdder dropNode,
                DropHint dropHint,
                Consumer<ProcessDefinition.Node> selectNode,
                BiConsumer<NodeDescriptor, Node> paletteNodeCreated) {
        View {
            Objects.requireNonNull(paletteItemsContainer);
            Objects.requireNonNull(text);
            Objects.requireNonNull(nodeCount);
            Objects.requireNonNull(addNode);
            Objects.requireNonNull(dropNode);
            Objects.requireNonNull(dropHint);
            Objects.requireNonNull(selectNode);
            Objects.requireNonNull(paletteNodeCreated);
        }
    }

    @FunctionalInterface
    interface NodeAdder {
        ProcessDefinition.Node add(String type, String label, double x, double y);
    }

    /** Told where a block is being dragged over the canvas, and {@code over} false once it leaves. */
    @FunctionalInterface
    interface DropHint {
        void at(boolean over, double x, double y);
    }

    void buildPalette(View view, String filter) {
        filterPalette(view, filter);
    }

    void filterPalette(View view, String filter) {
        VBox paletteItemsContainer = view.paletteItemsContainer().get();
        if (paletteItemsContainer == null) return;
        paletteItemsContainer.getChildren().clear();

        Function<String, String> text = view.text();
        Supplier<Integer> nodeCount = view.nodeCount();
        NodeAdder addNode = view.addNode();
        Consumer<ProcessDefinition.Node> selectNode = view.selectNode();
        String query = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
        boolean first = true;
        for (String category : NodeCatalog.categories()) {
            List<NodeDescriptor> matching = offered(category).stream()
                    .filter(descriptor -> matchesSearch(view, descriptor, query))
                    .toList();
            if (matching.isEmpty()) continue;

            String categoryKey = "module.process.category." + switch (category) {
                case "Inputs" -> "inputs";
                case "Conversions" -> "conversions";
                case "Crypto" -> "crypto";
                case "Generators" -> "generators";
                case "Key Material" -> "keyMaterial";
                case "WS-Security" -> "wsSecurity";
                case "Outputs" -> "outputs";
                case "Wallet / eIDAS" -> "walletEidas";
                default -> category.toLowerCase(Locale.ROOT);
            };
            Label categoryHeader = new Label(text.apply(categoryKey).toUpperCase(Locale.ROOT));
            categoryHeader.getStyleClass().add("process-palette-category");
            paletteItemsContainer.getChildren().add(categoryHeader);

            for (NodeDescriptor descriptor : matching) {
                Block item = new Block(() -> add(nodeCount, addNode, selectNode, text, descriptor));
                item.setPadding(new Insets(4, 6, 4, 6));
                item.getStyleClass().add("process-palette-item");

                item.setAlignment(Pos.CENTER_LEFT);
                Label iconLabel = new Label();
                iconLabel.setGraphic(IconRegistry.processCategory(category));

                VBox textBox = new VBox(1);
                Label titleLabel = new Label(text.apply(descriptor.labelKey()));
                titleLabel.getStyleClass().add("process-palette-name");
                Label descLabel = new Label(text.apply(descriptor.descriptionKey()));
                descLabel.getStyleClass().add("helper-text");
                descLabel.setWrapText(true);
                // The list shows the names, so that more blocks fit; the tip says what each one does.
                descLabel.setVisible(false);
                descLabel.setManaged(false);
                Tooltip tip = new Tooltip(descLabel.getText() + "\n" + text.apply("module.process.palette.howToAdd"));
                tip.setWrapText(true);
                tip.setMaxWidth(320);
                Tooltip.install(item, tip);
                textBox.getChildren().addAll(titleLabel, descLabel);
                item.getChildren().addAll(iconLabel, textBox);
                view.paletteNodeCreated().accept(descriptor, item);
                item.setAccessibleText(titleLabel.getText());
                item.setAccessibleHelp(tip.getText());
                item.setFocusTraversable(first);
                first = false;

                item.setOnMouseClicked(event -> {
                    item.requestFocus();
                    if (event.getClickCount() == 2) item.add.run();
                });
                item.setOnDragDetected(event -> {
                    ClipboardContent dragged = new ClipboardContent();
                    dragged.put(BLOCK_TYPE, descriptor.type());
                    item.startDragAndDrop(TransferMode.COPY).setContent(dragged);
                    event.consume();
                });
                paletteItemsContainer.getChildren().add(item);
            }
        }
    }

    /** A block of the list, which the keyboard and a screen reader can add too. */
    private static final class Block extends HBox {
        private final Runnable add;

        Block(Runnable add) {
            super(6);
            this.add = add;
            setAccessibleRole(AccessibleRole.BUTTON);
            focusedProperty().addListener((observable, before, focused) -> { if (focused) reached(this); });
        }

        @Override
        public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
            if (action == AccessibleAction.FIRE) add.run();
            else super.executeAccessibleAction(action, parameters);
        }
    }

    /**
     * The list is a single stop of the Tab key: the arrows go through its blocks, and down from the search.
     * Enter or the space bar adds the one that has the focus, which stays there to add more.
     */
    void followKeys(TextField search, VBox items) {
        search.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() != KeyCode.DOWN || blocks(items).isEmpty()) return;
            goTo(blocks(items).get(0));
            event.consume();
        });
        items.addEventHandler(KeyEvent.KEY_PRESSED, event -> {
            if (!(event.getTarget() instanceof Block block) || event.isShortcutDown() || event.isAltDown()) return;
            List<Block> blocks = blocks(items);
            int at = blocks.indexOf(block);
            switch (event.getCode()) {
                case ENTER, SPACE -> block.add.run();
                case DOWN -> goTo(blocks.get(Math.min(at + 1, blocks.size() - 1)));
                case UP -> { if (at == 0) search.requestFocus(); else goTo(blocks.get(at - 1)); }
                case HOME -> goTo(blocks.get(0));
                case END -> goTo(blocks.get(blocks.size() - 1));
                default -> { return; }
            }
            event.consume();
        });
    }

    private static void goTo(Block block) {
        block.requestFocus();
        reached(block);
    }

    private static List<Block> blocks(VBox items) {
        return items.getChildren().stream().filter(Block.class::isInstance).map(Block.class::cast).toList();
    }

    /** The Tab key comes back to it, and the list moves just enough to show it. */
    private static void reached(Block block) {
        if (!(block.getParent() instanceof VBox items)) return;
        for (Block each : blocks(items)) each.setFocusTraversable(each == block);
        Node up = items.getParent();
        while (up != null && !(up instanceof ScrollPane)) up = up.getParent();
        if (!(up instanceof ScrollPane list)) return;
        double shown = list.getViewportBounds().getHeight(), hidden = items.getHeight() - shown;
        if (hidden <= 0) return;
        double from = list.getVvalue() * hidden;
        // With the name of its group, when it is the first.
        double top = items.getChildren().indexOf(block) <= 1 ? 0 : block.getBoundsInParent().getMinY();
        double bottom = block.getBoundsInParent().getMaxY();
        if (top < from) list.setVvalue(top / hidden);
        else if (bottom > from + shown) list.setVvalue((bottom - shown) / hidden);
    }

    /** Adds the first block of the list, for whoever searches and presses Enter. */
    void addFirst(View view, String filter) {
        String query = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return;
        NodeCatalog.categories().stream()
                .flatMap(category -> offered(category).stream())
                .filter(descriptor -> matchesSearch(view, descriptor, query)).findFirst()
                .ifPresent(descriptor -> add(view.nodeCount(), view.addNode(), view.selectNode(), view.text(), descriptor));
    }

    /** Lets the blocks of the list be dropped where they are wanted. */
    void acceptBlocks(Pane canvas, Supplier<View> view) {
        canvas.setOnDragOver(event -> {
            if (!event.getDragboard().hasContent(BLOCK_TYPE)) return;
            event.acceptTransferModes(TransferMode.COPY);
            view.get().dropHint().at(true, event.getX(), event.getY());
            event.consume();
        });
        canvas.setOnDragExited(event -> view.get().dropHint().at(false, 0, 0));
        canvas.setOnDragDropped(event -> {
            if (!event.getDragboard().hasContent(BLOCK_TYPE)) return;
            drop(view.get(), (String) event.getDragboard().getContent(BLOCK_TYPE), event.getX(), event.getY());
            event.setDropCompleted(true);
            event.consume();
        });
    }

    /** Adds a block at the given point of the canvas, or in the middle of the connection that passes there. */
    void drop(View view, String type, double x, double y) {
        NodeCatalog.descriptor(type).ifPresent(descriptor -> view.selectNode().accept(view.dropNode().add(type,
                view.text().apply(descriptor.labelKey()), x, y)));
    }

    private static void add(Supplier<Integer> nodeCount, NodeAdder addNode, Consumer<ProcessDefinition.Node> selectNode,
                            Function<String, String> text, NodeDescriptor descriptor) {
        int count = nodeCount.get();
        double placeX = 60 + (count % 5) * 40;
        double placeY = 80 + (count % 6) * 35;
        ProcessDefinition.Node added = addNode.add(
                descriptor.type(), text.apply(descriptor.labelKey()), placeX, placeY);
        selectNode.accept(added);
    }

    /** Some types are other names of a block, kept for processes saved long ago; the list has each block once. */
    static List<NodeDescriptor> offered(String category) {
        Set<String> names = new HashSet<>();
        return NodeCatalog.descriptorsByCategory(category).stream()
                .filter(descriptor -> names.add(descriptor.labelKey())).toList();
    }

    private boolean matchesSearch(View view, NodeDescriptor descriptor, String query) {
        if (query.isEmpty()) return true;
        return descriptor.type().toLowerCase(Locale.ROOT).contains(query)
                || descriptor.category().toLowerCase(Locale.ROOT).contains(query)
                || view.text().apply(descriptor.labelKey()).toLowerCase(Locale.ROOT).contains(query)
                || view.text().apply(descriptor.descriptionKey()).toLowerCase(Locale.ROOT).contains(query);
    }
}
