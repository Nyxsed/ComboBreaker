package ru.nyxsed.combobreaker.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.core.designsystem.component.CARD_ASPECT_RATIO
import ru.nyxsed.combobreaker.core.designsystem.theme.CardPictureShape
import androidx.compose.foundation.layout.aspectRatio

/** At most so many cards can be told apart in the space of one. */
const val MAX_STACKED_CARDS = 3

/** Size of each card of a pile relative to the space of one card. */
private fun cardFraction(count: Int): Float = when (count) {
    1 -> 1f
    2 -> 0.84f
    else -> 0.72f
}

/**
 * Pictures of several cards in the space of exactly one: they overlap along the diagonal, the
 * first one peeking out from under the next.
 *
 * @param count how many cards there are; only the first [MAX_STACKED_CARDS] are drawn.
 * @param card draws the card of the given index into the modifier's width.
 */
@Composable
fun StackedCards(
    count: Int,
    width: Dp,
    modifier: Modifier = Modifier,
    card: @Composable (index: Int, modifier: Modifier) -> Unit,
) {
    val shown = count.coerceAtMost(MAX_STACKED_CARDS)
    Box(
        modifier
            .width(width)
            .aspectRatio(CARD_ASPECT_RATIO),
    ) {
        for (index in 0 until shown) {
            // From the top left corner (-1) to the bottom right one (1).
            val position = if (shown == 1) 0f else 2f * index / (shown - 1) - 1f
            val placed = Modifier
                .fillMaxWidth(cardFraction(shown))
                .align(BiasAlignment(position, position))
            card(index, if (index == 0) placed else placed.shadow(4.dp, CardPictureShape))
        }
    }
}
