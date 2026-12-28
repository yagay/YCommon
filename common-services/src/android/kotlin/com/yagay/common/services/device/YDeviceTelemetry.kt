package com.yagay.common.services.device

import android.content.Context
import com.yagay.common.services.hosted.YHostedServices
import com.yagay.hook.CommonRootCommand

/** Read-only device metrics shared by hosted plugins. Call from a single background worker.
 * Root probes never run before explicit host authorization. Missing counters remain unavailable;
 * UID data is never synthesized from device-total traffic. */
class YDeviceTelemetry(context: Context, services: YHostedServices) {
    private val app=context.applicationContext
    private val root=YDeviceRoot { services.permissions().root()=="authorized" }
    private val gpu=GpuRepository(app,root)
    private val system=SystemStatsRepository(root)
    private val network=NetworkRepository(app,root)
    @Synchronized fun system(): SystemSnapshot =
        if(root.available()) runCatching { system.read() }.getOrElse { system.readUnprivileged(app) }
        else system.readUnprivileged(app)
    @Synchronized fun gpu(): GpuSnapshot = gpu.read()
    @Synchronized fun network(knownUids: Set<Int>): NetworkSnapshot = network.read(knownUids)
}
internal class YDeviceRoot(private val authorized: ()->Boolean) {
    data class Output(val stdout: String)
    fun available()=authorized()
    fun execute(command:String, timeoutMillis:Int): Output {
        check(available()) { "Root not authorized" }
        val result=CommonRootCommand.run(command,((timeoutMillis+999)/1000).coerceIn(1,60),2*1024*1024,false)
        check(result.ok()&&!result.truncated()) { "Device sample unavailable" }
        return Output(result.output())
    }
}
