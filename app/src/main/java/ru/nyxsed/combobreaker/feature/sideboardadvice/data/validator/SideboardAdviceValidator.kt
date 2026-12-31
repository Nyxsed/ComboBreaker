package ru.nyxsed.combobreaker.feature.sideboardadvice.data.validator

import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CopyLimits
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLegality
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.CardLookup
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.parser.AdviceCardPointerDto
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.parser.SIDEBOARD_ADVICE_SCHEMA_VERSION
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.parser.SideboardAdviceDto
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.AdviceCard
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.AdviceCardOrigin
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.AdviceError
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.AdviceIssue
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.AdviceWarning
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.RejectedReplacement
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdvice
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdviceGeneration
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdviceValidation
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardReplacement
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
 * Checks sideboard advice against the deck and the card database. A wrong swap is left out with
 * the reason told; a wrong answer version, fingerprint or format blocks the whole answer.
 */
class SideboardAdviceValidator @Inject constructor() {

    private class Rejection(val issue: AdviceIssue) : Exception()

    private sealed interface AddTarget {
        data class Owned(val card: SnapshotCard) : AddTarget
        data class External(val name: String, val found: CardLookup.Found?) : AddTarget
    }

    fun validate(
        dto: SideboardAdviceDto,
        snapshot: DeckSnapshot,
        generation: SideboardAdviceGeneration,
        sources: List<ResearchSource>,
        sourceOrigin: SourceOrigin,
        lookups: Map<String, CardLookup>,
    ): SideboardAdviceValidation {
        val errors = errors(dto, snapshot)
        if (errors.isNotEmpty()) return SideboardAdviceValidation(errors = errors)

        val names = CardRefNames(DeckSnapshotFactory.request(snapshot, RequestParameters()))
        val sideboard = snapshot.cardsOf(SnapshotSection.SIDEBOARD)
        val sideboardCounts = mutableMapOf<Long, Int>()
        sideboard.forEach { sideboardCounts[it.cardId] = (sideboardCounts[it.cardId] ?: 0) + it.quantity }
        val externalCounts = mutableMapOf<String, Int>()
        val commanderColors = commanderColors(snapshot)
        val replacements = mutableListOf<SideboardReplacement>()
        val rejected = mutableListOf<RejectedReplacement>()

        dto.replacements.forEach { entry ->
            val removeRef = entry.removeCardRef.trim()
            val addLabel = entry.addCard.let { pointer ->
                pointer.cardRef?.trim()?.ifEmpty { null } ?: pointer.name?.trim().orEmpty()
            }
            try {
                if (entry.quantity < 1) reject(AdviceIssue.MissingQuantity)
                if (entry.reason.isBlank()) reject(AdviceIssue.EmptyReason)
                val removeCard = snapshot.card(removeRef) ?: reject(AdviceIssue.UnknownCard(removeRef))
                if (removeCard.section != SnapshotSection.SIDEBOARD) {
                    reject(AdviceIssue.NotInSideboard(removeCard.name))
                }
                val available = sideboardCounts[removeCard.cardId] ?: 0
                if (entry.quantity > available) {
                    reject(AdviceIssue.TooManyRemoved(removeCard.name, entry.quantity, available))
                }
                val target = resolveAdd(entry.addCard, snapshot, lookups, commanderColors)
                val added = when (target) {
                    is AddTarget.Owned -> {
                        val card = target.card
                        if (card.cardId == removeCard.cardId || isSameName(card.name, removeCard.name)) {
                            reject(AdviceIssue.SameCard(card.name))
                        }
                        val limit = CopyLimits.of(snapshot.format, card.name, card.typeLine, card.oracleText)
                        if (limit != null) {
                            val outside = snapshot.cards
                                .filter { it.cardId == card.cardId && it.section != SnapshotSection.SIDEBOARD }
                                .sumOf { it.quantity }
                            val total = outside + (sideboardCounts[card.cardId] ?: 0) + entry.quantity
                            if (total > limit) reject(AdviceIssue.OverCopyLimit(card.name, limit))
                        }
                        AdviceCard(
                            name = card.name,
                            ref = card.ref,
                            cardId = card.cardId,
                            section = card.section,
                            origin = AdviceCardOrigin.IN_DECK,
                        ).also {
                            sideboardCounts[removeCard.cardId] = available - entry.quantity
                            sideboardCounts[card.cardId] = (sideboardCounts[card.cardId] ?: 0) + entry.quantity
                        }
                    }

                    is AddTarget.External -> {
                        val found = target.found
                        val displayName = found?.name ?: target.name
                        if (isSameName(displayName, removeCard.name)) reject(AdviceIssue.SameCard(displayName))
                        val key = CardNames.normalize(displayName)
                        val origin = if (found != null) {
                            if (found.legalities[snapshot.format] == CardLegality.ILLEGAL) {
                                reject(AdviceIssue.NotLegal(displayName))
                            }
                            if (commanderColors != null && !commanderColors.containsAll(found.colorIdentity)) {
                                reject(AdviceIssue.OutsideColorIdentity(displayName))
                            }
                            val limit = if (found.legalities[snapshot.format] == CardLegality.RESTRICTED) {
                                1
                            } else {
                                CopyLimits.of(snapshot.format, found.name, found.typeLine, oracleText = null)
                            }
                            if (limit != null && (externalCounts[key] ?: 0) + entry.quantity > limit) {
                                reject(AdviceIssue.OverCopyLimit(found.name, limit))
                            }
                            AdviceCardOrigin.EXTERNAL_VERIFIED
                        } else {
                            val limit = CopyLimits.of(snapshot.format, displayName, typeLine = null, oracleText = null)
                            if (limit != null && (externalCounts[key] ?: 0) + entry.quantity > limit) {
                                reject(AdviceIssue.OverCopyLimit(displayName, limit))
                            }
                            AdviceCardOrigin.EXTERNAL_UNVERIFIED
                        }
                        AdviceCard(
                            name = displayName,
                            origin = origin,
                            pageUrl = found?.pageUrl,
                        ).also {
                            sideboardCounts[removeCard.cardId] = available - entry.quantity
                            externalCounts[key] = (externalCounts[key] ?: 0) + entry.quantity
                        }
                    }
                }
                replacements += SideboardReplacement(
                    remove = AdviceCard(
                        name = removeCard.name,
                        ref = removeCard.ref,
                        cardId = removeCard.cardId,
                        section = removeCard.section,
                        origin = AdviceCardOrigin.IN_DECK,
                    ),
                    add = added,
                    quantity = entry.quantity,
                    reason = names.apply(entry.reason.trim()),
                )
            } catch (e: Rejection) {
                rejected += RejectedReplacement(removeRef, addLabel, e.issue)
            }
        }

        val unverified = replacements
            .filter { it.add.origin == AdviceCardOrigin.EXTERNAL_UNVERIFIED }
            .map { CardNames.normalize(it.add.name) }
            .distinct()
            .size
        val warnings = if (unverified > 0) listOf(AdviceWarning.UnverifiedCards(unverified)) else emptyList()
        val advice = SideboardAdvice(
            deckId = snapshot.deckId,
            deckName = snapshot.deckName,
            format = snapshot.format,
            deckFingerprint = snapshot.fingerprint,
            summary = names.apply(dto.summary.trim()),
            replacements = replacements,
            assumptions = dto.assumptions.map { names.apply(it.trim()) }.filter { it.isNotEmpty() },
            warnings = dto.warnings.map { names.apply(it.trim()) }.filter { it.isNotEmpty() },
            sources = sources,
            sourceOrigin = sourceOrigin,
            generation = generation,
        )
        return SideboardAdviceValidation(
            advice = advice,
            rejected = rejected,
            warnings = warnings,
        )
    }

    private fun errors(dto: SideboardAdviceDto, snapshot: DeckSnapshot): List<AdviceError> = buildList {
        if (dto.schemaVersion != SIDEBOARD_ADVICE_SCHEMA_VERSION) {
            add(AdviceError.UnsupportedSchemaVersion(dto.schemaVersion))
        }
        if (dto.deckFingerprint.trim() != snapshot.fingerprint) {
            add(AdviceError.FingerprintMismatch(snapshot.fingerprint, dto.deckFingerprint.trim()))
        }
        if (!dto.format.trim().equals(snapshot.format.contractCode, ignoreCase = true)) {
            add(AdviceError.FormatMismatch(snapshot.format.contractCode, dto.format.trim()))
        }
        if (dto.summary.isBlank()) add(AdviceError.EmptySummary)
    }

    private fun resolveAdd(
        pointer: AdviceCardPointerDto,
        snapshot: DeckSnapshot,
        lookups: Map<String, CardLookup>,
        commanderColors: Set<MtgColor>?,
    ): AddTarget {
        val ref = pointer.cardRef?.trim()?.ifEmpty { null }
        val name = pointer.name?.trim()?.ifEmpty { null }
        if (ref != null) {
            val card = snapshot.card(ref) ?: reject(AdviceIssue.UnknownCard(ref))
            if (name != null && !isSameName(name, card.name)) reject(AdviceIssue.UnclearCard)
            if (card.section != SnapshotSection.MAINBOARD && card.section != SnapshotSection.SIDEBOARD) {
                reject(AdviceIssue.WrongSection(card.name))
            }
            return AddTarget.Owned(card)
        }
        if (name != null) {
            val owned = snapshot.cards.filter { it.section in MOVABLE && isSameName(name, it.name) }
            if (owned.isNotEmpty()) return AddTarget.Owned(owned.first())
            val elsewhere = snapshot.cards.firstOrNull { isSameName(name, it.name) }
            if (elsewhere != null) reject(AdviceIssue.WrongSection(elsewhere.name))
            return when (val found = lookups[CardNames.normalize(name)]) {
                is CardLookup.Found -> AddTarget.External(found.name, found)
                CardLookup.NotFound -> reject(AdviceIssue.CardNotFound(name))
                CardLookup.Unavailable, null -> AddTarget.External(name, null)
            }
        }
        reject(AdviceIssue.UnclearCard)
    }

    private fun reject(issue: AdviceIssue): Nothing = throw Rejection(issue)

    private fun isSameName(first: String, second: String): Boolean =
        CardNames.matchKeys(first).any { it in CardNames.matchKeys(second) }

    /** The commander's color identity; `null` if there is no commander or its data is unknown. */
    private fun commanderColors(snapshot: DeckSnapshot): Set<MtgColor>? {
        val commanders = snapshot.cardsOf(SnapshotSection.COMMANDER)
        if (commanders.isEmpty() || commanders.any { it.typeLine == null }) return null
        return commanders.flatMap { it.colorIdentity.orEmpty().mapNotNull(MtgColor::fromSymbol) }.toSet()
    }

    private companion object {
        val MOVABLE = setOf(SnapshotSection.MAINBOARD, SnapshotSection.SIDEBOARD)
    }
}
