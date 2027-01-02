package com.yagay.common.services.hosted.host

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager

/** Optional host-owned foreground service for plugins with a user-visible active lifetime.
 * Declare it in the host manifest with the foregroundServiceType required by the host app. */
class YHostedForegroundService : Service() {
    companion object {
        const val ACTION_START = "com.yagay.common.action.HOSTED_FOREGROUND_START"
        const val ACTION_STOP = "com.yagay.common.action.HOSTED_FOREGROUND_STOP"
        const val EXTRA_PLUGIN = "plugin_id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_TEXT = "text"
        const val EXTRA_TYPE = "foreground_type"
        const val DEFAULT_TYPE = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        private const val CHANNEL = "ycommon_hosted_active"
        private const val NOTIFICATION_ID = 10901
        private val PLUGIN = Regex("[a-z][a-z0-9_.-]{0,63}")
        private data class Active(val title: String, val text: String, val type: Int)
        private val active = LinkedHashMap<String, Active>()

        @JvmOverloads
        fun start(context: Context, pluginId: String, title: String, text: String,
                  foregroundServiceType: Int = DEFAULT_TYPE) {
            if (!PLUGIN.matches(pluginId)) return
            val type = normalizeType(foregroundServiceType)
            val intent = Intent(context, YHostedForegroundService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_PLUGIN, pluginId)
                .putExtra(EXTRA_TITLE, title.take(120))
                .putExtra(EXTRA_TEXT, text.take(240))
                .putExtra(EXTRA_TYPE, type)
            runCatching { context.startForegroundService(intent) }
        }

        /** Android 14+ requires the manifest to declare the matching type and the host to hold its permission. */
        private fun normalizeType(value: Int): Int {
            val allowed = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            val masked = value and allowed
            return if (masked == 0) DEFAULT_TYPE else masked
        }

        @Synchronized
        fun activeType(pluginId: String): Int = active[pluginId]?.type ?: 0

        fun stop(context: Context, pluginId: String) {
            if (!PLUGIN.matches(pluginId)) return
            val intent = Intent(context, YHostedForegroundService::class.java)
                .setAction(ACTION_STOP)
                .putExtra(EXTRA_PLUGIN, pluginId)
            runCatching { context.startService(intent) }
        }

        @Synchronized
        fun isActive(pluginId: String): Boolean = active.containsKey(pluginId)

        @Synchronized
        fun activePlugins(): List<String> = active.keys.toList()
    }

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(NotificationChannel(CHANNEL, "Hosted activity",
            NotificationManager.IMPORTANCE_LOW).apply {
            description = "Keeps enabled hosted features running while they perform user-requested work"
            setShowBadge(false)
        })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val pluginId = intent?.getStringExtra(EXTRA_PLUGIN)?.takeIf { PLUGIN.matches(it) }
        val action = intent?.action
        if (pluginId != null && action == ACTION_STOP) {
            synchronized(this) { active.remove(pluginId) }
        } else if (pluginId != null) {
            val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { pluginId }
            val text = intent?.getStringExtra(EXTRA_TEXT).orEmpty().ifBlank { "Active" }
            val type = normalizeType(intent?.getIntExtra(EXTRA_TYPE, DEFAULT_TYPE) ?: DEFAULT_TYPE)
            synchronized(this) { active[pluginId] = Active(title, text, type) }
        }
        val snapshot = synchronized(this) { active.entries.map { it.key to it.value } }
        if (snapshot.isEmpty()) {
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val notification = buildNotification(snapshot)
        val types = snapshot.fold(0) { acc, item -> acc or item.second.type }
        try {
            startForeground(NOTIFICATION_ID, notification, normalizeType(types))
            acquireWakeLock()
        } catch (_: RuntimeException) {
            releaseWakeLock()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(snapshot: List<Pair<String, Active>>): Notification {
        val first = snapshot.first()
        val title = if (snapshot.size == 1) first.second.title else "${snapshot.size} hosted features active"
        val text = if (snapshot.size == 1) first.second.text
        else snapshot.joinToString(" · ") { it.second.title }.take(200)
        val icon = applicationInfo.icon.takeIf { it != 0 } ?: android.R.drawable.stat_sys_download
        val builder = Notification.Builder(this, CHANNEL)
        builder.setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
        val launch = packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            ?.putExtra("plugin_id", first.first)
        if (launch != null) {
            val pending = PendingIntent.getActivity(this, NOTIFICATION_ID, launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            builder.setContentIntent(pending)
        }
        return builder.build()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val manager = getSystemService(PowerManager::class.java) ?: return
        wakeLock = manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ycommon:hosted").apply {
            setReferenceCounted(false)
            runCatching { acquire() }
        }
    }

    private fun releaseWakeLock() {
        val lock = wakeLock
        wakeLock = null
        if (lock != null) runCatching { if (lock.isHeld) lock.release() }
    }

    override fun onDestroy() {
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
