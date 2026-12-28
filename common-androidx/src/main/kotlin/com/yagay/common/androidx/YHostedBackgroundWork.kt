package com.yagay.common.androidx

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.yagay.common.sdk.plugin.hosted.YHostedPluginAccess
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay

/** Runs a hosted plugin's durable queue after the host process has restored its enabled plugins. */
class YHostedBackgroundWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val pluginId = inputData.getString(PLUGIN_ID) ?: return Result.failure()
        repeat(20) {
            val registration = jobs[pluginId]
            if (registration != null && registration.access.granted(CAPABILITY)) {
                return if (registration.run()) Result.success() else Result.retry()
            }
            delay(500)
        }
        return Result.retry()
    }

    companion object {
        private const val PLUGIN_ID = "hosted.plugin"
        private const val CAPABILITY = "background_work"
        private data class Job(val access: YHostedPluginAccess, val run: suspend () -> Boolean)
        private val jobs = ConcurrentHashMap<String, Job>()

        /** Only an enabled plugin with the background grant can register work under its ID. */
        fun register(context: Context, access: YHostedPluginAccess, work: suspend () -> Boolean) {
            access.require(CAPABILITY)
            val id = access.pluginId()
            val name = "ycommon:hosted:$id"
            val manager = WorkManager.getInstance(context.applicationContext)
            val job = Job(access, work)
            check(jobs.putIfAbsent(id, job) == null) { "Hosted work already registered" }
            val lifetime = access.own(AutoCloseable {
                if (jobs.remove(id, job)) manager.cancelUniqueWork(name)
            })
            try {
                val request = PeriodicWorkRequestBuilder<YHostedBackgroundWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setInputData(workDataOf(PLUGIN_ID to id))
                    .build()
                manager.enqueueUniquePeriodicWork(name, ExistingPeriodicWorkPolicy.KEEP, request)
            } catch (error: Exception) {
                lifetime.close()
                throw error
            }
        }
    }
}
