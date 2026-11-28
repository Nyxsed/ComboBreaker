package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Standard screen frame: top app bar + content.
 * System bar insets are already consumed by the app-level scaffold, so none are applied here.
 *
 * @param isOverArt the content draws a picture that reaches the upper edge of the screen: the
 *   frame grows over the status bar, has no fill of its own, and the bar has no edge. The page
 *   color then comes from the app-level scaffold. The top padding given to the content covers the
 *   status bar and the top bar together.
 */
@Composable
fun ScreenScaffold(
    title: String,
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    isOverArt: Boolean = false,
    content: @Composable (PaddingValues) -> Unit,
) {
    // The app-level scaffold keeps screens below the status bar, and a frame clips what it draws.
    val statusBarHeight = if (isOverArt) {
        WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    } else {
        0.dp
    }
    Scaffold(
        modifier = modifier.growUpwards(statusBarHeight),
        containerColor = if (isOverArt) Color.Transparent else MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = snackbarHost,
        floatingActionButton = floatingActionButton,
        bottomBar = bottomBar,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            ThemedTopBar(
                title,
                modifier = Modifier.padding(top = statusBarHeight),
                onNavigateBack = onNavigateBack,
                actions = actions,
                hasEdge = !isOverArt,
            )
        },
        content = content,
    )
}

/** Makes the element taller by [height], reaching above the place it was given. */
private fun Modifier.growUpwards(height: Dp): Modifier = if (height == 0.dp) {
    this
} else {
    layout { measurable, constraints ->
        val extra = height.roundToPx()
        val placeable = measurable.measure(
            constraints.copy(
                minHeight = constraints.minHeight + extra,
                maxHeight = constraints.maxHeight + extra,
            ),
        )
        layout(placeable.width, placeable.height - extra) { placeable.place(0, -extra) }
    }
}
