package com.cryptocarver.crypto.icsf.diff;

import com.cryptocarver.crypto.icsf.IcsfMessages;
import com.cryptocarver.crypto.icsf.IcsfText;

/** A snapshot that cannot be read, with the reason as translatable text. */
public final class SnapshotFormatException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    private final transient IcsfText text;

    public SnapshotFormatException(IcsfText text) {
        super(IcsfMessages.resolve(text));
        this.text = text;
    }

    /** The reason, to resolve against the viewer's language. */
    public IcsfText text() {
        return text;
    }
}
