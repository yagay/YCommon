package com.yagay.common

import android.util.AtomicFile
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.function.Consumer
import java.util.function.Supplier

/** App/host-owned rolling snapshots, not global Logcat. No content or permissions are assumed. */
class CommonDiagnosticCheckpoint(private val directory:File,private val limit:Int,private val intervalSeconds:Long,
                                 private val snapshot:Supplier<String>,private val failure:Consumer<String>):AutoCloseable {
    init { require(limit in 4096..1048576 && intervalSeconds in 1..300) }
    private val started=AtomicBoolean(false)
    private val worker=Executors.newSingleThreadScheduledExecutor { r -> Thread(r,"Common-diagnostic-checkpoint").apply { isDaemon=true } }
    fun start(){
        if(!started.compareAndSet(false,true))return
        worker.execute {
            runCatching {
                require(directory.isDirectory||directory.mkdirs())
                val current=File(directory,"current.txt")
                if(current.isFile&&current.length()<=limit)write(File(directory,"previous.txt"),current.readBytes())
            }.onFailure { failure.accept("rotation "+it.javaClass.simpleName) }
            save()
        }
        worker.scheduleWithFixedDelay({save()},intervalSeconds,intervalSeconds,TimeUnit.SECONDS)
    }
    fun checkpoint(){ if(started.get()&&!worker.isShutdown)runCatching { worker.execute { save() } } }
    fun clearPrevious(){if(started.get()&&!worker.isShutdown)runCatching { worker.execute { AtomicFile(File(directory,"previous.txt")).delete();save() } }}
    private fun save(){
        runCatching {
            require(directory.isDirectory||directory.mkdirs())
            val data=snapshot.get().toByteArray(Charsets.UTF_8)
            write(File(directory,"current.txt"),if(data.size<=limit)data else data.copyOf(limit))
        }.onFailure { failure.accept("checkpoint "+it.javaClass.simpleName) }
    }
    private fun write(file:File,bytes:ByteArray){
        val atomic=AtomicFile(file);var stream:FileOutputStream?=null
        try { val output=atomic.startWrite();stream=output;output.write(bytes);atomic.finishWrite(output) }
        catch(e:Exception){stream?.let { atomic.failWrite(it) };throw e}
    }
    override fun close(){worker.shutdownNow()}
}
