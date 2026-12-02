package ru.nyxsed.combobreaker.core.data.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import ru.nyxsed.combobreaker.core.data.image.ScryfallCardImageSource
import ru.nyxsed.combobreaker.core.data.scryfall.ScryfallCardDataSource
import ru.nyxsed.combobreaker.core.domain.integration.CardDataSource
import ru.nyxsed.combobreaker.core.domain.integration.CardSetSource
import ru.nyxsed.combobreaker.core.network.RequestSpacingInterceptor
import javax.inject.Singleton

/** Separate from the other bindings so that tests never call Scryfall. */
@Module
@InstallIn(SingletonComponent::class)
object ScryfallModule {

    /** Scryfall asks for at most ten requests per second; the app stays well below. */
    private const val INTERVAL_MILLIS = 150L

    @Provides
    @Singleton
    fun provideScryfall(shared: OkHttpClient): ScryfallCardDataSource = ScryfallCardDataSource(
        shared.newBuilder()
            .addInterceptor(RequestSpacingInterceptor(ScryfallCardImageSource.API_HOST, INTERVAL_MILLIS))
            .build(),
    )

    @Provides
    fun provideCardDataSource(scryfall: ScryfallCardDataSource): CardDataSource = scryfall

    @Provides
    fun provideCardSetSource(scryfall: ScryfallCardDataSource): CardSetSource = scryfall
}
