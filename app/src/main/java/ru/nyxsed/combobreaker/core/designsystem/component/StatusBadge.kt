package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens

enum class BadgeStyle {
    /** A state worth noticing, e.g. "Active" or "Saved". */
    ACCENT,

    /** A plain fact, e.g. a format or a count. */
    NEUTRAL,

    WARNING,

    /** Something is broken and needs fixing, e.g. a plan the deck can no longer serve. */
    ERROR,
}

/** A small label in the shape of the theme, with an optional icon. */
@Composable
fun StatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    style: BadgeStyle = BadgeStyle.ACCENT,
    icon: ImageVector? = null,
) {
    val tokens = MaterialTheme.tokens
    val (container, content, edge) = when (style) {
        BadgeStyle.ACCENT -> Triple(tokens.colors.selected, tokens.colors.onSelected, tokens.effects.selectedBorder)
        BadgeStyle.NEUTRAL -> Triple(tokens.colors.surfaceVariant, tokens.colors.textPrimary, tokens.colors.border)
        BadgeStyle.WARNING ->
            Triple(tokens.colors.warningContainer, tokens.colors.onWarningContainer, tokens.colors.warning)
        BadgeStyle.ERROR ->
            Triple(tokens.colors.errorContainer, tokens.colors.onErrorContainer, tokens.colors.error)
    }
    Surface(
        modifier = modifier,
        shape = tokens.shapes.badge,
        color = container,
        contentColor = content,
        border = BorderStroke(tokens.shapes.borderWidth, edge),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.s, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(text = text, style = tokens.typography.technicalLabel)
        }
    }
}
