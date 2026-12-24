package com.cryptocarver.service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The error messages in the language of the interface. The exceptions speak English, because the command line and the
 * tests read them, and are translated on their way to the screen from the {@value #PREFIX} entries of the bundle. What
 * comes from the JDK or from a library has no entry and stays as it is, like the data of whoever uses the program.
 */
public final class ErrorWords {
    public static final String PREFIX = "error.text.";
    /** What a message names: the field in "Username is required", with its article, or the operation in "XML signing: …". */
    public static final String NAME_PREFIX = "error.name.";

    private static final UiText.Dictionary NAMES = new UiText.Dictionary(NAME_PREFIX);
    /** With the texts of the interface, so that the most specific wins. What opens a message is a name, never a frame. */
    private static final UiText.Dictionary MESSAGES = new UiText.Dictionary("([^:]+?)", UiText.KEY_PREFIX, PREFIX) {
        /** What the translation puts in quotes is data; after a colon or a bracket comes another message, or data. */
        @Override
        String part(String value, String before, I18nService i18n) {
            if (before.endsWith("«") || before.endsWith("`")) return value;
            String message = reason(value, i18n);
            boolean named = message.equals(value) && !before.endsWith(": ") && !before.endsWith("(") && !before.endsWith("\n");
            return named ? anyCase(NAMES, value, i18n) : message;
        }
    };

    /** Where a frame ends and the reason starts; the dialogs put it in a line of its own. */
    private static final Pattern PAUSE = Pattern.compile(": |\\n+");

    private ErrorWords() { }

    public static String localize(String text) { return localize(text, I18nService.getInstance()); }

    /** Whether a message in English is one of the program, and not of the JDK or of a library. */
    public static boolean knows(String text) {
        if (text == null || text.isBlank() || text.strip().indexOf(' ') < 0) return false;
        String message = text.strip();
        char first = message.charAt(0);
        String other = (Character.isUpperCase(first) ? Character.toLowerCase(first) : Character.toUpperCase(first)) + message.substring(1);
        return MESSAGES.knows(message) || MESSAGES.knows(other);
    }

    /** A message, or one inside a frame that may be translated already: "La operación ha fallado: Username is required." */
    static String localize(String text, I18nService i18n) {
        if (text == null || text.isBlank() || UiText.isEnglish(i18n)) return text;
        String found = anyCase(MESSAGES, text, i18n);
        for (Matcher pause = PAUSE.matcher(found); pause.find(); ) {
            String reason = found.substring(pause.end());
            String translated = reason(reason, i18n);
            if (!translated.equals(reason)) {
                found = found.substring(0, pause.end()) + translated;
                break;
            }
        }
        int first = found.indexOf(": ");
        return first < 0 ? found : frame(found.substring(0, first), i18n) + found.substring(first);
    }

    /** The operation that failed, alone or in brackets: "XML signing", "La operación PAdES ha fallado (PAdES signing)". */
    private static String frame(String text, I18nService i18n) {
        int open = text.endsWith(")") ? text.lastIndexOf('(') : -1;
        return open < 0 ? operation(text, i18n)
                : text.substring(0, open + 1) + operation(text.substring(open + 1, text.length() - 1), i18n) + ")";
    }

    /** A single word is data, even when it is also the name of a field. */
    private static String operation(String text, I18nService i18n) { return text.indexOf(' ') < 0 ? text : name(text, i18n); }

    /** The name of a field as it goes inside a sentence of the interface. */
    public static String fieldName(String name) { return name(name, I18nService.getInstance()); }

    static String name(String name, I18nService i18n) { return anyCase(NAMES, name, i18n); }

    /** A message inside another. A single word is data, even when some label says the same. */
    private static String reason(String text, I18nService i18n) {
        return text.strip().indexOf(' ') < 0 ? text : anyCase(MESSAGES, text, i18n);
    }

    /** The screens write in capitals the first letter of a message that the exception has in lower case. */
    private static String anyCase(UiText.Dictionary words, String text, I18nService i18n) {
        String found = words.localize(text, i18n);
        if (!found.equals(text) || text.isEmpty()) return found;
        char first = text.charAt(0);
        String other = (Character.isUpperCase(first) ? Character.toLowerCase(first) : Character.toUpperCase(first)) + text.substring(1);
        String translated = words.localize(other, i18n);
        return translated.equals(other) ? text : translated;
    }
}
