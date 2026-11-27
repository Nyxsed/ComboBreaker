package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.core.designsystem.effect.focusFrame
import ru.nyxsed.combobreaker.core.designsystem.effect.themeGlow
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens

/*
 * The buttons of the app. Their shape, colors, focus frame and glow come from the theme.
 */

private val ButtonMinHeight = 44.dp
private val CompactPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
private val TextPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)

/** The main action of a screen or a step; the only button that glows. */
@Composable
fun PrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val tokens = MaterialTheme.tokens
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val shape = tokens.shapes.button
    Button(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = ButtonMinHeight)
            .themeGlow(shape, radius = 6.dp, strength = if (!enabled) 0f else if (isPressed) 2.2f else 1f)
            .focusFrame(interactions, shape),
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = tokens.colors.action,
            contentColor = tokens.colors.onAction,
            disabledContainerColor = tokens.colors.disabledContainer,
            disabledContentColor = tokens.colors.textDisabled,
        ),
        contentPadding = CompactPadding,
        interactionSource = interactions,
        content = content,
    )
}

/** An action next to the main one: outlined. */
@Composable
fun SecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val tokens = MaterialTheme.tokens
    val interactions = remember { MutableInteractionSource() }
    val shape = tokens.shapes.button
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = ButtonMinHeight)
            .focusFrame(interactions, shape),
        enabled = enabled,
        shape = shape,
        border = BorderStroke(
            tokens.shapes.borderWidth,
            if (enabled) tokens.colors.primary else tokens.colors.disabledContainer,
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = tokens.colors.primary,
            disabledContentColor = tokens.colors.textDisabled,
        ),
        contentPadding = CompactPadding,
        interactionSource = interactions,
        content = content,
    )
}

/** A light action: text only, e.g. in dialogs and rows. */
@Composable
fun TertiaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val tokens = MaterialTheme.tokens
    val interactions = remember { MutableInteractionSource() }
    val shape = tokens.shapes.button
    TextButton(
        onClick = onClick,
        modifier = modifier.focusFrame(interactions, shape),
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.textButtonColors(
            contentColor = tokens.colors.primary,
            disabledContentColor = tokens.colors.textDisabled,
        ),
        contentPadding = TextPadding,
        interactionSource = interactions,
        content = content,
    )
}

/** An action that loses something. Its text must say what; the color only supports it. */
@Composable
fun DestructiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val tokens = MaterialTheme.tokens
    val interactions = remember { MutableInteractionSource() }
    val shape = tokens.shapes.button
    Button(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = ButtonMinHeight)
            .focusFrame(interactions, shape),
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = tokens.colors.errorContainer,
            contentColor = tokens.colors.onErrorContainer,
            disabledContainerColor = tokens.colors.disabledContainer,
            disabledContentColor = tokens.colors.textDisabled,
        ),
        contentPadding = CompactPadding,
        interactionSource = interactions,
        content = content,
    )
}

/** A button of one icon; the icon needs a content description. */
@Composable
fun ThemedIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val tokens = MaterialTheme.tokens
    val interactions = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        modifier = modifier.focusFrame(interactions, tokens.shapes.button),
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(disabledContentColor = tokens.colors.textDisabled),
        interactionSource = interactions,
        content = content,
    )
}

/** The main action of a list, floating over it. */
@Composable
fun PrimaryFloatingButton(onClick: () -> Unit, text: String, icon: ImageVector, modifier: Modifier = Modifier) {
    val tokens = MaterialTheme.tokens
    val interactions = remember { MutableInteractionSource() }
    val shape = tokens.shapes.button
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier
            .themeGlow(shape, radius = 7.dp)
            .focusFrame(interactions, shape),
        icon = { Icon(icon, contentDescription = null) },
        text = { Text(text) },
        shape = shape,
        containerColor = tokens.colors.action,
        contentColor = tokens.colors.onAction,
        interactionSource = interactions,
    )
}
