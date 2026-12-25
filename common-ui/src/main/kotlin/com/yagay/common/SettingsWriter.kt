package com.yagay.common

import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/** One serial worker per process; application adapters own validation, persistence and error text. */
object SettingsWriter {
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "common-settings-writer").apply { isDaemon = true } }
    @JvmStatic fun <T> submit(write: () -> T, fallback: T, done: (T) -> Unit) {
        worker.execute {
            val result = try { write() } catch (_: Exception) { fallback } catch (_: LinkageError) { fallback }
            main.post { done(result) }
        }
    }
}
