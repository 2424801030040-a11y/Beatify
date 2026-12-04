package com.example.spotifyclone.util;

import java.util.Locale;

public final class TimeUtils {

    private TimeUtils() { }

    /** Formats milliseconds as m:ss (e.g. 187000 -> "3:07"). */
    public static String format(long ms) {
        long totalSeconds = Math.max(0, ms) / 1000;
        return String.format(Locale.US, "%d:%02d", totalSeconds / 60, totalSeconds % 60);
    }
}
