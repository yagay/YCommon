package com.yagay.common.androidx

import com.yagay.common.sdk.config.YConfigStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/**
 * Returns a Flow emitting current and updated snapshots of this [YConfigStore].
 */
fun YConfigStore.asFlow(): Flow<YConfigStore.Snapshot> = flow {
    var lastRevision = -1L
    while (true) {
        val current = snapshot()
        if (current.revision() > lastRevision) {
            lastRevision = current.revision()
            emit(current)
        }
        kotlinx.coroutines.delay(100)
    }
}

/**
 * Returns a [StateFlow] representing the live snapshot state of this [YConfigStore].
 */
fun YConfigStore.asStateFlow(
    scope: CoroutineScope,
    started: SharingStarted = SharingStarted.Eagerly
): StateFlow<YConfigStore.Snapshot> = asFlow().stateIn(scope, started, snapshot())
