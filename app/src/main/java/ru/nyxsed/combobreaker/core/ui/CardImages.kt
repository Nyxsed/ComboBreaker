package ru.nyxsed.combobreaker.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import ru.nyxsed.combobreaker.core.domain.integration.CardImageSource
import ru.nyxsed.combobreaker.core.model.CardPrinting

/**
 * The app's [CardImageSource], provided once at the root so that any card list can show pictures.
 * Without it (previews) every card has the placeholder.
 */
val LocalCardImageSource = staticCompositionLocalOf<CardImageSource> {
    object : CardImageSource {
        override fun imageUrls(cardName: String, printing: CardPrinting): List<String> = emptyList()
    }
}

/**
 * Picture candidates of a card. The same card and printing always give the same URLs, so all
 * screens share one cached picture.
 */
@Composable
fun rememberCardImageUrls(cardName: String, printing: CardPrinting = CardPrinting.Unknown): List<String> {
    val source = LocalCardImageSource.current
    return remember(source, cardName, printing) { source.imageUrls(cardName, printing) }
}
