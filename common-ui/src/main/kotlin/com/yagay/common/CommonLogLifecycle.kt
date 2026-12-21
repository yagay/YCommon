package com.yagay.common

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.util.function.Consumer
import java.util.concurrent.atomic.AtomicBoolean

/** Optional Android adapter. One registration per owning application integration.
 * Only lifecycle codes, never Activity arguments, Intent extras or view data. */
class CommonLogLifecycle(private val application: Application, private val sink: Consumer<String>) :
    Application.ActivityLifecycleCallbacks, AutoCloseable {
    private val registered = AtomicBoolean(false)
    fun start() {
        if (registered.compareAndSet(false, true)) {
            try { application.registerActivityLifecycleCallbacks(this) }
            catch (e: RuntimeException) { registered.set(false); throw e }
            emit("application.attached")
        }
    }
    private fun emit(code: String) {
        if (registered.get()) try { sink.accept(code) } catch (_: RuntimeException) {} catch (_: LinkageError) {}
    }
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = emit("activity.created")
    override fun onActivityStarted(activity: Activity) = emit("activity.started")
    override fun onActivityResumed(activity: Activity) = emit("activity.resumed")
    override fun onActivityPaused(activity: Activity) = emit("activity.paused")
    override fun onActivityStopped(activity: Activity) = emit("activity.stopped")
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = emit("activity.save_state")
    override fun onActivityDestroyed(activity: Activity) = emit("activity.destroyed")
    override fun close() {
        if (registered.compareAndSet(true, false)) application.unregisterActivityLifecycleCallbacks(this)
    }
}
