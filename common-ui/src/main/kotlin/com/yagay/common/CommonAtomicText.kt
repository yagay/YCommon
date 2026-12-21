package com.yagay.common

import android.util.AtomicFile
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Bounded atomic file I/O. Schema, host identity, writer authorization and cross-process transport are consumer-owned. */
object CommonAtomicText {
    private fun bounds(limit:Int){require(limit in 1..2*1024*1024)}
    @JvmStatic @Synchronized @Throws(IOException::class)
    fun write(file:File,text:String,limit:Int) {
        bounds(limit)
        val bytes=text.toByteArray(Charsets.UTF_8)
        if(bytes.size>limit)throw IOException("snapshot too large")
        val atomic=AtomicFile(file)
        var output:FileOutputStream?=null
        try { val stream=atomic.startWrite();output=stream;stream.write(bytes);atomic.finishWrite(stream) }
        catch(e:Exception){output?.let{atomic.failWrite(it)};throw e}
    }
    @JvmStatic @Synchronized @Throws(IOException::class)
    fun read(file:File,limit:Int):String {
        bounds(limit)
        return AtomicFile(file).openRead().use { input->
            val out=java.io.ByteArrayOutputStream()
            val buf=ByteArray(8192)
            while(true){val n=input.read(buf);if(n<0)break;if(n>limit-out.size())throw IOException("snapshot too large");out.write(buf,0,n)}
            out.toString(Charsets.UTF_8.name())
        }
    }
}
