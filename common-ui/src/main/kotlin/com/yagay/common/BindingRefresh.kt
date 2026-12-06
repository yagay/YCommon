package com.yagay.common

/** Main-thread binding guard. Nested refresh and exceptions restore the previous state. */
class BindingRefresh {
    var updating: Boolean = false
        private set
    fun run(action: Runnable) {
        val previous = updating
        updating = true
        try { action.run() } finally { updating = previous }
    }
}
