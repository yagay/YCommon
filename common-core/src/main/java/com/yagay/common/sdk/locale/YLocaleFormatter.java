package com.yagay.common.sdk.locale;

import java.text.*;
import java.util.*;

/** Allocates formatters per call; java.text formatters are not thread safe. */
public final class YLocaleFormatter {
    private YLocaleFormatter() {}
    public static String number(Number number, Locale locale) {
        return NumberFormat.getNumberInstance(locale).format(number);
    }
    public static String dateTime(long millis, Locale locale, TimeZone zone) {
        DateFormat format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM,DateFormat.SHORT,locale);
        format.setTimeZone(zone);
        return format.format(new Date(millis));
    }
    public static String bytes(long bytes, Locale locale) {
        if (bytes < 0) throw new IllegalArgumentException("negative byte count");
        String[] units = {"B","KiB","MiB","GiB","TiB","PiB","EiB"};
        double size = bytes; int unit = 0;
        while (size >= 1024 && unit < units.length - 1) { size /= 1024; unit++; }
        NumberFormat format = NumberFormat.getNumberInstance(locale);
        format.setMaximumFractionDigits(unit == 0 ? 0 : 1);
        return format.format(size) + " " + units[unit];
    }
}
