package com.cryptocarver.service;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What each datum of an operation is called. Names are kept in English, so that what is saved does not
 * depend on the language it was saved in, and are said in the language of the interface.
 *
 * <p>They are the labels of the fields without what only helps to fill them in: "IV / Nonce (Hex):" is
 * the "IV / Nonce".</p>
 */
public final class FactNames {
    private static final String HINT = "(?iu)\\s*\\((?:[^()]*\\b(?:hex(?:adecimal)?|base64(?:url)?|pem|der|utf-8|opcional|optional|bytes?|d[ií]gitos|digits"
            + "|yymm|aamm|ascii|manual|si procede|if any)\\b[^()]*)\\)";
    /** The names of one language with the other as a key, by language. */
    private static final Map<String, Map<String, String>> TO_ENGLISH = new ConcurrentHashMap<>();
    private static final Map<String, Map<String, String>> FROM_ENGLISH = new ConcurrentHashMap<>();

    /** A longer label explains itself. */
    private static final int PLAIN = 36;
    public static final int LONGEST = 60;

    /** Between the section of a report and the datum, when several sections call theirs the same. */
    public static final String WITHIN = " · ";

    private FactNames() { }

    /** The English name of something the interface calls by a key. */
    public static String ofKey(String key) { return clean(bundle(Locale.ENGLISH).getString(key)); }

    /** The label of a field as a name: no colon, no format and no mark of being required. */
    public static String clean(String label) {
        if (label == null) return "";
        String name = label.strip().replaceFirst("^//\\s*", "").replaceAll(HINT, "").replaceFirst("[\\s:*]+$", "").strip();
        // What comes after is the help of the field: "File name — the validator is chosen from it".
        if (name.length() > PLAIN) name = name.replaceFirst("\\s+—\\s.*", "").replaceFirst("\\s*\\([^()]*\\)?$", "").strip();
        // A label that is all hint keeps it: it is the only thing it says.
        return name.isEmpty() ? label.strip().replaceFirst("[\\s:*]+$", "") : name;
    }

    /** The English name of what the screen calls {@code shown}. */
    public static String english(String shown) {
        String name = clean(shown);
        Locale language = I18nService.getInstance().getLocale();
        if (name.isEmpty() || UiText.isEnglish(I18nService.getInstance())) return name;
        Map<String, String> names = names(TO_ENGLISH, language, false);
        // The reports write some in lower case, as they go after a dash.
        return names.getOrDefault(name, names.getOrDefault(name.toLowerCase(language), name));
    }

    /** The name in the language of the interface; one that somebody wrote is left as it is. */
    public static String shown(String english) {
        if (english == null || english.isBlank() || UiText.isEnglish(I18nService.getInstance())) return english;
        int within = english.indexOf(WITHIN);
        if (within > 0) return shown(english.substring(0, within)) + WITHIN + shown(english.substring(within + WITHIN.length()));
        String found = names(FROM_ENGLISH, I18nService.getInstance().getLocale(), true).get(english);
        return found != null ? found : ReportWords.name(english);
    }

    private static Map<String, String> names(Map<String, Map<String, String>> known, Locale language, boolean fromEnglish) {
        return known.computeIfAbsent(language.getLanguage(), ignored -> read(language, fromEnglish));
    }

    private static Map<String, String> read(Locale language, boolean fromEnglish) {
        ResourceBundle english = bundle(Locale.ENGLISH);
        ResourceBundle other = bundle(language);
        Map<String, Map<String, Integer>> said = new HashMap<>();
        // The interface texts say it better than the ones a module has for itself, and the order has to be always the same.
        TreeSet<String> keys = new TreeSet<>(Comparator.comparing((String key) -> !key.startsWith(UiText.KEY_PREFIX))
                .thenComparing(Comparator.naturalOrder()));
        keys.addAll(english.keySet());
        for (String key : keys) {
            String text = english.getString(key);
            // Those of the errors are written to go in the middle of a sentence: "el PAN".
            if (key.startsWith("error.") || text.length() > 160 || text.indexOf('{') >= 0 || text.indexOf('\n') >= 0) continue;
            String name = clean(text);
            String translated = clean(other.getString(key));
            if (name.isEmpty() || translated.isEmpty() || name.length() > LONGEST) continue;
            said.computeIfAbsent(fromEnglish ? name : translated, ignored -> new java.util.LinkedHashMap<>())
                    .merge(fromEnglish ? translated : name, 1, Integer::sum);
        }
        Map<String, String> names = new HashMap<>();
        // The most said, and the first of those that are said as much.
        said.forEach((name, others) -> names.put(name, others.entrySet().stream()
                .reduce((before, now) -> now.getValue() > before.getValue() ? now : before).orElseThrow().getKey()));
        if (!fromEnglish) Map.copyOf(names).forEach((name, plain) -> names.putIfAbsent(name.toLowerCase(language), plain));
        return names;
    }

    private static ResourceBundle bundle(Locale language) {
        return ResourceBundle.getBundle(I18nService.BUNDLE_BASE_NAME, language, FactNames.class.getClassLoader());
    }
}
