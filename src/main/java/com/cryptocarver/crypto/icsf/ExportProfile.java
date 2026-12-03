package com.cryptocarver.crypto.icsf;

/**
 * How much of the input a saved batch report may carry.
 *
 * <p>{@link #SHAREABLE_SUMMARY} is minimised: aggregate counts and approved verdict columns only,
 * never token bytes, labels, Control Vectors, TVVs, MKVPs or free-text notes. It is not an
 * anonymisation: whatever classification rules apply to the dump still apply to its conclusions.
 * {@link #LOCAL_DETAIL} is the historical output, full tokens included.</p>
 */
public enum ExportProfile {
    SHAREABLE_SUMMARY,
    LOCAL_DETAIL
}
