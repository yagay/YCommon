package com.yagay.common

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Locale

/** User-triggered metadata check, not an updater or installer. No credentials or private feeds. */
object CommonReleaseCheck {
    enum class Status { AVAILABLE,CURRENT,NO_RELEASE,UNKNOWN_VERSION,FAILED }
    enum class Channel { RELEASE,BETA,DEBUG }
    enum class Eligibility { ELIGIBLE,WRONG_CHANNEL,NOT_NEWER,SDK_INCOMPATIBLE,IGNORED }
    /** Metadata decision only; existing transport and mandatory APK verification remain unchanged.
     * Consumer explicitly chooses channel and supplies installed version and SDK API requirement. */
    @JvmStatic fun eligibility(installedCode:Long,candidateCode:Long,selected:Channel,candidate:Channel,
        installedSdkApi:Int,minimumSdkApi:Int,ignoredCode:Long):Eligibility {
        require(installedCode>=0&&candidateCode>0&&installedSdkApi>=0&&minimumSdkApi>=0&&ignoredCode>=0)
        return when {
            selected!=candidate -> Eligibility.WRONG_CHANNEL
            candidateCode<=installedCode -> Eligibility.NOT_NEWER
            minimumSdkApi>installedSdkApi -> Eligibility.SDK_INCOMPATIBLE
            candidateCode==ignoredCode -> Eligibility.IGNORED
            else -> Eligibility.ELIGIBLE
        }
    }
    data class Result(val status:Status,val tag:String="",val page:String="")
    private val repository=Regex("[A-Za-z0-9_.-]{1,100}/[A-Za-z0-9_.-]{1,100}")
    private val stable=Regex("v?(\\d{1,9})\\.(\\d{1,9})\\.(\\d{1,9})")
    private val installed=Regex("v?(\\d{1,9})\\.(\\d{1,9})\\.(\\d{1,9})(?:[-+][A-Za-z0-9_.-]+)?")
    private fun numbers(value:String,pattern:Regex):List<Long>?=pattern.matchEntire(value.trim())?.groupValues?.drop(1)?.map{it.toLong()}
    @JvmStatic fun compare(current:String,tag:String):Status {
        val a=numbers(current,installed)?:return Status.UNKNOWN_VERSION
        val b=numbers(tag,stable)?:return Status.UNKNOWN_VERSION
        for(i in 0..2){if(b[i]>a[i])return Status.AVAILABLE;if(b[i]<a[i])return Status.CURRENT}
        return if(installed.matchEntire(current.trim())!=null&&stable.matchEntire(current.trim())==null)Status.UNKNOWN_VERSION else Status.CURRENT
    }
    @JvmStatic fun check(repo:String,current:String):Result {
        require(repository.matches(repo)&&repo.split('/').none{it=="."||it==".."})
        val page="https://github.com/"+repo+"/releases"
        return try {
            val connection=CommonUpdateTransport.connection("https://api.github.com/repos/"+repo+"/releases/latest","YCommon-release-metadata/1"){it=="api.github.com"}
            try {
                when(connection.responseCode){
                    404->Result(Status.NO_RELEASE,page=page)
                    200->{
                        val data=connection.inputStream.use{input->
                            val out=ByteArrayOutputStream();val buf=ByteArray(8192)
                            while(true){val n=input.read(buf);if(n<0)break;if(n>262144-out.size())throw IOException("metadata too large");out.write(buf,0,n)}
                            JSONObject(out.toString("UTF-8"))
                        }
                        val tag=data.optString("tag_name","").take(120)
                        if(data.optBoolean("draft",true)||data.optBoolean("prerelease",true)||tag.isBlank())Result(Status.NO_RELEASE,page=page)
                        else Result(compare(current,tag),tag,page)
                    }
                    else->Result(Status.FAILED,page=page)
                }
            }finally{connection.disconnect()}
        }catch(_:Exception){Result(Status.FAILED,page=page)}
    }
}
