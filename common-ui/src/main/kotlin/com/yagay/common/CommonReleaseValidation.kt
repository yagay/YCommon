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
    private val repositoryPattern=Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")
    private val assetPattern=Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,79}\\.[a-z]+")

    @JvmStatic fun validAsset(size:Long,limit:Long,sha256:String,signerSha256:String)=
        size in 1..limit && digest.matches(sha256) && digest.matches(signerSha256)

    /** GitHub owner/repository validation shared by updater configuration and tests. */
    @JvmStatic fun validRepository(repository:String):Boolean =
        repository.matches(repositoryPattern) && repository.split('/').none{it=="."||it==".."}

    /** Pinned release asset name: one basename, no path separators or double-dot segments. */
    @JvmStatic fun validAssetName(name:String,extension:String):Boolean =
        extension.isNotEmpty() && name.matches(assetPattern) && name.endsWith(".$extension") && !name.contains("..")

    @JvmStatic fun githubHost(host:String)=host in setOf("github.com","release-assets.githubusercontent.com",
        "objects.githubusercontent.com","github-releases.githubusercontent.com")

    private fun signers(info:PackageInfo):Set<String> =
        info.signingInfo?.apkContentsSigners?.map { certificate ->
            CommonUpdateTransport.hex(MessageDigest.getInstance("SHA-256").digest(certificate.toByteArray()))
        }?.toSet().orEmpty()

    /** Validate an already digest-checked APK against this installed module and the manifest.
     * Consumers retain their own version/channel rules. No silent installation. */
    @JvmStatic fun verifyArchive(context:Context,file:File,versionName:String,versionCode:Long,signerSha256:String) {
        if(!digest.matches(signerSha256)||versionName.isBlank()||versionCode<=0)throw IOException(YCommonUpdateError.INVALID_RELEASE_INFO)
        val pm=context.packageManager
        val installed=pm.getPackageInfo(context.packageName,PackageManager.GET_SIGNING_CERTIFICATES)
        val archive=pm.getPackageArchiveInfo(file.path,PackageManager.GET_SIGNING_CERTIFICATES)
            ?: throw IOException(YCommonUpdateError.UNRECOGNIZED_APK)
        if(archive.packageName!=context.packageName||archive.versionName!=versionName||
            archive.longVersionCode!=versionCode||versionCode<=installed.longVersionCode)
            throw IOException(YCommonUpdateError.APK_METADATA_MISMATCH)
        val signatures=signers(archive)
        if(signatures!=setOf(signerSha256)||signatures!=signers(installed))
            throw IOException(YCommonUpdateError.APK_SIGNATURE_MISMATCH)
    }
}
