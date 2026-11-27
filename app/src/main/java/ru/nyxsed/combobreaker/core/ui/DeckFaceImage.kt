package ru.nyxsed.combobreaker.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.core.designsystem.component.CARD_ASPECT_RATIO
import ru.nyxsed.combobreaker.core.designsystem.component.CardImage
import ru.nyxsed.combobreaker.core.designsystem.theme.CardPictureShape
import ru.nyxsed.combobreaker.core.model.DeckFaceCard

object DeckFaceTestTags {
    /** @param cardCount 0 for the placeholder. */
    fun face(cardCount: Int) = "deck_face_$cardCount"
}

/** Size of each card of a pair relative to the space of one card. */
private const val PAIR_CARD_FRACTION = 0.84f

/**
 * The picture that represents a deck. It always takes the space of exactly one card: a pair of
 * commanders is drawn overlapping, the first one peeking out from under the second.
 *
 * @param deckName describes the placeholder of a deck without a face.
 */
@Composable
fun DeckFaceImage(
    faces: List<DeckFaceCard>,
    deckName: String,
    width: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .width(width)
            .aspectRatio(CARD_ASPECT_RATIO)
            .testTag(DeckFaceTestTags.face(faces.size.coerceAtMost(2))),
    ) {
        when (faces.size) {
            0 -> CardImage(emptyList(), deckName, Modifier.fillMaxWidth(), compact = true)
            1 -> FaceCard(faces[0], Modifier.fillMaxWidth())
            else -> {
                FaceCard(faces[0], Modifier.fillMaxWidth(PAIR_CARD_FRACTION).align(Alignment.TopStart))
                FaceCard(
                    faces[1],
                    Modifier
                        .fillMaxWidth(PAIR_CARD_FRACTION)
                        .align(Alignment.BottomEnd)
                        .shadow(4.dp, CardPictureShape),
                )
            }
        }
    }
}

@Composable
private fun FaceCard(face: DeckFaceCard, modifier: Modifier) {
    CardImage(
        urls = rememberCardImageUrls(face.name, face.printing),
        cardName = face.name,
        modifier = modifier,
        compact = true,
    )
}
