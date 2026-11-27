package ru.nyxsed.combobreaker.feature.matchups.editor

import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardIssue
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardPlanValidator
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardValidation
import ru.nyxsed.combobreaker.core.domain.matchup.toEntry
import ru.nyxsed.combobreaker.core.domain.repository.SideboardEntry
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo

/** The editable, not yet saved matchup. Serializable to survive process death. */
@Serializable
data class MatchupDraft(
    val opponentName: String,
    val format: DeckFormat,
    val notes: String,
    /** Selected cards only (quantity above zero), in a stable order. */
    val lines: List<DraftLine>,
) {
    val entries: List<SideboardEntry> get() = lines.map { SideboardEntry(it.cardId, it.action, it.quantity) }

    fun quantityOf(cardId: Long, action: SideboardAction): Int =
        lines.firstOrNull { it.cardId == cardId && it.action == action }?.quantity ?: 0

    fun withQuantity(cardId: Long, action: SideboardAction, quantity: Int): MatchupDraft {
        val others = lines.filterNot { it.cardId == cardId && it.action == action }
        return copy(lines = if (quantity > 0) normalize(others + DraftLine(cardId, action, quantity)) else others)
    }

    fun withEntries(entries: List<SideboardEntry>): MatchupDraft =
        copy(lines = normalize(entries.map { DraftLine(it.cardId, it.action, it.quantity) }))

    companion object {
        fun empty(format: DeckFormat) = MatchupDraft("", format, "", emptyList())

        fun of(plan: MatchupPlan) = MatchupDraft(
            opponentName = plan.matchup.opponentName,
            format = plan.matchup.format,
            notes = plan.matchup.notes.orEmpty(),
            lines = normalize(plan.changes.map { it.toEntry() }.map { DraftLine(it.cardId, it.action, it.quantity) }),
        )

        /** A fixed order makes drafts comparable: equal selections mean "no changes". */
        private fun normalize(lines: List<DraftLine>) =
            lines.sortedWith(compareBy<DraftLine> { it.action }.thenBy { it.cardId })
    }
}

@Serializable
data class DraftLine(val cardId: Long, val action: SideboardAction, val quantity: Int)

/** One card of the IN or OUT list. */
data class SideboardRow(
    val cardId: Long,
    val name: String,
    val action: SideboardAction,
    /** Selected copies. */
    val quantity: Int,
    /** Copies in the source section of the deck; 0 if the card is no longer there. */
    val available: Int,
    val issue: SideboardIssue? = null,
    /** Printing listed in the source section of the deck, for the picture. */
    val printing: CardPrinting = CardPrinting.Unknown,
) {
    val canIncrement: Boolean get() = quantity < available
    val canDecrement: Boolean get() = quantity > 0
}

data class EditorContent(
    val isNew: Boolean,
    val draft: MatchupDraft,
    val rowsIn: List<SideboardRow>,
    val rowsOut: List<SideboardRow>,
    val validation: SideboardValidation,
    /** There are changes that are not saved yet. */
    val isDirty: Boolean,
    /** For a plan of the AI assistant. */
    val aiInfo: MatchupAiInfo? = null,
    /** The deck changed since the recommendation was made. */
    val isAiInfoOutdated: Boolean = false,
) {
    fun rows(action: SideboardAction) = if (action == SideboardAction.IN) rowsIn else rowsOut

    val canSave: Boolean get() = validation.isValid && draft.opponentName.isNotBlank() && (isNew || isDirty)
}

data class MatchupEditorUiState(
    val content: UiState<EditorContent> = UiState.Loading,
    val selectedAction: SideboardAction = SideboardAction.IN,
    val isSaving: Boolean = false,
    val isConfirmingDiscard: Boolean = false,
    val isConfirmingDelete: Boolean = false,
    val error: AppError? = null,
    /** The editor is done (saved, deleted or discarded) and should close. */
    val isFinished: Boolean = false,
    /** A copy was created; the editor should switch to it. */
    val copiedMatchupId: Long? = null,
)

/**
 * Builds the IN or OUT list: every card of the source section plus selected cards that have left it
 * (so that the user can see and remove them). Rows are ordered by name and do not jump while editing.
 */
internal fun buildRows(
    action: SideboardAction,
    draft: MatchupDraft,
    deckCards: List<DeckCard>,
    savedPlan: MatchupPlan?,
    validation: SideboardValidation,
): List<SideboardRow> {
    val available = SideboardPlanValidator.availableCopies(deckCards, action)
    val knownCards: Map<Long, Card> =
        (savedPlan?.changes?.map { it.card }.orEmpty() + deckCards.map { it.card }).associateBy { it.id }
    val sourceBoard = if (action == SideboardAction.IN) DeckBoard.SIDEBOARD else DeckBoard.MAIN
    // The source section's printing first; a card that has left it keeps any other printing.
    val printings = deckCards.sortedBy { it.board == sourceBoard }.associate { it.card.id to it.printing }
    val selectedIds = draft.lines.filter { it.action == action }.map { it.cardId }
    return (available.keys + selectedIds)
        .map { cardId ->
            SideboardRow(
                cardId = cardId,
                name = knownCards[cardId]?.name ?: "#$cardId",
                action = action,
                quantity = draft.quantityOf(cardId, action),
                available = available[cardId] ?: 0,
                issue = validation.issues.firstOrNull { it.cardId == cardId && it.action == action },
                printing = printings[cardId] ?: CardPrinting.Unknown,
            )
        }
        .sortedBy { it.name.lowercase() }
}
