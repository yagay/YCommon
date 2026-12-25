package com.yagay.xhongguo.ui

import com.yagay.common.CommonUpdateTransport
import com.yagay.common.CommonReleaseValidation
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

/** Module-app only. Public release manifest, pinned asset names, installed signer and system installer. */
class CommonModuleUpdater(private val activity: Activity, repository: String, private val apkName: String,
    private val manifestName: String, private val theme: () -> UiTheme, private val changed: () -> Unit) {
    data class Entry(val name: String, val code: Long, val tag: String, val size: Long, val sha256: String,
        val signerSha256: String, val packageName: String, val channel: String, val notes: String) {
        fun valid(expectedPackage: String): Boolean = packageName == expectedPackage && channel == "release" &&
            name.matches(Regex("[0-9][A-Za-z0-9._-]{0,79}")) && tag == "v$name" &&
            code > 0 && CommonReleaseValidation.validAsset(size, 64L * 1024 * 1024, sha256, signerSha256)
    }
    companion object {
        private val downloads = AtomicBoolean(false)
    }
    init {
        require(repository.matches(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")))
        require(apkName.matches(Regex("[A-Za-z0-9_.-]+\\.apk")) && manifestName.matches(Regex("[A-Za-z0-9_.-]+\\.json")))
    }
    private val root = "https://github.com/$repository/releases"
    private val main = Handler(Looper.getMainLooper())
    private var entry: Entry? = null
    private var checking = false
    private var interactive = false
    private var lastAttempt = -1L
    private var status = "正式发布通道 · 点击检查"
    private fun alive() = !activity.isFinishing && !activity.isDestroyed
    fun statusText() = status
    private fun installed(): PackageInfo = activity.packageManager.getPackageInfo(activity.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
    private fun hex(b: ByteArray) = CommonUpdateTransport.hex(b)
    private fun signers(info: PackageInfo) = info.signingInfo?.apkContentsSigners?.map { hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray())) }?.toSet().orEmpty()
    private fun dialog(title: String, message: String) {
        if (alive()) AlertDialog.Builder(theme().dialogContext()).setTitle(title).setMessage(message)
            .setPositiveButton("关闭", null).showStyled(theme())
    }
    fun checkAutomatic() { if (lastAttempt < 0 || SystemClock.elapsedRealtime() - lastAttempt >= 6 * 60 * 60 * 1000L) check(false) }
    fun checkInteractive() { check(true) }
    private fun check(user: Boolean) {
        if (!alive()) return
        if (user) interactive = true
        if (checking) return
        checking = true; lastAttempt = SystemClock.elapsedRealtime(); status = "正在检查公开发布版本…"; changed()
        Thread({
            val result = runCatching {
                val c = connection("$root/latest/download/$manifestName")
                try {
                    if (c.responseCode == 404) throw IOException("暂无可校验的正式更新清单")
                    if (c.responseCode != 200) throw IOException("检查失败 · HTTP " + c.responseCode)
                    val output = java.io.ByteArrayOutputStream()
                    c.inputStream.use { input ->
                        val buf = ByteArray(4096)
                        while (true) { val n = input.read(buf); if (n < 0) break; if (output.size() + n > 32768) throw IOException("更新清单过大"); output.write(buf, 0, n) }
                    }
                    val o = JSONObject(output.toString("UTF-8"))
                    val e = Entry(o.getString("versionName"), o.getLong("versionCode"), o.getString("tag"), o.getLong("size"),
                        o.getString("sha256"), o.getString("signerSha256"), o.getString("packageName"), o.getString("channel"), o.optString("notes"))
                    if (!e.valid(activity.packageName)) throw IOException("正式更新清单无效")
                    e
                } finally { c.disconnect() }
            }
            main.post {
                checking = false
                val show = interactive; interactive = false
                if (!alive()) return@post
                entry = result.getOrNull()
                val e = entry
                val code = runCatching { installed().longVersionCode }.getOrDefault(Long.MAX_VALUE)
                status = if (e == null) result.exceptionOrNull()?.message?.take(120) ?: "检查失败" else if (e.code > code) "发现新版本 · " + e.name else "已是最新或更高版本 · " + e.name
                changed()
                if (show) { if (e != null && e.code > code) showRelease(e) else AlertDialog.Builder(theme().dialogContext())
                    .setTitle("检查更新").setMessage(status).setPositiveButton("关闭", null)
                    .setNeutralButton("发布页面") { _, _ -> open(root) }.showStyled(theme()) }
            }
        }, "module-update-check").start()
    }
    private fun open(url: String) { runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.onFailure { dialog("无法打开链接", "请手动打开发布页面") } }
    private fun showRelease(e: Entry) {
        if (!alive()) return
        val same = runCatching { signers(installed()) == setOf(e.signerSha256) }.getOrDefault(false)
        val message = "最新版本：" + e.name + "\n大小：%.1f MB".format(e.size / 1048576.0) +
            (if (same) "" else "\n\n安装签名不同，不能覆盖安装；请先备份配置。") + "\n\n" + e.notes.take(12000)
        val builder = AlertDialog.Builder(theme().dialogContext()).setTitle("发现新版本").setMessage(message)
            .setNegativeButton("取消", null).setNeutralButton("完整更新日志") { _, _ -> open("$root/tag/" + e.tag) }
        if (same) builder.setPositiveButton("下载并安装") { _, _ -> download(e) }
        builder.showStyled(theme())
    }
    private fun connection(initial: String): HttpURLConnection =
        CommonUpdateTransport.connection(initial, "YCommon-module-updater", CommonReleaseValidation::githubHost)
    private fun verify(file: File, e: Entry) {
        CommonUpdateTransport.verifyDigest(file, e.size, e.sha256)
        CommonReleaseValidation.verifyArchive(activity, file, e.name, e.code, e.signerSha256)
    }
    private fun download(e: Entry) {
        if (!alive()) return
        if (!activity.packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(theme().dialogContext()).setTitle("允许安装更新").setMessage("请允许模块安装未知来源应用，返回后重新点击下载。")
                .setNegativeButton("取消", null).setPositiveButton("去设置") { _, _ -> runCatching { activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + activity.packageName))) }.onFailure { dialog("无法打开设置", "请手动授权安装") } }
                .showStyled(theme()); return
        }
        if (!downloads.compareAndSet(false, true)) return
        val cancelled = AtomicBoolean(false)
        val progress = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        val d = AlertDialog.Builder(theme().dialogContext()).setTitle("下载更新").setMessage("下载后校验 APK 完整性及签名").setView(progress)
            .setCancelable(false).setNegativeButton("取消") { _, _ -> cancelled.set(true) }.create()
        d.show(); UiDialogs.style(d, theme())
        Thread({
            var tmp: File? = null
            val result = runCatching {
                val dir = File(activity.cacheDir, "module-update")
                if (!dir.isDirectory && !dir.mkdirs()) throw IOException("无法创建更新缓存")
                val file = File(dir, apkName)
                val current = installed()
                if (e.code <= current.longVersionCode || signers(current) != setOf(e.signerSha256)) throw IOException("更新资格已变化")
                if (file.exists() && runCatching { verify(file, e) }.isFailure && !file.delete()) throw IOException("无法清除旧缓存")
                if (!file.exists()) {
                    val part = File.createTempFile("update-", ".apk", dir); tmp = part
                    val c = connection("$root/download/" + e.tag + "/" + apkName)
                    try {
                        if (c.responseCode != 200) throw IOException("下载失败 · HTTP " + c.responseCode)
                        c.inputStream.use { input -> part.outputStream().use { out ->
                            CommonUpdateTransport.copyExact(input, out, e.size, { cancelled.get() }) { percent ->
                                main.post { if (alive() && d.isShowing) progress.progress = percent }
                            }
                        } }
                        if (cancelled.get()) throw IOException("下载取消")
                        verify(part, e); if (!part.renameTo(file)) throw IOException("无法保存更新")
                    } finally { c.disconnect() }
                }
                verify(file, e); file
            }
            tmp?.delete()
            main.post {
                downloads.set(false)
                if (!alive()) return@post
                d.dismiss(); if (cancelled.get()) return@post
                result.fold({ file -> runCatching {
                    val uri = FileProvider.getUriForFile(activity, activity.packageName + ".update_files", file)
                    activity.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }.onFailure { dialog("安装失败", "无法打开系统安装器") } }, { error -> dialog("更新失败", error.message ?: "下载或校验失败") })
            }
        }, "module-update-download").start()
    }
}
