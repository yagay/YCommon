package com.yagay.common.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yagay.common.ui.R as UiR
import com.yagay.common.ui.UiPalette

/** Palette chooser with readable swatches; storage stays with the host. */
@Composable
fun YCommonPaletteDialog(
    selectedId: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    title: String = ""
) {
    val appearance = yCommonAppearance()
    val metrics = yCommonMetrics()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title.ifBlank { stringResource(UiR.string.yc_hosted_palette) }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                UiPalette.choices.forEach { choice ->
                    val selected = choice.id == selectedId
                    val rgb = if (choice.id == UiPalette.CUSTOM) appearance.customRgb else if (appearance.dark) choice.dark else choice.light
                    val readable = UiPalette.readable(rgb, appearance.dark)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = metrics.rowHeight.dp)
                            .clickable { onSelect(choice.id); onDismiss() }
                            .padding(horizontal = metrics.cardGap.dp, vertical = metrics.cardPaddingV.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(metrics.cardGap.dp)
                    ) {
                        Box(
                            Modifier.size(28.dp).background(
                                Color(0xFF000000.toInt() or readable),
                                CircleShape
                            )
                        )
                        Text(
                            yCommonPaletteLabel(choice.id),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        if (selected) {
                            YIcon("check", Modifier.size(metrics.iconSize.dp), MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_close)) } }
    )
}

/** Validated custom HEX color editor with live light/dark contrast preview. */
@Composable
fun YCommonCustomColorDialog(
    initialRgb: Int,
    onSave: (Int) -> Unit,
    onDismiss: () -> Unit,
    title: String = ""
) {
    val appearance = yCommonAppearance()
    var text by remember(initialRgb) { mutableStateOf("#%06X".format(initialRgb and 0xFFFFFF)) }
    var invalid by remember { mutableStateOf(false) }
    val parsed = remember(text) { UiPalette.parse(text) }
    val readable = parsed?.let { UiPalette.readable(it, appearance.dark) }
    val foreground = readable?.let { UiPalette.foreground(it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title.ifBlank { stringResource(UiR.string.yc_palette_custom) }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(yCommonMetrics().cardGap.dp)) {
                Text(
                    stringResource(UiR.string.yc_palette_hex_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; invalid = false },
                    singleLine = true,
                    isError = invalid,
                    supportingText = if (invalid) ({ Text(stringResource(UiR.string.yc_palette_invalid)) }) else null,
                    modifier = Modifier.fillMaxWidth()
                )
                Surface(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(yCommonMetrics().controlRadius.dp),
                    color = readable?.let { Color(0xFF000000.toInt() or it) } ?: MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Box(Modifier.padding(12.dp), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(UiR.string.yc_palette_preview),
                            color = foreground?.let { Color(0xFF000000.toInt() or it) } ?: MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val rgb = UiPalette.parse(text)
                if (rgb == null) {
                    invalid = true
                } else {
                    onSave(rgb)
                    onDismiss()
                }
            }) { Text(stringResource(UiR.string.yc_hosted_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
    )
}

/** Combined palette picker that also offers the custom HEX editor. */
@Composable
fun YCommonPaletteEditor(
    selectedId: Int,
    onSelect: (Int) -> Unit,
    onCustomColor: (Int) -> Unit,
    onDismiss: () -> Unit,
    title: String = ""
) {
    var custom by remember { mutableStateOf(false) }
    val appearance = yCommonAppearance()
    if (custom) {
        YCommonCustomColorDialog(
            initialRgb = appearance.customRgb,
            onSave = onCustomColor,
            onDismiss = onDismiss,
            title = title
        )
    } else {
        YCommonPaletteDialog(
            selectedId = selectedId,
            onSelect = { id -> if (id == UiPalette.CUSTOM) custom = true else { onSelect(id); onDismiss() } },
            onDismiss = onDismiss,
            title = title
        )
    }
}
