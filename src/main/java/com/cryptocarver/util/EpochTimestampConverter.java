package com.cryptocarver.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/** Pure conversion between Unix epoch seconds and the canonical UTC timestamp. */
public final class EpochTimestampConverter {
    private EpochTimestampConverter() {
    }

    public static String toUtc(String epochSeconds) {
        return Instant.ofEpochSecond(Long.parseLong(epochSeconds.trim())).toString();
    }

    /** The other way: an ISO date and time, with its offset or without one (then it is UTC), or just the day. */
    public static long toEpoch(String date) {
        String text = date.trim().replaceFirst("^(\\d{4}-\\d{2}-\\d{2}) +", "$1T");
        if (text.length() == 10) return LocalDate.parse(text).atStartOfDay(ZoneOffset.UTC).toEpochSecond();
        if (text.matches(".*T[0-9:.]+")) return LocalDateTime.parse(text).toEpochSecond(ZoneOffset.UTC);
        return OffsetDateTime.parse(text).toEpochSecond();
    }
}
