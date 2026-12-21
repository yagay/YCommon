package com.yagay.common

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.IOException
import java.net.URL
import java.net.HttpURLConnection
import java.security.MessageDigest
import java.util.Locale

/** Bounded HTTPS release transport. App-specific manifest, package and signer checks remain mandatory. */
object CommonUpdateTransport {
    @JvmStatic fun connection(initial:String,userAgent:String,allowed:(String)->Boolean):HttpURLConnection{
        var url=URL(initial)
        repeat(6){
            if(url.protocol!="https"||!allowed(url.host.lowercase(Locale.ROOT))||url.userInfo!=null||url.port !in setOf(-1,443))
                throw IOException("不允许的下载来源")
            val c=(url.openConnection() as HttpURLConnection).apply{
                instanceFollowRedirects=false;connectTimeout=12000;readTimeout=30000
                setRequestProperty("User-Agent",userAgent);setRequestProperty("Accept-Encoding","identity")
            }
            val status=try{c.responseCode}catch(error:Exception){c.disconnect();throw error}
            if(status in 300..399){
                val loc=c.getHeaderField("Location");c.disconnect()
                if(loc.isNullOrBlank())throw IOException("重定向无效")
                url=URL(url,loc)
            }else return c
        }
        throw IOException("重定向过多")
    }
    @JvmStatic fun copyExact(input:InputStream,output:OutputStream,size:Long,cancelled:()->Boolean,progress:(Int)->Unit){
        require(size>0 && size<=Long.MAX_VALUE/100)
        val buf=ByteArray(65536);var total=0L;var last=-1
        while(true){
            if(cancelled())throw IOException("下载取消")
            val n=input.read(buf);if(n<0)break
            if(n==0||n>size-total)throw IOException("文件超出发布大小或读取失败")
            output.write(buf,0,n);total+=n
            val pct=(total*100/size).toInt()
            if(pct!=last){last=pct;progress(pct)}
        }
        if(cancelled())throw IOException("下载取消")
        if(total!=size)throw IOException("文件大小不匹配")
    }
    @JvmStatic fun hex(bytes:ByteArray)=bytes.joinToString(""){"%02x".format(it.toInt() and 255)}
    @JvmStatic fun verifyDigest(file:File,size:Long,expected:String){
        if(size<=0 || file.length()!=size)throw IOException("文件大小不匹配")
        val digest=MessageDigest.getInstance("SHA-256")
        file.inputStream().use{ input->
            val buf=ByteArray(65536);var total=0L
            while(true){
                val n=input.read(buf);if(n<0)break
                if(n==0||n>size-total)throw IOException("文件大小不匹配")
                total+=n;digest.update(buf,0,n)
            }
            if(total!=size)throw IOException("文件大小不匹配")
        }
        if(hex(digest.digest())!=expected)throw IOException("SHA-256 不匹配")
    }
}
