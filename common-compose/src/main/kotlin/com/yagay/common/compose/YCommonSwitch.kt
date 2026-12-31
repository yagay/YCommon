package com.yagay.common.compose

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** Compact switch matching the host token scale without Material3's oversized touch padding. */
@Composable
fun YCompactSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val progress by animateFloatAsState(if (checked) 1f else 0f, label = "yCompactSwitch")
    val colors = MaterialTheme.colorScheme
    val interactive = if (onCheckedChange != null) {
        Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
    } else {
        Modifier
    }
    Canvas(
        modifier
            .size(width = 36.dp, height = 20.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .then(interactive)
    ) {
        val height = size.height
        val width = size.width
        val radius = height / 2f
        val track = lerp(colors.surfaceVariant, colors.primary, progress)
        drawRoundRect(color = track, cornerRadius = CornerRadius(radius, radius))
        if (progress < 1f) {
            drawRoundRect(
                color = colors.outline.copy(alpha = 0.9f * (1f - progress)),
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width = 1.dp.toPx())
            )
        }
        val inset = 3.dp.toPx()
        val thumb = height - inset * 2f
        val startX = inset + thumb / 2f
        val endX = width - inset - thumb / 2f
        val thumbCenter = Offset(
            x = startX + (endX - startX) * progress,
            y = height / 2f
        )
        drawCircle(color = lerp(colors.onSurfaceVariant, colors.onPrimary, progress), radius = thumb / 2f, center = thumbCenter)
    }
}
