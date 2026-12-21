package com.yagay.common

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Release-manifest fields independent of repository and application-specific versioning. */
object CommonReleaseValidation {
    private val digest=Regex("[a-f0-9]{64}")
    @JvmStatic fun validAsset(size:Long,limit:Long,sha256:String,signerSha256:String)=
        size in 1..limit && digest.matches(sha256) && digest.matches(signerSha256)
    @JvmStatic fun githubHost(host:String)=host in setOf("github.com","release-assets.githubusercontent.com",
        "objects.githubusercontent.com","github-releases.githubusercontent.com")

    private fun signers(info:PackageInfo):Set<String> =
        info.signingInfo?.apkContentsSigners?.map { certificate ->
            CommonUpdateTransport.hex(MessageDigest.getInstance("SHA-256").digest(certificate.toByteArray()))
        }?.toSet().orEmpty()

    /** Validate an already digest-checked APK against this installed module and the manifest.
     * Consumers retain their own version/channel rules. No silent installation. */
    @JvmStatic fun verifyArchive(context:Context,file:File,versionName:String,versionCode:Long,signerSha256:String) {
        if(!digest.matches(signerSha256)||versionName.isBlank()||versionCode<=0)throw IOException("发布信息无效")
        val pm=context.packageManager
        val installed=pm.getPackageInfo(context.packageName,PackageManager.GET_SIGNING_CERTIFICATES)
        val archive=pm.getPackageArchiveInfo(file.path,PackageManager.GET_SIGNING_CERTIFICATES)
            ?: throw IOException("无法识别 APK")
        if(archive.packageName!=context.packageName||archive.versionName!=versionName||
            archive.longVersionCode!=versionCode||versionCode<=installed.longVersionCode)
            throw IOException("APK 包名或版本不匹配")
        val signatures=signers(archive)
        if(signatures!=setOf(signerSha256)||signatures!=signers(installed))
            throw IOException("APK 签名与已安装版本不一致")
    }
}
