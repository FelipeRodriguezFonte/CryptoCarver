package com.cryptocarver.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Interface texts shared by every screen, looked up by their English value.
 *
 * <p>Forms declare their labels in English and the controllers write status and error
 * messages in English. This class finds the translation of those texts in the
 * {@value #KEY_PREFIX} entries of the bundle, including messages with a variable part such
 * as {@code "Error generating key: {0}"}. A text without an entry is returned as it is.</p>
 */
public final class UiText {
    public static final String KEY_PREFIX = "ui.text.";

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d)}");
    private static final String ANYTHING = "(.+?)";
    /** What comes before it can have parentheses of its own, as the name of an EMV tag does. */
    private static final String SIZE = "([^()]+?)";
    private static final Dictionary SHARED = new Dictionary(KEY_PREFIX);

    private UiText() { }

    /** English text to bundle key, for {@code ModuleI18n} bindings. */
    public static Map<String, String> keysByEnglishText() {
        return SHARED.keys;
    }

    public static String localize(String text) {
        return localize(text, I18nService.getInstance());
    }

    static String localize(String text, I18nService i18n) {
        return SHARED.localize(text, i18n);
    }

    /** English is the language the texts are written in, so nothing has to be looked up. */
    public static boolean isEnglish(I18nService i18n) {
        return Locale.ENGLISH.getLanguage().equals(i18n.getLocale().getLanguage());
    }

    /** The entries of the bundle under one prefix or several, looked up by their English value. */
    static class Dictionary {
        private final Map<String, String> keys;
        private final List<Template> templates;

        Dictionary(String prefix) { this(ANYTHING, prefix); }

        /** @param opening what can fill a slot that opens a message */
        Dictionary(String opening, String... prefixes) {
            keys = loadKeys(prefixes);
            templates = loadTemplates(opening);
        }

        String localize(String text) { return localize(text, I18nService.getInstance()); }

        String localize(String text, I18nService i18n) {
            if (text == null || text.isBlank() || isEnglish(i18n)) return text;
            String key = keys.get(text);
            if (key != null) return i18n.text(key);
            for (Template template : templates) {
                Matcher matcher = template.pattern.matcher(text);
                if (!matcher.matches()) continue;
                String[] values = new String[template.slots.length];
                for (int index = 0; index < values.length; index++) {
                    values[template.slots[index]] = matcher.group(index + 1);
                }
                String translated = i18n.text(template.key);
                return PLACEHOLDER.matcher(translated).replaceAll(slot -> Matcher.quoteReplacement(
                        part(values[Integer.parseInt(slot.group(1))], translated.substring(0, slot.start()), i18n)));
            }
            return text;
        }

        /** A frame such as "Error: {0}" says nothing by itself; what fills it has to be known too. */
        boolean knows(String text) {
            if (keys.containsKey(text)) return true;
            for (Template template : templates) {
                Matcher matcher = template.pattern.matcher(text);
                if (!matcher.matches()) continue;
                boolean frame = matcher.group(matcher.groupCount()).length() > 0
                        && text.substring(0, matcher.start(matcher.groupCount())).endsWith(": ");
                return !frame || knows(matcher.group(matcher.groupCount()));
            }
            return false;
        }

        /** The variable part of a message, which can be another message; {@code before} is what the translation says up to it. */
        String part(String value, String before, I18nService i18n) { return localize(value, i18n); }

        private static Map<String, String> loadKeys(String... prefixes) {
            ResourceBundle english = ResourceBundle.getBundle(I18nService.BUNDLE_BASE_NAME, Locale.ENGLISH,
                    UiText.class.getClassLoader());
            Map<String, String> keys = new LinkedHashMap<>();
            for (String prefix : prefixes) {
                for (String key : english.keySet()) {
                    if (key.startsWith(prefix)) keys.put(english.getString(key), key);
                }
            }
            return Collections.unmodifiableMap(keys);
        }

        /** Longest fixed text first, so the most specific message wins. */
        private List<Template> loadTemplates(String opening) {
            List<Template> found = new ArrayList<>();
            keys.forEach((english, key) -> {
                if (PLACEHOLDER.matcher(english).find()) found.add(Template.of(english, key, opening));
            });
            found.sort(Comparator.comparingInt((Template template) -> template.fixedLength).reversed()
                    .thenComparing(template -> template.key));
            return List.copyOf(found);
        }
    }

    private record Template(String key, Pattern pattern, int[] slots, int fixedLength) {
        private static Template of(String english, String key, String opening) {
            StringBuilder regex = new StringBuilder();
            List<Integer> slots = new ArrayList<>();
            Matcher matcher = PLACEHOLDER.matcher(english);
            int position = 0;
            int fixed = 0;
            while (matcher.find()) {
                regex.append(Pattern.quote(english.substring(position, matcher.start()))).append(matcher.start() == 0 ? opening
                        : english.startsWith(" bytes)", matcher.end()) ? SIZE : ANYTHING);
                fixed += matcher.start() - position;
                slots.add(Integer.parseInt(matcher.group(1)));
                position = matcher.end();
            }
            regex.append(Pattern.quote(english.substring(position)));
            fixed += english.length() - position;
            return new Template(key, Pattern.compile(regex.toString(), Pattern.DOTALL),
                    slots.stream().mapToInt(Integer::intValue).toArray(), fixed);
        }
    }
}
