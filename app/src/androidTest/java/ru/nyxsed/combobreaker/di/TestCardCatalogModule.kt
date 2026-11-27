package ru.nyxsed.combobreaker.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.feature.deckcoach.data.di.CardCatalogModule
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardCatalog
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLegality
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLookup
import javax.inject.Singleton

/** UI tests never call Scryfall: the card database knows one made-up card. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [CardCatalogModule::class])
object TestCardCatalogModule {

    const val KNOWN_CARD = "Test Duress"

    @Provides
    @Singleton
    fun provideCardCatalog(): CardCatalog = object : CardCatalog {
        override suspend fun find(name: String): CardLookup = if (name == KNOWN_CARD) {
            CardLookup.Found(
                name = KNOWN_CARD,
                oracleId = null,
                typeLine = "Sorcery",
                colorIdentity = emptySet(),
                legalities = DeckFormat.entries.associateWith { CardLegality.LEGAL },
                pageUrl = null,
            )
        } else {
            CardLookup.NotFound
        }
    }
}
