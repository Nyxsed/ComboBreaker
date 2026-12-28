package ru.nyxsed.combobreaker.core.background

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import dagger.hilt.android.EntryPointAccessors
import javax.inject.Inject
import javax.inject.Singleton

/** Creates WorkManager workers with their dependencies from the Hilt graph. */
@Singleton
class BackgroundWorkerFactory @Inject constructor() : WorkerFactory() {
    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters,
    ): ListenableWorker? = when (workerClassName) {
        MaintenanceWorker::class.java.name -> {
            val refresh = EntryPointAccessors
                .fromApplication(appContext, BackgroundEntryPoint::class.java)
                .refreshStaleData()
            MaintenanceWorker(appContext, workerParameters) { refresh() }
        }
        else -> null
    }
}
