package com.cryptocarver.model;

import com.cryptocarver.service.I18nService;
import com.cryptocarver.service.UiText;

/**
 * Names and descriptions of the operations as the user reads them.
 *
 * <p>The descriptor's own title, category and path stay in English because history,
 * favourites and navigation use them as identifiers. In another language the texts come
 * from the operation's help entry.</p>
 */
public final class OperationTexts {
    private OperationTexts() { }

    public static String title(OperationDescriptor operation) {
        return fromHelp(operation.getId(), "title", operation.getTitle());
    }

    /** The first sentence of the help's purpose, or the descriptor's subtitle. */
    public static String summary(OperationDescriptor operation) {
        String purpose = fromHelp(operation.getId(), "purpose", operation.getSubtitle());
        if (purpose.equals(operation.getSubtitle())) return purpose;
        int end = purpose.indexOf(". ");
        return end < 0 ? purpose : purpose.substring(0, end + 1);
    }

    /** The title in the side menu, shorter when the whole one does not fit in its column. */
    public static String menuTitle(OperationDescriptor operation) {
        I18nService i18n = I18nService.getInstance();
        String key = "side.short." + operation.getId();
        return i18n.getBundle().containsKey(key) ? i18n.text(key) : title(operation);
    }

    public static String category(OperationDescriptor operation) {
        MenuPlace place = MenuPlace.of(operation);
        return place == null ? UiText.localize(operation.getCategory()) : I18nService.getInstance().text(place.sectionKey());
    }

    /** Translates an operation name or path; any other text is looked up as interface text. */
    public static String name(String operation) {
        if (operation == null) return null;
        if (UiText.isEnglish(I18nService.getInstance())) return operation;
        return OperationRegistry.getInstance().resolveNavigation(operation)
                .map(OperationTexts::title).orElseGet(() -> UiText.localize(operation));
    }

    /** What a history entry says was done. Records keep the English name, often with a detail behind it. */
    public static String record(String operation) {
        if (operation == null || UiText.isEnglish(I18nService.getInstance())) return operation;
        String whole = recorded(operation);
        if (whole != null) return whole;
        for (String separator : new String[] {" - ", ": "}) {
            int end = operation.indexOf(separator);
            String kind = end < 0 ? null : recorded(operation.substring(0, end));
            if (kind == null) continue;
            String detail = operation.substring(end + separator.length());
            String known = recorded(detail);
            if (known == null && detail.contains(" → ")) {
                known = java.util.Arrays.stream(detail.split(" → ")).map(UiText::localize)
                        .collect(java.util.stream.Collectors.joining(" → "));
            }
            return kind + separator + (known == null ? UiText.localize(detail) : known);
        }
        return UiText.localize(operation);
    }

    private static String recorded(String name) {
        String key = "operation.record." + name.toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        I18nService i18n = I18nService.getInstance();
        return i18n.getBundle().containsKey(key) ? i18n.text(key) : null;
    }

    private static String fromHelp(String id, String field, String english) {
        I18nService i18n = I18nService.getInstance();
        String key = "help.operation." + id + "." + field;
        if (UiText.isEnglish(i18n) || !i18n.getBundle().containsKey(key)) return UiText.localize(english);
        return i18n.text(key);
    }
}
