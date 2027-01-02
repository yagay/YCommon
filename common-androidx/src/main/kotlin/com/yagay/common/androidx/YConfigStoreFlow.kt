package com.yagay.common.androidx

import com.yagay.common.sdk.config.YConfigStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/**
 * Returns a Flow emitting current and updated snapshots of this [YConfigStore].
 * Polling runs on [Dispatchers.IO] and is configurable (default 500 ms) instead of a fixed
 * 100 ms loop; callers that need immediate invalidation can call [YConfigReplica.signalRefresh]
 * or combine this flow with their own transport hint.
 */
@JvmOverloads
fun YConfigStore.asFlow(pollIntervalMillis: Long = 500L): Flow<YConfigStore.Snapshot> {
    require(pollIntervalMillis in 100L..60_000L) { "poll interval" }
    return flow {
        var lastRevision = -1L
        while (true) {
            val current = snapshot()
            if (current.revision() > lastRevision) {
                lastRevision = current.revision()
                emit(current)
            }
            delay(pollIntervalMillis)
        }
    }.flowOn(Dispatchers.IO)
}

/**
 * Returns a [StateFlow] representing the live snapshot state of this [YConfigStore].
 */
fun YConfigStore.asStateFlow(
    scope: CoroutineScope,
    started: SharingStarted = SharingStarted.Eagerly
): StateFlow<YConfigStore.Snapshot> = asStateFlow(scope, started, 500L)

/**
 * Returns a [StateFlow] with a caller-selected polling interval in milliseconds.
 */
fun YConfigStore.asStateFlow(
    scope: CoroutineScope,
    started: SharingStarted,
    pollIntervalMillis: Long
): StateFlow<YConfigStore.Snapshot> = asFlow(pollIntervalMillis).stateIn(scope, started, snapshot())
