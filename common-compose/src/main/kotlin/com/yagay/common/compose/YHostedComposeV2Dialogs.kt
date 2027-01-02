package com.yagay.common.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.yagay.common.hosted.YHostedFieldType
import com.yagay.common.hosted.YHostedFormSchema
import com.yagay.common.hosted.YHostedSchemaField
import com.yagay.common.ui.R as UiR
import java.util.Locale

@Composable
internal fun YHostedDatePickerDialogImpl(initialMillis: Long, onPicked: (Long) -> Unit, onDismiss: () -> Unit) {
    val calendar = remember(initialMillis) { java.util.Calendar.getInstance().apply { timeInMillis = if (initialMillis > 0) initialMillis else System.currentTimeMillis() } }
    var year by remember(initialMillis) { mutableStateOf(calendar.get(java.util.Calendar.YEAR).toString()) }
    var month by remember(initialMillis) { mutableStateOf((calendar.get(java.util.Calendar.MONTH) + 1).toString()) }
    var day by remember(initialMillis) { mutableStateOf(calendar.get(java.util.Calendar.DAY_OF_MONTH).toString()) }
    val y = year.toIntOrNull()
    val m = month.toIntOrNull()
    val d = day.toIntOrNull()
    val valid = y != null && m != null && d != null && y in 1900..2200 && m in 1..12 &&
        d in 1..java.time.YearMonth.of(y, m).lengthOfMonth()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(UiR.string.yc_hosted_pick_date)) },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(yCommonControlGap().dp)) {
                OutlinedTextField(
                    value = year,
                    onValueChange = { year = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text(stringResource(UiR.string.yc_date_year)) },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1.3f)
                )
                OutlinedTextField(
                    value = month,
                    onValueChange = { month = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text(stringResource(UiR.string.yc_date_month)) },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = day,
                    onValueChange = { day = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text(stringResource(UiR.string.yc_date_day)) },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                val result = java.util.Calendar.getInstance().apply {
                    clear()
                    set(y!!, m!! - 1, d!!)
                }
                onPicked(result.timeInMillis)
            }) { Text(stringResource(UiR.string.yc_hosted_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
    )
}

@Composable
internal fun YHostedTimePickerDialogImpl(initialMinutes: Int = -1, onPicked: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    var hour by remember(initialMinutes) { mutableStateOf((if (initialMinutes >= 0) initialMinutes / 60 else 0).toString()) }
    var minute by remember(initialMinutes) { mutableStateOf((if (initialMinutes >= 0) initialMinutes % 60 else 0).toString()) }
    val h = hour.toIntOrNull()
    val m = minute.toIntOrNull()
    val valid = h != null && m != null && h in 0..23 && m in 0..59
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(UiR.string.yc_hosted_pick_time)) },
        text = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(yCommonControlGap().dp)) {
                OutlinedTextField(
                    value = hour,
                    onValueChange = { hour = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text(stringResource(UiR.string.yc_time_hour)) },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = minute,
                    onValueChange = { minute = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text(stringResource(UiR.string.yc_time_minute)) },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onPicked(h!!, m!!) }) { Text(stringResource(UiR.string.yc_hosted_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
    )
}

@Composable
internal fun YHostedColorPickerDialogImpl(initialColor: Int, onPicked: (Int) -> Unit, onDismiss: () -> Unit) {
    val palette = remember { listOf(0xFF000000, 0xFFE53935, 0xFF1E88E5, 0xFF43A047, 0xFFFB8C00, 0xFF8E24AA, 0xFF00ACC1, 0xFFFFFFFF).map { it.toInt() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(UiR.string.yc_hosted_color)) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(yCommonCardGap().dp)) {
                    palette.take(4).forEach { color ->
                        Box(Modifier.width(yCommonChipHeight().dp).height(yCommonChipHeight().dp).background(Color(color)).clickable { onPicked(color) })
                    }
                }
                Spacer(Modifier.height(yCommonCardGap().dp))
                Row(horizontalArrangement = Arrangement.spacedBy(yCommonCardGap().dp)) {
                    palette.drop(4).forEach { color ->
                        Box(Modifier.width(yCommonChipHeight().dp).height(yCommonChipHeight().dp).background(Color(color)).clickable { onPicked(color) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) } }
    )
}

@Composable
internal fun YHostedKeyCaptureDialogImpl(onCaptured: (Int, String) -> Unit, onDismiss: () -> Unit) {
    val focus = remember { FocusRequester() }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(20.dp).focusRequester(focus).focusable().onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp) {
                    onCaptured(event.key.nativeKeyCode, event.key.toString())
                    true
                } else true
            }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(UiR.string.yc_hosted_key_capture), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(yCommonCardGap().dp))
                TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) }
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
internal fun YHostedSchemaFormDialogImpl(schema: YHostedFormSchema, initial: Map<String, String> = emptyMap(), onSave: (Map<String, String>) -> Unit, onDismiss: () -> Unit, onTest: ((Map<String, String>) -> Unit)? = null) {
    val values = remember { mutableStateMapOf<String, String>().apply { schema.fields.forEach { put(it.id, initial[it.id] ?: it.defaultValue) } } }
    val errors = remember { mutableStateMapOf<String, String>() }
    var dateField by remember { mutableStateOf<YHostedSchemaField?>(null) }
    var timeField by remember { mutableStateOf<YHostedSchemaField?>(null) }
    var colorField by remember { mutableStateOf<YHostedSchemaField?>(null) }
    val requiredMessage = stringResource(UiR.string.yc_hosted_required)
    val numberMessage = stringResource(UiR.string.yc_hosted_number_expected)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(schema.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (schema.note.isNotBlank()) Text(schema.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                schema.fields.forEach { field ->
                    if (field.type == YHostedFieldType.SECTION) {
                        Text(field.label, Modifier.padding(top = yCommonCardGap().dp), style = MaterialTheme.typography.labelLarge)
                        return@forEach
                    }
                    val visible = field.visibleWhenField.isBlank() || values[field.visibleWhenField] == field.visibleWhenValue
                    if (!visible) return@forEach
                    Column(Modifier.fillMaxWidth().padding(vertical = yCommonLabelGap().dp)) {
                        when (field.type) {
                            YHostedFieldType.SWITCH -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(field.label, Modifier.weight(1f))
                                YCompactSwitch(
                                    checked = values[field.id] == "true",
                                    onCheckedChange = { values[field.id] = it.toString() }
                                )
                            }
                            YHostedFieldType.CHOICE -> {
                                Text(field.label, style = MaterialTheme.typography.labelMedium)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(yCommonLabelGap().dp)) {
                                    field.options.forEach { option ->
                                        FilterChip(selected = values[field.id] == option, onClick = { values[field.id] = option }, label = { Text(option) })
                                    }
                                }
                            }
                            YHostedFieldType.MULTI_CHOICE -> {
                                Text(field.label, style = MaterialTheme.typography.labelMedium)
                                val selected = values[field.id].orEmpty().split(",").filter { it.isNotBlank() }.toSet()
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(yCommonLabelGap().dp)) {
                                    field.options.forEach { option ->
                                        FilterChip(selected = option in selected, onClick = {
                                            val next = if (option in selected) selected - option else selected + option
                                            values[field.id] = next.joinToString(",")
                                        }, label = { Text(option) })
                                    }
                                }
                            }
                            YHostedFieldType.SLIDER -> {
                                Text("${field.label}: ${values[field.id]}", style = MaterialTheme.typography.labelMedium)
                                val steps = (((field.max - field.min) / field.step.coerceAtLeast(1)) - 1).coerceAtLeast(0)
                                Slider(value = (values[field.id] ?: "").toFloatOrNull() ?: field.min.toFloat(), onValueChange = { values[field.id] = it.toInt().toString() }, valueRange = field.min.toFloat()..field.max.toFloat(), steps = steps)
                            }
                            YHostedFieldType.DATE -> {
                                Text(field.label, style = MaterialTheme.typography.labelMedium)
                                val raw = values[field.id].orEmpty()
                                val shown = raw.toLongOrNull()?.takeIf { it > 0 }?.let { java.text.DateFormat.getDateInstance().format(java.util.Date(it)) } ?: stringResource(UiR.string.yc_hosted_pick_date)
                                TextButton(onClick = { dateField = field }, modifier = Modifier.fillMaxWidth()) { Text(shown) }
                            }
                            YHostedFieldType.TIME -> {
                                Text(field.label, style = MaterialTheme.typography.labelMedium)
                                val shown = values[field.id].orEmpty().ifBlank { stringResource(UiR.string.yc_hosted_pick_time) }
                                TextButton(onClick = { timeField = field }, modifier = Modifier.fillMaxWidth()) { Text(shown) }
                            }
                            YHostedFieldType.COLOR -> {
                                Text(field.label, style = MaterialTheme.typography.labelMedium)
                                val shown = values[field.id].orEmpty().ifBlank { stringResource(UiR.string.yc_hosted_color) }
                                TextButton(onClick = { colorField = field }, modifier = Modifier.fillMaxWidth()) { Text(shown) }
                            }
                            else -> OutlinedTextField(
                                value = values[field.id].orEmpty(),
                                onValueChange = { values[field.id] = it },
                                label = { Text(field.label + if (field.required) " *" else "") },
                                isError = errors[field.id] != null,
                                supportingText = errors[field.id]?.let { message -> { Text(message) } },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                errors.clear()
                var valid = true
                schema.fields.forEach { field ->
                    if (field.type == YHostedFieldType.SECTION) return@forEach
                    val value = values[field.id].orEmpty()
                    val message = when {
                        field.required && value.isBlank() && field.type != YHostedFieldType.SWITCH -> requiredMessage
                        field.type == YHostedFieldType.NUMBER && value.isNotBlank() && value.toDoubleOrNull() == null -> numberMessage
                        field.validator != null -> field.validator?.invoke(value).orEmpty()
                        else -> ""
                    }
                    if (message.isNotBlank()) { errors[field.id] = message; valid = false }
                }
                if (valid) onSave(values.toMap())
            }) { Text(stringResource(UiR.string.yc_hosted_save)) }
        },
        dismissButton = {
            Row {
                if (onTest != null) TextButton(onClick = { onTest(values.toMap()) }) { Text(stringResource(UiR.string.yc_hosted_test)) }
                TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) }
            }
        }
    )
    dateField?.let { field ->
        YHostedDatePickerDialogImpl(
            initialMillis = values[field.id].orEmpty().toLongOrNull() ?: 0L,
            onPicked = { values[field.id] = it.toString(); dateField = null },
            onDismiss = { dateField = null }
        )
    }
    timeField?.let { field ->
        val raw = values[field.id].orEmpty()
        val initialMinutes = raw.split(":").takeIf { it.size == 2 }?.let { parts ->
            val h = parts[0].toIntOrNull(); val m = parts[1].toIntOrNull()
            if (h != null && m != null) h * 60 + m else -1
        } ?: -1
        YHostedTimePickerDialogImpl(
            initialMinutes = initialMinutes,
            onPicked = { h, m -> values[field.id] = String.format(Locale.US, "%02d:%02d", h, m); timeField = null },
            onDismiss = { timeField = null }
        )
    }
    colorField?.let { field ->
        YHostedColorPickerDialogImpl(
            initialColor = 0,
            onPicked = { color -> values[field.id] = String.format("#%08X", color); colorField = null },
            onDismiss = { colorField = null }
        )
    }
}

@Composable
internal fun YHostedCodeEditorImpl(title: String, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit, readOnly: Boolean = false) {
    var text by remember { mutableStateOf(initial) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth().height(520.dp)) {
            Column(Modifier.padding(yCommonPagePadding().dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = text, onValueChange = { if (!readOnly) text = it }, readOnly = readOnly, modifier = Modifier.weight(1f).fillMaxWidth().padding(top = yCommonCardGap().dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_cancel)) }
                    if (!readOnly) TextButton(onClick = { onSave(text) }) { Text(stringResource(UiR.string.yc_hosted_save)) }
                }
            }
        }
    }
}

