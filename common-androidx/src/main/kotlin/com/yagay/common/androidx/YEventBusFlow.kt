package com.yagay.common.androidx

import com.yagay.common.sdk.events.YEventBus
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Returns a Flow emitting events published to the given topic on this [YEventBus].
 * Unsubscribes automatically when the flow collection is cancelled.
 */
fun YEventBus.asFlow(topic: String): Flow<YEventBus.Event> = callbackFlow {
    val subscription = subscribe(topic) { event ->
        val result = trySend(event)
        // This bridge has finite buffering. Surface overflow instead of silently losing
        // notifications; callers can re-read authoritative state and subscribe again.
        if (result.isFailure && !result.isClosed) {
            close(IllegalStateException("YEventBus flow buffer overflow"))
        }
    }
    awaitClose {
        try {
            subscription.close()
        } catch (_: Exception) {
        }
    }
}
