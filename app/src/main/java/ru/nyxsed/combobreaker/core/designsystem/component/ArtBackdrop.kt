package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens

/** Enlargement of the art, and which part of the card stays in view. */
private const val ART_SCALE = 1.35f
private const val ART_VERTICAL_BIAS = -0.55f

/**
 * The art behind the top of a page: an enlarged, half-transparent copy of a card picture, from
 * the upper edge of the screen to the end of the page's header. The theme's gradient ends in the
 * color of the page, so the art fades out without an edge.
 *
 * It takes no room and draws above its own place, under the top bar and the status bar (use
 * `ScreenScaffold(isOverArt = true)`), and moves up as the page is scrolled.
 *
 * @param url of the picture; without one only the gradient is drawn.
 * @param heightAbove of what lies above the place of the backdrop.
 * @param headerHeight how far below its place the art reaches, in pixels.
 * @param scrolled how far the page is scrolled, in pixels. Both are read while the backdrop is
 *   placed, so scrolling does not recompose it.
 */
@Composable
fun ArtBackdrop(url: String?, heightAbove: Dp, headerHeight: () -> Int, scrolled: () -> Int) {
    val tokens = MaterialTheme.tokens
    Box(
        Modifier
            .layout { measurable, constraints ->
                val above = heightAbove.roundToPx()
                val placeable = measurable.measure(
                    Constraints.fixed(constraints.maxWidth, above + headerHeight()),
                )
                layout(constraints.maxWidth, 0) { placeable.place(0, -above - scrolled()) }
            }
            .clipToBounds(),
    ) {
        if (url != null) {
            AsyncImage(
                model = url,
                // Decoration only: the picture in front is what gets described.
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0f, ART_VERTICAL_BIAS),
                alpha = tokens.effects.headerArtAlpha,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = ART_SCALE
                        scaleY = ART_SCALE
                    },
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(tokens.effects.headerOverlay)),
        )
    }
}
