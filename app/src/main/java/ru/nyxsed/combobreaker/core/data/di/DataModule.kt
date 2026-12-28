package ru.nyxsed.combobreaker.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ru.nyxsed.combobreaker.core.data.image.ScryfallCardImageSource
import ru.nyxsed.combobreaker.core.data.repository.DefaultAppThemeRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineCardRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineComboRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineDeckRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineMatchGameRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineMatchupCommentRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineMatchupRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineMetagameRepository
import ru.nyxsed.combobreaker.core.data.repository.OfflineWishlistAuctionRepository
import ru.nyxsed.combobreaker.core.data.repository.RoomCardPriceCacheRepository
import ru.nyxsed.combobreaker.core.domain.integration.CardImageSource
import ru.nyxsed.combobreaker.core.domain.repository.CardPriceCacheRepository
import ru.nyxsed.combobreaker.core.domain.repository.CardRepository
import ru.nyxsed.combobreaker.core.domain.repository.ComboRepository
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchGameRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupCommentRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.domain.repository.MetagameRepository
import ru.nyxsed.combobreaker.core.domain.repository.WishlistAuctionRepository
import ru.nyxsed.combobreaker.core.domain.repository.AppThemeRepository
import javax.inject.Singleton

/** Binds domain repository interfaces to their data-layer implementations. */
@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {

    @Binds
    abstract fun bindCardImageSource(impl: ScryfallCardImageSource): CardImageSource

    @Binds
    @Singleton
    abstract fun bindDeckRepository(impl: OfflineDeckRepository): DeckRepository

    @Binds
    @Singleton
    abstract fun bindCardRepository(impl: OfflineCardRepository): CardRepository

    @Binds
    @Singleton
    abstract fun bindComboRepository(impl: OfflineComboRepository): ComboRepository

    @Binds
    @Singleton
    abstract fun bindMatchupRepository(impl: OfflineMatchupRepository): MatchupRepository

    @Binds
    @Singleton
    abstract fun bindMatchupCommentRepository(impl: OfflineMatchupCommentRepository): MatchupCommentRepository

    @Binds
    @Singleton
    abstract fun bindMatchGameRepository(impl: OfflineMatchGameRepository): MatchGameRepository

    @Binds
    @Singleton
    abstract fun bindMetagameRepository(impl: OfflineMetagameRepository): MetagameRepository

    @Binds
    @Singleton
    abstract fun bindAppThemeRepository(impl: DefaultAppThemeRepository): AppThemeRepository

    @Binds
    @Singleton
    abstract fun bindCardPriceCache(impl: RoomCardPriceCacheRepository): CardPriceCacheRepository

    @Binds
    @Singleton
    abstract fun bindWishlistAuctionRepository(impl: OfflineWishlistAuctionRepository): WishlistAuctionRepository
}
