package com.cryptocarver.model;

import com.cryptocarver.service.I18nService;
import com.cryptocarver.ui.UiNavigationRegistry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Builds the command palette's model without depending on JavaFX controls. */
public final class PaletteCommandCatalog {
    public interface Actions {
        void showQuickStart();
        void navigateToModule(String moduleName);
        void openBatchEncryptRecord();
        void openBatchDecryptRecord();
        void toggleInspector();
        void toggleSidePanel();
        default void runMainAction() { }
        default void togglePresentationMode() { }
        boolean hasCurrentResult();
        void openExpandedResultViewer();
        void increaseFontSize();
        void decreaseFontSize();
        void copyOutput();
        void addCurrentOutputToShelf();
        void toggleFavorite();
    }

    private PaletteCommandCatalog() {
    }

    public static List<CommandItem> build(Actions actions) {
        return build(actions, List.of());
    }

    /** Every command, with the operations of {@code recents} first and the favourites after them. */
    public static List<CommandItem> build(Actions actions, List<OperationDescriptor> recents) {
        List<CommandItem> commands = new ArrayList<>();
        if (actions == null) {
            return commands;
        }
        I18nService i18n = I18nService.getInstance();
        commands.add(command("nav_quickstart", i18n.text("command.quickStart.title"),
                i18n.text("command.category.navigationRoot"), i18n.text("command.quickStart.description"),
                List.of("quickstart", "home", "start", "dashboard", "guided"), null, () -> true,
                actions::showQuickStart));
        List<OperationDescriptor> favorites = AppSettings.getInstance().getFavorites().stream()
                .flatMap(route -> OperationRegistry.getInstance().resolveNavigation(route).stream()).toList();
        for (OperationDescriptor descriptor : OperationRegistry.getInstance().getAll()) {
            String list = recents.contains(descriptor) ? "command.category.recent"
                    : favorites.contains(descriptor) ? "command.category.favorite" : "command.category.navigation";
            if (OperationMenu.isOtherName(descriptor) || UiNavigationRegistry.resolve(descriptor.getNavigationPath()).isEmpty()) {
                continue;
            }
            if ("op_auth_mac".equals(descriptor.getId())) {
                addMacCommands(commands, i18n, actions, list);
                continue;
            }
            List<String> keywords = new ArrayList<>(descriptor.getAliases());
            keywords.addAll(OperationSearchTerms.forOperation(descriptor.getId()));
            keywords.add(descriptor.getTitle());
            keywords.add(descriptor.getCategory());
            keywords.add(descriptor.getNavigationPath());
            commands.add(command("nav_" + descriptor.getId(), OperationTexts.title(descriptor),
                    i18n.text(list, OperationTexts.category(descriptor)),
                    OperationTexts.summary(descriptor),
                    keywords, null, () -> true, () -> actions.navigateToModule(descriptor.getNavigationPath())));
        }
        commands.add(command("batch_encrypt_record", i18n.text("command.batch.encryptRecord.title"),
                i18n.text("command.category.navigation", i18n.text("command.batch.category")),
                i18n.text("command.batch.encryptRecord.description"),
                List.of("Encrypt Record", "Batch Runner", "record batch", "encrypt many"), null,
                () -> true, actions::openBatchEncryptRecord));
        commands.add(command("batch_decrypt_record", i18n.text("command.batch.decryptRecord.title"),
                i18n.text("command.category.navigation", i18n.text("command.batch.category")),
                i18n.text("command.batch.decryptRecord.description"),
                List.of("Decrypt Record", "Batch Runner", "record batch", "decrypt many"), null,
                () -> true, actions::openBatchDecryptRecord));
        commands.add(command("action_run", i18n.text("menu.run"),
                i18n.text("command.category.actions"), i18n.text("command.run.description"),
                List.of("run", "execute", "calculate", "main action"), shortcut("Run Operation"), () -> true,
                actions::runMainAction));
        commands.add(command("view_presentation", i18n.text("menu.presentation"),
                i18n.text("command.category.toolsView"), i18n.text("command.presentation.description"),
                List.of("presentation", "present", "record", "video", "projector", "zoom"), shortcut("Presentation Mode"),
                () -> true, actions::togglePresentationMode));
        commands.add(command("view_inspector", i18n.text("command.inspector.title"),
                i18n.text("command.category.toolsView"), i18n.text("command.inspector.description"),
                List.of("inspector", "details", "toggle", "panel"), shortcut("Toggle Inspector"), () -> true,
                actions::toggleInspector));
        commands.add(command("view_side_panel", i18n.text("command.sidePanel.title"),
                i18n.text("command.category.toolsView"), i18n.text("command.sidePanel.description"),
                List.of("sidebar", "rail", "toggle", "panel"), shortcut("Toggle Side Panel"), () -> true,
                actions::toggleSidePanel));
        commands.add(command("view_expand_result", i18n.text("command.expandResult.title"),
                i18n.text("command.category.toolsView"), i18n.text("command.expandResult.description"),
                List.of("expand", "result", "viewer", "fullscreen"), shortcut("Expand Result"),
                actions::hasCurrentResult, actions::openExpandedResultViewer));
        commands.add(command("view_zoom_in", i18n.text("command.zoomIn.title"),
                i18n.text("command.category.toolsView"), i18n.text("command.zoomIn.description"),
                List.of("zoom", "font", "larger", "increase"), shortcut("Zoom In (Font)"), () -> true,
                actions::increaseFontSize));
        commands.add(command("view_zoom_out", i18n.text("command.zoomOut.title"),
                i18n.text("command.category.toolsView"), i18n.text("command.zoomOut.description"),
                List.of("zoom", "font", "smaller", "decrease"), shortcut("Zoom Out (Font)"), () -> true,
                actions::decreaseFontSize));
        commands.add(command("action_copy_output", i18n.text("command.copyOutput.title"),
                i18n.text("command.category.actions"), i18n.text("command.copyOutput.description"),
                List.of("copy", "output", "clipboard"), shortcut("Copy Output"),
                actions::hasCurrentResult, actions::copyOutput));
        commands.add(command("action_add_shelf", i18n.text("command.addShelf.title"),
                i18n.text("command.category.actions"), i18n.text("command.addShelf.description"),
                List.of("shelf", "add", "output", "buffer"), null, actions::hasCurrentResult,
                actions::addCurrentOutputToShelf));
        commands.add(command("action_toggle_favorite", i18n.text("command.favorite.title"),
                i18n.text("command.category.actions"), i18n.text("command.favorite.description"),
                List.of("favorite", "star", "bookmark", "toggle", "pin"), shortcut("Toggle Favorite"),
                () -> true, actions::toggleFavorite));
        List<String> first = Stream.concat(recents.stream(), favorites.stream())
                .flatMap(operation -> commandIds(operation).stream()).distinct().toList();
        commands.sort(Comparator.comparingInt(command -> {
            int place = first.indexOf(command.getId());
            return place < 0 ? first.size() : place;
        }));
        return commands;
    }

    /** The page of message authentication codes has a command for each algorithm. */
    private static List<String> commandIds(OperationDescriptor operation) {
        return "op_auth_mac".equals(operation.getId()) ? List.of("nav_auth_hmac", "nav_auth_cmac")
                : List.of("nav_" + operation.getId());
    }

    private static CommandItem command(String id, String title, String category, String description,
            List<String> keywords, String shortcut, java.util.function.BooleanSupplier enabled, Runnable action) {
        return new CommandItem(id, title, category, description, keywords, shortcut, enabled, action);
    }

    private static String shortcut(String action) {
        return KeyboardShortcutRegistry.findShortcutByAction(action)
                .map(KeyboardShortcutEntry::getKeyCombination).orElse(null);
    }

    private static void addMacCommands(List<CommandItem> commands, I18nService i18n, Actions actions, String list) {
        String navigation = i18n.text(list, i18n.text("nav.authentication"));
        commands.add(command("nav_auth_hmac", i18n.text("command.hmac.title"), navigation,
                i18n.text("command.hmac.description"), macKeywords("HMAC"),
                null, () -> true, () -> actions.navigateToModule("MAC")));
        commands.add(command("nav_auth_cmac", i18n.text("command.cmac.title"), navigation,
                i18n.text("command.cmac.description"), macKeywords("CMAC"),
                null, () -> true, () -> actions.navigateToModule("MAC")));
        commands.add(command("nav_auth_retail_mac", i18n.text("command.retailMac.title"),
                i18n.text("command.category.navigation", i18n.text("nav.payments")),
                i18n.text("command.retailMac.description"), Arrays.asList("Retail MAC", "MAC", "EMV", "ISO 9797-1"),
                null, () -> true, () -> actions.navigateToModule("EMV Operations")));
    }

    private static List<String> macKeywords(String name) {
        List<String> keywords = new ArrayList<>(List.of(name, "Message Authentication Codes", "MAC"));
        // The two commands open the same screen, but each one answers only to its own algorithm.
        OperationSearchTerms.forOperation("op_auth_mac").stream()
                .filter(term -> !term.contains("MAC") || term.startsWith(name))
                .filter(term -> !term.startsWith("RFC") || "HMAC".equals(name))
                .forEach(keywords::add);
        return keywords;
    }
}
