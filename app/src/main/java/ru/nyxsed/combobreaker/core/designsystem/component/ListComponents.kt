package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.core.designsystem.theme.Ornament
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens

/** Header of a group inside a list ("Main deck", "Matchups", ...), ornamented by the theme. */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    val tokens = MaterialTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        OrnamentMark()
        Text(
            text = text,
            style = tokens.typography.sectionTitle,
            color = tokens.colors.primary,
            modifier = Modifier.semantics { heading() },
        )
        // A line that carries the eye along the section.
        Box(
            Modifier
                .weight(1f)
                .height(if (tokens.ornament == Ornament.SLANT) 2.dp else 1.dp)
                .drawBehind {
                    drawRect(if (tokens.ornament == Ornament.NONE) tokens.colors.divider else tokens.colors.border)
                },
        )
    }
}

/** The small mark before a header; nothing in a theme without ornaments. */
@Composable
private fun OrnamentMark() {
    val tokens = MaterialTheme.tokens
    val accent = tokens.colors.accent
    when (tokens.ornament) {
        Ornament.NONE -> Unit
        Ornament.SLANT -> Box(
            Modifier
                .width(14.dp)
                .height(16.dp)
                .drawBehind {
                    // Two slanted bars.
                    listOf(0f, 0.5f).forEach { shift ->
                        val bar = Path().apply {
                            moveTo(size.width * (shift + 0.2f), 0f)
                            lineTo(size.width * (shift + 0.5f), 0f)
                            lineTo(size.width * (shift + 0.3f), size.height)
                            lineTo(size.width * shift, size.height)
                            close()
                        }
                        drawPath(bar, accent)
                    }
                },
        )
        Ornament.HUD -> Box(
            Modifier
                .size(8.dp)
                .drawBehind {
                    drawRect(accent, Offset.Zero, Size(size.width, size.height))
                },
        )
    }
}
