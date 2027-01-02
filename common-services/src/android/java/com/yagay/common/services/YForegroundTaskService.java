package com.yagay.common.services;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Optional host-declared foreground task service for long-running app work and media playback.
 * Declare this service in the host manifest with android:exported="false" and the exact
 * foregroundServiceType values used; request POST_NOTIFICATIONS and the matching
 * FOREGROUND_SERVICE_* permissions. The service does not start itself and does not request permissions. */
public class YForegroundTaskService extends Service {
    public static final String ACTION_START = "com.yagay.common.action.FOREGROUND_TASK_START";
    public static final String ACTION_UPDATE = "com.yagay.common.action.FOREGROUND_TASK_UPDATE";
    public static final String ACTION_STOP = "com.yagay.common.action.FOREGROUND_TASK_STOP";
    public static final String EXTRA_ID = "task_id";
    public static final String EXTRA_TYPE = "task_type";
    public static final String EXTRA_TITLE = "task_title";
    public static final String EXTRA_TEXT = "task_text";
    public static final String EXTRA_PROGRESS = "task_progress";
    public static final String EXTRA_MAX = "task_max";
    public static final String EXTRA_INDETERMINATE = "task_indeterminate";
    public static final String EXTRA_WAKE_LOCK = "task_wake_lock";
    private static final String CHANNEL = "ycommon_foreground_tasks";
    private static final int NOTIFICATION_ID = 10902;
    private static final Map<String, YForegroundTask> ACTIVE = new LinkedHashMap<>();
    private static volatile boolean running;
    private PowerManager.WakeLock wakeLock;

    public static boolean start(Context context, YForegroundTask task) {
        if (context == null || task == null) return false;
        try {
            context.startForegroundService(task.toIntent(context, ACTION_START));
            return true;
        } catch (RuntimeException denied) {
            return false;
        }
    }

    public static boolean update(Context context, YForegroundTask task) {
        if (context == null || task == null) return false;
        try {
            context.startService(task.toIntent(context, ACTION_UPDATE));
            return true;
        } catch (RuntimeException denied) {
            return false;
        }
    }

    public static boolean stop(Context context, String taskId) {
        if (context == null || taskId == null || !taskId.matches("[A-Za-z0-9_.-]{1,80}")) return false;
        try {
            context.startService(new Intent(context, YForegroundTaskService.class).setAction(ACTION_STOP)
                .putExtra(EXTRA_ID, taskId));
            return true;
        } catch (RuntimeException denied) {
            return false;
        }
    }

    public static synchronized boolean isActive(String taskId) {
        return taskId != null && ACTIVE.containsKey(taskId);
    }

    public static synchronized List<YForegroundTask> activeTasks() {
        return new ArrayList<>(ACTIVE.values());
    }

    public static synchronized boolean isRunning() { return running; }

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Background tasks",
                NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Shows progress for user-requested background tasks");
            channel.setShowBadge(false);
            manager.createNotificationChannel(channel);
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        String id = intent == null ? null : intent.getStringExtra(EXTRA_ID);
        if (id != null && !id.matches("[A-Za-z0-9_.-]{1,80}")) id = null;
        if (ACTION_STOP.equals(action) && id != null) {
            synchronized (YForegroundTaskService.class) { ACTIVE.remove(id); }
        } else if (id != null && (ACTION_START.equals(action) || ACTION_UPDATE.equals(action))) {
            YForegroundTask task = YForegroundTask.fromIntent(intent);
            if (task != null) {
                synchronized (YForegroundTaskService.class) { ACTIVE.put(task.id(), task); }
            }
        }
        List<YForegroundTask> snapshot;
        synchronized (YForegroundTaskService.class) { snapshot = new ArrayList<>(ACTIVE.values()); }
        if (snapshot.isEmpty()) {
            releaseWakeLock();
            running = false;
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        int types = 0;
        boolean needsWakeLock = false;
        for (YForegroundTask task : snapshot) {
            types |= task.type().serviceType();
            needsWakeLock |= task.wakeLock();
        }
        try {
            startForeground(NOTIFICATION_ID, buildNotification(snapshot), foregroundTypes(types));
            running = true;
            if (needsWakeLock) acquireWakeLock(); else releaseWakeLock();
        } catch (RuntimeException denied) {
            running = false;
            releaseWakeLock();
            synchronized (YForegroundTaskService.class) { ACTIVE.clear(); }
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private static int foregroundTypes(int requested) {
        int result = requested;
        if (Build.VERSION.SDK_INT < 34) {
            // SPECIAL_USE is API 34+; fall back to dataSync on older platforms where the host declares it.
            if ((result & ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) != 0) {
                result &= ~ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE;
                result |= ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC;
            }
        }
        if (result == 0) result = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC;
        return result;
    }

    private Notification buildNotification(List<YForegroundTask> snapshot) {
        YForegroundTask first = snapshot.get(0);
        String title = snapshot.size() == 1 ? first.title() : snapshot.size() + " background tasks";
        String text = snapshot.size() == 1 ? first.text() : first.title();
        int icon = getApplicationInfo().icon != 0 ? getApplicationInfo().icon : android.R.drawable.stat_sys_download;
        Notification.Builder builder = new Notification.Builder(this, CHANNEL)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE);
        if (first.maxProgress() > 0) {
            builder.setProgress(first.maxProgress(), Math.max(0, first.progress()), first.indeterminate());
        } else if (first.indeterminate()) {
            builder.setProgress(0, 0, true);
        }
        Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pending = PendingIntent.getActivity(this, NOTIFICATION_ID, launch,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            builder.setContentIntent(pending);
        }
        return builder.build();
    }

    private void acquireWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) return;
        PowerManager manager = getSystemService(PowerManager.class);
        if (manager == null) return;
        wakeLock = manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ycommon:foreground-task");
        wakeLock.setReferenceCounted(false);
        try { wakeLock.acquire(10 * 60 * 1000L); } catch (RuntimeException ignored) {}
    }

    private void releaseWakeLock() {
        PowerManager.WakeLock lock = wakeLock;
        wakeLock = null;
        if (lock != null) try { if (lock.isHeld()) lock.release(); } catch (RuntimeException ignored) {}
    }

    @Override public void onDestroy() {
        releaseWakeLock();
        running = false;
        synchronized (YForegroundTaskService.class) { ACTIVE.clear(); }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
