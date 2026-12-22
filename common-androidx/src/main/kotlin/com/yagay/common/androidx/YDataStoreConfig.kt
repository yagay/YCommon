package com.yagay.common.androidx

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import com.yagay.common.sdk.config.YConfigStore
import com.yagay.hook.CommonEarlyConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Adapter over the caller's single DataStore instance. Only non-secret, declared keys.
 * Each namespace owns an independent revision. All writers for it must use this adapter. */
class YDataStoreConfig(
    private val store: DataStore<Preferences>,
    namespace: String,
    defaults: Map<String, Any>
) {
    init { require(namespace.matches(Regex("[A-Za-z0-9_.-]{1,80}"))) }
    private val prefix = "yc.$namespace."
    private val rev = longPreferencesKey(prefix + "revision")
    private val schema = defaults.toMap().also { values ->
        require(values.size <= 256)
        values.forEach { (k,v) ->
            require(k.matches(Regex("[A-Za-z0-9_.-]{1,100}")) && valid(v))
        }
    }
    private fun valid(v: Any): Boolean = when (v) {
        is Boolean, is Int, is Long -> true
        is Float -> v.isFinite()
        is String -> v.length <= 8192
        else -> false
    }
    private fun name(key: String) = prefix + "v." + key
    private fun snapshot(p: Preferences): YConfigStore.Snapshot {
        val values = schema.mapValues { (k,default) ->
            val n = name(k)
            when (default) {
                is Boolean -> p[booleanPreferencesKey(n)] ?: default
                is Int -> p[intPreferencesKey(n)] ?: default
                is Long -> p[longPreferencesKey(n)] ?: default
                is Float -> p[floatPreferencesKey(n)] ?: default
                is String -> p[stringPreferencesKey(n)] ?: default
                else -> error("schema")
            }
        }
        return YConfigStore.Snapshot(p[rev] ?: 0L, CommonEarlyConfig(values))
    }
    val snapshots: Flow<YConfigStore.Snapshot> = store.data.map(::snapshot)
    suspend fun read(): YConfigStore.Snapshot = snapshots.first()
    suspend fun patch(expected: Long, changes: Map<String, Any>): YConfigStore.Result {
        val next = changes.toMap()
        require(next.size <= 256 && next.all { (k,v) -> valid(v) && schema[k]?.javaClass == v.javaClass })
        var result = YConfigStore.Result.STALE
        store.edit { p ->
            val current = snapshot(p)
            if (current.revision() != expected) return@edit
            if (next.all { (k,v) -> current.values().snapshot()[k] == v }) {
                result = YConfigStore.Result.UNCHANGED
                return@edit
            }
            check(expected >= 0 && expected < Long.MAX_VALUE) { "revision exhausted" }
            next.forEach { (k,v) ->
                val n = name(k)
                when (v) {
                    is Boolean -> p[booleanPreferencesKey(n)] = v
                    is Int -> p[intPreferencesKey(n)] = v
                    is Long -> p[longPreferencesKey(n)] = v
                    is Float -> p[floatPreferencesKey(n)] = v
                    is String -> p[stringPreferencesKey(n)] = v
                }
            }
            p[rev] = expected + 1
            result = YConfigStore.Result.COMMITTED
        }
        return result
    }
    suspend fun reset(expected: Long, keys: Collection<String>): YConfigStore.Result =
        patch(expected, keys.associateWith { requireNotNull(schema[it]) })
}
