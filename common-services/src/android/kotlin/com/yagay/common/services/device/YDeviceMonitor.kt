package com.yagay.common.services.device

import android.content.Context
import java.util.function.BooleanSupplier

/** App-level device telemetry facade independent of hosted plugin grants. Call from a background worker.
 * Root probes only run when the caller explicitly authorizes them; missing counters remain unavailable. */
class YDeviceMonitor @JvmOverloads constructor(
    context: Context,
    rootAuthorized: BooleanSupplier = BooleanSupplier { false },
) {
    private val app = context.applicationContext
    private val root = YDeviceRoot { runCatching { rootAuthorized.asBoolean }.getOrDefault(false) }
    private val gpu = GpuRepository(app, root)
    private val system = SystemStatsRepository(root)
    private val network = NetworkRepository(app, root)

    fun isRootAuthorized(): Boolean = root.available()

    @Synchronized
    fun system(): SystemSnapshot =
        if (root.available()) runCatching { system.read() }.getOrElse { system.readUnprivileged(app) }
        else system.readUnprivileged(app)

    @Synchronized
    fun gpu(): GpuSnapshot = gpu.read()

    @Synchronized
    @JvmOverloads
    fun network(knownUids: Set<Int> = emptySet()): NetworkSnapshot = network.read(knownUids)
}
