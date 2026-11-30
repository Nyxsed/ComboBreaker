package ru.nyxsed.combobreaker.feature.deckcoach.domain.usecase

import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CardSuggestion
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachIssue
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachPart
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachValidation
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachWarning
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CopyLimits
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.DeckCoachReport
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.ExternalCard
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.ExternalCheck
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.RejectedItem
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SuggestedCard
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardCatalog
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLegality
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLookup
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import javax.inject.Inject

/**
 * Checks the cards an analysis names from outside the deck. A card that does not exist, is not
 * legal in the format or does not fit the commander's colors is left out of the analysis. A card
 * that could not be checked stays, marked as unverified.
 */
class VerifyExternalCardsUseCase @Inject constructor(
    private val catalog: CardCatalog,
) {
    /**
     * Looks up the names of [report] that [known] does not answer yet; at most [MAX_LOOKUPS] of
     * them, the rest stay unverified.
     */
    suspend fun lookUp(report: DeckCoachReport, known: Map<String, CardLookup>): Map<String, CardLookup> {
        val result = known.toMutableMap()
        ExternalCardRules.names(report)
            .distinctBy(ExternalCardRules::key)
            .filter { result[ExternalCardRules.key(it)].let { found -> found == null || found == CardLookup.Unavailable } }
            .take(MAX_LOOKUPS)
            .forEach { name ->
                val answer = catalog.find(name)
                result[ExternalCardRules.key(name)] = answer
            }
        return result
    }

    private companion object {
        const val MAX_LOOKUPS = 40
    }
}

/** What the answers of the card database do to an analysis. */
object ExternalCardRules {

    fun key(name: String): String = CardNames.normalize(name)

    /** The names of all cards from outside the deck. */
    fun names(report: DeckCoachReport): List<String> =
        ((report.mainboardSuggestions + report.sideboardSuggestions).mapNotNull { it.card } +
            report.swaps.flatMap { listOf(it.remove, it.add) } +
            report.alternativeSideboard?.cards.orEmpty().map { it.card })
            .mapNotNull { it.external?.name }

    /** @return [validation] with the cards marked, and the items about unusable cards moved to the rejected. */
    fun apply(validation: CoachValidation, snapshot: DeckSnapshot, lookups: Map<String, CardLookup>): CoachValidation {
        val report = validation.report ?: return validation
        val rejected = validation.rejected.toMutableList()
        val commanderColors = commanderColors(snapshot)

        /** @return the checked card, or the reason it cannot be suggested. */
        fun check(card: SuggestedCard, quantity: Int?): Pair<SuggestedCard, CoachIssue?> {
            val external = card.external ?: return card to null
            return when (val found = lookups[key(external.name)]) {
                null, CardLookup.Unavailable -> card to null
                CardLookup.NotFound -> card to CoachIssue.CardNotFound(external.name)
                is CardLookup.Found -> {
                    val verified = SuggestedCard(
                        external = ExternalCard(
                            name = found.name,
                            check = ExternalCheck.VERIFIED,
                            oracleId = found.oracleId,
                            typeLine = found.typeLine,
                            pageUrl = found.pageUrl,
                        ),
                    )
                    verified to problem(found, quantity, report.format, snapshot, commanderColors)
                }
            }
        }

        fun suggestions(part: CoachPart, list: List<CardSuggestion>) = list.mapNotNull { suggestion ->
            val card = suggestion.card ?: return@mapNotNull suggestion
            val (checked, issue) = check(card, suggestion.quantity)
            if (issue == null) {
                suggestion.copy(card = checked)
            } else {
                rejected += RejectedItem(part, card.name, issue)
                null
            }
        }

        val swaps = report.swaps.mapNotNull { swap ->
            val (added, issue) = check(swap.add, swap.quantity)
            if (issue == null) {
                swap.copy(add = added)
            } else {
                rejected += RejectedItem(CoachPart.SWAP, "${swap.remove.name} → ${swap.add.name}", issue)
                null
            }
        }
        val alternative = report.alternativeSideboard?.let { sideboard ->
            val cards = sideboard.cards.mapNotNull { entry ->
                val (checked, issue) = check(entry.card, entry.quantity)
                if (issue == null) {
                    entry.copy(card = checked)
                } else {
                    rejected += RejectedItem(CoachPart.ALTERNATIVE_SIDEBOARD, entry.card.name, issue)
                    null
                }
            }
            sideboard.copy(cards = cards).takeIf { cards.isNotEmpty() }
        }
        val checkedReport = report.copy(
            alternativeSideboard = alternative,
            mainboardSuggestions = suggestions(CoachPart.MAIN_SUGGESTION, report.mainboardSuggestions),
            sideboardSuggestions = suggestions(CoachPart.SIDE_SUGGESTION, report.sideboardSuggestions),
            swaps = swaps,
        )
        val unverified = ((checkedReport.mainboardSuggestions + checkedReport.sideboardSuggestions)
            .mapNotNull { it.card } + checkedReport.swaps.map { it.add } +
            checkedReport.alternativeSideboard?.cards.orEmpty().map { it.card })
            .mapNotNull { it.external }
            .filter { it.check == ExternalCheck.UNVERIFIED }
            .distinctBy { key(it.name) }
            .size
        val warnings = validation.warnings.filterNot { it is CoachWarning.UnverifiedCards } +
            listOfNotNull(CoachWarning.UnverifiedCards(unverified).takeIf { unverified > 0 })
        return validation.copy(report = checkedReport, rejected = rejected, warnings = warnings)
    }

    private fun problem(
        card: CardLookup.Found,
        quantity: Int?,
        format: DeckFormat,
        snapshot: DeckSnapshot,
        commanderColors: Set<MtgColor>?,
    ): CoachIssue? {
        // A name the database writes differently may turn out to be a card of the deck.
        if (snapshot.cards.any { owned -> CardNames.matchKeys(owned.name).any { it in CardNames.matchKeys(card.name) } }) {
            return CoachIssue.AlreadyInDeck(card.name)
        }
        val legality = card.legalities[format]
        if (legality == CardLegality.ILLEGAL) return CoachIssue.NotLegal(card.name)
        if (commanderColors != null && !commanderColors.containsAll(card.colorIdentity)) {
            return CoachIssue.OutsideColorIdentity(card.name)
        }
        if (quantity != null) {
            val limit = if (legality == CardLegality.RESTRICTED) {
                1
            } else {
                CopyLimits.of(format, card.name, card.typeLine, oracleText = null)
            }
            if (limit != null && quantity > limit) return CoachIssue.OverCopyLimit(card.name, limit)
        }
        return null
    }

    /** The commander's color identity; `null` if there is no commander or its data is unknown. */
    private fun commanderColors(snapshot: DeckSnapshot): Set<MtgColor>? {
        val commanders = snapshot.cardsOf(SnapshotSection.COMMANDER)
        if (commanders.isEmpty() || commanders.any { it.typeLine == null }) return null
        return commanders.flatMap { it.colorIdentity.orEmpty().mapNotNull(MtgColor::fromSymbol) }.toSet()
    }
}
