package com.cryptocarver.model.practice;

import java.util.List;

/**
 * Why a criterion got its verdict, as a bundle key {@code practice.cause.<code>} plus arguments,
 * so it reads in either language without re-evaluating anything.
 */
public record RubricCause(String code, List<String> args) {
    public static final RubricCause NONE = new RubricCause("none", List.of());

    public RubricCause {
        args = args == null ? List.of() : List.copyOf(args);
    }

    public static RubricCause of(String code, String... args) {
        return new RubricCause(code, List.of(args));
    }

    public String bundleKey() { return "practice.cause." + code; }
}
