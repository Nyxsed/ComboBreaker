package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import ru.nyxsed.combobreaker.core.designsystem.effect.focusFrame
import ru.nyxsed.combobreaker.core.designsystem.effect.themeGlow
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens

/*
 * The cards (panels) of the app. Their corners, borders and gradients come from the theme.
 */

@Composable
private fun ThemedCard(
    modifier: Modifier,
    onClick: (() -> Unit)?,
    colors: CardColors,
    border: BorderStroke?,
    elevated: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = MaterialTheme.tokens
    val shape = tokens.shapes.card
    val elevation = CardDefaults.cardElevation(
        defaultElevation = if (elevated) tokens.shapes.cardElevation else tokens.shapes.cardElevation * 0,
    )
    if (onClick == null) {
        Card(modifier = modifier, shape = shape, colors = colors, elevation = elevation, border = border, content = content)
    } else {
        val interactions = remember { MutableInteractionSource() }
        Card(
            onClick = onClick,
            modifier = modifier.focusFrame(interactions, shape),
            shape = shape,
            colors = colors,
            elevation = elevation,
            border = border,
            interactionSource = interactions,
            content = content,
        )
    }
}

/** The ordinary panel of content, e.g. a deck, a combo or a candidate. */
@Composable
fun ContentCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = MaterialTheme.tokens
    ThemedCard(
        modifier = modifier,
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = tokens.colors.cardBackground,
            contentColor = tokens.colors.textPrimary,
        ),
        border = BorderStroke(tokens.shapes.borderWidth, tokens.colors.border),
        elevated = true,
        content = content,
    )
}

/**
 * The panel that matters most on a screen, such as the chosen theme: a gradient of the theme and
 * the border of a chosen element.
 *
 * @param glows the panel is lit in themes with glow.
 */
@Composable
fun HighlightCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    glows: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = MaterialTheme.tokens
    ThemedCard(
        modifier = if (glows) modifier.themeGlow(tokens.shapes.card, strength = 0.7f) else modifier,
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent, contentColor = tokens.colors.textPrimary),
        border = BorderStroke(tokens.shapes.borderWidth, tokens.effects.selectedBorder),
        elevated = false,
    ) {
        Column(Modifier.background(Brush.linearGradient(tokens.effects.cardGradient)), content = content)
    }
}

/** A quiet panel of explanations and side information. */
@Composable
fun InfoCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = MaterialTheme.tokens
    ThemedCard(
        modifier = modifier,
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = tokens.colors.surface,
            contentColor = tokens.colors.textPrimary,
        ),
        border = BorderStroke(tokens.shapes.borderWidth, tokens.colors.divider),
        elevated = false,
        content = content,
    )
}
