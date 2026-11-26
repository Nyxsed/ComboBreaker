package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing

/** Width to height of a Magic card. */
private const val CARD_ASPECT_RATIO = 63f / 88f

/**
 * Card picture that never gets in the way: while loading, offline or for an unknown card it is a
 * plain card-shaped placeholder. A loaded picture can be tapped to see it large.
 * The picture is shown whole (never cropped).
 *
 * @param urls candidates, best first.
 */
@Composable
fun CardImage(
    urls: List<String>,
    cardName: String,
    modifier: Modifier = Modifier,
) {
    var attempt by remember(urls) { mutableIntStateOf(0) }
    var isLoaded by remember(urls) { mutableStateOf(false) }
    var isEnlarged by remember(urls) { mutableStateOf(false) }
    val url = urls.getOrNull(attempt)
    val description = stringResource(R.string.card_image_description, cardName)

    Box(
        modifier = modifier
            .aspectRatio(CARD_ASPECT_RATIO)
            .clip(MaterialTheme.shapes.extraSmall)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = isLoaded, onClickLabel = description) { isEnlarged = true },
        contentAlignment = Alignment.Center,
    ) {
        if (!isLoaded) {
            Text(
                text = stringResource(R.string.card_image_placeholder),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(Spacing.xs),
            )
        }
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = if (isLoaded) description else null,
                contentScale = ContentScale.Fit,
                onSuccess = { isLoaded = true },
                onError = { if (attempt < urls.lastIndex) attempt++ },
                modifier = Modifier.aspectRatio(CARD_ASPECT_RATIO),
            )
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
