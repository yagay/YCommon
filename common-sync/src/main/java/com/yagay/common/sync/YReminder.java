package com.yagay.common.sync;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** Immutable reminder definition supporting one-shot, repeating and local-time daily schedules. */
public record YReminder(String id, String title, String text, long triggerAtMillis,
                        long repeatIntervalMillis, String zoneId, int hourOfDay, int minuteOfHour,
                        boolean daily) {
    public static final long MIN_REPEAT_MILLIS = 60L * 1000;
    public static final long MAX_REPEAT_MILLIS = 366L * 24 * 60 * 60 * 1000;

    public YReminder {
        if (id == null || !id.matches("[A-Za-z0-9_.-]{1,80}")) throw new IllegalArgumentException("reminder id");
        if (title == null || title.trim().isEmpty() || title.length() > 120) throw new IllegalArgumentException("title");
        if (text == null) text = "";
        if (text.length() > 240) text = text.substring(0, 240);
        if (triggerAtMillis <= 0) throw new IllegalArgumentException("trigger time");
        if (repeatIntervalMillis < 0 || repeatIntervalMillis > MAX_REPEAT_MILLIS) throw new IllegalArgumentException("repeat");
        if (repeatIntervalMillis > 0 && repeatIntervalMillis < MIN_REPEAT_MILLIS)
            throw new IllegalArgumentException("repeat interval");
        if (zoneId == null) zoneId = "";
        if (!zoneId.isEmpty()) {
            try { ZoneId.of(zoneId); }
            catch (RuntimeException invalid) { throw new IllegalArgumentException("time zone"); }
        }
        if (daily) {
            if (zoneId.isEmpty() || hourOfDay < 0 || hourOfDay > 23 || minuteOfHour < 0 || minuteOfHour > 59)
                throw new IllegalArgumentException("daily schedule");
            if (repeatIntervalMillis > 0) throw new IllegalArgumentException("daily cannot also repeat");
        } else {
            if (hourOfDay != -1 || minuteOfHour != -1) throw new IllegalArgumentException("daily fields");
        }
        title = title.trim();
    }

    public static YReminder at(String id, String title, String text, long triggerAtMillis) {
        return new YReminder(id, title, text, triggerAtMillis, 0, "", -1, -1, false);
    }

    public static YReminder repeating(String id, String title, String text, long triggerAtMillis, long repeatIntervalMillis) {
        return new YReminder(id, title, text, triggerAtMillis, repeatIntervalMillis, "", -1, -1, false);
    }

    public static YReminder daily(String id, String title, String text, int hourOfDay, int minuteOfHour, String zoneId) {
        return daily(id, title, text, hourOfDay, minuteOfHour, zoneId, System.currentTimeMillis());
    }

    public static YReminder daily(String id, String title, String text, int hourOfDay, int minuteOfHour,
                                  String zoneId, long fromMillis) {
        if (zoneId == null || zoneId.isEmpty()) throw new IllegalArgumentException("time zone");
        ZoneId zone;
        try { zone = ZoneId.of(zoneId); }
        catch (RuntimeException invalid) { throw new IllegalArgumentException("time zone"); }
        if (hourOfDay < 0 || hourOfDay > 23 || minuteOfHour < 0 || minuteOfHour > 59)
            throw new IllegalArgumentException("daily time");
        long next = nextDaily(fromMillis, hourOfDay, minuteOfHour, zone);
        return new YReminder(id, title, text, next, 0, zoneId, hourOfDay, minuteOfHour, true);
    }

    public static long nextDaily(long afterMillis, int hourOfDay, int minuteOfHour, ZoneId zone) {
        if (afterMillis < 0) throw new IllegalArgumentException("time");
        if (hourOfDay < 0 || hourOfDay > 23 || minuteOfHour < 0 || minuteOfHour > 59)
            throw new IllegalArgumentException("daily time");
        ZonedDateTime base = Instant.ofEpochMilli(afterMillis).atZone(zone);
        ZonedDateTime candidate = base.withHour(hourOfDay).withMinute(minuteOfHour).withSecond(0).withNano(0);
        if (!candidate.isAfter(base)) candidate = candidate.plusDays(1);
        return candidate.toInstant().toEpochMilli();
    }

    public boolean repeating() { return repeatIntervalMillis > 0 || daily; }

    public long nextTriggerMillis(long afterMillis) {
        if (daily) return nextDaily(afterMillis, hourOfDay, minuteOfHour, ZoneId.of(zoneId));
        if (repeatIntervalMillis > 0) {
            if (triggerAtMillis > afterMillis) return triggerAtMillis;
            long elapsed = afterMillis - triggerAtMillis + 1;
            long steps = (elapsed + repeatIntervalMillis - 1) / repeatIntervalMillis;
            return triggerAtMillis + steps * repeatIntervalMillis;
        }
        return triggerAtMillis;
    }

    public YReminder withTriggerAt(long nextTriggerAtMillis) {
        return new YReminder(id, title, text, nextTriggerAtMillis, repeatIntervalMillis, zoneId,
            hourOfDay, minuteOfHour, daily);
    }
}
