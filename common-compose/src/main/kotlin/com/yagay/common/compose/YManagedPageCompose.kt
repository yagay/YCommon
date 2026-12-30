package com.yagay.common.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yagay.common.sdk.plugin.YManagedPage
import com.yagay.common.ui.R as UiR

/** Compose renderer for the signed managed-page protocol. Remote rows only carry bounded data. */
@Composable
fun YManagedPageContent(
    page: YManagedPage,
    modifier: Modifier = Modifier,
    onChoice: (String, String) -> Unit = { _, _ -> },
    showTitle: Boolean = true
) {
    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = yCommonCardPaddingH().dp, vertical = yCommonCardGap().dp)
    ) {
        if (showTitle && page.title().isNotBlank()) {
            Text(page.title(), style = MaterialTheme.typography.titleMedium)
        }
        page.fields().forEach { field ->
            if (field.choices().isEmpty()) {
                YHostedValueRow(field.label(), field.value())
            } else {
                val selected = field.choices().indexOfFirst { it.id() == field.value() }.coerceAtLeast(0)
                YHostedChoiceRow(
                    title = field.label(),
                    labels = field.choices().map { it.label() },
                    selected = selected,
                    onSelect = { index -> field.choices().getOrNull(index)?.let { onChoice(field.id(), it.id()) } }
                )
            }
        }
    }
}

@Composable
fun YManagedPageDialog(
    page: YManagedPage,
    onChoice: (String, String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(page.title()) },
        text = { YManagedPageContent(page, onChoice = onChoice, showTitle = false) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.yc_hosted_close)) }
        }
    )
}
