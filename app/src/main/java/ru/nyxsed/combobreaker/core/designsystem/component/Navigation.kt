package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.effect.focusFrame
import ru.nyxsed.combobreaker.core.designsystem.effect.themeGlow
import ru.nyxsed.combobreaker.core.designsystem.theme.Ornament
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens

/* The bars and tabs of the app. */

/** The line under a top bar, drawn as the theme's ornament asks. */
@Composable
private fun Modifier.barEdge(atTop: Boolean): Modifier {
    val tokens = MaterialTheme.tokens
    val line = tokens.colors.divider
    val accent = tokens.colors.accent
    return drawBehind {
        val thin = 1.dp.toPx()
        val y = if (atTop) 0f else size.height - thin
        drawRect(line, Offset(0f, y), Size(size.width, thin))
        when (tokens.ornament) {
            Ornament.NONE -> Unit
            // A thick rounded stroke of the accent.
            Ornament.CAPSULE -> {
                val height = 4.dp.toPx()
                val top = if (atTop) 0f else size.height - height
                drawRoundRect(
                    accent,
                    topLeft = Offset(16.dp.toPx(), top),
                    size = Size(size.width * 0.34f, height),
                    cornerRadius = CornerRadius(height / 2),
                )
            }
            // A short bright segment and a tick, like the frame of a display.
            Ornament.HUD -> {
                val height = 2.dp.toPx()
                val top = if (atTop) 0f else size.height - height
                drawRect(accent, Offset(0f, top), Size(size.width * 0.22f, height))
                drawRect(accent, Offset(size.width * 0.22f + 6.dp.toPx(), top), Size(10.dp.toPx(), height))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemedTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    hasEdge: Boolean = true,
) {
    val tokens = MaterialTheme.tokens
    TopAppBar(
        title = {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = if (hasEdge) modifier.barEdge(atTop = false) else modifier,
        navigationIcon = {
            if (onNavigateBack != null) {
                ThemedIconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                    )
                }
            }
        },
        actions = actions,
        windowInsets = WindowInsets(0),
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = tokens.colors.surfaceElevated,
            titleContentColor = tokens.colors.textPrimary,
            navigationIconContentColor = tokens.colors.textPrimary,
            actionIconContentColor = tokens.colors.textPrimary,
        ),
    )
}

data class ThemedNavigationItem(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit,
    val modifier: Modifier = Modifier,
)

/**
 * The bottom bar. The chosen tab is marked by a shaped plate behind its icon and a heavier
 * label, so it is not told by color alone.
 *
 * @param insets of the system navigation bar; none in a preview.
 */
@Composable
fun ThemedBottomNavigation(
    items: List<ThemedNavigationItem>,
    modifier: Modifier = Modifier,
    insets: WindowInsets = WindowInsets.navigationBars,
) {
    val tokens = MaterialTheme.tokens
    Surface(color = tokens.colors.surfaceElevated, contentColor = tokens.colors.textSecondary, modifier = modifier) {
        Row(
            Modifier
                .barEdge(atTop = true)
                .windowInsetsPadding(insets)
                .selectableGroup()
                .fillMaxWidth(),
        ) {
            items.forEach { item -> NavigationCell(item, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun NavigationCell(item: ThemedNavigationItem, modifier: Modifier) {
    val tokens = MaterialTheme.tokens
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val shape = tokens.shapes.indicator
    Column(
        modifier = modifier
            .then(item.modifier)
            .selectable(
                selected = item.selected,
                interactionSource = interactions,
                indication = androidx.compose.material3.ripple(),
                role = Role.Tab,
                onClick = item.onClick,
            )
            .focusFrame(interactions, shape)
            .heightIn(min = 64.dp)
            .padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        val plate = if (item.selected) {
            Modifier
                .themeGlow(shape, radius = 5.dp, strength = if (isPressed) 2f else 1f)
                .clip(shape)
                .background(tokens.colors.selected)
                .border(tokens.shapes.borderWidth, tokens.effects.selectedBorder, shape)
        } else {
            Modifier
        }
        Box(plate.padding(horizontal = 16.dp, vertical = 3.dp)) {
            Icon(
                item.icon,
                contentDescription = null,
                tint = if (item.selected) tokens.colors.onSelected else tokens.colors.textSecondary,
            )
        }
        // Five labels share the width: with large text a long one shrinks instead of being cut.
        val labelStyle = MaterialTheme.typography.labelMedium.copy(
            fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium,
            color = if (item.selected) tokens.colors.textPrimary else tokens.colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        BasicText(
            item.label,
            modifier = Modifier.fillMaxWidth(),
            style = labelStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = labelStyle.fontSize),
        )
    }
}

/** The tabs of a screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemedTabRow(
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    hasDivider: Boolean = true,
    tabs: @Composable () -> Unit,
) {
    val tokens = MaterialTheme.tokens
    PrimaryTabRow(
        selectedTabIndex = selectedIndex,
        modifier = modifier,
        containerColor = Color.Transparent,
        contentColor = tokens.colors.textPrimary,
        divider = { if (hasDivider) HorizontalDivider() },
        indicator = {
            TabRowDefaults.PrimaryIndicator(
                modifier = Modifier
                    .tabIndicatorOffset(selectedIndex, matchContentSize = true)
                    .themeGlow(tokens.shapes.indicator, radius = 4.dp),
                width = androidx.compose.ui.unit.Dp.Unspecified,
                height = 3.dp,
                color = tokens.colors.accent,
            )
        },
        tabs = tabs,
    )
}

@Composable
fun ThemedTab(selected: Boolean, onClick: () -> Unit, text: String, modifier: Modifier = Modifier) {
    val tokens = MaterialTheme.tokens
    Tab(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        selectedContentColor = tokens.colors.primary,
        unselectedContentColor = tokens.colors.textSecondary,
        text = {
            Text(
                text,
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                // One line for every tab: a long label shrinks instead of making its tab taller.
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 10.sp,
                    maxFontSize = MaterialTheme.typography.titleSmall.fontSize,
                ),
            )
        },
    )
}
