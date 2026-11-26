package ru.nyxsed.combobreaker.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.dao.CardDao
import ru.nyxsed.combobreaker.core.database.dao.DeckCardDao
import ru.nyxsed.combobreaker.core.database.dao.DeckDao
import ru.nyxsed.combobreaker.core.database.dao.MatchupDao
import ru.nyxsed.combobreaker.core.database.di.DatabaseModule
import javax.inject.Singleton

/** UI tests use a fresh in-memory database, so they neither see nor change the user's data. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DatabaseModule::class])
object TestDatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ComboBreakerDatabase =
        Room.inMemoryDatabaseBuilder(context, ComboBreakerDatabase::class.java).build()

    @Provides
    fun provideDeckDao(db: ComboBreakerDatabase): DeckDao = db.deckDao()

    @Provides
    fun provideCardDao(db: ComboBreakerDatabase): CardDao = db.cardDao()

    @Provides
    fun provideDeckCardDao(db: ComboBreakerDatabase): DeckCardDao = db.deckCardDao()

    @Provides
    fun provideMatchupDao(db: ComboBreakerDatabase): MatchupDao = db.matchupDao()
}
