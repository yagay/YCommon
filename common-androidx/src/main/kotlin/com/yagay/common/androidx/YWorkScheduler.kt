package com.yagay.common.androidx

import androidx.work.*
import java.util.concurrent.TimeUnit

/** Durable scheduling adapter. Workers and business task journals remain caller-owned.
 * Unique KEEP policy prevents concurrent duplicate work for the same namespace/id. */
class YWorkScheduler(private val workManager: WorkManager, private val namespace: String) {
    init { require(namespace.matches(Regex("[A-Za-z0-9_.-]{1,80}"))) }
    private fun name(id: String): String {
        require(id.matches(Regex("[A-Za-z0-9_.-]{1,100}")))
        return "ycommon:$namespace:$id"
    }
    fun enqueue(id: String, kind: String, worker: Class<out ListenableWorker>,
                constraints: Constraints = Constraints.NONE, delayMillis: Long = 0): Operation {
        require(kind.matches(Regex("[A-Za-z0-9_.-]{1,80}")) && delayMillis >= 0)
        val request = OneTimeWorkRequest.Builder(worker)
            .setInputData(Data.Builder().putString(KEY_ID, id).putString(KEY_KIND, kind).putString(KEY_NAMESPACE, namespace).build())
            .setConstraints(constraints)
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .addTag("ycommon:$namespace")
            .build()
        return workManager.enqueueUniqueWork(name(id), ExistingWorkPolicy.KEEP, request)
    }
    fun cancel(id: String): Operation = workManager.cancelUniqueWork(name(id))
    fun workInfo(id: String) = workManager.getWorkInfosForUniqueWork(name(id))
    companion object {
        const val KEY_ID = "yc.id"
        const val KEY_KIND = "yc.kind"
        const val KEY_NAMESPACE = "yc.namespace"
    }
}
