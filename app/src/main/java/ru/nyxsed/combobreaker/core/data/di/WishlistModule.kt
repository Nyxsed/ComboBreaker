package ru.nyxsed.combobreaker.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ru.nyxsed.combobreaker.core.data.importer.moxfield.MoxfieldWishlistRepositoryImpl
import ru.nyxsed.combobreaker.core.data.repository.OfflineWishlistRepository
import ru.nyxsed.combobreaker.core.domain.repository.MoxfieldWishlistRepository
import ru.nyxsed.combobreaker.core.domain.repository.WishlistRepository
import javax.inject.Singleton

/** The wish list is a table of the local database, like every other saved list. */
@Module
@InstallIn(SingletonComponent::class)
abstract class WishlistModule {

    @Binds
    @Singleton
    abstract fun bindWishlist(impl: OfflineWishlistRepository): WishlistRepository

    @Binds
    @Singleton
    abstract fun bindMoxfieldWishlist(impl: MoxfieldWishlistRepositoryImpl): MoxfieldWishlistRepository
}
