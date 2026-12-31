package com.yagay.common.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yagay.common.YAppearancePreferences
import com.yagay.common.YCommonAppearance
import com.yagay.common.core.R
import com.yagay.common.sdk.locale.YLocalePolicy
import java.util.Locale

/** Shared Material theme host; both public theme entry points resolve to this implementation. */
@Composable
internal fun YCommonThemeHost(resolved: YCommonAppearance, content: @Composable () -> Unit) {
    val colors = remember(resolved) { resolved.toYCommonColorScheme() }
    val typography = remember(resolved) { resolved.scaledTypography() }
    val shapes = remember(resolved) { resolved.toYCommonShapes() }
    YCommonSystemBarsEffect(resolved.dark)
    CompositionLocalProvider(
        LocalYCommonAppearance provides resolved,
        LocalYCommonMetrics provides resolved.metrics()
    ) {
        MaterialTheme(colorScheme = colors, typography = typography, shapes = shapes, content = content)
    }
}

/** These components own no app navigation, persisted settings or business state. */
@Composable
fun YCommonTheme(
    dark: Boolean? = null,
    appearance: YCommonAppearance? = null,
    content: @Composable () -> Unit
) {
    if (appearance != null) {
        YCommonThemeHost(appearance, content)
        return
    }
    if (dark == null) {
        YCommonAppTheme(content = content)
        return
    }
    val context = LocalContext.current
    val resolved = remember(context, dark) {
        YCommonAppearance.from(context, YAppearancePreferences.preferences(context), dark)
    }
    YCommonThemeHost(resolved, content)
}

@Composable
fun YSettingsGroup(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val metrics = yCommonMetrics()
    Column(modifier.fillMaxWidth()) {
        Text(
            title,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(
                start = metrics.cardPaddingH.dp,
                top = metrics.cardGap.dp,
                bottom = yCommonLabelGap().dp
            )
        )
        content()
    }
}

@Composable
fun YSettingSwitch(
    title: String, checked: Boolean, onChange: (Boolean) -> Unit,
    description: String? = null, enabled: Boolean = true, modifier: Modifier = Modifier
) {
    val metrics = yCommonMetrics()
    YCompactRow(modifier = modifier, onClick = if (enabled) ({ onChange(!checked) }) else null, enabled = enabled, minHeight = metrics.rowHeight.dp) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (description != null) Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        YCompactSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
fun YSettingAction(
    title: String, onClick: () -> Unit, description: String? = null,
    enabled: Boolean = true, modifier: Modifier = Modifier
) {
    val metrics = yCommonMetrics()
    YCompactRow(modifier = modifier, onClick = if (enabled) onClick else null, enabled = enabled, minHeight = metrics.rowHeight.dp) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (description != null) Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        YIcon("chevron-right", Modifier.padding(start = yCommonLabelGap().dp).size(yCommonSmallIconSize().dp))
    }
}

@Composable
fun YConfirmationDialog(title: String, message: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.yc_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.yc_cancel)) } }
    )
}

@Composable
fun YLanguagePicker(choice: String, onSelect: (String) -> Unit) {
    val choices = listOf(YLocalePolicy.SYSTEM, YLocalePolicy.INHERIT) + YLocalePolicy.LANGUAGES
    Column(Modifier.fillMaxWidth()) {
        choices.forEach { tag ->
            val label = when (tag) {
                YLocalePolicy.SYSTEM -> stringResource(R.string.yc_system)
                YLocalePolicy.INHERIT -> stringResource(R.string.yc_inherit)
                else -> YLocalePolicy.displayName(tag, Locale.forLanguageTag(tag))
            }
            YCompactRow(onClick = { onSelect(tag) }) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                YCompactRadio(selected = choice == tag)
            }
        }
    }
}

@Composable
fun YProgress(value: Float? = null, modifier: Modifier = Modifier) {
    if (value == null || !value.isFinite()) LinearProgressIndicator(modifier.fillMaxWidth())
    else LinearProgressIndicator(progress = { value.coerceIn(0f, 1f) }, modifier = modifier.fillMaxWidth())
}

/** Reusable card container matching YCommon elevation and rounded surface shape. */
@Composable
fun YCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val metrics = yCommonMetrics()
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(metrics.cardRadius.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        content = content
    )
}

/** Dashboard hero overview header displaying status, title and subtitle. */
@Composable
fun YDashboardHero(
    title: String,
    subtitle: String,
    statusText: String,
    modifier: Modifier = Modifier
) {
    val metrics = yCommonMetrics()
    YCard(modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(metrics.cardPaddingH.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.padding(top = yCommonControlGap().dp)
            ) {
                Text(
                    statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = metrics.cardGap.dp, vertical = yCommonLabelGap().dp)
                )
            }
        }
    }
}

/** Page-level or card-level description summary text. */
@Composable
fun YPageSummary(
    text: String,
    modifier: Modifier = Modifier
) {
    val metrics = yCommonMetrics()
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        modifier = modifier.fillMaxWidth().padding(
            horizontal = metrics.pagePadding.dp,
            vertical = metrics.cardGap.dp
        )
    )
}

/** Safe content owner for Compose screens without a Scaffold/insets owner.
 * For a custom Scaffold use its innerPadding instead of wrapping it a second time. */
@Composable
fun YSafeScreen(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding(), content = content)
    }
}
