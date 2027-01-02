package com.yagay.common.sync;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/** Posts one reminder notification and reschedules repeating/daily reminders after delivery. */
public final class YReminderWorker extends Worker {
    public YReminderWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
        super(context, parameters);
    }

    @NonNull @Override public Result doWork() {
        YReminder reminder = YReminderScheduler.fromData(getInputData());
        if (reminder == null) return Result.failure();
        try {
            YReminderScheduler.postNotification(getApplicationContext(), reminder);
            if (reminder.repeating()) {
                long next = reminder.nextTriggerMillis(System.currentTimeMillis());
                YReminderScheduler.schedule(getApplicationContext(), reminder.withTriggerAt(next));
            }
            return Result.success();
        } catch (RuntimeException unavailable) {
            return Result.retry();
        }
    }
}
