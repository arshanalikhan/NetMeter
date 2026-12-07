package com.netmeter;

import java.util.Locale;

public class Fmt {
    /** bytes/second to short speed string. */
    public static String speed(double bps) {
        if (bps < 1024) return String.format(Locale.US, "%.0f B/s", bps);
        double k = bps / 1024;
        if (k < 1000) return String.format(Locale.US, k < 10 ? "%.1f KB/s" : "%.0f KB/s", k);
        double m = k / 1024;
        return String.format(Locale.US, m < 10 ? "%.1f MB/s" : "%.0f MB/s", m);
    }
    /** For the status bar icon: two lines, value + unit. */
    public static String[] iconParts(double bps) {
        double k = bps / 1024;
        if (k < 1000) return new String[]{k < 10 ? String.format(Locale.US, "%.1f", k) : String.format(Locale.US, "%.0f", k), "KB/s"};
        double m = k / 1024;
        return new String[]{m < 10 ? String.format(Locale.US, "%.1f", m) : String.format(Locale.US, "%.0f", m), "MB/s"};
    }
    public static String mb(double mb) {
        if (mb < 1) return String.format(Locale.US, "%.0f KB", mb * 1024);
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb);
        return String.format(Locale.US, "%.2f GB", mb / 1024);
    }
}
