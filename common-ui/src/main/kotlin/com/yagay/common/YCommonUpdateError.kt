package com.yagay.common

/** Stable machine-readable update failure codes shared by transport, validation and Compose UI. */
object YCommonUpdateError {
    const val INVALID_MANIFEST = "invalid_manifest"
    const val SIGNATURE_MISMATCH = "signature_mismatch"
    const val INSTALL_FAILED = "install_failed"
    const val NOT_DOWNLOADED = "not_downloaded"
    const val SETTINGS_FAILED = "settings_failed"
    const val RELEASE_PAGE_FAILED = "release_page_failed"
    const val DOWNLOAD_FAILED = "download_failed"
    const val CHECK_FAILED = "check_failed"
    const val VERIFY_FAILED = "verify_failed"
    const val ELIGIBILITY_CHANGED = "eligibility_changed"
    const val CANCELLED = "cancelled"
    const val CACHE_UNAVAILABLE = "cache_unavailable"
    const val CACHE_CLEAR_FAILED = "cache_clear_failed"
    const val SAVE_FAILED = "save_failed"
    const val MANIFEST_TOO_LARGE = "manifest_too_large"
    const val HTTP_ERROR = "http_error"
    const val DISALLOWED_SOURCE = "disallowed_source"
    const val INVALID_REDIRECT = "invalid_redirect"
    const val TOO_MANY_REDIRECTS = "too_many_redirects"
    const val SIZE_MISMATCH = "size_mismatch"
    const val DIGEST_MISMATCH = "digest_mismatch"
    const val INVALID_RELEASE_INFO = "invalid_release_info"
    const val UNRECOGNIZED_APK = "unrecognized_apk"
    const val APK_METADATA_MISMATCH = "apk_metadata_mismatch"
    const val APK_SIGNATURE_MISMATCH = "apk_signature_mismatch"

    private val known = setOf(
        INVALID_MANIFEST, SIGNATURE_MISMATCH, INSTALL_FAILED, NOT_DOWNLOADED, SETTINGS_FAILED,
        RELEASE_PAGE_FAILED, DOWNLOAD_FAILED, CHECK_FAILED, VERIFY_FAILED, ELIGIBILITY_CHANGED,
        CANCELLED, CACHE_UNAVAILABLE, CACHE_CLEAR_FAILED, SAVE_FAILED, MANIFEST_TOO_LARGE,
        HTTP_ERROR, DISALLOWED_SOURCE, INVALID_REDIRECT, TOO_MANY_REDIRECTS, SIZE_MISMATCH,
        DIGEST_MISMATCH, INVALID_RELEASE_INFO, UNRECOGNIZED_APK, APK_METADATA_MISMATCH,
        APK_SIGNATURE_MISMATCH
    )

    /** Keep only known ASCII codes; raw platform exception text never reaches the UI. */
    @JvmStatic
    fun normalize(message: String?, fallback: String): String {
        val value = message?.trim().orEmpty()
        return if (value in known) value else fallback
    }

    @JvmStatic
    fun isKnown(code: String): Boolean = code in known
}
