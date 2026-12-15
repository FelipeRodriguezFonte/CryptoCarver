package com.cryptocarver.crypto.icsf;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/** One inventory row: the countable code of every column, for one token. */
public final class InventoryRow {

    /** Value used when a dimension does not apply, or the token did not parse. */
    public static final String NONE = "-";

    private final Map<InventoryColumn, String> values = new EnumMap<>(InventoryColumn.class);

    InventoryRow() {
        for (InventoryColumn column : InventoryColumn.values()) values.put(column, NONE);
    }

    public String get(InventoryColumn column) {
        return values.getOrDefault(column, NONE);
    }

    /** Preserve the raw analyser codes in get() for statistics, snapshots and JSON. */
    public String display(InventoryColumn column) {
        String code = get(column);
        return switch (column) {
            case KEY_LENGTH -> switch (code) {
                case "SINGLE" -> "SINGLE (8 bytes)";
                case "DOUBLE" -> "DOUBLE (16 bytes)";
                case "TRIPLE" -> "TRIPLE (24 bytes)";
                default -> code;
            };
            case EFFECTIVE_STRENGTH -> switch (code) {
                case "SINGLE_LENGTH", "UNRELIABLE_SINGLE" -> "SINGLE";
                case "UNRELIABLE_DOUBLE" -> "DOUBLE";
                case "UNRELIABLE_TRIPLE" -> "TRIPLE";
                default -> code;
            };
            default -> code;
        };
    }

    InventoryRow set(InventoryColumn column, String value) {
        values.put(column, value == null || value.isBlank() ? NONE : value);
        return this;
    }

    public Map<InventoryColumn, String> values() {
        return Collections.unmodifiableMap(values);
    }

    /** True when the token could not be read or analysed. */
    public boolean failed() {
        return "ERROR".equals(get(InventoryColumn.STATUS));
    }

    /** Whether any column contains the given text, case-insensitively. Drives the table filter. */
    public boolean matches(String filter) {
        if (filter == null || filter.isBlank()) return true;
        String needle = filter.strip().toLowerCase(java.util.Locale.ROOT);
        for (String value : values.values()) {
            if (value.toLowerCase(java.util.Locale.ROOT).contains(needle)) return true;
        }
        return display(InventoryColumn.KEY_LENGTH).toLowerCase(java.util.Locale.ROOT).contains(needle);
    }
}
