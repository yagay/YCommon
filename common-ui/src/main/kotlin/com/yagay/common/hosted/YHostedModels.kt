package com.yagay.common.hosted

import java.util.Locale
import java.util.function.Consumer

/** Compact metric shown by Compose `YHostedMetricGrid`. */
data class YHostedMetric @JvmOverloads constructor(
    val label: String,
    val value: String,
    val caption: String = "",
    val tone: YHostedTone = YHostedTone.NEUTRAL
)

/** A label/value pair used by summary cards and detail sheets. */
data class YHostedKeyValue @JvmOverloads constructor(
    val label: String,
    val value: String,
    val tone: YHostedTone = YHostedTone.NEUTRAL
)

/** Toolbar action for a Compose `YHostedScaffold` or hosted page. */
data class YHostedAction @JvmOverloads constructor(
    val label: String,
    val icon: String? = null,
    val tone: YHostedTone = YHostedTone.ACCENT,
    val enabled: Boolean = true,
    val onClick: Runnable
)

/**
 * Row model for Compose `YHostedRichList`. Use [of] to build rows in Java or Kotlin without
 * remembering every optional field.
 */
class YHostedListItem @JvmOverloads constructor(
    val title: String,
    val summary: String = "",
    val value: String = "",
    val badge: String = "",
    val badgeTone: YHostedTone = YHostedTone.NEUTRAL,
    val icon: String? = null,
    val showChevron: Boolean = false,
    val enabled: Boolean = true
) {
    class Builder(private val title: String) {
        private var summary: String = ""
        private var value: String = ""
        private var badge: String = ""
        private var badgeTone: YHostedTone = YHostedTone.NEUTRAL
        private var icon: String? = null
        private var showChevron: Boolean = false
        private var enabled: Boolean = true

        fun summary(value: String): Builder = apply { summary = value }
        fun value(value: String): Builder = apply { this.value = value }
        fun badge(value: String, tone: YHostedTone = YHostedTone.NEUTRAL): Builder = apply {
            badge = value
            badgeTone = tone
        }
        fun icon(value: String?): Builder = apply { icon = value }
        fun chevron(show: Boolean = true): Builder = apply { showChevron = show }
        fun enabled(value: Boolean): Builder = apply { enabled = value }
        fun build(): YHostedListItem = YHostedListItem(title, summary, value, badge, badgeTone, icon, showChevron, enabled)
    }

    companion object {
        @JvmStatic fun of(title: String): Builder = Builder(title)
    }
}

/** Field definition for [YHostedFormDialog] in common-compose. */
data class YHostedFormField @JvmOverloads constructor(
    val key: String,
    val label: String,
    val initial: String = "",
    val hint: String = "",
    val multiline: Boolean = false,
    val numeric: Boolean = false,
    val secret: Boolean = false
)

/** Option model for searchable multi-pickers in common-compose. */
data class YHostedPickerOption @JvmOverloads constructor(
    val id: String,
    val label: String,
    val summary: String = "",
    val group: String = "",
    val locked: Boolean = false,
    val history: Boolean = false
)

/** Small formatting helpers shared by hosted data views. */
object YHostedFormat {
    @JvmStatic fun humanBytes(bytes: Long): String {
        val value = bytes.coerceAtLeast(0L).toDouble()
        val units = arrayOf("B", "KiB", "MiB", "GiB", "TiB")
        var index = 0
        var current = value
        while (current >= 1024.0 && index < units.size - 1) {
            current /= 1024.0
            index++
        }
        return if (index == 0) "${current.toLong()} ${units[index]}"
        else String.format(Locale.US, "%.1f %s", current, units[index])
    }

    @JvmStatic fun humanDate(millis: Long): String =
        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(millis))

    @JvmStatic fun humanDuration(millis: Long): String {
        var seconds = (millis.coerceAtLeast(0L) / 1000L)
        val days = seconds / 86400L
        seconds %= 86400L
        val hours = seconds / 3600L
        seconds %= 3600L
        val minutes = seconds / 60L
        seconds %= 60L
        return when {
            days > 0 -> String.format(Locale.US, "%dd %02d:%02d:%02d", days, hours, minutes, seconds)
            hours > 0 -> String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            else -> String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    @JvmStatic fun percent(value: Float, digits: Int = 1): String =
        String.format(Locale.US, "%.${digits.coerceIn(0, 3)}f%%", value)

    /** Offset / hex / ASCII dump bounded to [maxBytes]. */
    @JvmStatic fun hexDump(bytes: ByteArray, maxBytes: Int = 4096): String {
        val limit = minOf(bytes.size, maxBytes.coerceAtLeast(0))
        val out = StringBuilder()
        var offset = 0
        while (offset < limit) {
            out.append(String.format(Locale.US, "%08X  ", offset))
            val ascii = StringBuilder()
            for (i in 0 until 16) {
                if (offset + i < limit) {
                    val value = bytes[offset + i].toInt() and 0xff
                    out.append(String.format(Locale.US, "%02X ", value))
                    ascii.append(if (value in 32..126) value.toChar() else '.')
                } else out.append("   ")
                if (i == 7) out.append(' ')
            }
            out.append(" |").append(ascii).append("|\n")
            offset += 16
        }
        if (bytes.size > limit) out.append("… ${bytes.size - limit} bytes omitted")
        return out.toString().trimEnd()
    }
}
