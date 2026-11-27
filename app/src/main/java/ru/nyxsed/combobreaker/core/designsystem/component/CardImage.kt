package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.theme.CardPictureShape
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing

/** Width to height of a Magic card. */
const val CARD_ASPECT_RATIO = 63f / 88f

private enum class PictureState { LOADING, LOADED, UNAVAILABLE }

/**
 * Card picture that never gets in the way: while loading, offline or for an unknown card it is a
 * card-shaped placeholder. The picture is shown whole (never cropped or stretched). Pictures
 * come from the shared loader, so a picture seen once is also shown offline.
 *
 * @param urls candidates, best first.
 * @param compact a thumbnail: placeholders are reduced to fit a small size.
 * @param enlargeOnClick a loaded picture can be tapped to see it large (ignored with [onClick]).
 * @param onClick action of the picture; works also while there is no picture.
 * @param onClickLabel what [onClick] does, for accessibility.
 * @param allowRetry offer to load again after a failure.
 *
 * Without [onClick] and enlarging, taps go to whatever contains the picture.
 */
@Composable
fun CardImage(
    urls: List<String>,
    cardName: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    enlargeOnClick: Boolean = !compact,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    allowRetry: Boolean = false,
) {
    var retry by remember(urls) { mutableIntStateOf(0) }
    var attempt by remember(urls, retry) { mutableIntStateOf(0) }
    var state by remember(urls, retry) {
        mutableStateOf(if (urls.isEmpty()) PictureState.UNAVAILABLE else PictureState.LOADING)
    }
    var isEnlarged by remember(urls) { mutableStateOf(false) }
    val url = urls.getOrNull(attempt)
    val description = stringResource(R.string.card_image_description, cardName)
    val clickModifier = when {
        onClick != null -> Modifier
            .clickable(onClickLabel = onClickLabel ?: description, onClick = onClick)
            .semantics { contentDescription = description }
        enlargeOnClick && state == PictureState.LOADED ->
            Modifier.clickable(onClickLabel = description) { isEnlarged = true }
        else -> Modifier
    }

    Box(
        modifier = modifier
            .aspectRatio(CARD_ASPECT_RATIO)
            .clip(CardPictureShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(clickModifier),
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            PictureState.LOADING -> CircularProgressIndicator(
                modifier = Modifier.size(if (compact) 14.dp else 28.dp),
                strokeWidth = 2.dp,
            )
            PictureState.UNAVAILABLE -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier = Modifier.padding(if (compact) 2.dp else Spacing.xs),
            ) {
                Text(
                    text = if (compact) "?" else stringResource(R.string.card_image_placeholder),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (allowRetry && urls.isNotEmpty()) {
                    TextButton(onClick = { retry++ }) { Text(stringResource(R.string.action_retry)) }
                }
            }
            PictureState.LOADED -> Unit
        }
        if (url != null && state != PictureState.UNAVAILABLE) {
            key(retry) {
                AsyncImage(
                    model = url,
                    // With onClick the box already has the description.
                    contentDescription = description.takeIf { state == PictureState.LOADED && onClick == null },
                    contentScale = ContentScale.Fit,
                    onSuccess = { state = PictureState.LOADED },
                    onError = {
                        if (attempt < urls.lastIndex) attempt++ else state = PictureState.UNAVAILABLE
                    },
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
    }

    if (isEnlarged && url != null) {
        Dialog(onDismissRequest = { isEnlarged = false }) {
            AsyncImage(
                model = url,
                contentDescription = description,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(CARD_ASPECT_RATIO)
                    .clickable { isEnlarged = false },
            )
        }
    }
}
