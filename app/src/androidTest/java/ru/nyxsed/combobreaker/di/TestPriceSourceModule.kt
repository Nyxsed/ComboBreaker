package ru.nyxsed.combobreaker.di

import dagger.Binds
import dagger.Module
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import ru.nyxsed.combobreaker.core.data.price.di.PriceSourceModule
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardPriceSource
import ru.nyxsed.combobreaker.core.domain.integration.SalesResult
import ru.nyxsed.combobreaker.core.model.PriceListing
import java.time.LocalDate
import javax.inject.Inject

/** UI tests never call a shop: it knows no offers and no sales. */
class TestCardPriceSource @Inject constructor() : CardPriceSource {
    override val shopName = "Test shop"
    override fun offersPageUrl(cardName: String) = "https://shop.test/offers"
    override fun salesPageUrl(cardName: String) = "https://shop.test/sales"

    override suspend fun findOffers(cardName: String): AppResult<List<PriceListing>> =
        AppResult.Success(emptyList())

    override suspend fun findSales(cardName: String, since: LocalDate): AppResult<SalesResult> =
        AppResult.Success(SalesResult(emptyList()))
}

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [PriceSourceModule::class])
abstract class TestPriceSourceModule {
    @Binds
    abstract fun bindCardPriceSource(impl: TestCardPriceSource): CardPriceSource
}
