package ru.nyxsed.combobreaker.core.background

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import ru.nyxsed.combobreaker.core.datastore.SettingsDataSource
import ru.nyxsed.combobreaker.core.domain.usecase.RefreshStaleDataUseCase

/** The app's background work, reachable from [android.app.Application] and workers. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface BackgroundEntryPoint {
    fun settings(): SettingsDataSource

    fun scheduler(): BackgroundRefreshScheduler

    fun workerFactory(): BackgroundWorkerFactory

    fun refreshStaleData(): RefreshStaleDataUseCase
}
