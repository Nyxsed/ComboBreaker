package ru.nyxsed.combobreaker.core.background

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.domain.background.AiNotice
import ru.nyxsed.combobreaker.core.domain.background.AiNotifier
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/** Shows the results of background requests as notifications of the system. */
@Singleton
class SystemAiNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) : AiNotifier {

    private val nextId = AtomicInteger(FIRST_ID)

    override fun notify(notice: AiNotice) {
        if (!isAllowed()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.results_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        // Brings the running app forward as it is.
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val text = text(notice)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title(notice))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(nextId.getAndIncrement(), notification)
        } catch (_: SecurityException) {
            // The permission was taken away meanwhile; the app shows the result anyway.
        }
    }

    private fun isAllowed(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

    private fun title(notice: AiNotice): String = context.getString(
        when (notice) {
            is AiNotice.MatchupReady, is AiNotice.AnalysisReady, is AiNotice.OpponentsProposed,
            is AiNotice.EmptyMatchupsCreated,
            -> R.string.results_ready_title
            is AiNotice.MatchupFailed, is AiNotice.AnalysisFailed, AiNotice.DiscoveryFailed,
            -> R.string.results_failed_title
        },
    )

    private fun text(notice: AiNotice): String = when (notice) {
        is AiNotice.MatchupReady -> context.getString(R.string.results_matchup_ready, notice.opponent)
        is AiNotice.MatchupFailed -> context.getString(
            if (notice.isEmptyCreated) R.string.results_matchup_empty else R.string.results_matchup_failed,
            notice.opponent,
        )
        is AiNotice.OpponentsProposed -> context.getString(R.string.results_opponents, notice.count)
        is AiNotice.EmptyMatchupsCreated -> context.getString(R.string.results_empty_created, notice.count)
        AiNotice.DiscoveryFailed -> context.getString(R.string.results_discovery_failed)
        is AiNotice.AnalysisReady -> context.getString(R.string.results_analysis_ready, notice.deckName)
        is AiNotice.AnalysisFailed -> context.getString(R.string.results_analysis_failed, notice.deckName)
    }

    private companion object {
        const val CHANNEL_ID = "ai_results"

        /** Above the id of the notification of the foreground service. */
        const val FIRST_ID = 100
    }
}
