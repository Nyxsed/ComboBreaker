package ru.nyxsed.combobreaker.core.background.di

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import ru.nyxsed.combobreaker.core.background.SystemAiNotifier
import ru.nyxsed.combobreaker.core.background.SystemWishlistScanNotifier
import ru.nyxsed.combobreaker.core.domain.background.AiNotifier
import ru.nyxsed.combobreaker.core.domain.background.WishlistScanNotifier
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobScope
import ru.nyxsed.combobreaker.core.background.ForegroundBackgroundWork
import ru.nyxsed.combobreaker.core.background.RequestForegroundService
import ru.nyxsed.combobreaker.core.domain.background.BackgroundWork
import ru.nyxsed.combobreaker.core.domain.undo.UndoScope
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object BackgroundWorkModule {
    @Provides
    @Singleton
    fun provideForegroundBackgroundWork(@ApplicationContext context: Context): ForegroundBackgroundWork =
        ForegroundBackgroundWork {
            try {
                ContextCompat.startForegroundService(context, Intent(context, RequestForegroundService::class.java))
            } catch (e: IllegalStateException) {
                // The system refuses a start from the background; the request itself still runs.
                Log.w("BackgroundWork", "The foreground service was not started", e)
            }
        }

    @Provides
    fun provideBackgroundWork(work: ForegroundBackgroundWork): BackgroundWork = work

    @Provides
    @Singleton
    @AiJobScope
    fun provideAiJobScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Provides
    @Singleton
    @UndoScope
    fun provideUndoScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Provides
    fun provideAiNotifier(notifier: SystemAiNotifier): AiNotifier = notifier

    @Provides
    fun provideWishlistScanNotifier(notifier: SystemWishlistScanNotifier): WishlistScanNotifier = notifier
}
