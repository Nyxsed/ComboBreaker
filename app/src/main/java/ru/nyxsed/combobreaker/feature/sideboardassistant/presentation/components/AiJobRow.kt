package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ContentCard
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJob
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobKind
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobState

object AiJobTestTags {
    fun job(id: Long) = "ai_job_$id"
    fun action(id: Long) = "ai_job_action_$id"
}

/**
 * A request in the background as the page of its deck shows it: running, with a way to cancel it,
 * or failed, with the reason, until the user hides it.
 */
@Composable
fun AiJobRow(job: AiJob, onCancel: () -> Unit, onHide: () -> Unit, modifier: Modifier = Modifier) {
    val failure = (job.state as? AiJobState.Failed)?.failure
    val text = if (failure == null) {
        when (job.kind) {
            AiJobKind.PLAN -> stringResource(R.string.jobs_plan_running, job.title)
            AiJobKind.DISCOVERY -> stringResource(R.string.jobs_discovery_running)
            AiJobKind.COACH -> stringResource(R.string.jobs_coach_running)
            AiJobKind.SIDEBOARD_ADVICE -> stringResource(R.string.jobs_sideboard_advice_running)
        }
    } else {
        val reason = generationFailureText(failure)
        when (job.kind) {
            AiJobKind.PLAN -> stringResource(R.string.jobs_plan_failed, job.title, reason)
            AiJobKind.DISCOVERY -> stringResource(R.string.jobs_discovery_failed, reason)
            AiJobKind.COACH -> stringResource(R.string.jobs_coach_failed, reason)
            AiJobKind.SIDEBOARD_ADVICE -> stringResource(R.string.jobs_sideboard_advice_failed, reason)
        }
    }
    ContentCard(
        modifier
            .fillMaxWidth()
            .testTag(AiJobTestTags.job(job.id)),
    ) {
        Column(Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s)) {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (failure == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
            )
            if (failure == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = Spacing.xs))
            TertiaryButton(
                onClick = if (failure == null) onCancel else onHide,
                modifier = Modifier.testTag(AiJobTestTags.action(job.id)),
            ) {
                Text(stringResource(if (failure == null) R.string.ai_api_stop else R.string.jobs_hide))
            }
        }
    }
}
