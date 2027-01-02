package com.yagay.common.services;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import java.util.Objects;

/** Immutable foreground task descriptor used by {@link YForegroundTaskService}.
 * The host must declare the service with the matching foregroundServiceType and request the
 * corresponding runtime permission (for example FOREGROUND_SERVICE_DATA_SYNC or
 * FOREGROUND_SERVICE_MEDIA_PLAYBACK; Android 14+ also requires the type-specific permission). */
public final class YForegroundTask {
    public enum Type {
        DATA_SYNC(ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC),
        MEDIA_PLAYBACK(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK),
        LOCATION(ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION),
        CONNECTED_DEVICE(ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE),
        MEDIA_PROJECTION(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION),
        SPECIAL_USE(ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);

        private final int serviceType;

        Type(int serviceType) { this.serviceType = serviceType; }
        public int serviceType() { return serviceType; }

        static Type fromServiceType(int value) {
            for (Type type : values()) if (type.serviceType == value) return type;
            return DATA_SYNC;
        }
    }

    private final String id;
    private final Type type;
    private final String title;
    private final String text;
    private final int progress;
    private final int maxProgress;
    private final boolean indeterminate;
    private final boolean wakeLock;

    private YForegroundTask(String id, Type type, String title, String text, int progress, int maxProgress,
                            boolean indeterminate, boolean wakeLock) {
        if (id == null || !id.matches("[A-Za-z0-9_.-]{1,80}")) throw new IllegalArgumentException("task id");
        if (type == null) throw new IllegalArgumentException("task type");
        if (title == null || title.trim().isEmpty() || title.length() > 120) throw new IllegalArgumentException("title");
        if (text == null) text = "";
        if (text.length() > 240) text = text.substring(0, 240);
        if (maxProgress < 0 || progress < -1 || progress > maxProgress) throw new IllegalArgumentException("progress");
        this.id = id;
        this.type = type;
        this.title = title.trim();
        this.text = text;
        this.progress = progress;
        this.maxProgress = maxProgress;
        this.indeterminate = indeterminate;
        this.wakeLock = wakeLock;
    }

    public static YForegroundTask of(String id, Type type, String title, String text) {
        return new YForegroundTask(id, type, title, text, -1, 0, false, false);
    }

    public static YForegroundTask progress(String id, Type type, String title, String text,
                                           int progress, int maxProgress, boolean indeterminate) {
        return new YForegroundTask(id, type, title, text, progress, maxProgress, indeterminate, false);
    }

    public YForegroundTask withWakeLock(boolean enabled) {
        return new YForegroundTask(id, type, title, text, progress, maxProgress, indeterminate, enabled);
    }

    public YForegroundTask withProgress(int progress, int maxProgress, boolean indeterminate) {
        return new YForegroundTask(id, type, title, text, progress, maxProgress, indeterminate, wakeLock);
    }

    public YForegroundTask withText(String nextText) {
        return new YForegroundTask(id, type, title, nextText, progress, maxProgress, indeterminate, wakeLock);
    }

    public String id() { return id; }
    public Type type() { return type; }
    public String title() { return title; }
    public String text() { return text; }
    public int progress() { return progress; }
    public int maxProgress() { return maxProgress; }
    public boolean indeterminate() { return indeterminate; }
    public boolean wakeLock() { return wakeLock; }

    public Intent toIntent(Context context, String action) {
        Objects.requireNonNull(context);
        Intent intent = new Intent(context, YForegroundTaskService.class).setAction(action)
            .putExtra(YForegroundTaskService.EXTRA_ID, id)
            .putExtra(YForegroundTaskService.EXTRA_TYPE, type.name())
            .putExtra(YForegroundTaskService.EXTRA_TITLE, title)
            .putExtra(YForegroundTaskService.EXTRA_TEXT, text)
            .putExtra(YForegroundTaskService.EXTRA_PROGRESS, progress)
            .putExtra(YForegroundTaskService.EXTRA_MAX, maxProgress)
            .putExtra(YForegroundTaskService.EXTRA_INDETERMINATE, indeterminate)
            .putExtra(YForegroundTaskService.EXTRA_WAKE_LOCK, wakeLock);
        return intent;
    }

    static YForegroundTask fromIntent(Intent intent) {
        if (intent == null) return null;
        try {
            String id = intent.getStringExtra(YForegroundTaskService.EXTRA_ID);
            String rawType = intent.getStringExtra(YForegroundTaskService.EXTRA_TYPE);
            Type type = rawType == null ? Type.DATA_SYNC : Type.valueOf(rawType);
            String title = intent.getStringExtra(YForegroundTaskService.EXTRA_TITLE);
            String text = intent.getStringExtra(YForegroundTaskService.EXTRA_TEXT);
            int progress = intent.getIntExtra(YForegroundTaskService.EXTRA_PROGRESS, -1);
            int max = intent.getIntExtra(YForegroundTaskService.EXTRA_MAX, 0);
            boolean indeterminate = intent.getBooleanExtra(YForegroundTaskService.EXTRA_INDETERMINATE, false);
            boolean wake = intent.getBooleanExtra(YForegroundTaskService.EXTRA_WAKE_LOCK, false);
            return new YForegroundTask(id, type, title, text, progress, max, indeterminate, wake);
        } catch (RuntimeException invalid) {
            return null;
        }
    }
}
