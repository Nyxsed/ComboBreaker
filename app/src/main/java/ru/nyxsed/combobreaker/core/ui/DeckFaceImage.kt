package ru.nyxsed.combobreaker.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import ru.nyxsed.combobreaker.core.designsystem.component.CARD_ASPECT_RATIO
import ru.nyxsed.combobreaker.core.designsystem.component.CardImage
import ru.nyxsed.combobreaker.core.model.DeckFaceCard

object DeckFaceTestTags {
    /** @param cardCount 0 for the placeholder. */
    fun face(cardCount: Int) = "deck_face_$cardCount"
}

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
    val tag = Modifier.testTag(DeckFaceTestTags.face(faces.size.coerceAtMost(2)))
    if (faces.isEmpty()) {
        Box(modifier.width(width).aspectRatio(CARD_ASPECT_RATIO).then(tag)) {
            CardImage(emptyList(), deckName, Modifier.fillMaxWidth(), compact = true)
        }
    } else {
        // A deck's face is one card or a pair of commanders.
        StackedCards(faces.size.coerceAtMost(2), width, modifier.then(tag)) { index, cardModifier ->
            FaceCard(faces[index], cardModifier)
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
