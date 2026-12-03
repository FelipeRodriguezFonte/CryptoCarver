package com.cryptocarver.crypto.icsf.diff;

/**
 * What happened to one inventory entry between the two snapshots. The declaration order is the
 * order the result is sorted and reported in.
 */
public enum DiffKind {
    /** Present only after, and readable. */
    ADDED,
    /** Present only before, and readable. */
    REMOVED,
    /** Present on both sides, readable, with at least one verdict that differs. */
    CHANGED,
    /** Present on both sides, readable, with every verdict equal. */
    UNCHANGED,
    /** No reliable correspondence: the id is empty or appears more than once on a side. */
    AMBIGUOUS,
    /** An entry that could not be read or analysed on at least one side: not a removal. */
    UNREADABLE
}
