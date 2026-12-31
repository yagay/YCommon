package com.yagay.common.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Compact radio indicator without Material3's oversized touch padding. */
@Composable
fun YCompactRadio(
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    Canvas(modifier.size(18.dp).alpha(if (enabled) 1f else 0.45f)) {
        val stroke = 1.5.dp.toPx()
        val radius = size.minDimension / 2f - stroke / 2f
        drawCircle(
            color = if (selected) colors.primary else colors.outline,
            radius = radius,
            style = Stroke(width = stroke)
        )
        if (selected) {
            drawCircle(color = colors.primary, radius = size.minDimension * 0.24f)
        }
    }
}

/** Compact checkbox indicator matching [YCompactSwitch] dimensions. */
@Composable
fun YCompactCheckbox(
    checked: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onCheckedChange: ((Boolean) -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val interaction = if (onCheckedChange != null) {
        Modifier.toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
    } else {
        Modifier
    }
    Canvas(modifier.size(18.dp).alpha(if (enabled) 1f else 0.45f).then(interaction)) {
        val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        if (checked) {
            drawRoundRect(color = colors.primary, cornerRadius = corner)
            val path = Path().apply {
                moveTo(size.width * 0.24f, size.height * 0.52f)
                lineTo(size.width * 0.43f, size.height * 0.70f)
                lineTo(size.width * 0.77f, size.height * 0.32f)
            }
            drawPath(
                path,
                color = colors.onPrimary,
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        } else {
            drawRoundRect(
                color = colors.outline,
                cornerRadius = corner,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }
}

/** Compact single-line list row shared by Common settings, language pickers and choice lists. */
@Composable
fun YCompactRow(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    minHeight: Dp = 36.dp,
    horizontalPadding: Dp? = null,
    content: @Composable RowScope.() -> Unit
) {
    val interaction = if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier
    val horizontal = horizontalPadding ?: yCommonCardPaddingH().dp
    Row(
        modifier.fillMaxWidth()
            .heightIn(min = minHeight)
            .then(interaction)
            .alpha(if (enabled) 1f else 0.55f)
            .padding(horizontal = horizontal, vertical = yCommonRowVertical().dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}
