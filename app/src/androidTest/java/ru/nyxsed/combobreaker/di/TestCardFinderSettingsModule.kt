package ru.nyxsed.combobreaker.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.flow.MutableStateFlow
import ru.nyxsed.combobreaker.core.data.di.CardFinderSettingsModule
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.CardFinderSettingsRepository
import javax.inject.Singleton

/** The card finder settings of UI tests, in memory. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [CardFinderSettingsModule::class])
object TestCardFinderSettingsModule {

    @Provides
    @Singleton
    fun provideCardFinderSettings(): CardFinderSettingsRepository = object : CardFinderSettingsRepository {
        override val sameFormatOnly = MutableStateFlow(false)

        override suspend fun setSameFormatOnly(enabled: Boolean): AppResult<Unit> {
            sameFormatOnly.value = enabled
            return AppResult.Success(Unit)
        }

        override val includeBasicLands = MutableStateFlow(true)

        override suspend fun setIncludeBasicLands(enabled: Boolean): AppResult<Unit> {
            includeBasicLands.value = enabled
            return AppResult.Success(Unit)
        }
    }
}
