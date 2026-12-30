package com.yagay.common.compose

import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.yagay.common.PanelGeometry
import com.yagay.common.YCommonPanelKeys
import com.yagay.common.YCommonPanelPreferences
import com.yagay.common.ui.R as UiR

/** Mutable state of the Compose settings panel: height, mode, scrim, outside dismissal and drag policy. */
@Stable
class YCommonPanelState internal constructor(
    private val modulePrefs: SharedPreferences,
    private val localPrefs: SharedPreferences,
    val keys: YCommonPanelKeys
) {
    var heightPercent by mutableIntStateOf(YCommonPanelPreferences.heightPercent(modulePrefs, localPrefs, keys))
        private set
    var mode by mutableIntStateOf(YCommonPanelPreferences.mode(modulePrefs, keys))
        private set
    var outsideDismiss by mutableStateOf(YCommonPanelPreferences.outsideDismiss(modulePrefs, keys))
        private set
    var dimPercent by mutableIntStateOf(YCommonPanelPreferences.dimPercent(modulePrefs, keys))
        private set
    var dragEnabled by mutableStateOf(YCommonPanelPreferences.dragEnabled(modulePrefs, keys))
        private set
    internal var defaultHeight by mutableIntStateOf(YCommonPanelPreferences.defaultHeight(modulePrefs, keys))
        private set
    internal var rememberHeight by mutableStateOf(YCommonPanelPreferences.rememberHeight(modulePrefs, keys))
        private set

    fun updateHeightPercent(percent: Int) {
        heightPercent = percent.coerceIn(YCommonPanelPreferences.MIN_PERCENT, YCommonPanelPreferences.MAX_PERCENT)
    }

    fun persistHeight() {
        if (rememberHeight) {
            YCommonPanelPreferences.saveDraggedHeight(localPrefs, defaultHeight, heightPercent)
        }
    }

    /** Re-read module/local preferences after a settings change without recreating the panel. */
    fun reload() {
        val nextDefault = YCommonPanelPreferences.defaultHeight(modulePrefs, keys)
        val nextRemember = YCommonPanelPreferences.rememberHeight(modulePrefs, keys)
        if (nextDefault != defaultHeight || nextRemember != rememberHeight) {
            YCommonPanelPreferences.clearRemembered(localPrefs)
        }
        defaultHeight = nextDefault
        rememberHeight = nextRemember
        heightPercent = YCommonPanelPreferences.heightPercent(modulePrefs, localPrefs, keys)
        mode = YCommonPanelPreferences.mode(modulePrefs, keys)
        outsideDismiss = YCommonPanelPreferences.outsideDismiss(modulePrefs, keys)
        dimPercent = YCommonPanelPreferences.dimPercent(modulePrefs, keys)
        dragEnabled = YCommonPanelPreferences.dragEnabled(modulePrefs, keys)
    }
}

private fun dialogWindow(view: android.view.View): android.view.Window? {
    var current: Any? = view
    repeat(6) {
        if (current is DialogWindowProvider) return current.window
        current = (current as? android.view.View)?.parent
    }
    return null
}

/** Remembers panel preferences and keeps them in sync with both preference files. */
@Composable
fun rememberYCommonPanelState(
    modulePrefs: SharedPreferences,
    localPrefs: SharedPreferences,
    keys: YCommonPanelKeys = YCommonPanelKeys()
): YCommonPanelState {
    val state = remember(modulePrefs, localPrefs, keys) { YCommonPanelState(modulePrefs, localPrefs, keys) }
    DisposableEffect(modulePrefs, state) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (state.keys.matches(key)) state.reload()
        }
        modulePrefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { modulePrefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return state
}

/**
 * Compose settings panel matching the removed native panel policy: bottom/centered/full-height
 * modes, 30–100% height with drag handle, remembered height, scrim dim, outside dismissal,
 * safe-drawing padding and IME-aware full height. Content is host-owned and scroll policy is
 * controlled by [scrollable].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YCommonSettingsPanel(
    modulePrefs: SharedPreferences,
    localPrefs: SharedPreferences,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    keys: YCommonPanelKeys = YCommonPanelKeys(),
    state: YCommonPanelState = rememberYCommonPanelState(modulePrefs, localPrefs, keys),
    scrollable: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false
        )
    ) {
        val dialogView = LocalView.current
        androidx.compose.runtime.SideEffect {
            dialogWindow(dialogView)?.setDimAmount(0f)
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val availablePx = with(density) { maxHeight.toPx() }.toInt().coerceAtLeast(0)
            val minPx = with(density) { 200.dp.toPx() }.toInt()
            val imeVisible = WindowInsets.ime.getBottom(density) > 0
            val full = YCommonPanelPreferences.fullHeight(state.mode, imeVisible)
            val heightPx = PanelGeometry.height(availablePx, state.heightPercent, minPx, full)
            val height = with(density) { heightPx.toDp() }
            val shape = if (state.mode == YCommonPanelPreferences.MODE_CENTER) RoundedCornerShape(26.dp)
            else RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
            val alignment = if (state.mode == YCommonPanelPreferences.MODE_CENTER) Alignment.Center
            else Alignment.BottomCenter
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier.fillMaxSize()
                        .background(Color.Black.copy(alpha = state.dimPercent / 100f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { if (state.outsideDismiss) onDismiss() }
                )
                Surface(
                    modifier = modifier.fillMaxWidth().widthIn(max = 620.dp).height(height).align(alignment),
                    shape = shape,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp
                ) {
                    Column(
                        Modifier.fillMaxSize().clip(shape)
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .imePadding()
                    ) {
                        val handleDescription = if (state.mode == YCommonPanelPreferences.MODE_FULL) {
                            stringResource(UiR.string.yc_panel_full)
                        } else {
                            stringResource(UiR.string.yc_panel_height, state.heightPercent) + " · " +
                                stringResource(UiR.string.yc_panel_resize_hint)
                        }
                        val dragModifier = if (state.dragEnabled && state.mode != YCommonPanelPreferences.MODE_FULL && !imeVisible) {
                            Modifier.pointerInput(state.mode, state.dragEnabled, availablePx, imeVisible) {
                                var startPercent = state.heightPercent
                                var startHeight = 0
                                var delta = 0f
                                detectDragGestures(
                                    onDragStart = {
                                        startPercent = state.heightPercent
                                        startHeight = PanelGeometry.height(availablePx, startPercent, minPx, false)
                                        delta = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        delta -= amount.y
                                        state.updateHeightPercent(
                                            PanelGeometry.dragPercent(
                                                availablePx, startHeight, delta,
                                                state.mode == YCommonPanelPreferences.MODE_CENTER,
                                                YCommonPanelPreferences.MIN_PERCENT,
                                                YCommonPanelPreferences.MAX_PERCENT,
                                                startPercent
                                            )
                                        )
                                    },
                                    onDragEnd = { state.persistHeight() },
                                    onDragCancel = { state.updateHeightPercent(startPercent) }
                                )
                            }
                        } else Modifier
                        Box(
                            Modifier.fillMaxWidth().height(36.dp).then(dragModifier)
                                .semantics { contentDescription = handleDescription },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier.size(width = 36.dp, height = 4.dp)
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                            )
                            Text(
                                if (state.mode == YCommonPanelPreferences.MODE_FULL) stringResource(UiR.string.yc_panel_full)
                                else "${state.heightPercent}%",
                                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val bodyModifier = if (scrollable) Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                        else Modifier.weight(1f).fillMaxWidth()
                        Column(bodyModifier, content = content)
                    }
                }
            }
        }
    }
}
