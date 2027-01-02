package com.yagay.common.sync;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import java.util.concurrent.TimeUnit;

/** Durable WorkManager reminder scheduler with a local notification channel. One-shot, repeating
 * and time-zone-aware daily reminders survive process death; notification permission remains the
 * host's responsibility (Android 13+ POST_NOTIFICATIONS). */
public final class YReminderScheduler {
    public static final String CHANNEL = "ycommon_reminders";
    public static final String TAG = "ycommon:reminder";
    private static final String WORK_PREFIX = "ycommon:reminder:";
    private static final String KEY_ID = "reminder_id";
    private static final String KEY_TITLE = "reminder_title";
    private static final String KEY_TEXT = "reminder_text";
    private static final String KEY_TRIGGER = "reminder_trigger";
    private static final String KEY_REPEAT = "reminder_repeat";
    private static final String KEY_ZONE = "reminder_zone";
    private static final String KEY_HOUR = "reminder_hour";
    private static final String KEY_MINUTE = "reminder_minute";
    private static final String KEY_DAILY = "reminder_daily";

    private YReminderScheduler() {}

    private static void validateId(String id) {
        if (id == null || !id.matches("[A-Za-z0-9_.-]{1,80}")) throw new IllegalArgumentException("reminder id");
    }

    public static boolean schedule(Context context, YReminder reminder) {
        if (context == null || reminder == null) return false;
        Context app = context.getApplicationContext();
        long delay = Math.max(0, reminder.triggerAtMillis() - System.currentTimeMillis());
        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(YReminderWorker.class)
            .setInputData(data(reminder))
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .addTag(TAG)
            .build();
        try {
            WorkManager.getInstance(app).enqueueUniqueWork(WORK_PREFIX + reminder.id(),
                ExistingWorkPolicy.REPLACE, request);
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    public static boolean cancel(Context context, String id) {
        if (context == null) return false;
        validateId(id);
        try {
            WorkManager.getInstance(context.getApplicationContext()).cancelUniqueWork(WORK_PREFIX + id);
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    public static void cancelAll(Context context) {
        if (context == null) return;
        try { WorkManager.getInstance(context.getApplicationContext()).cancelAllWorkByTag(TAG); }
        catch (RuntimeException ignored) {}
    }

    static Data data(YReminder reminder) {
        return new Data.Builder()
            .putString(KEY_ID, reminder.id())
            .putString(KEY_TITLE, reminder.title())
            .putString(KEY_TEXT, reminder.text())
            .putLong(KEY_TRIGGER, reminder.triggerAtMillis())
            .putLong(KEY_REPEAT, reminder.repeatIntervalMillis())
            .putString(KEY_ZONE, reminder.zoneId())
            .putInt(KEY_HOUR, reminder.hourOfDay())
            .putInt(KEY_MINUTE, reminder.minuteOfHour())
            .putBoolean(KEY_DAILY, reminder.daily())
            .build();
    }

    static YReminder fromData(Data data) {
        if (data == null) return null;
        try {
            String id = data.getString(KEY_ID);
            String title = data.getString(KEY_TITLE);
            String text = data.getString(KEY_TEXT);
            long trigger = data.getLong(KEY_TRIGGER, -1);
            long repeat = data.getLong(KEY_REPEAT, 0);
            String zone = data.getString(KEY_ZONE);
            int hour = data.getInt(KEY_HOUR, -1);
            int minute = data.getInt(KEY_MINUTE, -1);
            boolean daily = data.getBoolean(KEY_DAILY, false);
            return new YReminder(id, title, text, trigger, repeat, zone, hour, minute, daily);
        } catch (RuntimeException invalid) {
            return null;
        }
    }

    public static boolean postNotification(Context context, YReminder reminder) {
        if (context == null || reminder == null) return false;
        Context app = context.getApplicationContext();
        if (Build.VERSION.SDK_INT >= 33
            && app.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            return false;
        NotificationManager manager = app.getSystemService(NotificationManager.class);
        if (manager == null) return false;
        try {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Reminders",
                NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("User-configured reminder notifications");
            manager.createNotificationChannel(channel);
            int icon = app.getApplicationInfo().icon != 0 ? app.getApplicationInfo().icon : android.R.drawable.ic_popup_reminder;
            Notification.Builder builder = new Notification.Builder(app, CHANNEL)
                .setSmallIcon(icon)
                .setContentTitle(reminder.title())
                .setContentText(reminder.text())
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_REMINDER);
            Intent launch = app.getPackageManager().getLaunchIntentForPackage(app.getPackageName());
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                PendingIntent pending = PendingIntent.getActivity(app, notificationId(reminder.id()), launch,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                builder.setContentIntent(pending);
            }
            manager.notify(notificationId(reminder.id()), builder.build());
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    static int notificationId(String id) {
        return 0x20000000 | (id.hashCode() & 0x0fffffff);
    }
}
