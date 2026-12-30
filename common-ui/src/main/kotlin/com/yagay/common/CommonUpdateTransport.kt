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
                throw IOException(YCommonUpdateError.DISALLOWED_SOURCE)
            val c=(url.openConnection() as HttpURLConnection).apply{
                instanceFollowRedirects=false;connectTimeout=12000;readTimeout=30000
                setRequestProperty("User-Agent",userAgent);setRequestProperty("Accept-Encoding","identity")
            }
            val status=try{c.responseCode}catch(error:Exception){c.disconnect();throw error}
            if(status in 300..399){
                val loc=c.getHeaderField("Location");c.disconnect()
                if(loc.isNullOrBlank())throw IOException(YCommonUpdateError.INVALID_REDIRECT)
                url=URL(url,loc)
            }else return c
        }
        throw IOException(YCommonUpdateError.TOO_MANY_REDIRECTS)
    }
    @JvmStatic fun copyExact(input:InputStream,output:OutputStream,size:Long,cancelled:()->Boolean,progress:(Int)->Unit){
        require(size>0 && size<=Long.MAX_VALUE/100)
        val buf=ByteArray(65536);var total=0L;var last=-1
        while(true){
            if(cancelled())throw IOException(YCommonUpdateError.CANCELLED)
            val n=input.read(buf);if(n<0)break
            if(n==0||n>size-total)throw IOException(YCommonUpdateError.SIZE_MISMATCH)
            output.write(buf,0,n);total+=n
            val pct=(total*100/size).toInt()
            if(pct!=last){last=pct;progress(pct)}
        }
        if(cancelled())throw IOException(YCommonUpdateError.CANCELLED)
        if(total!=size)throw IOException(YCommonUpdateError.SIZE_MISMATCH)
    }
    @JvmStatic fun hex(bytes:ByteArray)=bytes.joinToString(""){"%02x".format(it.toInt() and 255)}
    @JvmStatic fun verifyDigest(file:File,size:Long,expected:String){
        if(size<=0 || file.length()!=size)throw IOException(YCommonUpdateError.SIZE_MISMATCH)
        val digest=MessageDigest.getInstance("SHA-256")
        file.inputStream().use{ input->
            val buf=ByteArray(65536);var total=0L
            while(true){
                val n=input.read(buf);if(n<0)break
                if(n==0||n>size-total)throw IOException(YCommonUpdateError.SIZE_MISMATCH)
                total+=n;digest.update(buf,0,n)
            }
            if(total!=size)throw IOException(YCommonUpdateError.SIZE_MISMATCH)
        }
        if(hex(digest.digest())!=expected)throw IOException(YCommonUpdateError.DIGEST_MISMATCH)
    }
}
