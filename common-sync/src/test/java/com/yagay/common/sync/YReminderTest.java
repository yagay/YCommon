package com.yagay.common.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.Test;

public class YReminderTest {
    @Test public void dailyReminderComputesNextLocalTimeIncludingDst() {
        ZoneId utc = ZoneId.of("UTC");
        long morning = Instant.parse("2026-01-01T10:00:00Z").toEpochMilli();
        long nextMorning = YReminder.nextDaily(morning, 9, 30, utc);
        assertEquals(Instant.parse("2026-01-02T09:30:00Z").toEpochMilli(), nextMorning);
        long laterSameDay = YReminder.nextDaily(morning, 11, 0, utc);
        assertEquals(Instant.parse("2026-01-01T11:00:00Z").toEpochMilli(), laterSameDay);
        ZoneId london = ZoneId.of("Europe/London");
        long beforeDst = Instant.parse("2026-03-28T12:00:00Z").toEpochMilli();
        long afterDst = YReminder.nextDaily(beforeDst, 9, 0, london);
        ZonedDateTime local = Instant.ofEpochMilli(afterDst).atZone(london);
        assertEquals(9, local.getHour());
        assertEquals(0, local.getMinute());
        assertEquals(29, local.getDayOfMonth());
    }

    @Test public void repeatingAndOneShotTriggers() {
        long start = Instant.parse("2026-01-01T00:00:00Z").toEpochMilli();
        YReminder reminder = YReminder.repeating("sync", "Sync", "Run", start, 60_000);
        assertTrue(reminder.repeating());
        assertEquals(start + 60_000, reminder.nextTriggerMillis(start));
        assertEquals(start + 120_000, reminder.nextTriggerMillis(start + 60_000));
        assertEquals(start + 180_000, reminder.nextTriggerMillis(start + 150_000));
        YReminder one = YReminder.at("once", "Once", "Text", start);
        assertFalse(one.repeating());
        assertEquals(start, one.nextTriggerMillis(start + 10_000));
        assertEquals(start, one.withTriggerAt(start).triggerAtMillis());
    }

    @Test public void validationRejectsInvalidSchedules() {
        long now = System.currentTimeMillis();
        assertThrows(IllegalArgumentException.class, () -> YReminder.at("bad id", "T", "", now));
        assertThrows(IllegalArgumentException.class, () -> YReminder.at("ok", " ", "", now));
        assertThrows(IllegalArgumentException.class, () -> YReminder.at("ok", "T", "", 0));
        assertThrows(IllegalArgumentException.class, () -> YReminder.repeating("ok", "T", "", now, 1000));
        assertThrows(IllegalArgumentException.class, () -> YReminder.daily("ok", "T", "", 24, 0, "UTC"));
        assertThrows(IllegalArgumentException.class, () -> YReminder.daily("ok", "T", "", 9, 0, "Not/AZone"));
    }
}
