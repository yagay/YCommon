package com.yagay.common.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier

/** A host-owned route entry for [YHostedNavigatorState]; titles are supplied, never inferred. */
data class YHostedRoute @JvmOverloads constructor(
    val id: String,
    val title: String = ""
) {
    init {
        require(id.isNotBlank()) { "route id" }
    }
}

/** Compose replacement for the removed native YHostedNavigator stack. */
@Stable
class YHostedNavigatorState(initialRoute: YHostedRoute? = null) {
    private val stack = mutableStateListOf<YHostedRoute>()

    init {
        if (initialRoute != null) stack.add(initialRoute)
    }

    val depth: Int get() = stack.size
    val canGoBack: Boolean get() = stack.size > 1
    val current: YHostedRoute? get() = stack.lastOrNull()
    val currentId: String? get() = current?.id
    val currentTitle: String get() = current?.title.orEmpty()
    val routes: List<YHostedRoute> get() = stack.toList()

    fun setRoot(route: YHostedRoute) {
        stack.clear()
        stack.add(route)
    }

    fun push(route: YHostedRoute) {
        stack.add(route)
    }

    fun replace(route: YHostedRoute) {
        if (stack.isEmpty()) stack.add(route) else stack[stack.lastIndex] = route
    }

    fun pop(): Boolean {
        if (stack.size <= 1) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun clearToRoot(): Boolean {
        if (stack.size <= 1) return false
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
        return true
    }

    fun onBack(): Boolean = pop()
}

@Composable
fun rememberYHostedNavigatorState(initialRoute: YHostedRoute? = null): YHostedNavigatorState =
    remember { YHostedNavigatorState(initialRoute) }

/** Renders the current route with per-route saveable state; host handles system back via [state]. */
@Composable
fun YHostedNavigator(
    state: YHostedNavigatorState,
    modifier: Modifier = Modifier,
    content: @Composable (YHostedRoute) -> Unit
) {
    val holder: SaveableStateHolder = rememberSaveableStateHolder()
    val route = state.current
    Box(modifier.fillMaxSize()) {
        if (route != null) {
            holder.SaveableStateProvider(route.id) { content(route) }
        }
    }
}
