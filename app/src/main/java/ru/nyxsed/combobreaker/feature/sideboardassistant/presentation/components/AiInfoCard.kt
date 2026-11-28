package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.InfoCard
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens.GenerationLine

object AiInfoTestTags {
    const val CARD = "ai_info_card"
    const val TOGGLE = "ai_info_toggle"
    const val OUTDATED = "ai_info_outdated"
}

/**
 * How a matchup was produced, shown in the matchup editor. The explanations are those of the
 * recommendation; the plan may have been edited since.
 */
@Composable
fun AiInfoCard(info: MatchupAiInfo, isOutdated: Boolean, modifier: Modifier = Modifier) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    InfoCard(
        modifier
            .fillMaxWidth()
            .testTag(AiInfoTestTags.CARD),
    ) {
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(stringResource(R.string.ai_info_title), style = MaterialTheme.typography.titleSmall)
            if (isOutdated) {
                Notice(stringResource(R.string.ai_info_outdated), Modifier.testTag(AiInfoTestTags.OUTDATED))
            }
            GenerationLine(info.generation)
            TertiaryButton(onClick = { isExpanded = !isExpanded }, modifier = Modifier.testTag(AiInfoTestTags.TOGGLE)) {
                Text(stringResource(if (isExpanded) R.string.ai_info_hide else R.string.ai_info_show))
            }
            if (isExpanded) {
                val byOrder = info.explanations.groupBy { it.playOrder }
                byOrder.forEach { (order, changes) ->
                    // Older plans had no play order: they are shown without a heading.
                    if (byOrder.size > 1) {
                        Text(stringResource(order.labelRes()), style = MaterialTheme.typography.titleMedium)
                    }
                    changes.forEach { change ->
                        val direction = if (change.isIn) "IN" else "OUT"
                        Text(
                            "$direction ${change.quantity} × ${change.cardName}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        ManaText(change.reason, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                BulletSection(stringResource(R.string.ai_assumptions), info.assumptions)
                BulletSection(stringResource(R.string.ai_model_warnings), info.warnings)
                if (info.sources.isNotEmpty()) SourceList(info.sources, info.sourceOrigin)
            }
        }
    }
}
