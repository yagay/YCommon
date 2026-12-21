package com.yagay.common

import android.app.Activity
import android.content.Intent
import android.net.Uri
import java.io.InputStream
import java.io.ByteArrayOutputStream

/** Shared SAF transport; application owns schema, validation and confirmation. */
object BackupTransport {
    @JvmStatic fun intent(restore:Boolean,name:String):Intent =
        Intent(if(restore)Intent.ACTION_OPEN_DOCUMENT else Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE);type="application/json"
            if(!restore)putExtra(Intent.EXTRA_TITLE,name)
        }
    @JvmStatic fun readText(input:InputStream,maxBytes:Int):String {
        require(maxBytes>0)
        val out=ByteArrayOutputStream();val buffer=ByteArray(4096)
        while(true){
            val n=input.read(buffer)
            if(n<0)break
            require(n>0 && n<=maxBytes-out.size()){"备份文件过大或无法读取"}
            out.write(buffer,0,n)
        }
        return out.toString("UTF-8")
    }
    @JvmStatic fun read(activity:Activity,uri:Uri,maxBytes:Int):String =
        activity.contentResolver.openInputStream(uri)?.use { readText(it,maxBytes) } ?: error("无法打开备份文件")
    @JvmStatic fun write(activity:Activity,uri:Uri,text:String,maxBytes:Int){
        val bytes=text.toByteArray(Charsets.UTF_8)
        require(bytes.size<=maxBytes){"备份文件过大"}
        activity.contentResolver.openOutputStream(uri,"wt")?.use { it.write(bytes) } ?: error("无法打开备份文件")
    }
}
