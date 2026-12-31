package com.cryptocarver.model;

import java.util.List;
import java.util.Locale;

/**
 * Persisted appearance preference for the modern shell. A theme only gives other values to the colour tokens: the light
 * and dark ones give them all, and each of the others changes some of the one that it is based on.
 */
public enum ThemePreference {
    SYSTEM(false, "", ""),
    LIGHT(false, "#eef0ef", "#0d5c4a"),
    PAPER(false, "#f2eadb", "#8c3f14"),
    SKY(false, "#eaf0f7", "#0b4f9c"),
    DAWN(false, "#faf4ed", "#975366"),
    LATTE(false, "#eff1f5", "#8538ea"),
    AUBERGINE(false, "#f8f4f9", "#611f69"),
    DARK(true, "#121514", "#6fd3b4"),
    MIDNIGHT(true, "#0c1220", "#8ab8ff"),
    VIOLET(true, "#17121f", "#c9a2f7"),
    DRACULA(true, "#282a36", "#ff7cc7"),
    NORD(true, "#2e3440", "#88c0d0"),
    TOKYO(true, "#1a1b26", "#7aa2f7"),
    GRUVBOX(true, "#282828", "#fabd2f"),
    SYNTHWAVE(true, "#262335", "#ff7edb"),
    TERMINAL(true, "#050805", "#4ade80"),
    CONTRAST(true, "#000000", "#ffd84d");

    private final boolean dark;
    private final String background;
    private final String accent;

    ThemePreference(boolean dark, String background, String accent) {
        this.dark = dark;
        this.background = background;
        this.accent = accent;
    }

    /** The one that the system asks for is not known here. */
    public boolean isDark() { return dark; }

    /** The colours that tell it apart in a menu, the same as in its style sheet. */
    public String background() { return background; }

    public String accent() { return accent; }

    /** Its style sheets, in the order in which they are applied. */
    public List<String> stylesheets() {
        ThemePreference base = dark ? DARK : LIGHT;
        return this == base || this == SYSTEM ? List.of(base.file()) : List.of(base.file(), file());
    }

    private String file() { return "/css/theme-" + name().toLowerCase(Locale.ROOT) + ".css"; }
}
