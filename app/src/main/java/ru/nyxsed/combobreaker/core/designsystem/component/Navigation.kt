package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.roundToInt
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

/** Room on each side of a tab's label before the free width is shared. */
private val TabPadding = 6.dp

/** The smallest size of a label, as a part of its usual size. */
private const val MIN_TAB_TEXT_SCALE = 0.75f

/**
 * The tabs of a screen. A tab is as wide as its label needs, and all labels have one size: when
 * they do not fit, all are shrunk alike, and after that the row scrolls.
 *
 * @param position which tab is shown, in tabs: between two whole numbers while the pages move.
 *   The line under the tabs follows it, so it moves together with a swipe.
 * @param tabModifier of the tab at an index.
 */
@Composable
fun ThemedTabRow(
    labels: List<String>,
    position: () -> Float,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hasDivider: Boolean = true,
    tabModifier: (Int) -> Modifier = { Modifier },
) {
    val tokens = MaterialTheme.tokens
    val style = MaterialTheme.typography.titleSmall
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val labelWidths = labels.map { textMeasurer.measure(it, style, maxLines = 1, softWrap = false).size.width }
        val layout = tabWidths(
            labelWidths = labelWidths,
            rowWidth = constraints.maxWidth,
            padding = with(density) { TabPadding.roundToPx() },
            minTextScale = MIN_TAB_TEXT_SCALE,
        )
        val textStyle = style.copy(
            fontSize = style.fontSize * layout.textScale,
            letterSpacing = if (style.letterSpacing.isSpecified) {
                style.letterSpacing * layout.textScale
            } else {
                style.letterSpacing
            },
        )
        // The line under a tab is as wide as its label.
        val lineWidths = labelWidths.map { (it * layout.textScale).toInt() }
        val lineStarts = layout.widths.runningFold(0, Int::plus)
            .zip(layout.widths.zip(lineWidths)) { start, (tab, line) -> start + (tab - line) / 2 }
        // The tab the pages are closest to: it changes half way through a swipe.
        val currentPosition by rememberUpdatedState(position)
        val selectedIndex by remember(labels.size) {
            derivedStateOf { currentPosition().roundToInt().coerceIn(0, labels.lastIndex) }
        }
        val selectedStart = layout.widths.take(selectedIndex).sum()
        val selectedWidth = layout.widths[selectedIndex]
        val scrollState = rememberScrollState()
        LaunchedEffect(selectedStart, selectedWidth, constraints.maxWidth) {
            // In a row that scrolls, the chosen tab is brought to the middle.
            scrollState.animateScrollTo(selectedStart - (constraints.maxWidth - selectedWidth) / 2)
        }
        if (hasDivider) HorizontalDivider(Modifier.align(Alignment.BottomStart))
        Box(Modifier.horizontalScroll(scrollState)) {
            Row(Modifier.selectableGroup()) {
                labels.forEachIndexed { index, label ->
                    Tab(
                        selected = index == selectedIndex,
                        onClick = { onSelected(index) },
                        modifier = tabModifier(index)
                            .width(with(density) { layout.widths[index].toDp() })
                            .heightIn(min = 48.dp),
                        selectedContentColor = tokens.colors.primary,
                        unselectedContentColor = tokens.colors.textSecondary,
                    ) {
                        Text(label, style = textStyle, maxLines = 1, softWrap = false)
                    }
                }
            }
            TabRowDefaults.PrimaryIndicator(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    // Read while the line is placed: a swipe moves it without recomposition.
                    .layout { measurable, constraints ->
                        val at = position().coerceIn(0f, labels.lastIndex.toFloat())
                        val from = at.toInt()
                        val to = minOf(from + 1, labels.lastIndex)
                        val part = at - from
                        val width = lerp(lineWidths[from], lineWidths[to], part)
                        val placeable = measurable.measure(
                            constraints.copy(minWidth = width, maxWidth = width),
                        )
                        layout(width, placeable.height) {
                            placeable.placeRelative(lerp(lineStarts[from], lineStarts[to], part), 0)
                        }
                    }
                    .themeGlow(tokens.shapes.indicator, radius = 4.dp),
                width = Dp.Unspecified,
                height = 3.dp,
                color = tokens.colors.accent,
            )
        }
    }
}
