package ru.nyxsed.combobreaker.core.designsystem.effect

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens

private const val GLOW_LAYERS = 4
private const val GLOW_ALPHA = 0.16f

/**
 * A soft light around [shape] in the theme's glow color; nothing in themes without glow. Only
 * for main actions, chosen tabs and key figures — never for ordinary text.
 *
 * @param strength 0 turns it off, above 1 makes it brighter (e.g. while pressed).
 */
fun Modifier.themeGlow(shape: Shape, radius: Dp = 8.dp, strength: Float = 1f): Modifier = composed {
    val color = MaterialTheme.tokens.effects.glow
    if (color == null || strength <= 0f) {
        this
    } else {
        drawBehind {
            val outline = shape.createOutline(size, layoutDirection, this)
            // Wider and fainter strokes under narrower ones: a blur that needs no blur filter.
            for (layer in GLOW_LAYERS downTo 1) {
                drawOutline(
                    outline = outline,
                    color = color.copy(alpha = (GLOW_ALPHA * strength / layer).coerceAtMost(1f)),
                    style = Stroke(width = radius.toPx() * 2 * layer / GLOW_LAYERS),
                )
            }
        }
    }
}

/** A clear frame around the element that has the keyboard or D-pad focus. */
@Composable
fun Modifier.focusFrame(interactionSource: InteractionSource, shape: Shape): Modifier {
    val isFocused by interactionSource.collectIsFocusedAsState()
    return if (isFocused) border(2.dp, MaterialTheme.tokens.effects.focusBorder, shape) else this
}
