package com.cryptocarver.model.practice;

import java.util.Optional;

/** The exercise code convention for practices: {@code <id>@<version>}. */
public record PracticeRef(String id, int version) {
    public String code() { return id + "@" + version; }

    /** Empty when the code is a free exercise code, not shaped like a practice reference. */
    public static Optional<PracticeRef> parse(String exerciseCode) {
        if (exerciseCode == null) return Optional.empty();
        String code = exerciseCode.trim();
        int at = code.lastIndexOf('@');
        if (at <= 0 || at == code.length() - 1) return Optional.empty();
        String id = code.substring(0, at);
        String number = code.substring(at + 1);
        if (!id.matches("[a-z0-9]+(-[a-z0-9]+)*") || !number.matches("[0-9]{1,6}")) return Optional.empty();
        int version = Integer.parseInt(number);
        return version < 1 ? Optional.empty() : Optional.of(new PracticeRef(id, version));
    }
}
