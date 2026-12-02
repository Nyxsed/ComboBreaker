package ru.nyxsed.combobreaker.core.data.price.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ru.nyxsed.combobreaker.core.data.price.TopdeckPriceSource
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource

/** The shop the app asks for prices. In its own module so that UI tests can replace it. */
@Module
@InstallIn(SingletonComponent::class)
abstract class PriceSourceModule {

    @Binds
    abstract fun bindCardPriceSource(impl: TopdeckPriceSource): CardPriceSource
}
