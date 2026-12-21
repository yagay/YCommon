package com.yagay.hook

import java.lang.reflect.Method

/** Host-neutral exact method identity. Never initializes classes or invokes methods. */
object MethodIdentity {
    @JvmStatic fun signature(method: Method): String =
        method.name + "(" + method.parameterTypes.joinToString(",") { it.name } + ")" + method.returnType.name

    @JvmStatic fun findDeclared(owner: Class<*>, signature: String): Method? =
        owner.declaredMethods.filter { signature(it) == signature }.singleOrNull()
}

/** Process-local bounded LRU. Cache successful negative lookups, not transient exceptions.
 * Class identity and scope belong in the caller's key. */
class ResolutionCache<K : Any, V : Any>(private val limit: Int) {
    init { require(limit > 0) }
    private val values = object : LinkedHashMap<K, V?>(minOf(limit, 96), .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V?>): Boolean = size > limit
    }

    @Synchronized fun resolve(key: K, lookup: () -> V?): V? {
        if (values.containsKey(key)) return values[key]
        return try { lookup().also { values[key] = it } }
        catch (_: Exception) { null }
        catch (_: LinkageError) { null }
    }
    @Synchronized fun invalidate(key: K) { values.remove(key) }
    @Synchronized fun clear() { values.clear() }
    @Synchronized fun size(): Int = values.size
}

/** Reuse only completed roles whose declared prerequisites are also reusable. */
object RoleDependencies {
    @JvmStatic fun reusable(completed: Set<String>, invalid: Set<String>,
                            dependencies: Map<String, Set<String>>): Set<String> {
        var result = (completed intersect dependencies.keys) - invalid
        while (true) {
            val next = result.filterTo(linkedSetOf()) { role ->
                dependencies.getValue(role).all { it in result }
            }
            if (next == result) return next
            result = next
        }
    }
}
