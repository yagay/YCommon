package com.yagay.common.services.device

import android.graphics.drawable.Drawable

data class CpuCoreInfo(
    val core: Int,
    val minKHz: Long? = null,
    val currentKHz: Long? = null,
    val maxKHz: Long? = null,
)

data class SystemSnapshot(
    val cpuPercent: Float? = null,
    val ramUsedBytes: Long = 0,
    val ramTotalBytes: Long = 0,
    val ramAvailableBytes: Long = 0,
    val cachedBytes: Long = 0,
    val buffersBytes: Long = 0,
    val swapUsedBytes: Long = 0,
    val swapTotalBytes: Long = 0,
    val load1: Float = 0f,
    val uptimeMillis: Long = 0L,
    val soc: String = "",
    val architecture: String = "",
    val abi: String = "",
    val cpuCoreCount: Int = 0,
    val governor: String = "",
    val cpuTemperatureC: Float? = null,
    val cpuCores: List<CpuCoreInfo> = emptyList(),
    val timestampMs: Long = 0L,
)

data class GpuSnapshot(
    val vendor: String? = null,
    val renderer: String? = null,
    val openGlVersion: String? = null,
    val glslVersion: String? = null,
    val vulkanSupported: Boolean = false,
    val vulkanApiVersion: String? = null,
    val usagePercent: Float? = null,
    val currentHz: Long? = null,
    val minHz: Long? = null,
    val maxHz: Long? = null,
)

data class NetworkEntry(
    val uid: Int,
    val label: String,
    val packageNames: List<String> = emptyList(),
    val icon: Drawable? = null,
    val system: Boolean = false,
    val rxBytesPerSecond: Long = 0,
    val txBytesPerSecond: Long = 0,
) {
    val totalBytesPerSecond: Long get() = rxBytesPerSecond + txBytesPerSecond
}

data class NetworkSnapshot(
    val entries: List<NetworkEntry> = emptyList(),
    val totalRxBytesPerSecond: Long = 0,
    val totalTxBytesPerSecond: Long = 0,
    val backend: String = "Not sampled",
    val uidCountersAvailable: Boolean = false,
    val observedUids: Set<Int> = emptySet(),
    val timestampMs: Long = 0L,
)

