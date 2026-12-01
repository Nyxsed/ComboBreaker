package ru.nyxsed.combobreaker.feature.deckcoach.data.validator

import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.CardPointerDto
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.DECK_ANALYSIS_SCHEMA_VERSION
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.DeckAnalysisDto
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.ProposedCardDto
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.ProposedSideboardDto
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.SuggestionDto
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.Archetype
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.BadHand
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CardMention
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CardSuggestion
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachError
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachIssue
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachPart
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachValidation
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CoachWarning
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CopyLimits
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.DeckCoachGeneration
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.DeckCoachReport
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.ExternalCard
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.GoodHand
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.HandGuidelines
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.KeyCard
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.MulliganStrategy
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.PlanStage
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.ProposedCard
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.ProposedSideboard
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.RejectedItem
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.ReplacedCard
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.RequestedSideboards
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SuggestedCard
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SuggestionKind
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.WinCondition
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.sideboardWarnings
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRules
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotCard
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.contractCode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.CardRefNames
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DeckSnapshotFactory
import javax.inject.Inject

/**
 * Checks an answer against the deck it was asked about, the same way for the API and the manual
 * mode, and turns it into a report of only the items that passed. A wrong card is never replaced
 * by a similar one: the item is left out and the reason told.
 */
class DeckAnalysisValidator @Inject constructor() {

    private class Rejection(val issue: CoachIssue) : Exception()

    fun validate(
        answer: DeckAnalysisDto,
        snapshot: DeckSnapshot,
        generation: DeckCoachGeneration,
        sources: List<ResearchSource>,
        sourceOrigin: SourceOrigin,
    ): CoachValidation {
        val errors = errors(answer, snapshot)
        if (errors.isNotEmpty()) return CoachValidation(report = null, errors = errors)

        val rejected = mutableListOf<RejectedItem>()
        // The errors above guarantee that the answer is about this very snapshot.
        val names = CardRefNames(DeckSnapshotFactory.request(snapshot, RequestParameters()))

        fun String.text() = names.apply(trim())

        fun List<String>.texts() = names.apply(clean())

        /** Runs [build]; a rejected item is recorded and left out. */
        fun <T> item(part: CoachPart, label: String, build: () -> T): T? = try {
            build()
        } catch (e: Rejection) {
            rejected += RejectedItem(part, label, e.issue)
            null
        }

        fun mentions(part: CoachPart, label: String, refs: List<String>): List<CardMention> =
            refs.map { it.trim() }.distinct().mapNotNull { ref ->
                item(part, label) { mention(card(snapshot, ref)) }
            }

        val keyCards = mutableListOf<KeyCard>()
        answer.keyCards.forEach { dto ->
            item(CoachPart.KEY_CARD, label(snapshot, dto.cardRef)) {
                val card = card(snapshot, dto.cardRef.trim())
                if (keyCards.any { it.card.cardId == card.cardId }) reject(CoachIssue.DuplicateCard)
                if (dto.role.isBlank() || dto.importance.isBlank()) reject(CoachIssue.EmptyText)
                keyCards += KeyCard(
                    card = mention(card),
                    copies = snapshot.cards.filter { it.cardId == card.cardId }.sumOf { it.quantity },
                    role = dto.role.text(),
                    importance = dto.importance.text(),
                    usage = dto.usage.text(),
                )
            }
        }

        val goodHands = answer.goodHands.mapIndexedNotNull { index, dto ->
            item(CoachPart.GOOD_HAND, "#${index + 1}") {
                if (dto.explanation.isBlank()) reject(CoachIssue.EmptyText)
                GoodHand(
                    hand(dto.cardRefs, snapshot),
                    dto.explanation.text(),
                    dto.firstTurns.text(),
                    dto.keepReason.text(),
                )
            }
        }
        val badHands = answer.badHands.mapIndexedNotNull { index, dto ->
            item(CoachPart.BAD_HAND, "#${index + 1}") {
                if (dto.problem.isBlank()) reject(CoachIssue.EmptyText)
                BadHand(hand(dto.cardRefs, snapshot), dto.problem.text(), dto.keepIf.text())
            }
        }

        val requested = RequestedSideboards.of(snapshot.format, generation.usedLocalMeta)

        val report = DeckCoachReport(
            deckId = snapshot.deckId,
            deckName = snapshot.deckName,
            format = snapshot.format,
            deckFingerprint = snapshot.fingerprint,
            summary = answer.summary.text(),
            archetype = Archetype(answer.archetype.name.text(), answer.archetype.isCertain),
            gamePlan = answer.gamePlan.overview.text(),
            stages = answer.gamePlan.stages.map { PlanStage(it.title.text(), it.text.text()) },
            winConditions = answer.winConditions.map {
                WinCondition(
                    it.title.text(),
                    it.description.text(),
                    mentions(CoachPart.WIN_CONDITION, it.title.text(), it.cardRefs),
                )
            },
            keyCards = keyCards,
            handGuidelines = HandGuidelines(answer.openingHands.landCount.text(), answer.openingHands.principles.texts()),
            goodHands = goodHands,
            badHands = badHands,
            mulligan = MulliganStrategy(
                keep = answer.mulligan.keep.texts(),
                mulligan = answer.mulligan.mulligan.texts(),
                valuableCards = mentions(CoachPart.VALUABLE_CARD, "", answer.mulligan.valuableCardRefs),
                riskyKeeps = answer.mulligan.riskyKeeps.texts(),
            ),
            mainboardSuggestions = answer.mainboardSuggestions.mapNotNull { dto ->
                item(CoachPart.MAIN_SUGGESTION, "${dto.type}: ${label(snapshot, dto.card)}") {
                    suggestion(dto, snapshot).withNames(names)
                }
            },
            openSideboard = answer.openSideboard?.takeIf { requested.open }?.let {
                sideboard(CoachPart.OPEN_SIDEBOARD, it, snapshot, names, rejected)
            },
            localSideboard = answer.localSideboard?.takeIf { requested.local }?.let {
                sideboard(CoachPart.LOCAL_SIDEBOARD, it, snapshot, names, rejected)
            },
            notes = answer.notes.texts(),
            assumptions = answer.assumptions.texts(),
            warnings = answer.warnings.texts(),
            sources = sources,
            sourceOrigin = sourceOrigin,
            generation = generation,
        )
        return CoachValidation(report, rejected = rejected, warnings = warnings(report, snapshot))
    }

    private fun errors(answer: DeckAnalysisDto, snapshot: DeckSnapshot): List<CoachError> = buildList {
        if (answer.schemaVersion != DECK_ANALYSIS_SCHEMA_VERSION) {
            add(CoachError.UnsupportedSchemaVersion(answer.schemaVersion))
        }
        if (answer.deckFingerprint.trim() != snapshot.fingerprint) {
            add(CoachError.FingerprintMismatch(snapshot.fingerprint, answer.deckFingerprint.trim()))
        }
        if (!answer.format.trim().equals(snapshot.format.contractCode, ignoreCase = true)) {
            add(CoachError.FormatMismatch(snapshot.format.contractCode, answer.format.trim()))
        }
        if (answer.summary.isBlank()) add(CoachError.EmptySummary)
        if (answer.gamePlan.overview.isBlank()) add(CoachError.EmptyGamePlan)
    }

    private fun reject(issue: CoachIssue): Nothing = throw Rejection(issue)

    private fun card(snapshot: DeckSnapshot, ref: String): SnapshotCard =
        snapshot.card(ref) ?: reject(CoachIssue.UnknownCard(ref))

    private fun mention(card: SnapshotCard) =
        CardMention(card.ref, card.cardId, card.name, card.section, card.quantity)

    private fun hand(refs: List<String>, snapshot: DeckSnapshot): List<CardMention> =
        when (val result = OpeningHandValidator.check(refs, snapshot)) {
            is OpeningHandValidator.Result.Valid -> result.cards.map(::mention)
            is OpeningHandValidator.Result.Invalid -> reject(result.issue)
        }

    /**
     * A card of the deck or one from outside it. The AI does not see the sideboard, so a card of
     * it is named like any other outside card; the app knows that the deck has it.
     */
    private fun resolve(pointer: CardPointerDto, snapshot: DeckSnapshot): SuggestedCard {
        val ref = pointer.cardRef?.trim()?.ifEmpty { null }
        val name = pointer.name?.trim()?.ifEmpty { null }
        return when {
            ref != null -> {
                val card = card(snapshot, ref)
                // A name next to a reference must speak of the same card.
                if (name != null && !isSameName(name, card.name)) reject(CoachIssue.UnclearCard)
                SuggestedCard(inDeck = mention(card))
            }
            name != null -> {
                val owned = snapshot.cards.filter { isSameName(name, it.name) }
                when {
                    owned.isEmpty() -> SuggestedCard(external = ExternalCard(name))
                    owned.all { it.section == SnapshotSection.SIDEBOARD } ->
                        SuggestedCard(inDeck = mention(owned.first()))
                    else -> reject(CoachIssue.AlreadyInDeck(name))
                }
            }
            else -> reject(CoachIssue.UnclearCard)
        }
    }

    private fun isSameName(first: String, second: String): Boolean =
        CardNames.matchKeys(first).any { it in CardNames.matchKeys(second) }

    private fun suggestion(dto: SuggestionDto, snapshot: DeckSnapshot): CardSuggestion {
        if (dto.reason.isBlank()) reject(CoachIssue.EmptyText)
        if (dto.quantity != null && dto.quantity < 1) reject(CoachIssue.MissingQuantity)
        val kind = SuggestionKind.valueOf(dto.type.uppercase())
        val card = resolve(dto.card, snapshot)
        val inDeck = card.inDeck
        val section = inDeck?.section
        var quantity = dto.quantity

        fun requireSection(allowed: SnapshotSection) {
            if (section != allowed) reject(CoachIssue.WrongSection(card.name))
        }

        fun requireQuantity(): Int = quantity ?: reject(CoachIssue.MissingQuantity)

        fun requireAvailable(copies: Int) {
            val wanted = requireQuantity()
            if (wanted > copies) reject(CoachIssue.TooManyCopies(card.name, wanted, copies))
        }

        when (kind) {
            SuggestionKind.ADD -> {
                // The main deck takes new cards, also those that are in the sideboard now.
                if (section != null) requireSection(SnapshotSection.SIDEBOARD)
                checkRoom(card, requireQuantity(), SnapshotSection.MAINBOARD, snapshot)
            }
            SuggestionKind.INCREASE -> {
                requireSection(SnapshotSection.MAINBOARD)
                checkRoom(card, requireQuantity(), SnapshotSection.MAINBOARD, snapshot)
            }
            SuggestionKind.DECREASE -> {
                requireSection(SnapshotSection.MAINBOARD)
                requireAvailable(checkNotNull(inDeck).copies)
            }
            SuggestionKind.CUT -> {
                requireSection(SnapshotSection.MAINBOARD)
                quantity = quantity ?: checkNotNull(inDeck).copies
                requireAvailable(checkNotNull(inDeck).copies)
            }
        }
        val replaces = if (kind == SuggestionKind.ADD || kind == SuggestionKind.INCREASE) {
            replaced(dto, card, requireQuantity(), snapshot)
        } else {
            emptyList()
        }
        return CardSuggestion(kind, card, quantity, dto.reason.trim(), dto.tradeoffs.trim(), replaces)
    }

    /**
     * What goes out for [quantity] new copies of [card]: as many cards of the main deck. A main
     * deck that is still too small may take cards without losing as many.
     */
    private fun replaced(
        dto: SuggestionDto,
        card: SuggestedCard,
        quantity: Int,
        snapshot: DeckSnapshot,
    ): List<ReplacedCard> {
        fun wrong(): Nothing = reject(CoachIssue.BadReplacement(card.name))

        val result = dto.replaces.map { entry ->
            val out = card(snapshot, entry.cardRef.trim())
            if (out.section != SnapshotSection.MAINBOARD) wrong()
            if (isSameName(out.name, card.name)) reject(CoachIssue.SameCard(out.name))
            if (entry.quantity < 1 || entry.quantity > out.quantity) wrong()
            ReplacedCard(mention(out), entry.quantity)
        }
        if (result.distinctBy { it.card.cardId }.size != result.size) wrong()
        val total = result.sumOf { it.quantity }
        val minimum = (SideboardRules.of(snapshot.format) as? SideboardRules.Constructed)?.minimumMainDeck
        val isShort = minimum != null &&
            snapshot.cardsOf(SnapshotSection.MAINBOARD).sumOf { it.quantity } < minimum
        if (total > quantity || total < quantity && !isShort) wrong()
        return result
    }

    /**
     * Whether [quantity] copies may come into [target]: copies the deck has in other sections
     * only move over, and what is new must keep the whole deck within the format's limit.
     */
    private fun checkRoom(card: SuggestedCard, quantity: Int, target: SnapshotSection, snapshot: DeckSnapshot) {
        val inDeck = card.inDeck
        val entries = snapshot.cards.filter { inDeck != null && it.cardId == inDeck.cardId }
        val movable = entries.filter { it.section != target && it.section in MOVABLE }.sumOf { it.quantity }
        val newCopies = quantity - movable
        if (newCopies <= 0) return
        val known = entries.firstOrNull()
        // The text of an outside card is not known here: only basic lands are told by name.
        val limit = CopyLimits.of(snapshot.format, card.name, known?.typeLine, known?.oracleText) ?: return
        if (entries.sumOf { it.quantity } + newCopies > limit) reject(CoachIssue.OverCopyLimit(card.name, limit))
    }

    /** A proposed sideboard of the cards that passed; `null` if none of it can be shown. */
    private fun sideboard(
        part: CoachPart,
        dto: ProposedSideboardDto,
        snapshot: DeckSnapshot,
        names: CardRefNames,
        rejected: MutableList<RejectedItem>,
    ): ProposedSideboard? {
        val size = CopyLimits.sideboardSize(snapshot.format) ?: return null
        val cards = mutableListOf<ProposedCard>()
        dto.cards.forEach { entry ->
            try {
                cards += proposedCard(entry, cards, snapshot).let { it.copy(reason = names.apply(it.reason)) }
            } catch (e: Rejection) {
                rejected += RejectedItem(part, label(snapshot, entry.card), e.issue)
            }
        }
        val count = cards.sumOf { it.quantity }
        if (count > size) {
            rejected += RejectedItem(part, "", CoachIssue.SideboardTooLarge(count, size))
            return null
        }
        if (cards.isEmpty()) return null
        return ProposedSideboard(names.apply(dto.overview.trim()), cards, size)
    }

    private fun proposedCard(
        dto: ProposedCardDto,
        accepted: List<ProposedCard>,
        snapshot: DeckSnapshot,
    ): ProposedCard {
        if (dto.reason.isBlank()) reject(CoachIssue.EmptyText)
        if (dto.quantity < 1) reject(CoachIssue.MissingQuantity)
        val card = resolve(dto.card, snapshot)
        val inDeck = card.inDeck
        if (inDeck != null && inDeck.section !in MOVABLE) reject(CoachIssue.WrongSection(card.name))
        val isListed = accepted.any {
            if (inDeck != null) it.card.inDeck?.cardId == inDeck.cardId else isSameName(it.card.name, card.name)
        }
        if (isListed) reject(CoachIssue.DuplicateCard)
        val entries = snapshot.cards.filter { inDeck != null && it.cardId == inDeck.cardId }
        // The main deck stays as it is; only the current sideboard is replaced.
        val outside = entries.filter { it.section != SnapshotSection.SIDEBOARD }.sumOf { it.quantity }
        val known = entries.firstOrNull()
        val limit = CopyLimits.of(snapshot.format, card.name, known?.typeLine, known?.oracleText)
        if (limit != null && outside + dto.quantity > limit) reject(CoachIssue.OverCopyLimit(card.name, limit))
        return ProposedCard(
            card = card,
            quantity = dto.quantity,
            reason = dto.reason.trim(),
            copiesInSideboard = entries.filter { it.section == SnapshotSection.SIDEBOARD }.sumOf { it.quantity },
        )
    }

    private fun warnings(report: DeckCoachReport, snapshot: DeckSnapshot): List<CoachWarning> = buildList {
        val sentences = report.summary.split(SENTENCE_END).count { it.isNotBlank() }
        if (sentences !in 2..4) add(CoachWarning.SummaryLength(sentences))
        val mainDeck = snapshot.cardsOf(SnapshotSection.MAINBOARD).sumOf { it.quantity }
        if (mainDeck < OpeningHandValidator.HAND_SIZE) {
            add(CoachWarning.SmallMainDeck(mainDeck))
        } else if (report.goodHands.size < MIN_GOOD_HANDS) {
            add(CoachWarning.FewGoodHands(report.goodHands.size))
        }
        if (report.keyCards.isEmpty()) add(CoachWarning.NoKeyCards)
        addAll(sideboardWarnings(report))
        val texts = listOf(report.summary, report.gamePlan) + report.notes + report.stages.map { it.text }
        if (report.sources.isEmpty() && texts.any { PERCENTAGE.containsMatchIn(it) }) {
            add(CoachWarning.UnverifiedPercentages)
        }
    }

    /** Resolved name of a reference, for telling which item was rejected. */
    private fun label(snapshot: DeckSnapshot, ref: String): String = snapshot.card(ref.trim())?.name ?: ref

    private fun label(snapshot: DeckSnapshot, pointer: CardPointerDto?): String =
        pointer?.cardRef?.takeIf { it.isNotBlank() }?.let { label(snapshot, it) } ?: pointer?.name.orEmpty()

    private fun CardSuggestion.withNames(names: CardRefNames) =
        copy(reason = names.apply(reason), tradeoffs = names.apply(tradeoffs))

    private fun List<String>.clean() = map { it.trim() }.filter { it.isNotEmpty() }

    private companion object {
        const val MIN_GOOD_HANDS = 3

        /** The sections whose cards can change places. */
        val MOVABLE = setOf(SnapshotSection.MAINBOARD, SnapshotSection.SIDEBOARD)
        val SENTENCE_END = Regex("[.!?…]+(\\s|$)")
        val PERCENTAGE = Regex("\\d\\s?%")
    }
}
