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
import ru.nyxsed.combobreaker.core.model.MatchupComment
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiVersion

/** The editable, not yet saved matchup. Serializable to survive process death. */
@Serializable
data class MatchupDraft(
    val opponentName: String,
    val format: DeckFormat,
    /** Advice on the play. */
    val notes: String,
    /** Selected cards only (quantity above zero) of both play orders, in a stable order. */
    val lines: List<DraftLine>,
    /** Advice on the draw. */
    val notesOnTheDraw: String = "",
) {
    val entries: List<SideboardEntry>
        get() = lines.map { SideboardEntry(it.cardId, it.action, it.quantity, it.playOrder) }

    fun notes(order: PlayOrder): String = if (order == PlayOrder.ON_THE_PLAY) notes else notesOnTheDraw

    fun withNotes(order: PlayOrder, value: String): MatchupDraft =
        if (order == PlayOrder.ON_THE_PLAY) copy(notes = value) else copy(notesOnTheDraw = value)

    fun quantityOf(order: PlayOrder, cardId: Long, action: SideboardAction): Int =
        lines.firstOrNull { it.matches(order, cardId, action) }?.quantity ?: 0

    fun withQuantity(order: PlayOrder, cardId: Long, action: SideboardAction, quantity: Int): MatchupDraft {
        val others = lines.filterNot { it.matches(order, cardId, action) }
        val line = DraftLine(cardId, action, quantity, order)
        return copy(lines = if (quantity > 0) normalize(others + line) else others)
    }

    fun withEntries(entries: List<SideboardEntry>): MatchupDraft =
        copy(lines = normalize(entries.map { DraftLine(it.cardId, it.action, it.quantity, it.playOrder) }))

    companion object {
        fun empty(format: DeckFormat) = MatchupDraft("", format, "", emptyList(), "")

        fun of(plan: MatchupPlan) = MatchupDraft(
            opponentName = plan.matchup.opponentName,
            format = plan.matchup.format,
            notes = plan.matchup.notes.orEmpty(),
            lines = emptyList(),
            notesOnTheDraw = plan.matchup.notesOnTheDraw.orEmpty(),
        ).withEntries(plan.changes.map { it.toEntry() })

        /** A fixed order makes drafts comparable: equal selections mean "no changes". */
        private fun normalize(lines: List<DraftLine>) =
            lines.sortedWith(compareBy<DraftLine> { it.playOrder }.thenBy { it.action }.thenBy { it.cardId })
    }
}

@Serializable
data class DraftLine(
    val cardId: Long,
    val action: SideboardAction,
    val quantity: Int,
    val playOrder: PlayOrder = PlayOrder.ON_THE_PLAY,
) {
    fun matches(order: PlayOrder, cardId: Long, action: SideboardAction) =
        playOrder == order && this.cardId == cardId && this.action == action
}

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
    val playOrder: PlayOrder = PlayOrder.ON_THE_PLAY,
    /** The card is marked as never going out of the main deck, so it cannot be added to OUT. */
    val isProtected: Boolean = false,
) {
    val canIncrement: Boolean get() = quantity < available && !isProtected
    val canDecrement: Boolean get() = quantity > 0
}

data class EditorContent(
    val isNew: Boolean,
    val draft: MatchupDraft,
    /** IN and OUT lists of each play order. */
    val rows: Map<Pair<PlayOrder, SideboardAction>, List<SideboardRow>>,
    val validation: SideboardValidation,
    /** There are changes that are not saved yet. */
    val isDirty: Boolean,
    /** For a plan of the AI assistant. */
    val aiInfo: MatchupAiInfo? = null,
    /** All saved AI generations of this matchup, newest first. */
    val aiVersions: List<MatchupAiVersion> = emptyList(),
    /** The deck changed since the recommendation was made. */
    val isAiInfoOutdated: Boolean = false,
    /** Protected cards the plan takes out, across both play orders; the plan may still be saved. */
    val protectedOut: List<String> = emptyList(),
) {
    fun rows(order: PlayOrder, action: SideboardAction): List<SideboardRow> = rows[order to action].orEmpty()

    val canSave: Boolean get() = validation.isValid && draft.opponentName.isNotBlank() && (isNew || isDirty)
}

data class MatchupEditorUiState(
    val content: UiState<EditorContent> = UiState.Loading,
    val selectedOrder: PlayOrder = PlayOrder.ON_THE_PLAY,
    val selectedAction: SideboardAction = SideboardAction.IN,
    val isSaving: Boolean = false,
    val isConfirmingDiscard: Boolean = false,
    val isConfirmingDelete: Boolean = false,
    val error: AppError? = null,
    /** The editor is done (saved, deleted or discarded) and should close. */
    val isFinished: Boolean = false,
    /** A copy was created; the editor should switch to it. */
    val copiedMatchupId: Long? = null,
    /** Comments about played matches, the oldest first; stored apart from the draft. */
    val comments: List<MatchupComment> = emptyList(),
    val areCommentsShown: Boolean = false,
    val commentEdit: CommentEdit? = null,
    val commentPendingDeletion: MatchupComment? = null,
    /**
     * For a new matchup: the saved local metagame of its format, shown as a suggestion of whom to
     * prepare for. Nothing is taken from it by the app.
     */
    val localMeta: String? = null,
    val isLocalMetaShown: Boolean = false,
)

/**
 * Builds the IN or OUT list of one play order: every card of the source section plus selected cards
 * that have left it (so that the user can see and remove them). Rows are ordered by name and do not
 * jump while editing.
 */
internal fun buildRows(
    order: PlayOrder,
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
    val protectedIds = deckCards.filter { it.board == DeckBoard.MAIN && it.isProtected }.map { it.card.id }.toSet()
    val selectedIds = draft.lines.filter { it.playOrder == order && it.action == action }.map { it.cardId }
    return (available.keys + selectedIds)
        .map { cardId ->
            SideboardRow(
                cardId = cardId,
                name = knownCards[cardId]?.name ?: "#$cardId",
                action = action,
                quantity = draft.quantityOf(order, cardId, action),
                available = available[cardId] ?: 0,
                issue = validation.issues.firstOrNull {
                    it.playOrder == order && it.cardId == cardId && it.action == action
                },
                printing = printings[cardId] ?: CardPrinting.Unknown,
                playOrder = order,
                isProtected = action == SideboardAction.OUT && cardId in protectedIds,
            )
        }
        .sortedBy { it.name.lowercase() }
}
