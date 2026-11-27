package ru.nyxsed.combobreaker.feature.deckcoach.data.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import ru.nyxsed.combobreaker.core.data.image.ScryfallCardImageSource
import ru.nyxsed.combobreaker.core.network.RequestSpacingInterceptor
import ru.nyxsed.combobreaker.feature.deckcoach.data.repository.OfflineDeckCoachRepository
import ru.nyxsed.combobreaker.feature.deckcoach.data.repository.ScryfallCardCatalog
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardCatalog
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.DeckCoachRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DeckCoachDataModule {

    @Binds
    @Singleton
    abstract fun bindDeckCoachRepository(impl: OfflineDeckCoachRepository): DeckCoachRepository
}

/** Separate from the other bindings so that tests never call Scryfall. */
@Module
@InstallIn(SingletonComponent::class)
object CardCatalogModule {

    /** Scryfall asks for at most ten requests per second; the app stays well below. */
    private const val INTERVAL_MILLIS = 150L

    @Provides
    @Singleton
    fun provideCardCatalog(shared: OkHttpClient): CardCatalog = ScryfallCardCatalog(
        shared.newBuilder()
            .addInterceptor(RequestSpacingInterceptor(ScryfallCardImageSource.API_HOST, INTERVAL_MILLIS))
            .build(),
    )
}
