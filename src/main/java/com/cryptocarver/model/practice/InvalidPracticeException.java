package com.cryptocarver.model.practice;

/** A manifest that cannot be trusted as a practice; the message says why. */
public final class InvalidPracticeException extends Exception {
    private static final long serialVersionUID = 1L;

    public InvalidPracticeException(String message) { super(message); }
    public InvalidPracticeException(String message, Throwable cause) { super(message, cause); }
}
