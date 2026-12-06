package com.yagay.common

/** Release-manifest fields independent of repository and application-specific versioning. */
object CommonReleaseValidation {
    private val digest=Regex("[a-f0-9]{64}")
    @JvmStatic fun validAsset(size:Long,limit:Long,sha256:String,signerSha256:String)=
        size in 1..limit && digest.matches(sha256) && digest.matches(signerSha256)
    @JvmStatic fun githubHost(host:String)=host in setOf("github.com","release-assets.githubusercontent.com",
        "objects.githubusercontent.com","github-releases.githubusercontent.com")
}
