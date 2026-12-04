package com.cryptocarver.model.practice;

/** What a criterion checks in the hand-in trail. */
public enum CriterionType {
    /** A successful step of the practice operation exists. */
    STEP_PRESENT,
    /** Some successful step has a public detail with the expected value. */
    DETAIL_EQUALS,
    /** Some successful step has a public detail containing the expected text. */
    DETAIL_CONTAINS,
    /** Some successful step has a public output equal to the expected value. */
    OUTPUT_EQUALS;

    public boolean needsExpected() { return this != STEP_PRESENT; }
    public boolean needsDetail() { return this == DETAIL_EQUALS || this == DETAIL_CONTAINS; }
}
