package ru.nyxsed.combobreaker.core.data.di

import android.content.Context
import coil3.ImageLoader
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import ru.nyxsed.combobreaker.core.data.repository.FileAppStorageRepository
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.domain.repository.AppStorageRepository
import javax.inject.Singleton

/** Storage sizes and clearing with the real app directories and Coil's disk cache. */
@Module
@InstallIn(SingletonComponent::class)
object StorageModule {

    @Provides
    @Singleton
    fun provideAppStorageRepository(
        @ApplicationContext context: Context,
        imageLoader: ImageLoader,
    ): AppStorageRepository {
        val diskCache = imageLoader.diskCache
        return FileAppStorageRepository(
            cacheDir = context.cacheDir,
            databaseFile = context.getDatabasePath(ComboBreakerDatabase.NAME),
            clearImageCache = diskCache?.let { cache -> { cache.clear() } },
        )
    }
}
