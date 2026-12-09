package com.yagay.xhongguo.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.widget.ProgressBar
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.function.Supplier

/** Module-app only. Public release manifest, pinned asset names, installed signer and system installer. */
class CommonModuleUpdater(private val activity:Activity,repository:String,private val apkName:String,
    private val manifestName:String,private val theme:Supplier<UiTheme>,private val changed:Runnable){
    data class Entry(val name:String,val code:Long,val tag:String,val size:Long,val sha256:String,
        val signerSha256:String,val packageName:String,val channel:String,val notes:String){
        fun valid(expectedPackage:String):Boolean = packageName==expectedPackage && channel=="release" &&
            name.matches(Regex("[0-9][A-Za-z0-9._-]{0,79}")) && tag=="v$name" &&
            code>0 && size in 1..(64L*1024*1024) && sha256.matches(DIGEST) && signerSha256.matches(DIGEST)
    }
    companion object{
        private val DIGEST=Regex("[a-f0-9]{64}")
        private val downloads=AtomicBoolean(false)
        private val hosts=setOf("github.com","release-assets.githubusercontent.com","objects.githubusercontent.com","github-releases.githubusercontent.com")
    }
    init{
        require(repository.matches(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")))
        require(apkName.matches(Regex("[A-Za-z0-9_.-]+\\.apk")) && manifestName.matches(Regex("[A-Za-z0-9_.-]+\\.json")))
    }
    private val root="https://github.com/$repository/releases"
    private val main=Handler(Looper.getMainLooper())
    private var entry:Entry?=null
    private var checking=false
    private var interactive=false
    private var lastAttempt=-1L
    private var status="正式发布通道 · 点击检查"
    private fun alive()=!activity.isFinishing&&!activity.isDestroyed
    fun statusText()=status
    private fun installed():PackageInfo=activity.packageManager.getPackageInfo(activity.packageName,PackageManager.GET_SIGNING_CERTIFICATES)
    private fun hex(b:ByteArray)=b.joinToString(""){"%02x".format(it.toInt() and 255)}
    private fun signers(info:PackageInfo)=info.signingInfo?.apkContentsSigners?.map{hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray()))}?.toSet().orEmpty()
    private fun dialog(title:String,message:String){
        if(alive())AlertDialog.Builder(theme.get().dialogContext()).setTitle(title).setMessage(message)
            .setPositiveButton("关闭",null).showStyled(theme.get())
    }
    fun checkAutomatic(){if(lastAttempt<0||SystemClock.elapsedRealtime()-lastAttempt>=6*60*60*1000L)check(false)}
    fun checkInteractive(){check(true)}
    private fun check(user:Boolean){
        if(!alive())return
        if(user)interactive=true
        if(checking)return
        checking=true;lastAttempt=SystemClock.elapsedRealtime();status="正在检查公开发布版本…";changed.run()
        Thread({
            val result=runCatching{
                val c=connection("$root/latest/download/$manifestName")
                try{
                    if(c.responseCode==404)throw IOException("暂无可校验的正式更新清单")
                    if(c.responseCode!=200)throw IOException("检查失败 · HTTP "+c.responseCode)
                    val output=java.io.ByteArrayOutputStream()
                    c.inputStream.use{input->
                        val buf=ByteArray(4096)
                        while(true){val n=input.read(buf);if(n<0)break;if(output.size()+n>32768)throw IOException("更新清单过大");output.write(buf,0,n)}
                    }
                    val o=JSONObject(output.toString("UTF-8"))
                    val e=Entry(o.getString("versionName"),o.getLong("versionCode"),o.getString("tag"),o.getLong("size"),
                        o.getString("sha256"),o.getString("signerSha256"),o.getString("packageName"),o.getString("channel"),o.optString("notes"))
                    if(!e.valid(activity.packageName))throw IOException("正式更新清单无效")
                    e
                }finally{c.disconnect()}
            }
            main.post{
                checking=false
                val show=interactive;interactive=false
                if(!alive())return@post
                entry=result.getOrNull()
                val e=entry
                val code=runCatching{installed().longVersionCode}.getOrDefault(Long.MAX_VALUE)
                status=if(e==null)result.exceptionOrNull()?.message?.take(120)?:"检查失败" else if(e.code>code)"发现新版本 · "+e.name else "已是最新或更高版本 · "+e.name
                changed.run()
                if(show){if(e!=null&&e.code>code)showRelease(e) else AlertDialog.Builder(theme.get().dialogContext())
                    .setTitle("检查更新").setMessage(status).setPositiveButton("关闭",null)
                    .setNeutralButton("发布页面"){_,_->open(root)}.showStyled(theme.get())}
            }
        },"module-update-check").start()
    }
    private fun open(url:String){runCatching{activity.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))}.onFailure{dialog("无法打开链接","请手动打开发布页面")}}
    private fun showRelease(e:Entry){
        if(!alive())return
        val same=runCatching{signers(installed())==setOf(e.signerSha256)}.getOrDefault(false)
        val message="最新版本："+e.name+"\n大小：%.1f MB".format(e.size/1048576.0)+
            (if(same)"" else "\n\n安装签名不同，不能覆盖安装；请先备份配置。")+"\n\n"+e.notes.take(12000)
        val builder=AlertDialog.Builder(theme.get().dialogContext()).setTitle("发现新版本").setMessage(message)
            .setNegativeButton("取消",null).setNeutralButton("完整更新日志"){_,_->open("$root/tag/"+e.tag)}
        if(same)builder.setPositiveButton("下载并安装"){_,_->download(e)}
        builder.showStyled(theme.get())
    }
    private fun connection(initial:String):HttpURLConnection{
        var url=URL(initial)
        repeat(6){
            if(url.protocol!="https"||url.host.lowercase(Locale.ROOT) !in hosts||url.userInfo!=null||url.port !in setOf(-1,443))throw IOException("不允许的更新来源")
            val c=(url.openConnection() as HttpURLConnection).apply{instanceFollowRedirects=false;connectTimeout=12000;readTimeout=30000;setRequestProperty("User-Agent","YCommon-module-updater");setRequestProperty("Accept-Encoding","identity")}
            val response=try{c.responseCode}catch(e:Exception){c.disconnect();throw e}
            if(response in 300..399){val loc=c.getHeaderField("Location");c.disconnect();if(loc.isNullOrBlank())throw IOException("无效重定向");url=URL(url,loc)}else return c
        }
        throw IOException("重定向过多")
    }
    private fun verify(file:File,e:Entry){
        if(file.length()!=e.size)throw IOException("APK 大小不匹配")
        val digest=MessageDigest.getInstance("SHA-256")
        file.inputStream().use{input->val buf=ByteArray(65536);while(true){val n=input.read(buf);if(n<0)break;digest.update(buf,0,n)}}
        if(hex(digest.digest())!=e.sha256)throw IOException("APK SHA-256 不匹配")
        val archive=activity.packageManager.getPackageArchiveInfo(file.path,PackageManager.GET_SIGNING_CERTIFICATES)?:throw IOException("无法识别 APK")
        val current=installed()
        if(archive.packageName!=activity.packageName||archive.versionName!=e.name||archive.longVersionCode!=e.code||e.code<=current.longVersionCode)throw IOException("APK 包名或版本不匹配")
        if(signers(archive)!=setOf(e.signerSha256)||signers(archive)!=signers(current))throw IOException("APK 签名不匹配")
    }
    private fun download(e:Entry){
        if(!alive())return
        if(!activity.packageManager.canRequestPackageInstalls()){
            AlertDialog.Builder(theme.get().dialogContext()).setTitle("允许安装更新").setMessage("请允许模块安装未知来源应用，返回后重新点击下载。")
                .setNegativeButton("取消",null).setPositiveButton("去设置"){_,_->runCatching{activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.packageName)))}.onFailure{dialog("无法打开设置","请手动授权安装")}}
                .showStyled(theme.get());return
        }
        if(!downloads.compareAndSet(false,true))return
        val cancelled=AtomicBoolean(false)
        val progress=ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal).apply{max=100}
        val d=AlertDialog.Builder(theme.get().dialogContext()).setTitle("下载更新").setMessage("下载后校验 APK 完整性及签名").setView(progress)
            .setCancelable(false).setNegativeButton("取消"){_,_->cancelled.set(true)}.create()
        d.show();UiDialogs.style(d,theme.get())
        Thread({
            var tmp:File?=null
            val result=runCatching{
                val dir=File(activity.cacheDir,"module-update")
                if(!dir.isDirectory&&!dir.mkdirs())throw IOException("无法创建更新缓存")
                val file=File(dir,apkName)
                val current=installed()
                if(e.code<=current.longVersionCode||signers(current)!=setOf(e.signerSha256))throw IOException("更新资格已变化")
                if(file.exists()&&runCatching{verify(file,e)}.isFailure&&!file.delete())throw IOException("无法清除旧缓存")
                if(!file.exists()){
                    val part=File.createTempFile("update-",".apk",dir);tmp=part
                    val c=connection("$root/download/"+e.tag+"/"+apkName)
                    try{
                        if(c.responseCode!=200)throw IOException("下载失败 · HTTP "+c.responseCode)
                        c.inputStream.use{input->part.outputStream().use{out->
                            val buf=ByteArray(65536);var total=0L;var last=-1
                            while(true){if(cancelled.get())throw IOException("下载取消");val n=input.read(buf);if(n<0)break;total+=n;if(total>e.size)throw IOException("APK 超出发布大小");out.write(buf,0,n)
                                val percent=(total*100/e.size).toInt();if(percent!=last){last=percent;main.post{if(alive()&&d.isShowing)progress.progress=percent}}}
                        }}
                        if(cancelled.get())throw IOException("下载取消")
                        verify(part,e);if(!part.renameTo(file))throw IOException("无法保存更新")
                    }finally{c.disconnect()}
                }
                verify(file,e);file
            }
            tmp?.delete()
            main.post{
                downloads.set(false)
                if(!alive())return@post
                d.dismiss();if(cancelled.get())return@post
                result.fold({file->runCatching{
                    val uri=FileProvider.getUriForFile(activity,activity.packageName+".update_files",file)
                    activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }.onFailure{dialog("安装失败","无法打开系统安装器")}}, {error->dialog("更新失败",error.message?:"下载或校验失败")})
            }
        },"module-update-download").start()
    }
}
