package com.yagay.common

import android.os.Handler
import android.os.Looper
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.function.Consumer

/** One serial worker per process; application adapters own validation, persistence and error text. */
object SettingsWriter {
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val worker=Executors.newSingleThreadExecutor { r->Thread(r,"common-settings-writer").apply { isDaemon=true } }
    @JvmStatic fun <T> submit(write:Callable<T>,fallback:T,done:Consumer<T>) {
        worker.execute {
            val result=try{write.call()}catch(_:Exception){fallback}catch(_:LinkageError){fallback}
            main.post { done.accept(result) }
        }
    }
}
