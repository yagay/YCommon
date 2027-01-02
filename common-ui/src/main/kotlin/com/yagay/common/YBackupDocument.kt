package com.yagay.common

import org.json.JSONObject
import java.security.MessageDigest
import kotlin.math.floor

/** Bounded, allowlisted JSON backup envelope for portable settings and small user data. */
class YBackupException(message: String) : IllegalArgumentException(message)

data class YBackupDocument(
    val format: String,
    val ownerId: String,
    val schema: Int,
    val version: Int,
    val exportedAt: Long,
    val payload: Map<String, Any>,
    val checksum: String? = null
)

data class YBackupPreview(val added: Int, val changed: Int, val unchanged: Int, val removed: Int) {
    val changedCount: Int get() = added + changed + removed
}

object YBackupCodec {
    const val DEFAULT_MAX_CHARS = 2_000_000
    private const val MAX_KEYS = 4096
    private const val MAX_STRING_CHARS = 65_536
    private val FORMAT = Regex("[A-Za-z0-9_.:-]{1,100}")
    private val OWNER = Regex("[A-Za-z0-9_.:-]{1,100}")
    private val KEY = Regex("[A-Za-z0-9_.-]{1,100}")

    @JvmStatic
    @JvmOverloads
    fun encode(document: YBackupDocument, maxChars: Int = DEFAULT_MAX_CHARS): String {
        if (maxChars < 256) throw YBackupException("invalid backup limit")
        validateDocument(document)
        val payload = JSONObject()
        for ((key, value) in document.payload.toSortedMap()) {
            validateValue(key, value)
            payload.put(key, value)
        }
        val checksum = checksum(payload)
        val root = JSONObject()
            .put("format", document.format)
            .put("ownerId", document.ownerId)
            .put("schema", document.schema)
            .put("version", document.version)
            .put("exportedAt", document.exportedAt)
            .put("payload", payload)
            .put("checksum", checksum)
        val encoded = root.toString()
        if (encoded.length > maxChars) throw YBackupException("backup too large")
        return encoded
    }

    @JvmStatic
    @JvmOverloads
    fun decode(
        json: String,
        expectedFormat: String,
        expectedOwnerId: String,
        supportedVersions: IntRange = 1..1,
        maxChars: Int = DEFAULT_MAX_CHARS,
        schema: CommonSettingSchema? = null,
        migrate: ((Int, Map<String, Any>) -> Map<String, Any>)? = null,
        expectedSchemaVersion: Int? = null
    ): YBackupDocument {
        if (maxChars < 256) throw YBackupException("invalid backup limit")
        if (json.length > maxChars) throw YBackupException("backup too large")
        if (json.isBlank()) throw YBackupException("backup is empty")
        val root = try {
            JSONObject(json)
        } catch (error: Exception) {
            throw YBackupException("invalid backup JSON")
        }
        val format = root.optString("format", "")
        val ownerId = root.optString("ownerId", "")
        val schemaVersion = root.optInt("schema", 0)
        val version = root.optInt("version", 0)
        val exportedAt = root.optLong("exportedAt", -1L)
        if (format != expectedFormat) throw YBackupException("unsupported backup format")
        if (ownerId != expectedOwnerId) throw YBackupException("backup belongs to another owner")
        if (schemaVersion < 1) throw YBackupException("unsupported backup schema")
        if (expectedSchemaVersion != null && schemaVersion != expectedSchemaVersion)
            throw YBackupException("unsupported backup schema version")
        if (version !in supportedVersions) throw YBackupException("unsupported backup version")
        if (exportedAt < 0L) throw YBackupException("invalid export time")
        val payloadObject = root.optJSONObject("payload") ?: throw YBackupException("missing backup payload")
        val rawPayload = readPayload(payloadObject)
        val storedChecksum = root.optString("checksum", "")
        if (storedChecksum.isEmpty()) throw YBackupException("missing backup checksum")
        if (!storedChecksum.equals(checksum(payloadObject), ignoreCase = true))
            throw YBackupException("backup checksum mismatch")
        val migrated = migrate?.invoke(version, rawPayload) ?: rawPayload
        val typed = if (schema == null) validateGeneric(migrated) else coerceToSchema(migrated, schema)
        return YBackupDocument(format, ownerId, schemaVersion, version, exportedAt, typed, storedChecksum)
    }

    @JvmStatic
    fun preview(current: Map<String, Any>, incoming: Map<String, Any>): YBackupPreview {
        var added = 0
        var changed = 0
        var unchanged = 0
        for ((key, value) in incoming) {
            if (!current.containsKey(key)) added++
            else if (current[key] == value) unchanged++
            else changed++
        }
        val removed = current.keys.count { it !in incoming }
        return YBackupPreview(added, changed, unchanged, removed)
    }

    private fun validateDocument(document: YBackupDocument) {
        if (!FORMAT.matches(document.format)) throw YBackupException("invalid backup format")
        if (!OWNER.matches(document.ownerId)) throw YBackupException("invalid backup owner")
        if (document.schema < 1) throw YBackupException("invalid backup schema")
        if (document.version < 1) throw YBackupException("invalid backup version")
        if (document.exportedAt < 0L) throw YBackupException("invalid export time")
        if (document.payload.size > MAX_KEYS) throw YBackupException("backup payload too large")
        var estimated = 256
        for ((key, value) in document.payload) {
            validateValue(key, value)
            estimated += key.length + 16 + when (value) {
                is String -> value.length
                else -> 32
            }
            if (estimated > DEFAULT_MAX_CHARS) throw YBackupException("backup too large")
        }
    }

    private fun validateValue(key: String, value: Any) {
        if (!KEY.matches(key)) throw YBackupException("invalid backup key")
        when (value) {
            is Boolean, is Int, is Long -> Unit
            is String -> if (value.length > MAX_STRING_CHARS) throw YBackupException("backup value too large")
            is Float -> if (!value.isFinite()) throw YBackupException("invalid backup value")
            is Double -> if (!value.isFinite()) throw YBackupException("invalid backup value")
            else -> throw YBackupException("unsupported backup value")
        }
    }

    private fun readPayload(payload: JSONObject): Map<String, Any> {
        if (payload.length() > MAX_KEYS) throw YBackupException("backup payload too large")
        val out = linkedMapOf<String, Any>()
        val keys = payload.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (!KEY.matches(key)) throw YBackupException("invalid backup key")
            when (val value = payload.opt(key)) {
                is Boolean -> out[key] = value
                is String -> {
                    if (value.length > MAX_STRING_CHARS) throw YBackupException("backup value too large")
                    out[key] = value
                }
                is Number -> {
                    val number = when (value) {
                        is Int, is Long -> value
                        is Float -> value.takeIf { it.isFinite() } ?: throw YBackupException("invalid backup value")
                        is Double -> value.takeIf { it.isFinite() } ?: throw YBackupException("invalid backup value")
                        else -> value.toDouble().takeIf { it.isFinite() } ?: throw YBackupException("invalid backup value")
                    }
                    out[key] = number
                }
                else -> throw YBackupException("unsupported backup value")
            }
        }
        return out
    }

    private fun validateGeneric(input: Map<String, Any>): Map<String, Any> {
        if (input.size > MAX_KEYS) throw YBackupException("backup payload too large")
        val out = linkedMapOf<String, Any>()
        for ((key, value) in input) {
            validateValue(key, value)
            out[key] = value
        }
        return out
    }

    private fun coerceToSchema(input: Map<String, Any>, schema: CommonSettingSchema): Map<String, Any> {
        val defaults = schema.defaults()
        val out = linkedMapOf<String, Any>()
        for ((key, raw) in input) {
            if (!schema.known(key)) continue
            val expected = defaults[key] ?: continue
            val value = coerce(raw, expected) ?: throw YBackupException("invalid setting type: $key")
            val valid = try {
                schema.validate(mapOf(key to value))[key]
            } catch (error: RuntimeException) {
                throw YBackupException("invalid setting: $key")
            } ?: throw YBackupException("invalid setting: $key")
            out[key] = valid
        }
        return out
    }

    private fun coerce(raw: Any?, expected: Any): Any? = when (expected) {
        is Boolean -> raw as? Boolean
        is Int -> when (raw) {
            is Int -> raw
            is Long -> if (raw in Int.MIN_VALUE..Int.MAX_VALUE) raw.toInt() else null
            is Number -> {
                val d = raw.toDouble()
                if (d.isFinite() && d == floor(d) && d >= Int.MIN_VALUE && d <= Int.MAX_VALUE) d.toInt() else null
            }
            else -> null
        }
        is Long -> when (raw) {
            is Long -> raw
            is Int -> raw.toLong()
            is Number -> {
                val d = raw.toDouble()
                if (d.isFinite() && d == floor(d) && d >= -9.223372036854776E18 && d <= 9.223372036854776E18) raw.toLong() else null
            }
            else -> null
        }
        is Float -> (raw as? Number)?.toFloat()?.takeIf { it.isFinite() }
        is String -> raw as? String
        else -> null
    }

    private fun numberText(value: Number): String {
        if (value is Double || value is Float) {
            val d = value.toDouble()
            if (d.isFinite() && d == floor(d) && d >= -9.223372036854776E18 && d <= 9.223372036854776E18) {
                return d.toLong().toString()
            }
        }
        return value.toString()
    }

    private fun checksum(payload: JSONObject): String {
        val canonical = StringBuilder()
        val keys = payload.keys().asSequence().toList().sorted()
        for (key in keys) {
            canonical.append(key).append('\u0000')
            when (val value = payload.opt(key)) {
                is Boolean -> canonical.append("b:").append(value)
                is Number -> canonical.append("n:").append(numberText(value))
                is String -> canonical.append("s:").append(JSONObject.quote(value))
                else -> throw YBackupException("unsupported backup value")
            }
            canonical.append('\n')
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(canonical.toString().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
