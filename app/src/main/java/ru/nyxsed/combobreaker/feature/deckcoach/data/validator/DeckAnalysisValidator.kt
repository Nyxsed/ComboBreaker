package ru.nyxsed.combobreaker.feature.deckcoach.data.validator

import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.AlternativeCardDto
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.AlternativeSideboardDto
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.CardPointerDto
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.DECK_ANALYSIS_SCHEMA_VERSION
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.DeckAnalysisDto
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.SuggestionDto
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.SwapDto
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.AlternativeCard
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.AlternativeSideboard
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.Archetype
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.BadHand
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CardMention
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CardSuggestion
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CardSwap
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
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.RejectedItem
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SuggestedCard
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SuggestionKind
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.WinCondition
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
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

        fun suggestions(part: CoachPart, isMain: Boolean, list: List<SuggestionDto>) = list.mapNotNull { dto ->
            item(part, "${dto.type}: ${label(snapshot, dto.card)}") { suggestion(dto, isMain, snapshot).withNames(names) }
        }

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
            mainboardSuggestions = suggestions(CoachPart.MAIN_SUGGESTION, true, answer.mainboardSuggestions),
            sideboardSuggestions = suggestions(CoachPart.SIDE_SUGGESTION, false, answer.sideboardSuggestions),
            alternativeSideboard = alternativeSideboard(answer.alternativeSideboard, snapshot, names, rejected),
            swaps = answer.swaps.mapNotNull { dto ->
                item(CoachPart.SWAP, "${label(snapshot, dto.remove)} → ${label(snapshot, dto.add)}") {
                    swap(dto, snapshot).withNames(names)
                }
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

    /** A card of the deck or one from outside it. */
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
                if (snapshot.cards.any { isSameName(name, it.name) }) reject(CoachIssue.AlreadyInDeck(name))
                SuggestedCard(external = ExternalCard(name))
            }
            else -> reject(CoachIssue.UnclearCard)
        }
    }

    private fun isSameName(first: String, second: String): Boolean =
        CardNames.matchKeys(first).any { it in CardNames.matchKeys(second) }

    private fun suggestion(dto: SuggestionDto, isMain: Boolean, snapshot: DeckSnapshot): CardSuggestion {
        if (dto.reason.isBlank()) reject(CoachIssue.EmptyText)
        if (dto.quantity != null && dto.quantity < 1) reject(CoachIssue.MissingQuantity)
        val kind = SuggestionKind.valueOf(dto.type.uppercase())
        val pointer = dto.card?.takeIf { !it.cardRef.isNullOrBlank() || !it.name.isNullOrBlank() }
        if (pointer == null) {
            if (kind != SuggestionKind.MISSING_ANSWERS) reject(CoachIssue.UnclearCard)
            return CardSuggestion(kind, null, dto.quantity, dto.reason.trim(), dto.tradeoffs.trim())
        }
        val card = resolve(pointer, snapshot)
        val inDeck = card.inDeck
        val section = inDeck?.section
        var quantity = dto.quantity

        fun requireSection(vararg allowed: SnapshotSection) {
            if (section == null || section !in allowed) reject(CoachIssue.WrongSection(card.name))
        }

        fun requireQuantity(): Int = quantity ?: reject(CoachIssue.MissingQuantity)

        fun requireAvailable(copies: Int) {
            val wanted = requireQuantity()
            if (wanted > copies) reject(CoachIssue.TooManyCopies(card.name, wanted, copies))
        }

        when (kind) {
            SuggestionKind.ADD -> {
                // The main deck takes cards of the sideboard or new ones; the sideboard the reverse.
                val source = if (isMain) SnapshotSection.SIDEBOARD else SnapshotSection.MAINBOARD
                if (section != null) requireSection(source)
                val target = if (isMain) SnapshotSection.MAINBOARD else SnapshotSection.SIDEBOARD
                checkRoom(card, requireQuantity(), target, snapshot)
            }
            SuggestionKind.INCREASE -> {
                if (!isMain) reject(CoachIssue.WrongSection(card.name))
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
            SuggestionKind.RARELY_USEFUL -> {
                requireSection(SnapshotSection.SIDEBOARD)
                if (quantity != null) requireAvailable(checkNotNull(inDeck).copies)
            }
            SuggestionKind.REDISTRIBUTE -> {
                requireSection(SnapshotSection.SIDEBOARD, SnapshotSection.MAINBOARD)
                requireAvailable(checkNotNull(inDeck).copies)
            }
            SuggestionKind.MISSING_ANSWERS -> Unit
        }
        return CardSuggestion(kind, card, quantity, dto.reason.trim(), dto.tradeoffs.trim())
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

    private fun swap(dto: SwapDto, snapshot: DeckSnapshot): CardSwap {
        if (dto.reason.isBlank()) reject(CoachIssue.EmptyText)
        val remove = resolve(dto.remove, snapshot)
        val removed = remove.inDeck?.takeIf { it.section in MOVABLE } ?: reject(CoachIssue.WrongSection(remove.name))
        val add = resolve(dto.add, snapshot)
        if (isSameName(remove.name, add.name)) reject(CoachIssue.SameCard(add.name))
        if (dto.quantity < 1) reject(CoachIssue.MissingQuantity)
        if (dto.quantity > removed.copies) {
            reject(CoachIssue.TooManyCopies(remove.name, dto.quantity, removed.copies))
        }
        val addedSection = add.inDeck?.section
        if (addedSection != null && addedSection !in MOVABLE) reject(CoachIssue.WrongSection(add.name))
        // The new card takes the place of the removed one.
        checkRoom(add, dto.quantity, removed.section, snapshot)
        return CardSwap(remove, add, dto.quantity, dto.reason.trim(), dto.benefit.trim(), dto.drawbacks.trim())
    }

    /**
     * The proposed sideboard of the cards that passed. Anything the model sends for a format
     * without one is ignored: it was not asked for.
     */
    private fun alternativeSideboard(
        dto: AlternativeSideboardDto,
        snapshot: DeckSnapshot,
        names: CardRefNames,
        rejected: MutableList<RejectedItem>,
    ): AlternativeSideboard? {
        val current = snapshot.cardsOf(SnapshotSection.SIDEBOARD).sumOf { it.quantity }
        val size = CopyLimits.alternativeSideboardSize(snapshot.format, current) ?: return null
        val cards = mutableListOf<AlternativeCard>()
        dto.cards.forEach { entry ->
            try {
                cards += alternativeCard(entry, cards, snapshot).let { it.copy(reason = names.apply(it.reason)) }
            } catch (e: Rejection) {
                rejected += RejectedItem(CoachPart.ALTERNATIVE_SIDEBOARD, label(snapshot, entry.card), e.issue)
            }
        }
        val count = cards.sumOf { it.quantity }
        if (count > size) {
            rejected += RejectedItem(
                CoachPart.ALTERNATIVE_SIDEBOARD,
                "",
                CoachIssue.SideboardTooLarge(count, size),
            )
            return null
        }
        if (cards.isEmpty()) return null
        return AlternativeSideboard(names.apply(dto.overview.trim()), cards, size)
    }

    private fun alternativeCard(
        dto: AlternativeCardDto,
        accepted: List<AlternativeCard>,
        snapshot: DeckSnapshot,
    ): AlternativeCard {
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
        return AlternativeCard(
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

    private fun CardSwap.withNames(names: CardRefNames) =
        copy(reason = names.apply(reason), benefit = names.apply(benefit), drawbacks = names.apply(drawbacks))

    private fun List<String>.clean() = map { it.trim() }.filter { it.isNotEmpty() }

    private companion object {
        const val MIN_GOOD_HANDS = 3

        /** The sections whose cards can change places. */
        val MOVABLE = setOf(SnapshotSection.MAINBOARD, SnapshotSection.SIDEBOARD)
        val SENTENCE_END = Regex("[.!?…]+(\\s|$)")
        val PERCENTAGE = Regex("\\d\\s?%")
    }
}
