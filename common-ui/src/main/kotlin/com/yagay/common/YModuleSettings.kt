package com.yagay.common

import android.content.SharedPreferences

/** Typed persistence port for YModuleSettings. Unknown app state is never read or overwritten. */
interface YSettingsStorage {
    fun read(): Map<String, Any?>
    fun write(values: Map<String, Any>): Boolean
}

/** Default SharedPreferences adapter. Other stores can implement YSettingsStorage directly. */
class SharedPreferencesSettingsStorage(private val prefs: SharedPreferences) : YSettingsStorage {
    override fun read(): Map<String, Any?> = LinkedHashMap(prefs.all)

    override fun write(values: Map<String, Any>): Boolean =
        CommonSettingsStore.writeTyped(prefs, values)
}

/**
 * App-level settings binding for CommonSettingSchema + YSettingsCatalog + YCommonSettingsScreen.
 * Persistence stays in YSettingsStorage; save failures never mutate the in-memory snapshot.
 */
class YModuleSettings @JvmOverloads constructor(
    private val schema: CommonSettingSchema,
    private val storage: YSettingsStorage,
    private val ownerId: String = "app",
    private val backupFormat: String = "ycommon.settings-backup",
    private val backupVersion: Int = 1,
    private val schemaVersion: Int = 1,
    private val onChanged: ((Map<String, Any>) -> Unit)? = null
) {
    enum class SaveResult { SAVED, UNCHANGED, INVALID, WRITE_FAILED }

    private val stateLock = Any()
    private val current = LinkedHashMap<String, Any>(schema.defaults())

    @Volatile
    var revision: Long = 0L
        private set

    @Volatile
    var lastError: String? = null
        private set

    init {
        synchronized(stateLock) { reloadState() }
    }

    fun snapshot(): Map<String, Any> = synchronized(stateLock) { LinkedHashMap(current) }

    fun stringValues(): Map<String, String> = synchronized(stateLock) {
        current.mapValues { (_, value) -> value.toString() }
    }

    fun reload(): Map<String, Any> {
        val (snapshot, changed) = synchronized(stateLock) { reloadState() }
        if (changed != null) notifyChanged(changed)
        return snapshot
    }

    private fun reloadState(): Pair<Map<String, Any>, Map<String, Any>?> {
        val raw = try {
            storage.read()
        } catch (_: RuntimeException) {
            lastError = "settings read failed"
            return LinkedHashMap(current) to null
        }
        val next = LinkedHashMap(schema.defaults())
        for (key in next.keys.toList()) {
            val value = raw[key] ?: continue
            runCatching { schema.validate(mapOf(key to value))[key] }
                .getOrNull()
                ?.let { next[key] = it }
        }
        var changed: Map<String, Any>? = null
        if (next != current) {
            current.clear()
            current.putAll(next)
            revision++
            changed = LinkedHashMap(current)
        }
        lastError = null
        return LinkedHashMap(current) to changed
    }

    fun set(key: String, value: Any): SaveResult = apply(mapOf(key to value))

    fun setString(key: String, raw: String): SaveResult {
        val defaults = schema.defaults()
        val expected = defaults[key] ?: return invalid("unknown setting: $key")
        val parsed: Any = when (expected) {
            is Boolean -> when (raw) {
                "true", "1" -> true
                "false", "0" -> false
                else -> return invalid("invalid boolean: $key")
            }
            is Int -> raw.toIntOrNull() ?: return invalid("invalid integer: $key")
            is Long -> raw.toLongOrNull() ?: return invalid("invalid long: $key")
            is Float -> raw.toFloatOrNull()?.takeIf { it.isFinite() }
                ?: return invalid("invalid float: $key")
            is String -> raw
            else -> return invalid("unsupported setting: $key")
        }
        return apply(mapOf(key to parsed))
    }

    fun apply(changes: Map<String, Any>): SaveResult {
        var changed: Map<String, Any>? = null
        val result = synchronized(stateLock) {
            if (changes.isEmpty()) {
                lastError = null
                return@synchronized SaveResult.UNCHANGED
            }
            val validated = try {
                for (key in changes.keys) {
                    if (!schema.known(key)) return@synchronized invalid("unknown setting: $key")
                }
                schema.validate(changes)
            } catch (error: RuntimeException) {
                return@synchronized invalid(error.message ?: "invalid setting")
            }
            val pending = LinkedHashMap<String, Any>()
            for ((key, value) in validated) {
                if (current[key] != value) pending[key] = value
            }
            if (pending.isEmpty()) {
                lastError = null
                return@synchronized SaveResult.UNCHANGED
            }
            val written = try {
                storage.write(pending)
            } catch (_: RuntimeException) {
                false
            }
            if (!written) {
                lastError = "settings write failed"
                return@synchronized SaveResult.WRITE_FAILED
            }
            current.putAll(pending)
            revision++
            lastError = null
            changed = LinkedHashMap(current)
            SaveResult.SAVED
        }
        val snapshot = changed
        if (result == SaveResult.SAVED && snapshot != null) notifyChanged(snapshot)
        return result
    }

    fun reset(): SaveResult = apply(schema.defaults())

    fun bulkSet(keys: Collection<String>, raw: String): SaveResult {
        if (keys.isEmpty()) return SaveResult.UNCHANGED
        val defaults = schema.defaults()
        val changes = LinkedHashMap<String, Any>()
        for (key in keys) {
            val expected = defaults[key] ?: return invalid("unknown setting: $key")
            if (expected !is Boolean) return invalid("bulk value requires boolean setting: $key")
            changes[key] = when (raw) {
                "true", "1" -> true
                "false", "0" -> false
                else -> return invalid("invalid boolean: $key")
            }
        }
        return apply(changes)
    }

    fun exportBackup(exportedAt: Long = System.currentTimeMillis()): String {
        val payload = snapshot()
        return YBackupCodec.encode(
            YBackupDocument(
                format = backupFormat,
                ownerId = ownerId,
                schema = schemaVersion,
                version = backupVersion,
                exportedAt = exportedAt,
                payload = payload
            )
        )
    }

    fun previewBackup(
        json: String,
        migrations: Map<Int, (Map<String, Any>) -> Map<String, Any>> = emptyMap()
    ): YBackupPreview {
        val document = decodeBackup(json, migrations)
        return YBackupCodec.preview(snapshot(), document.payload)
    }

    fun restoreBackup(
        json: String,
        migrations: Map<Int, (Map<String, Any>) -> Map<String, Any>> = emptyMap()
    ): SaveResult {
        val document = try {
            decodeBackup(json, migrations)
        } catch (error: YBackupException) {
            return invalid(error.message ?: "invalid backup")
        } catch (error: RuntimeException) {
            return invalid(error.message ?: "invalid backup")
        }
        val merged = LinkedHashMap(schema.defaults())
        merged.putAll(document.payload)
        return apply(merged)
    }

    fun clearError() {
        synchronized(stateLock) { lastError = null }
    }

    private fun notifyChanged(changed: Map<String, Any>) {
        onChanged?.let { callback -> runCatching { callback(changed) } }
    }

    private fun decodeBackup(
        json: String,
        migrations: Map<Int, (Map<String, Any>) -> Map<String, Any>>
    ): YBackupDocument {
        val migration: ((Int, Map<String, Any>) -> Map<String, Any>)? =
            if (migrations.isEmpty()) null else { version, payload ->
                migrations[version]?.invoke(payload) ?: payload
            }
        return YBackupCodec.decode(
            json = json,
            expectedFormat = backupFormat,
            expectedOwnerId = ownerId,
            supportedVersions = 1..backupVersion,
            schema = schema,
            migrate = migration,
            expectedSchemaVersion = schemaVersion
        )
    }

    private fun invalid(message: String): SaveResult {
        lastError = message
        return SaveResult.INVALID
    }

    companion object {
        @JvmStatic
        @JvmOverloads
        fun sharedPreferences(
            schema: CommonSettingSchema,
            prefs: SharedPreferences,
            ownerId: String = "app"
        ): YModuleSettings = YModuleSettings(schema, SharedPreferencesSettingsStorage(prefs), ownerId)
    }
}
