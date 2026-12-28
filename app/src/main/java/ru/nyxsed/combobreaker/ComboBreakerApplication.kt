package ru.nyxsed.combobreaker

import android.app.Application
import androidx.work.Configuration
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.background.BackgroundEntryPoint

@HiltAndroidApp
class ComboBreakerApplication : Application(), Configuration.Provider {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(
                EntryPointAccessors.fromApplication(this, BackgroundEntryPoint::class.java).workerFactory(),
            )
            .build()

    override fun onCreate() {
        super.onCreate()
        val entryPoint = EntryPointAccessors.fromApplication(this, BackgroundEntryPoint::class.java)
        scope.launch {
            entryPoint.settings().backgroundRefreshEnabled.collect { enabled ->
                entryPoint.scheduler().apply(enabled)
            }
        }
    }
}
