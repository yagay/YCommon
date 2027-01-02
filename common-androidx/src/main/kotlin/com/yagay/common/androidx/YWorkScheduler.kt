package com.yagay.common.androidx

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.ListenableWorker
import androidx.work.OneTimeWorkRequest
import androidx.work.Operation
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/** Durable WorkManager adapter. Workers and business task journals remain caller-owned.
 * Unique work names prevent concurrent duplicates for the same namespace/id; periodic work
 * supports KEEP/UPDATE/CANCEL_AND_REENQUEUE, input Data, tags, constraints, backoff and
 * expedited one-time requests. Foreground work uses [foregroundInfo] from a Worker. */
class YWorkScheduler(private val workManager: WorkManager, private val namespace: String) {
    init { require(namespace.matches(Regex("[A-Za-z0-9_.-]{1,80}"))) }

    private fun name(id: String): String {
        require(id.matches(Regex("[A-Za-z0-9_.-]{1,100}"))) { "work id" }
        return "ycommon:$namespace:$id"
    }

    private fun baseData(id: String, kind: String, input: Data): Data {
        require(kind.matches(Regex("[A-Za-z0-9_.-]{1,80}"))) { "work kind" }
        val builder = Data.Builder()
            .putString(KEY_ID, id)
            .putString(KEY_KIND, kind)
            .putString(KEY_NAMESPACE, namespace)
        for (key in input.keyValueMap.keys) {
            @Suppress("DEPRECATION")
            if (key != KEY_ID && key != KEY_KIND && key != KEY_NAMESPACE) {
                val value = input.keyValueMap[key] ?: continue
                when (value) {
                    is Boolean -> builder.putBoolean(key, value)
                    is Int -> builder.putInt(key, value)
                    is Long -> builder.putLong(key, value)
                    is Float -> builder.putFloat(key, value)
                    is Double -> builder.putDouble(key, value)
                    is String -> builder.putString(key, value)
                    is ByteArray -> builder.putByteArray(key, value)
                    else -> throw IllegalArgumentException("unsupported work input")
                }
            }
        }
        return builder.build()
    }

    private fun tags(input: Collection<String>): List<String> {
        require(input.size <= 32) { "tag limit" }
        val result = ArrayList<String>()
        result.add("ycommon:$namespace")
        for (tag in input) {
            require(tag.matches(Regex("[A-Za-z0-9_.:-]{1,100}"))) { "work tag" }
            if (tag !in result) result.add(tag)
        }
        return result
    }

    private fun backoff(policy: BackoffPolicy, delayMillis: Long): Long {
        require(policy == BackoffPolicy.LINEAR || policy == BackoffPolicy.EXPONENTIAL)
        require(delayMillis >= 0) { "backoff delay" }
        return maxOf(10_000L, minOf(delayMillis, 24 * 60 * 60 * 1000L))
    }

    fun enqueue(id: String, kind: String, worker: Class<out ListenableWorker>,
                constraints: Constraints = Constraints.NONE, delayMillis: Long = 0): Operation =
        enqueue(id, kind, worker, constraints, delayMillis, Data.EMPTY, ExistingWorkPolicy.KEEP,
            BackoffPolicy.EXPONENTIAL, 30_000L, emptySet(), false)

    /** Convenience overload with defaults while retaining the historical five-argument ABI. */
    @JvmOverloads
    fun enqueueWithOptions(id: String, kind: String, worker: Class<out ListenableWorker>,
                           constraints: Constraints = Constraints.NONE, delayMillis: Long = 0,
                           input: Data = Data.EMPTY, policy: ExistingWorkPolicy = ExistingWorkPolicy.KEEP,
                           backoffPolicy: BackoffPolicy = BackoffPolicy.EXPONENTIAL,
                           backoffDelayMillis: Long = 30_000,
                           tags: Set<String> = emptySet(), expedited: Boolean = false): Operation =
        enqueue(id, kind, worker, constraints, delayMillis, input, policy, backoffPolicy,
            backoffDelayMillis, tags, expedited)

    fun enqueue(id: String, kind: String, worker: Class<out ListenableWorker>,
                constraints: Constraints, delayMillis: Long, input: Data,
                policy: ExistingWorkPolicy, backoffPolicy: BackoffPolicy,
                backoffDelayMillis: Long, tags: Set<String>, expedited: Boolean): Operation {
        require(delayMillis >= 0) { "delay" }
        val requestBuilder = OneTimeWorkRequest.Builder(worker)
            .setInputData(baseData(id, kind, input))
            .setConstraints(constraints)
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setBackoffCriteria(backoffPolicy, backoff(backoffPolicy, backoffDelayMillis), TimeUnit.MILLISECONDS)
        for (tag in tags(tags)) requestBuilder.addTag(tag)
        if (expedited) requestBuilder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        return workManager.enqueueUniqueWork(name(id), policy, requestBuilder.build())
    }

    /** Schedule a durable periodic worker. WorkManager enforces a 15-minute minimum interval. */
    @JvmOverloads
    fun enqueuePeriodic(id: String, kind: String, worker: Class<out ListenableWorker>,
                        intervalMillis: Long, flexMillis: Long = 0,
                        constraints: Constraints = Constraints.NONE, initialDelayMillis: Long = 0,
                        input: Data = Data.EMPTY,
                        policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.KEEP,
                        backoffPolicy: BackoffPolicy = BackoffPolicy.EXPONENTIAL, backoffDelayMillis: Long = 30_000,
                        tags: Set<String> = emptySet()): Operation {
        require(intervalMillis >= 15 * 60 * 1000L) { "periodic interval must be at least 15 minutes" }
        require(initialDelayMillis >= 0) { "initial delay" }
        val builder = if (flexMillis > 0) {
            require(flexMillis >= 5 * 60 * 1000L && flexMillis < intervalMillis) { "flex interval" }
            PeriodicWorkRequest.Builder(worker, intervalMillis, TimeUnit.MILLISECONDS, flexMillis, TimeUnit.MILLISECONDS)
        } else {
            PeriodicWorkRequest.Builder(worker, intervalMillis, TimeUnit.MILLISECONDS)
        }
        builder.setInputData(baseData(id, kind, input))
            .setConstraints(constraints)
            .setInitialDelay(initialDelayMillis, TimeUnit.MILLISECONDS)
            .setBackoffCriteria(backoffPolicy, backoff(backoffPolicy, backoffDelayMillis), TimeUnit.MILLISECONDS)
        for (tag in tags(tags)) builder.addTag(tag)
        return workManager.enqueueUniquePeriodicWork(name(id), policy, builder.build())
    }

    fun cancel(id: String): Operation = workManager.cancelUniqueWork(name(id))

    fun cancelAll(): Operation = workManager.cancelAllWorkByTag("ycommon:$namespace")

    fun workInfo(id: String) = workManager.getWorkInfosForUniqueWork(name(id))

    companion object {
        const val KEY_ID = "yc.id"
        const val KEY_KIND = "yc.kind"
        const val KEY_NAMESPACE = "yc.namespace"

        /** Build input Data for a worker while reserving scheduler-owned keys. */
        fun input(values: Map<String, Any>): Data {
            require(values.size <= 64) { "work input limit" }
            val builder = Data.Builder()
            for ((key, value) in values) {
                require(key.matches(Regex("[A-Za-z0-9_.-]{1,100}")) && key != KEY_ID && key != KEY_KIND && key != KEY_NAMESPACE) { "work input key" }
                when (value) {
                    is Boolean -> builder.putBoolean(key, value)
                    is Int -> builder.putInt(key, value)
                    is Long -> builder.putLong(key, value)
                    is Float -> builder.putFloat(key, value)
                    is Double -> builder.putDouble(key, value)
                    is String -> builder.putString(key, value)
                    is ByteArray -> builder.putByteArray(key, value)
                    else -> throw IllegalArgumentException("unsupported work input")
                }
            }
            return builder.build()
        }

        /** Foreground notification helper for ListenableWorker.setForegroundAsync / setForeground. */
        @JvmOverloads
        fun foregroundInfo(context: Context, notificationId: Int, channelId: String, title: String,
                           text: String, progress: Int = -1, max: Int = 0,
                           indeterminate: Boolean = false): ForegroundInfo {
            require(channelId.matches(Regex("[A-Za-z0-9_.-]{1,80}"))) { "channel id" }
            val app = context.applicationContext
            val manager = app.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(NotificationChannel(channelId, "Background work",
                NotificationManager.IMPORTANCE_LOW).apply {
                description = "Progress for user-requested background work"
                setShowBadge(false)
            })
            val icon = app.applicationInfo.icon.takeIf { it != 0 } ?: android.R.drawable.stat_sys_download
            val builder = Notification.Builder(app, channelId)
                .setSmallIcon(icon)
                .setContentTitle(title.take(120))
                .setContentText(text.take(240))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
            if (max > 0) builder.setProgress(max, progress.coerceIn(0, max), indeterminate)
            else if (indeterminate) builder.setProgress(0, 0, true)
            return ForegroundInfo(notificationId, builder.build())
        }
    }
}
