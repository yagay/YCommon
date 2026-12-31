package com.yagay.common.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.yagay.common.hosted.YHostedAction
import com.yagay.common.hosted.YHostedFormField
import com.yagay.common.hosted.YHostedTone
import com.yagay.common.ui.R as UiR

/** Compose scaffold mirroring the native hosted page structure. */
@Composable
fun YHostedScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    onBack: (() -> Unit)? = null,
    actions: List<YHostedAction> = emptyList(),
    busy: Boolean = false,
    banner: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = yCommonLabelGap().dp, vertical = yCommonLabelGap().dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        YIcon("chevron-right", Modifier.rotate(180f), MaterialTheme.colorScheme.onSurface)
                    }
                }
                Column(Modifier.weight(1f).padding(horizontal = yCommonControlGap().dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    if (subtitle.isNotBlank()) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
                if (actions.isNotEmpty()) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        actions.forEach { action ->
                            if (action.label.isNotBlank()) {
                                TextButton(onClick = { action.onClick.run() }, enabled = action.enabled) {
                                    Text(action.label, color = hostedToneColor(action.tone))
                                }
                            } else {
                                val icon = action.icon
                                if (icon != null) {
                                    IconButton(onClick = { action.onClick.run() }, enabled = action.enabled) {
                                        YIcon(icon, tint = hostedToneColor(action.tone))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (banner != null) {
            Box(Modifier.fillMaxWidth().padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonLabelGap().dp)) { CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { banner() } }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) { content() } }
    }
}

/** Stateless tab pager; the host owns the selected index. */
@Composable
fun YHostedPager(
    labels: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
    content: @Composable (Int) -> Unit
) {
    val index = selected.coerceIn(0, (labels.size - 1).coerceAtLeast(0))
    Column(modifier) {
        if (labels.isNotEmpty()) YHostedSegmented(labels, index, onSelect = onSelect)
        Box(Modifier.fillMaxWidth()) { content(index) }
    }
}

@Composable
fun YHostedSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String = "",
    enabled: Boolean = true
) {
    Row(
        modifier.fillMaxWidth()
            .heightIn(min = 36.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .alpha(if (enabled) 1f else 0.55f)
            .padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonRowVertical().dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (summary.isNotBlank()) {
                Text(
                    summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        YCompactSwitch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            modifier = Modifier.padding(start = yCommonControlGap().dp)
        )
    }
}

@Composable
fun YHostedActionRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String = "",
    value: String = "",
    icon: String? = null,
    tone: YHostedTone = YHostedTone.NEUTRAL,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier.fillMaxWidth()
            .clickable(enabled = enabled && onClick != null) { onClick?.invoke() }
            .alpha(if (enabled) 1f else 0.55f)
            .padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonRowVertical().dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            YIcon(icon, Modifier.padding(end = yCommonControlGap().dp).size(yCommonIconSize().dp), hostedToneColor(tone))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (summary.isNotBlank()) {
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (value.isNotBlank()) {
            Text(
                value,
                modifier = Modifier.padding(start = yCommonControlGap().dp).widthIn(max = 156.dp),
                style = MaterialTheme.typography.labelLarge,
                color = hostedToneColor(tone),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End
            )
        }
        if (onClick != null) {
            YIcon("chevron-right", Modifier.padding(start = yCommonLabelGap().dp).size(yCommonSmallIconSize().dp))
        }
    }
}

@Composable
fun YHostedValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    summary: String = "",
    tone: YHostedTone = YHostedTone.NEUTRAL
) {
    Column(modifier.fillMaxWidth().padding(horizontal = yCommonCardPaddingH().dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(value, style = MaterialTheme.typography.labelLarge, color = hostedToneColor(tone))
        }
        if (summary.isNotBlank()) {
            Text(
                summary,
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YHostedSliderRow(
    title: String,
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    summary: String = "",
    step: Int = 1,
    unit: String = ""
) {
    val safeStep = step.coerceAtLeast(1)
    val start = range.first
    val end = range.last.coerceAtLeast(start + safeStep)
    val steps = (((end - start) / safeStep) - 1).coerceAtLeast(0)
    Column(modifier.fillMaxWidth().padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonRowVertical().dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (title.isNotBlank()) Text(title, style = MaterialTheme.typography.bodyLarge)
                if (summary.isNotBlank()) {
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                "$value$unit",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 34.dp) {
            Slider(
                value = value.coerceIn(start, end).toFloat(),
                onValueChange = { raw ->
                    val offset = (raw.toInt() - start).coerceAtLeast(0)
                    val snapped = start + ((offset + safeStep / 2) / safeStep) * safeStep
                    onValueChange(snapped.coerceIn(start, end))
                },
                modifier = Modifier.fillMaxWidth().height(34.dp),
                valueRange = start.toFloat()..end.toFloat(),
                steps = steps,
                thumb = {
                    Box(Modifier.size(18.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                },
                track = { state ->
                    val fraction = state.coercedValueAsFraction.coerceIn(0f, 1f)
                    Box(
                        Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(2.5.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Box(
                            Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(RoundedCornerShape(2.5.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            )
        }
    }
}

@Composable
fun YHostedChoiceRow(
    title: String,
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    summary: String = ""
) {
    var open by remember { mutableStateOf(false) }
    YHostedActionRow(
        title = title,
        modifier = modifier,
        summary = summary,
        value = labels.getOrNull(selected).orEmpty(),
        onClick = { open = true }
    )
    if (open) {
        YHostedChoiceDialog(
            title = title,
            labels = labels,
            selected = selected,
            onSelect = { index -> open = false; onSelect(index) },
            onDismiss = { open = false }
        )
    }
}

@Composable
fun YHostedChoiceDialog(
    title: String,
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                labels.forEachIndexed { index, label ->
                    YCompactRow(onClick = { onSelect(index) }, horizontalPadding = 0.dp) {
                        YCompactRadio(selected = index == selected)
                        Text(label, Modifier.padding(start = yCommonControlGap().dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) }
        }
    )
}

@Composable
fun YHostedMultiChoiceDialog(
    title: String,
    labels: List<String>,
    selected: Set<Int>,
    onDone: (Set<Int>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    confirmLabel: String? = null
) {
    var draft by remember(selected) { mutableStateOf(selected) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                labels.forEachIndexed { index, label ->
                    YCompactRow(onClick = {
                        draft = if (index in draft) draft - index else draft + index
                    }, horizontalPadding = 0.dp) {
                        YCompactCheckbox(checked = index in draft)
                        Text(label, Modifier.padding(start = yCommonControlGap().dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(draft.toSet()) }) {
                Text(confirmLabel ?: stringResource(UiR.string.yc_hosted_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) }
        }
    )
}

@Composable
fun YHostedLoadingState(modifier: Modifier = Modifier, text: String = "") {
    Column(
        modifier.padding(yCommonTouchTarget().dp / 2),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator()
        if (text.isNotBlank()) {
            Text(
                text,
                modifier = Modifier.padding(top = yCommonCardGap().dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun YHostedErrorState(
    title: String,
    summary: String = "",
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.padding(yCommonTouchTarget().dp / 2),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
        if (summary.isNotBlank()) {
            Text(
                summary,
                modifier = Modifier.padding(top = yCommonLabelGap().dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (retryLabel != null && onRetry != null) {
            TextButton(onClick = onRetry, modifier = Modifier.padding(top = yCommonCardGap().dp)) { Text(retryLabel) }
        }
    }
}

@Composable
fun YHostedStateHost(
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    loadingText: String = "",
    emptyTitle: String? = null,
    emptySummary: String = "",
    emptyActionLabel: String? = null,
    onEmptyAction: (() -> Unit)? = null,
    errorTitle: String? = null,
    errorSummary: String = "",
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Box(modifier.fillMaxWidth()) {
        when {
            loading -> YHostedLoadingState(Modifier.align(Alignment.Center), loadingText)
            errorTitle != null -> YHostedErrorState(
                errorTitle, errorSummary, retryLabel, onRetry, Modifier.align(Alignment.Center)
            )
            emptyTitle != null -> YHostedEmptyState(
                emptyTitle, emptySummary, Modifier.align(Alignment.Center), emptyActionLabel, onEmptyAction
            )
            else -> content()
        }
    }
}

@Composable
fun YHostedSparkline(
    values: List<Float>,
    modifier: Modifier = Modifier,
    maxValue: Float? = null,
    color: Color = MaterialTheme.colorScheme.primary
) {
    val data = remember(values) { values.takeLast(128) }
    val outline = MaterialTheme.colorScheme.outline
    Canvas(modifier.fillMaxWidth().height(56.dp)) {
        val pad = 4.dp.toPx()
        val bottom = size.height - pad
        val top = pad
        drawLine(outline, Offset(pad, bottom), Offset(size.width - pad, bottom), strokeWidth = 1f)
        if (data.size < 2) return@Canvas
        val max = (maxValue ?: data.maxOrNull() ?: 1f).coerceAtLeast(0.0001f)
        val step = (size.width - pad * 2) / (data.size - 1).toFloat()
        val path = Path()
        val fill = Path()
        data.forEachIndexed { index, raw ->
            val x = pad + index * step
            val ratio = raw.coerceIn(0f, max) / max
            val y = bottom - ratio * (bottom - top)
            if (index == 0) {
                path.moveTo(x, y)
                fill.moveTo(x, bottom)
                fill.lineTo(x, y)
            } else {
                path.lineTo(x, y)
                fill.lineTo(x, y)
            }
        }
        fill.lineTo(size.width - pad, bottom)
        fill.close()
        drawPath(fill, color.copy(alpha = 0.12f))
        drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun YHostedProgressRow(
    title: String,
    value: Int,
    modifier: Modifier = Modifier,
    max: Int = 100,
    showPercent: Boolean = true
) {
    val safeMax = max.coerceAtLeast(1)
    val clamped = value.coerceIn(0, safeMax)
    Column(modifier.fillMaxWidth().padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonRowVertical().dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            if (showPercent) {
                Text(
                    "${(clamped * 100L / safeMax).toInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        LinearProgressIndicator(
            progress = { clamped.toFloat() / safeMax },
            modifier = Modifier.fillMaxWidth().padding(top = yCommonCardGap().dp)
        )
    }
}

@Composable
fun YHostedConfirmDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    confirmLabel: String? = null,
    cancelLabel: String? = null,
    danger: Boolean = false
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    confirmLabel ?: stringResource(UiR.string.yc_hosted_confirm),
                    color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(cancelLabel ?: stringResource(UiR.string.yc_hosted_cancel))
            }
        }
    )
}

@Composable
fun YHostedPromptDialog(
    title: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    initial: String = "",
    hint: String = "",
    label: String = "",
    multiline: Boolean = false,
    numeric: Boolean = false,
    secret: Boolean = false,
    validator: (String) -> String? = { null },
    saveLabel: String? = null,
    cancelLabel: String? = null
) {
    var value by rememberSaveable(initial) { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = if (label.isNotBlank()) ({ Text(label) }) else null,
                    placeholder = if (hint.isNotBlank()) ({ Text(hint) }) else null,
                    singleLine = !multiline,
                    isError = error != null,
                    visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text
                    )
                )
                if (error != null) {
                    Text(
                        error.orEmpty(),
                        modifier = Modifier.padding(top = yCommonLabelGap().dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val trimmed = value.trim()
                val message = validator(trimmed)
                if (message != null) error = message else onSave(trimmed)
            }) {
                Text(saveLabel ?: stringResource(UiR.string.yc_hosted_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(cancelLabel ?: stringResource(UiR.string.yc_hosted_cancel))
            }
        }
    )
}

@Composable
fun YHostedFormDialog(
    title: String,
    fields: List<YHostedFormField>,
    onSave: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    validator: ((Map<String, String>) -> String?)? = null,
    saveLabel: String? = null,
    cancelLabel: String? = null
) {
    val values = remember(fields) {
        mutableStateMapOf<String, String>().apply { fields.forEach { put(it.key, it.initial) } }
    }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                fields.forEach { field ->
                    OutlinedTextField(
                        value = values[field.key].orEmpty(),
                        onValueChange = { values[field.key] = it; error = null },
                        modifier = Modifier.fillMaxWidth().padding(bottom = yCommonCardGap().dp),
                        label = { Text(field.label) },
                        placeholder = if (field.hint.isNotBlank()) ({ Text(field.hint) }) else null,
                        singleLine = !field.multiline,
                        isError = error != null,
                        visualTransformation = if (field.secret) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (field.numeric) KeyboardType.Decimal else KeyboardType.Text
                        )
                    )
                }
                if (error != null) {
                    Text(
                        error.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val snapshot = fields.associate { it.key to values[it.key].orEmpty().trim() }
                val message = validator?.invoke(snapshot)
                if (message != null) error = message else onSave(snapshot)
            }) {
                Text(saveLabel ?: stringResource(UiR.string.yc_hosted_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(cancelLabel ?: stringResource(UiR.string.yc_hosted_cancel))
            }
        }
    )
}
