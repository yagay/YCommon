package com.yagay.common.compose

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.yagay.common.core.R
import com.yagay.common.sdk.locale.YLocalePolicy
import java.util.Locale

/** These components own no app navigation, persisted settings or business state. */
@Composable
fun YCommonTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme(), content = content)
}

@Composable
fun YSettingsGroup(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier) {
        ListItem(headlineContent = { Text(title, color = MaterialTheme.colorScheme.primary) })
        content()
    }
}

@Composable
fun YSettingSwitch(title: String, checked: Boolean, onChange: (Boolean) -> Unit,
                   description: String? = null, enabled: Boolean = true) {
    ListItem(headlineContent = { Text(title) },
        supportingContent = if (description != null) ({ Text(description) }) else null,
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange, enabled = enabled) })
}

@Composable
fun YSettingAction(title: String, onClick: () -> Unit, description: String? = null, enabled: Boolean = true) {
    ListItem(headlineContent = { Text(title) },
        supportingContent = if (description != null) ({ Text(description) }) else null,
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick))
}

@Composable
fun YConfirmationDialog(title: String, message: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.yc_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.yc_cancel)) } })
}

@Composable
fun YLanguagePicker(choice: String, onSelect: (String) -> Unit) {
    val choices = listOf(YLocalePolicy.SYSTEM, YLocalePolicy.INHERIT) + YLocalePolicy.LANGUAGES
    Column {
        choices.forEach { tag ->
            val label = when (tag) {
                YLocalePolicy.SYSTEM -> stringResource(R.string.yc_system)
                YLocalePolicy.INHERIT -> stringResource(R.string.yc_inherit)
                else -> YLocalePolicy.displayName(tag, Locale.forLanguageTag(tag))
            }
            ListItem(headlineContent = { Text(label) },
                trailingContent = { RadioButton(selected = choice == tag, onClick = { onSelect(tag) }) },
                modifier = Modifier.clickable { onSelect(tag) })
        }
    }
}

@Composable
fun YProgress(value: Float? = null, modifier: Modifier = Modifier) {
    if (value == null || !value.isFinite()) LinearProgressIndicator(modifier.fillMaxWidth())
    else LinearProgressIndicator(progress = { value.coerceIn(0f, 1f) }, modifier = modifier.fillMaxWidth())
}

/** Safe content owner for Compose screens without a Scaffold/insets owner.
 * For a custom Scaffold use its innerPadding instead of wrapping it a second time. */
@Composable
fun YSafeScreen(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
) {
    androidx.compose.foundation.layout.Box(modifier.fillMaxSize().safeDrawingPadding(), content = content)
}
