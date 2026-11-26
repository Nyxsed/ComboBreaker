package ru.nyxsed.combobreaker.core.database.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.DatabaseMigrations
import ru.nyxsed.combobreaker.core.database.dao.CardDao
import ru.nyxsed.combobreaker.core.database.dao.DeckCardDao
import ru.nyxsed.combobreaker.core.database.dao.DeckDao
import ru.nyxsed.combobreaker.core.database.dao.MatchupDao
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ComboBreakerDatabase =
        Room.databaseBuilder(context, ComboBreakerDatabase::class.java, ComboBreakerDatabase.NAME)
            .addMigrations(*DatabaseMigrations.ALL)
            .build()

    @Provides
    fun provideDeckDao(db: ComboBreakerDatabase): DeckDao = db.deckDao()

    @Provides
    fun provideCardDao(db: ComboBreakerDatabase): CardDao = db.cardDao()

    @Provides
    fun provideDeckCardDao(db: ComboBreakerDatabase): DeckCardDao = db.deckCardDao()

    @Provides
    fun provideMatchupDao(db: ComboBreakerDatabase): MatchupDao = db.matchupDao()
}
