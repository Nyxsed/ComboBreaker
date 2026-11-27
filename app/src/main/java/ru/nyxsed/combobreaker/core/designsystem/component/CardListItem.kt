package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.layout.width
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Small enough to keep list rows low: about 45 dp high. */
val CardThumbnailWidth: Dp = 32.dp

/**
 * A card in a list: a small picture next to the text. By default the picture has no action of its
 * own, so taps on it act on the whole row.
 *
 * @param headline the text of the row, usually the card name with a quantity.
 * @param onImageClick separate action of the picture.
 */
@Composable
fun CardListItem(
    cardName: String,
    imageUrls: List<String>,
    modifier: Modifier = Modifier,
    headline: String = cardName,
    imageWidth: Dp = CardThumbnailWidth,
    onImageClick: (() -> Unit)? = null,
    imageClickLabel: String? = null,
    imageModifier: Modifier = Modifier,
    supportingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    colors: ListItemColors = ListItemDefaults.colors(),
) {
    ListItem(
        modifier = modifier,
        colors = colors,
        leadingContent = {
            CardImage(
                urls = imageUrls,
                cardName = cardName,
                modifier = imageModifier.width(imageWidth),
                compact = true,
                onClick = onImageClick,
                onClickLabel = imageClickLabel,
            )
        },
        headlineContent = { Text(headline) },
        supportingContent = supportingContent,
        trailingContent = trailingContent,
    )
}
