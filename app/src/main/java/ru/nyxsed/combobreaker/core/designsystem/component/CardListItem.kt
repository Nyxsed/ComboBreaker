package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens
import ru.nyxsed.combobreaker.core.ui.mana.ManaCost

/** Small enough to keep list rows low: about 45 dp high. */
val CardThumbnailWidth: Dp = 32.dp

/** Long costs wrap inside this width, so the name keeps its room. */
private val ManaCostMaxWidth = 116.dp

/**
 * A card in a compact list: a small picture, the name and what the list needs. Deliberately
 * without decorations: only the theme's colors and type. By default the picture has no action of
 * its own, so taps on it act on the whole row.
 *
 * @param headline the text of the row, usually the card name with a quantity.
 * @param manaCost in Scryfall notation, shown at the end of the row.
 * @param onImageClick separate action of the picture.
 * @param containerColor of the row, e.g. of a chosen one.
 */
@Composable
fun CardListItem(
    cardName: String,
    imageUrls: List<String>,
    modifier: Modifier = Modifier,
    headline: String = cardName,
    manaCost: String? = null,
    imageWidth: Dp = CardThumbnailWidth,
    onImageClick: (() -> Unit)? = null,
    imageClickLabel: String? = null,
    imageModifier: Modifier = Modifier,
    supportingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    containerColor: Color = Color.Transparent,
    headlineMaxLines: Int = 3,
) {
    val tokens = MaterialTheme.tokens
    Row(
        // The row is read and found as one element.
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .fillMaxWidth()
            .background(containerColor)
            .heightIn(min = 52.dp)
            .padding(horizontal = Spacing.m, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CardImage(
            urls = imageUrls,
            cardName = cardName,
            modifier = imageModifier.width(imageWidth),
            compact = true,
            onClick = onImageClick,
            onClickLabel = imageClickLabel,
        )
        Column(Modifier.weight(1f)) {
            Text(
                headline,
                style = MaterialTheme.typography.bodyLarge,
                color = tokens.colors.textPrimary,
                maxLines = headlineMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (supportingContent != null) {
                CompositionLocalProvider(
                    androidx.compose.material3.LocalContentColor provides tokens.colors.textSecondary,
                    androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.bodyMedium,
                ) { supportingContent() }
            }
        }
        if (!manaCost.isNullOrBlank()) {
            ManaCost(manaCost, Modifier.widthIn(max = ManaCostMaxWidth), symbolSize = 16.sp)
        }
        trailingContent?.invoke()
    }
}
