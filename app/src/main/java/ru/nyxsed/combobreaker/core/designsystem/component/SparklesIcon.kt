package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.core.designsystem.theme.IconInk

/**
 * Three four-pointed stars, the usual sign of generation by a neural network. Drawn here because
 * the core icon set has none. It is tinted by whatever shows it.
 */
val SparklesIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Sparkles",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    )
        .path(fill = SolidColor(IconInk)) {
            star(centerX = 9f, centerY = 13f, radius = 8f)
            star(centerX = 18f, centerY = 6f, radius = 4.5f)
            star(centerX = 18.5f, centerY = 18.5f, radius = 3f)
        }
        .build()
}

/** A star with four points and sides curved towards its center. */
private fun PathBuilder.star(centerX: Float, centerY: Float, radius: Float) {
    val waist = radius * 0.18f
    moveTo(centerX, centerY - radius)
    quadTo(centerX + waist, centerY - waist, centerX + radius, centerY)
    quadTo(centerX + waist, centerY + waist, centerX, centerY + radius)
    quadTo(centerX - waist, centerY + waist, centerX - radius, centerY)
    quadTo(centerX - waist, centerY - waist, centerX, centerY - radius)
    close()
}
