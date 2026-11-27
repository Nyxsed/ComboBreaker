package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ContentCard
import ru.nyxsed.combobreaker.core.designsystem.component.PrimaryButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.PlanWarning
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchStructure
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.PlayDraw
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRules
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.Choice
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.FieldLabel
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.Notice
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.labelRes
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components.planWarningText

@Composable
internal fun ModeStep(onModeChosen: (SideboardAssistantMode) -> Unit, modifier: Modifier) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        ModeCard(
            title = stringResource(R.string.ai_mode_direct),
            description = stringResource(R.string.ai_mode_direct_description),
            tag = AssistantTestTags.mode(SideboardAssistantMode.DIRECT_MATCHUP),
            onClick = { onModeChosen(SideboardAssistantMode.DIRECT_MATCHUP) },
        )
        ModeCard(
            title = stringResource(R.string.ai_mode_discovery),
            description = stringResource(R.string.ai_mode_discovery_description),
            tag = AssistantTestTags.mode(SideboardAssistantMode.MATCHUP_DISCOVERY),
            onClick = { onModeChosen(SideboardAssistantMode.MATCHUP_DISCOVERY) },
        )
        Text(stringResource(R.string.ai_mode_disclaimer), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ModeCard(title: String, description: String, tag: String, onClick: () -> Unit) {
    ContentCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
    ) {
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(description, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * @param generationOptions how the request will be sent (manual or API), shown above the button.
 */
@Composable
internal fun FormStep(
    snapshot: DeckSnapshot,
    form: RequestParameters,
    onFormChange: ((RequestParameters) -> RequestParameters) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier,
    canSubmit: Boolean = true,
    submitLabel: String = stringResource(R.string.ai_continue),
    generationOptions: @Composable () -> Unit = {},
) {
    val isDirect = form.mode == SideboardAssistantMode.DIRECT_MATCHUP
    Column(
        modifier
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.m)
            .testTag(AssistantTestTags.FORM),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        DeckSummary(snapshot)
        if (isDirect) {
            FormTextField(
                value = form.opponentName,
                onValueChange = { value -> onFormChange { it.copy(opponentName = value) } },
                label = stringResource(R.string.ai_opponent),
                tag = AssistantTestTags.OPPONENT,
                singleLine = true,
            )
            FormTextField(
                value = form.opponentDecklist,
                onValueChange = { value -> onFormChange { it.copy(opponentDecklist = value) } },
                label = stringResource(R.string.ai_opponent_decklist),
                tag = AssistantTestTags.OPPONENT_LIST,
                hint = stringResource(R.string.ai_opponent_decklist_hint),
            )
            FieldLabel(stringResource(R.string.ai_match_structure))
            Choice(
                options = MatchStructure.entries,
                selected = form.matchStructure,
                label = { it.name },
                onSelected = { value -> onFormChange { it.copy(matchStructure = value) } },
                testTag = { AssistantTestTags.structure(it) },
            )
            if (form.matchStructure == MatchStructure.BO1) Notice(stringResource(R.string.ai_bo1_notice))
            FieldLabel(stringResource(R.string.ai_play_draw))
            Choice(
                options = PlayDraw.entries,
                selected = form.playDraw,
                label = {
                    stringResource(
                        when (it) {
                            PlayDraw.UNSPECIFIED -> R.string.ai_play_draw_any
                            PlayDraw.ON_THE_PLAY -> R.string.ai_on_the_play
                            PlayDraw.ON_THE_DRAW -> R.string.ai_on_the_draw
                        },
                    )
                },
                onSelected = { value -> onFormChange { it.copy(playDraw = value) } },
                testTag = { "ai_play_draw_$it" },
            )
        }
        FormTextField(
            value = form.localMetaNotes,
            onValueChange = { value -> onFormChange { it.copy(localMetaNotes = value) } },
            label = stringResource(R.string.ai_local_meta),
            tag = AssistantTestTags.LOCAL_META,
        )
        FormTextField(
            value = form.additionalInstructions,
            onValueChange = { value -> onFormChange { it.copy(additionalInstructions = value) } },
            label = stringResource(R.string.ai_instructions),
            tag = AssistantTestTags.INSTRUCTIONS,
        )
        FieldLabel(stringResource(R.string.ai_knowledge))
        Choice(
            options = KnowledgeMode.entries,
            selected = form.knowledgeMode,
            label = { stringResource(it.labelRes()) },
            onSelected = { value -> onFormChange { it.copy(knowledgeMode = value) } },
            testTag = { AssistantTestTags.knowledge(it) },
        )
        if (form.knowledgeMode == KnowledgeMode.WEB_RESEARCH) {
            Text(stringResource(R.string.ai_web_notice), style = MaterialTheme.typography.bodySmall)
        }
        generationOptions()
        PrimaryButton(
            onClick = onSubmit,
            enabled = canSubmit && (!isDirect || form.opponentName.isNotBlank()),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(AssistantTestTags.SUBMIT),
        ) { Text(submitLabel) }
    }
}

/** What is sent about the deck, and what the app cannot tell the model. */
@Composable
private fun DeckSummary(snapshot: DeckSnapshot) {
    var isExpanded by remember { mutableStateOf(false) }
    val main = snapshot.cardsOf(SnapshotSection.MAINBOARD).sumOf { it.quantity }
    val side = snapshot.cardsOf(SnapshotSection.SIDEBOARD).sumOf { it.quantity }
    val commanders = snapshot.cardsOf(SnapshotSection.COMMANDER).joinToString(", ") { it.name }
    Text(snapshot.deckName, style = MaterialTheme.typography.titleLarge)
    Text(
        stringResource(R.string.ai_deck_summary, stringResource(snapshot.format.labelRes()), main, side),
        style = MaterialTheme.typography.bodyMedium,
    )
    if (commanders.isNotEmpty()) Text(commanders, style = MaterialTheme.typography.bodyMedium)
    when (SideboardRules.of(snapshot.format)) {
        is SideboardRules.Constructed -> Unit
        SideboardRules.Commander -> Notice(planWarningText(PlanWarning.CommanderWithoutSideboard))
        SideboardRules.Unknown -> Notice(planWarningText(PlanWarning.UnknownFormatRules(snapshot.format)))
    }
    if (side == 0) Notice(stringResource(R.string.ai_empty_sideboard))
    val withoutData = snapshot.cards.count { it.typeLine == null && it.oracleText == null }
    if (withoutData > 0) {
        Notice(stringResource(R.string.ai_cards_without_data, withoutData, snapshot.cards.size))
    }
}

@Composable
internal fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    tag: String,
    singleLine: Boolean = false,
    hint: String? = null,
) {
    // The field keeps its own text so that typing never waits for the state round trip.
    var text by remember { mutableStateOf(value) }
    ThemedTextField(
        value = text,
        onValueChange = {
            text = it
            onValueChange(it)
        },
        label = { Text(label) },
        supportingText = hint?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 2,
        maxLines = if (singleLine) 1 else 8,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
    )
}

@Composable
internal fun FullSize(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) { content() }
}
