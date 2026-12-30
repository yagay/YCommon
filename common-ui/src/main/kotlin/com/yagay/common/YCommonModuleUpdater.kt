package com.yagay.common

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Compose-era module updater: public GitHub release manifest, pinned asset names, digest and
 * installed-signer verification, bounded transport, cache download and system installer hand-off.
 * All dialogs/UI remain in common-compose; this class owns no Views and runs network/file work off
 * the calling thread. The host manifest must expose the `${applicationId}.update_files`
 * FileProvider with `cache-path` covering `module-update/`.
 */
class YCommonModuleUpdater @JvmOverloads constructor(
    context: Context,
    repository: String,
    private val apkName: String,
    private val manifestName: String,
    listener: Listener? = null
) {
    @Volatile private var listener: Listener? = listener

    fun setListener(value: Listener?) {
        listener = value
    }

    fun interface Listener {
        fun onStateChanged(state: State)
    }

    enum class Phase {
        IDLE, CHECKING, UP_TO_DATE, AVAILABLE, NO_MANIFEST, ERROR,
        DOWNLOADING, READY, PERMISSION_REQUIRED
    }

    data class Entry(
        val name: String,
        val code: Long,
        val tag: String,
        val size: Long,
        val sha256: String,
        val signerSha256: String,
        val packageName: String,
        val channel: String,
        val notes: String
    ) {
        fun valid(expectedPackage: String): Boolean =
            packageName == expectedPackage && channel == "release" &&
                name.matches(Regex("[0-9][A-Za-z0-9._-]{0,79}")) && tag == "v$name" &&
                code > 0 && CommonReleaseValidation.validAsset(size, MAX_BYTES, sha256, signerSha256)

        companion object {
            const val MAX_BYTES = 64L * 1024 * 1024

            @JvmStatic
            fun parse(json: String, expectedPackage: String): Entry {
                val obj = runCatching { JSONObject(json) }.getOrElse { throw IllegalArgumentException(YCommonUpdateError.INVALID_MANIFEST) }
                val entry = runCatching {
                    Entry(
                        name = obj.getString("versionName"),
                        code = obj.getLong("versionCode"),
                        tag = obj.getString("tag"),
                        size = obj.getLong("size"),
                        sha256 = obj.getString("sha256"),
                        signerSha256 = obj.getString("signerSha256"),
                        packageName = obj.getString("packageName"),
                        channel = obj.getString("channel"),
                        notes = obj.optString("notes")
                    )
                }.getOrElse { throw IllegalArgumentException(YCommonUpdateError.INVALID_MANIFEST) }
                if (!entry.valid(expectedPackage)) throw IllegalArgumentException(YCommonUpdateError.INVALID_MANIFEST)
                return entry
            }
        }
    }

    data class State(
        val phase: Phase = Phase.IDLE,
        val entry: Entry? = null,
        val installedVersionCode: Long = 0L,
        val signatureMatches: Boolean = true,
        val progress: Int = -1,
        val error: String = "",
        val httpStatus: Int = 0,
        val apkPath: String = "",
        val actionError: String = ""
    ) {
        val updateAvailable: Boolean get() = phase == Phase.AVAILABLE || phase == Phase.DOWNLOADING || phase == Phase.READY || phase == Phase.PERMISSION_REQUIRED

        /** Record a non-fatal action failure without discarding the current phase/entry. */
        fun withActionError(code: String): State = copy(actionError = code)
    }

    private class HttpStatusException(val status: Int) : IOException("HTTP $status")
    private class ManifestMissing : IOException("no_manifest")

    private val appContext = context.applicationContext
    private val root = "https://github.com/$repository/releases"
    private val main = Handler(Looper.getMainLooper())
    private val checking = AtomicBoolean(false)
    private val cancelled = AtomicBoolean(false)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile private var state = State()

    init {
        require(CommonReleaseValidation.validRepository(repository)) { "repository" }
        require(CommonReleaseValidation.validAssetName(apkName, "apk")) { "apkName" }
        require(CommonReleaseValidation.validAssetName(manifestName, "json")) { "manifestName" }
    }

    fun currentState(): State = state

    fun installedVersionCode(): Long = runCatching {
        installedPackage().longVersionCode
    }.getOrDefault(Long.MAX_VALUE)

    fun hasInstallPermission(): Boolean = appContext.packageManager.canRequestPackageInstalls()

    /**
     * Automatic checks are rate-limited to at most once every six hours, persisted across process
     * restarts. Failed checks also consume the interval; use [checkInteractive] for an explicit retry.
     */
    fun checkAutomatic() {
        val last = prefs.getLong(KEY_LAST_AUTO_CHECK, -1L)
        if (autoCheckDue(last, System.currentTimeMillis())) check()
    }

    fun checkInteractive() = check()

    private fun check() {
        if (!checking.compareAndSet(false, true)) return
        prefs.edit().putLong(KEY_LAST_AUTO_CHECK, System.currentTimeMillis()).apply()
        publish(state.copy(phase = Phase.CHECKING, error = "", httpStatus = 0, progress = -1, actionError = ""))
        Thread({
            val result = runCatching {
                val connection = connection("$root/latest/download/$manifestName")
                try {
                    val status = connection.responseCode
                    if (status == 404) throw ManifestMissing()
                    if (status != 200) throw HttpStatusException(status)
                    val output = ByteArrayOutputStream()
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(4096)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (output.size() + read > MAX_MANIFEST_BYTES) throw IOException(YCommonUpdateError.MANIFEST_TOO_LARGE)
                            output.write(buffer, 0, read)
                        }
                    }
                    Entry.parse(output.toString("UTF-8"), appContext.packageName)
                } finally {
                    connection.disconnect()
                }
            }
            main.post {
                checking.set(false)
                val installed = installedVersionCode()
                val entry = result.getOrNull()
                val next = when {
                    entry != null -> {
                        val sameSigner = runCatching { signers(installedPackage()) == setOf(entry.signerSha256) }.getOrDefault(false)
                        State(
                            phase = if (entry.code > installed) Phase.AVAILABLE else Phase.UP_TO_DATE,
                            entry = entry,
                            installedVersionCode = installed,
                            signatureMatches = sameSigner
                        )
                    }
                    result.exceptionOrNull() is ManifestMissing -> State(
                        phase = Phase.NO_MANIFEST,
                        installedVersionCode = installed
                    )
                    result.exceptionOrNull() is HttpStatusException -> {
                        val status = (result.exceptionOrNull() as HttpStatusException).status
                        State(
                            phase = Phase.ERROR,
                            installedVersionCode = installed,
                            error = YCommonUpdateError.HTTP_ERROR,
                            httpStatus = status
                        )
                    }
                    result.exceptionOrNull() is IllegalArgumentException -> State(
                        phase = Phase.ERROR,
                        installedVersionCode = installed,
                        error = YCommonUpdateError.INVALID_MANIFEST
                    )
                    else -> State(
                        phase = Phase.ERROR,
                        installedVersionCode = installed,
                        error = YCommonUpdateError.normalize(
                            result.exceptionOrNull()?.message,
                            YCommonUpdateError.CHECK_FAILED
                        )
                    )
                }
                publish(next)
            }
        }, "ycommon-update-check").start()
    }

    /** Download only after install permission and signer eligibility checks; verification happens off main. */
    fun download() {
        val entry = state.entry ?: return
        if (state.phase == Phase.DOWNLOADING || DOWNLOADS.get()) return
        if (!entry.valid(appContext.packageName)) {
            publish(state.copy(phase = Phase.ERROR, error = YCommonUpdateError.INVALID_MANIFEST, actionError = ""))
            return
        }
        if (!state.signatureMatches) {
            publish(state.copy(phase = Phase.ERROR, error = YCommonUpdateError.SIGNATURE_MISMATCH, actionError = ""))
            return
        }
        if (!hasInstallPermission()) {
            publish(state.copy(phase = Phase.PERMISSION_REQUIRED, error = "", actionError = ""))
            return
        }
        if (!DOWNLOADS.compareAndSet(false, true)) return
        cancelled.set(false)
        publish(state.copy(phase = Phase.DOWNLOADING, progress = 0, error = "", httpStatus = 0, apkPath = "", actionError = ""))
        Thread({
            var temp: File? = null
            val result = runCatching {
                val directory = File(appContext.cacheDir, "module-update")
                if (!directory.isDirectory && !directory.mkdirs()) throw IOException(YCommonUpdateError.CACHE_UNAVAILABLE)
                val target = File(directory, apkName)
                val installed = installedPackage()
                if (entry.code <= installed.longVersionCode || signers(installed) != setOf(entry.signerSha256)) {
                    throw IOException(YCommonUpdateError.ELIGIBILITY_CHANGED)
                }
                if (target.exists() && runCatching { verify(target, entry) }.isFailure && !target.delete()) {
                    throw IOException(YCommonUpdateError.CACHE_CLEAR_FAILED)
                }
                if (!target.exists()) {
                    val part = File.createTempFile("update-", ".apk", directory)
                    temp = part
                    val connection = connection("$root/download/${entry.tag}/$apkName")
                    try {
                        val status = connection.responseCode
                        if (status != 200) throw HttpStatusException(status)
                        connection.inputStream.use { input ->
                            part.outputStream().use { output ->
                                CommonUpdateTransport.copyExact(
                                    input, output, entry.size, { cancelled.get() },
                                    { percent -> main.post { if (!cancelled.get()) publish(state.copy(progress = percent)) } }
                                )
                            }
                        }
                        if (cancelled.get()) throw IOException(YCommonUpdateError.CANCELLED)
                        verify(part, entry)
                        if (!part.renameTo(target)) throw IOException(YCommonUpdateError.SAVE_FAILED)
                    } finally {
                        connection.disconnect()
                    }
                }
                verify(target, entry)
                target
            }
            temp?.delete()
            main.post {
                DOWNLOADS.set(false)
                if (cancelled.get()) {
                    cancelled.set(false)
                    publish(state.copy(phase = Phase.AVAILABLE, progress = -1, error = "", actionError = ""))
                    return@post
                }
                result.fold(
                    { file -> publish(state.copy(phase = Phase.READY, progress = 100, apkPath = file.absolutePath, error = "", actionError = "")) },
                    { error ->
                        val next = when (error) {
                            is HttpStatusException -> state.copy(
                                phase = Phase.ERROR,
                                progress = -1,
                                error = YCommonUpdateError.HTTP_ERROR,
                                httpStatus = error.status,
                                actionError = ""
                            )
                            else -> state.copy(
                                phase = Phase.ERROR,
                                progress = -1,
                                error = YCommonUpdateError.normalize(error.message, YCommonUpdateError.DOWNLOAD_FAILED),
                                actionError = ""
                            )
                        }
                        publish(next)
                    }
                )
            }
        }, "ycommon-update-download").start()
    }

    fun cancelDownload() {
        if (state.phase == Phase.DOWNLOADING) cancelled.set(true)
    }

    /** Launch the system installer for the verified cached APK. No silent installation. */
    fun installDownloaded() {
        val path = state.apkPath
        if (path.isBlank()) {
            publish(state.copy(phase = Phase.ERROR, error = YCommonUpdateError.NOT_DOWNLOADED, actionError = ""))
            return
        }
        if (!hasInstallPermission()) {
            publish(state.copy(phase = Phase.PERMISSION_REQUIRED, error = "", actionError = ""))
            return
        }
        val file = File(path)
        if (!file.isFile) {
            publish(state.copy(phase = Phase.ERROR, error = YCommonUpdateError.NOT_DOWNLOADED, actionError = ""))
            return
        }
        val launched = runCatching {
            val uri = FileProvider.getUriForFile(appContext, appContext.packageName + ".update_files", file)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
        }.isSuccess
        if (!launched) publish(state.withActionError(YCommonUpdateError.INSTALL_FAILED))
    }

    fun openInstallPermissionSettings() {
        val launched = runCatching {
            appContext.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${appContext.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (!launched) publish(state.withActionError(YCommonUpdateError.SETTINGS_FAILED))
    }

    fun openReleasePage() {
        val launched = runCatching {
            appContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(root)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!launched) publish(state.withActionError(YCommonUpdateError.RELEASE_PAGE_FAILED))
    }

    private fun connection(initial: String): HttpURLConnection =
        CommonUpdateTransport.connection(initial, "YCommon-module-updater", CommonReleaseValidation::githubHost)

    private fun installedPackage(): PackageInfo =
        appContext.packageManager.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNING_CERTIFICATES)

    private fun signers(info: PackageInfo): Set<String> =
        info.signingInfo?.apkContentsSigners?.map { signature ->
            CommonUpdateTransport.hex(MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()))
        }?.toSet().orEmpty()

    private fun verify(file: File, entry: Entry) {
        CommonUpdateTransport.verifyDigest(file, entry.size, entry.sha256)
        CommonReleaseValidation.verifyArchive(appContext, file, entry.name, entry.code, entry.signerSha256)
    }

    private fun publish(next: State) {
        state = next
        if (Looper.myLooper() == Looper.getMainLooper()) {
            listener?.onStateChanged(next)
        } else {
            main.post { listener?.onStateChanged(next) }
        }
    }

    companion object {
        const val MAX_MANIFEST_BYTES = 32768
        const val AUTO_CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000
        const val PREFS_NAME = "ycommon_module_updater"
        const val KEY_LAST_AUTO_CHECK = "last_auto_check"
        private val DOWNLOADS = AtomicBoolean(false)

        @JvmStatic
        fun autoCheckDue(lastAttemptWallMs: Long, nowWallMs: Long): Boolean =
            lastAttemptWallMs < 0 ||
                nowWallMs < lastAttemptWallMs ||
                nowWallMs - lastAttemptWallMs >= AUTO_CHECK_INTERVAL_MS
    }
}
