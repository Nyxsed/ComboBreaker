package ru.nyxsed.combobreaker.feature.deckcoach.domain.model

/** What happened to one item of an analysis between two versions. */
enum class CoachChangeKind {
    ADDED,
    REMOVED,
    CHANGED,
}

/** A main deck idea added, removed or changed in quantity. */
data class CoachSuggestionChange(
    val cardName: String,
    val suggestionKind: SuggestionKind,
    val change: CoachChangeKind,
    val beforeQuantity: Int? = null,
    val afterQuantity: Int? = null,
)

/** A sideboard card added, removed or changed in quantity. */
data class CoachCardChange(
    val cardName: String,
    val change: CoachChangeKind,
    val before: Int = 0,
    val after: Int = 0,
)

data class CoachSideboardDiff(
    val overviewChanged: Boolean = false,
    val cards: List<CoachCardChange> = emptyList(),
) {
    val hasChanges: Boolean get() = overviewChanged || cards.isNotEmpty()
}

/** A key card added, removed or changed in role, importance or usage. */
data class CoachKeyCardChange(val cardName: String, val change: CoachChangeKind)

/** Text or structured parts of an analysis that stayed the same or changed. */
enum class CoachTextSection {
    ARCHETYPE,
    SUMMARY,
    GAME_PLAN,
    STAGES,
    WIN_CONDITIONS,
    HAND_GUIDELINES,
    GOOD_HANDS,
    BAD_HANDS,
    NOTES,
    SOURCES,
}

/** The differences of an analysis against the one before it. Computed from stored data only. */
data class CoachReportDiff(
    val mainboard: List<CoachSuggestionChange> = emptyList(),
    val openSideboard: CoachSideboardDiff = CoachSideboardDiff(),
    val localSideboard: CoachSideboardDiff = CoachSideboardDiff(),
    val keyCards: List<CoachKeyCardChange> = emptyList(),
    val mulliganChanged: Boolean = false,
    val changedSections: List<CoachTextSection> = emptyList(),
    val assumptionsAdded: List<String> = emptyList(),
    val assumptionsRemoved: List<String> = emptyList(),
    val warningsAdded: List<String> = emptyList(),
    val warningsRemoved: List<String> = emptyList(),
) {
    val hasChanges: Boolean
        get() = mainboard.isNotEmpty() ||
            openSideboard.hasChanges ||
            localSideboard.hasChanges ||
            keyCards.isNotEmpty() ||
            mulliganChanged ||
            changedSections.isNotEmpty() ||
            assumptionsAdded.isNotEmpty() ||
            assumptionsRemoved.isNotEmpty() ||
            warningsAdded.isNotEmpty() ||
            warningsRemoved.isNotEmpty()
}

object CoachReportDiffCalculator {

    /** @param before the older analysis, @param after the newer one. */
    fun compare(before: DeckCoachReport, after: DeckCoachReport): CoachReportDiff {
        val changedSections = CoachTextSection.entries.filter { section ->
            when (section) {
                CoachTextSection.ARCHETYPE -> before.archetype != after.archetype
                CoachTextSection.SUMMARY -> before.summary != after.summary
                CoachTextSection.GAME_PLAN -> before.gamePlan != after.gamePlan
                CoachTextSection.STAGES -> before.stages != after.stages
                CoachTextSection.WIN_CONDITIONS -> winConditions(before) != winConditions(after)
                CoachTextSection.HAND_GUIDELINES -> before.handGuidelines != after.handGuidelines
                CoachTextSection.GOOD_HANDS -> goodHands(before) != goodHands(after)
                CoachTextSection.BAD_HANDS -> badHands(before) != badHands(after)
                CoachTextSection.NOTES -> before.notes != after.notes
                CoachTextSection.SOURCES -> before.sources != after.sources || before.sourceOrigin != after.sourceOrigin
            }
        }
        return CoachReportDiff(
            mainboard = suggestionChanges(before.mainboardSuggestions, after.mainboardSuggestions),
            openSideboard = sideboardDiff(before.openSideboard, after.openSideboard),
            localSideboard = sideboardDiff(before.localSideboard, after.localSideboard),
            keyCards = keyCardChanges(before.keyCards, after.keyCards),
            mulliganChanged = mulligan(before.mulligan) != mulligan(after.mulligan),
            changedSections = changedSections,
            assumptionsAdded = added(before.assumptions, after.assumptions),
            assumptionsRemoved = added(after.assumptions, before.assumptions),
            warningsAdded = added(before.warnings, after.warnings),
            warningsRemoved = added(after.warnings, before.warnings),
        )
    }

    private fun suggestionChanges(before: List<CardSuggestion>, after: List<CardSuggestion>): List<CoachSuggestionChange> {
        val old = before.associateBy { it.kind to it.card.name.lowercase() }
        val new = after.associateBy { it.kind to it.card.name.lowercase() }
        return (old.keys + new.keys).distinct()
            .sortedWith(compareBy({ it.second }, { it.first.ordinal }))
            .mapNotNull { key ->
                val oldSuggestion = old[key]
                val newSuggestion = new[key]
                val change = changeKind(oldSuggestion != null, newSuggestion != null) ?: when {
                    oldSuggestion?.quantity != newSuggestion?.quantity -> CoachChangeKind.CHANGED
                    else -> return@mapNotNull null
                }
                CoachSuggestionChange(
                    cardName = newSuggestion?.card?.name ?: oldSuggestion?.card?.name.orEmpty(),
                    suggestionKind = key.first,
                    change = change,
                    beforeQuantity = oldSuggestion?.quantity,
                    afterQuantity = newSuggestion?.quantity,
                )
            }
    }

    private fun sideboardDiff(before: ProposedSideboard?, after: ProposedSideboard?): CoachSideboardDiff {
        val old = before?.cards.orEmpty()
            .groupBy { it.card.name.lowercase() }
            .mapValues { (_, cards) -> cards.sumOf { it.quantity } to cards.first().card.name }
        val new = after?.cards.orEmpty()
            .groupBy { it.card.name.lowercase() }
            .mapValues { (_, cards) -> cards.sumOf { it.quantity } to cards.first().card.name }
        val cards = (old.keys + new.keys).distinct().sorted().mapNotNull { key ->
            val oldQuantity = old[key]?.first ?: 0
            val newQuantity = new[key]?.first ?: 0
            val change = when {
                oldQuantity == newQuantity -> return@mapNotNull null
                oldQuantity == 0 -> CoachChangeKind.ADDED
                newQuantity == 0 -> CoachChangeKind.REMOVED
                else -> CoachChangeKind.CHANGED
            }
            CoachCardChange(
                cardName = new[key]?.second ?: old[key]?.second.orEmpty(),
                change = change,
                before = oldQuantity,
                after = newQuantity,
            )
        }
        return CoachSideboardDiff(
            overviewChanged = before?.overview != after?.overview,
            cards = cards,
        )
    }

    private fun keyCardChanges(before: List<KeyCard>, after: List<KeyCard>): List<CoachKeyCardChange> {
        fun signature(card: KeyCard) = listOf(card.copies, card.role, card.importance, card.usage)
        val old = before.associateBy { it.card.name.lowercase() }
        val new = after.associateBy { it.card.name.lowercase() }
        return (old.keys + new.keys).distinct().sorted().mapNotNull { key ->
            val oldCard = old[key]
            val newCard = new[key]
            val change = changeKind(oldCard != null, newCard != null) ?: when {
                oldCard != null && newCard != null && signature(oldCard) != signature(newCard) ->
                    CoachChangeKind.CHANGED
                else -> return@mapNotNull null
            }
            CoachKeyCardChange(newCard?.card?.name ?: oldCard?.card?.name.orEmpty(), change)
        }
    }

    private fun changeKind(wasThere: Boolean, isThere: Boolean): CoachChangeKind? = when {
        !wasThere && isThere -> CoachChangeKind.ADDED
        wasThere && !isThere -> CoachChangeKind.REMOVED
        else -> null
    }

    private fun mulligan(mulligan: MulliganStrategy) = listOf(
        mulligan.keep,
        mulligan.mulligan,
        mulligan.valuableCards.map { "${it.name} x${it.copies}" },
        mulligan.riskyKeeps,
    )

    private fun winConditions(report: DeckCoachReport) = report.winConditions.map {
        Triple(it.title, it.description, it.cards.map { card -> "${card.name} x${card.copies}" })
    }

    private fun goodHands(report: DeckCoachReport) = report.goodHands.map {
        listOf(
            it.cards.map { card -> "${card.name} x${card.copies}" },
            listOf(it.explanation, it.firstTurns, it.keepReason),
        )
    }

    private fun badHands(report: DeckCoachReport) = report.badHands.map {
        listOf(
            it.cards.map { card -> "${card.name} x${card.copies}" },
            listOf(it.problem, it.keepIf),
        )
    }

    private fun added(before: List<String>, after: List<String>): List<String> =
        after.filterNot { it in before.toSet() }.distinct()
}
