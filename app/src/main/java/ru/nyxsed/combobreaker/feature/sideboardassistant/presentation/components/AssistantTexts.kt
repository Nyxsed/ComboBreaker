package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.ui.labelRes
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.SchemaViolation
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.PlanError
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.PlanWarning
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CandidatePriority
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.PlanStatus

/* User-facing texts of the assistant's values. */

@StringRes
fun CandidatePriority.labelRes(): Int = when (this) {
    CandidatePriority.HIGH -> R.string.ai_priority_high
    CandidatePriority.MEDIUM -> R.string.ai_priority_medium
    CandidatePriority.LOW -> R.string.ai_priority_low
}

@StringRes
fun KnowledgeMode.labelRes(): Int = when (this) {
    KnowledgeMode.MODEL_KNOWLEDGE -> R.string.ai_knowledge_model
    KnowledgeMode.WEB_RESEARCH -> R.string.ai_knowledge_web
}

@StringRes
fun PlanStatus.labelRes(): Int = when (this) {
    PlanStatus.AWAITING_ANSWER -> R.string.ai_status_awaiting
    PlanStatus.READY -> R.string.ai_status_ready
    PlanStatus.INVALID -> R.string.ai_status_invalid
    PlanStatus.SAVED -> R.string.ai_status_saved
    PlanStatus.GENERATING -> R.string.ai_status_generating
    PlanStatus.FAILED -> R.string.ai_status_failed
}

@StringRes
fun SourceOrigin.labelRes(): Int = when (this) {
    SourceOrigin.NONE -> R.string.ai_sources_none
    SourceOrigin.PROVIDER_SEARCH -> R.string.ai_sources_provider
    SourceOrigin.STATED_BY_AI -> R.string.ai_sources_stated
}

/** Provider names are not translated. */
fun AIProviderType.displayName(): String = when (this) {
    AIProviderType.GEMINI -> "Google Gemini"
    AIProviderType.OPENROUTER -> "OpenRouter"
    AIProviderType.DEEPSEEK -> "DeepSeek"
    AIProviderType.OPENCODE -> "OpenCode"
    AIProviderType.CUSTOM -> "Custom"
}

@Composable
private fun SnapshotSection.label(): String = stringResource(
    when (this) {
        SnapshotSection.COMMANDER -> ru.nyxsed.combobreaker.core.model.DeckBoard.COMMANDER.labelRes()
        SnapshotSection.COMPANION -> ru.nyxsed.combobreaker.core.model.DeckBoard.COMPANION.labelRes()
        SnapshotSection.SIGNATURE_SPELL -> ru.nyxsed.combobreaker.core.model.DeckBoard.SIGNATURE_SPELLS.labelRes()
        SnapshotSection.MAINBOARD -> ru.nyxsed.combobreaker.core.model.DeckBoard.MAIN.labelRes()
        SnapshotSection.SIDEBOARD -> ru.nyxsed.combobreaker.core.model.DeckBoard.SIDEBOARD.labelRes()
    },
)

private fun direction(isIn: Boolean) = if (isIn) "IN" else "OUT"

/** A problem of one of the two plans, named by its play order. */
@Composable
private fun inPlan(order: PlayOrder, text: String): String =
    stringResource(R.string.ai_in_plan, stringResource(order.labelRes()), text)

@Composable
fun planErrorText(error: PlanError): String = when (error) {
    is PlanError.UnsupportedSchemaVersion -> stringResource(R.string.ai_error_schema_version, error.version)
    is PlanError.FingerprintMismatch ->
        stringResource(R.string.ai_error_fingerprint, error.expected, error.found)
    PlanError.EmptyMatchupName -> stringResource(R.string.ai_error_empty_name)
    is PlanError.FormatMismatch -> stringResource(R.string.ai_error_format, error.found, error.expected)
    is PlanError.EmptyGamePlan -> inPlan(error.order, stringResource(R.string.ai_error_empty_game_plan))
    is PlanError.UnknownCard ->
        inPlan(error.order, stringResource(R.string.ai_error_unknown_card, direction(error.isIn), error.ref))
    is PlanError.WrongSection -> inPlan(
        error.order,
        stringResource(
            R.string.ai_error_wrong_section,
            direction(error.isIn),
            error.ref,
            error.cardName,
            error.section.label(),
        ),
    )
    is PlanError.NonPositiveQuantity -> inPlan(
        error.order,
        stringResource(R.string.ai_error_quantity, direction(error.isIn), error.ref, error.quantity),
    )
    is PlanError.TooManyCopies -> inPlan(
        error.order,
        stringResource(
            R.string.ai_error_too_many,
            direction(error.isIn),
            error.cardName,
            error.requested,
            error.available,
        ),
    )
    is PlanError.DuplicateCard ->
        inPlan(error.order, stringResource(R.string.ai_error_duplicate, direction(error.isIn), error.ref))
    is PlanError.MissingReason ->
        inPlan(error.order, stringResource(R.string.ai_error_missing_reason, direction(error.isIn), error.ref))
    PlanError.NoCandidates -> stringResource(R.string.ai_error_no_candidates)
}

@Composable
fun planWarningText(warning: PlanWarning): String = when (warning) {
    is PlanWarning.Unbalanced ->
        inPlan(warning.order, stringResource(R.string.ai_warning_unbalanced, warning.totalIn, warning.totalOut))
    is PlanWarning.UnknownFormatRules ->
        stringResource(R.string.ai_warning_unknown_rules, stringResource(warning.format.labelRes()))
    PlanWarning.CommanderWithoutSideboard -> stringResource(R.string.ai_warning_commander)
    is PlanWarning.MainDeckBelowMinimum ->
        inPlan(warning.order, stringResource(R.string.ai_warning_main_too_small, warning.size, warning.minimum))
    is PlanWarning.NoChanges -> inPlan(warning.order, stringResource(R.string.ai_warning_no_changes))
    is PlanWarning.SameCardInAndOut ->
        inPlan(warning.order, stringResource(R.string.ai_warning_same_card, warning.cardName))
    is PlanWarning.ProtectedCardRemoved ->
        inPlan(warning.order, stringResource(R.string.ai_warning_protected_card, warning.cardName, warning.quantity))
    PlanWarning.UnverifiedPercentages -> stringResource(R.string.ai_warning_percentages)
}

@Composable
fun parseErrorText(error: ParseError): String = when (error) {
    ParseError.EmptyResponse -> stringResource(R.string.ai_parse_empty)
    ParseError.NoJson -> stringResource(R.string.ai_parse_no_json)
    is ParseError.InvalidJson -> stringResource(R.string.ai_parse_invalid_json, error.details) +
        error.fragment?.let { "\n" + stringResource(R.string.ai_parse_invalid_json_fragment, it) }.orEmpty()
    is ParseError.ContractViolation -> {
        val lines = error.violations.take(MAX_VIOLATIONS).map { violationText(it) }
        stringResource(R.string.ai_parse_contract) + lines.joinToString("") { "\n• $it" }
    }
}

@Composable
private fun violationText(violation: SchemaViolation): String {
    val problem = stringResource(
        when (violation.problem) {
            SchemaViolation.Problem.MISSING -> R.string.ai_schema_missing
            SchemaViolation.Problem.WRONG_TYPE -> R.string.ai_schema_wrong_type
            SchemaViolation.Problem.NOT_ALLOWED_VALUE -> R.string.ai_schema_not_allowed
            SchemaViolation.Problem.TOO_SMALL -> R.string.ai_schema_too_small
            SchemaViolation.Problem.TOO_SHORT -> R.string.ai_schema_empty
            SchemaViolation.Problem.UNEXPECTED_PROPERTY -> R.string.ai_schema_unexpected
        },
    )
    val detail = if (violation.detail.isEmpty()) "" else " (${violation.detail})"
    return "${violation.path}: $problem$detail"
}

private const val MAX_VIOLATIONS = 8
