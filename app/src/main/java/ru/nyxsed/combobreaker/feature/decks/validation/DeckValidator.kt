package ru.nyxsed.combobreaker.feature.decks.validation

import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.card.ScryfallFormats
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.Legality
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CopyLimits

enum class IssueSeverity { ERROR, WARNING }

/** A way a deck breaks the rules of its format, or cannot be checked against them. */
sealed interface DeckIssue {
    val severity: IssueSeverity get() = IssueSeverity.ERROR

    /** The card the issue is about; `null` for an issue of the deck as a whole. */
    val cardName: String? get() = null

    /** A constructed deck has fewer cards than the format's minimum. */
    data class TooFewCards(val have: Int, val minimum: Int) : DeckIssue

    /** A deck has to hold exactly [expected] cards (commanders included). */
    data class WrongDeckSize(val have: Int, val expected: Int) : DeckIssue

    /** Sideboard (with the companion) is larger than the format allows. */
    data class SideboardTooLarge(val have: Int, val maximum: Int) : DeckIssue

    data class WrongCommanderCount(val have: Int, val minimum: Int, val maximum: Int) : DeckIssue

    data class WrongSignatureSpellCount(val have: Int) : DeckIssue

    data class TooManyCopies(override val cardName: String, val have: Int, val maximum: Int) : DeckIssue

    /** A card the format bans, or that is not part of it. */
    data class NotLegal(override val cardName: String, val legality: Legality) : DeckIssue

    /** A restricted card (Vintage) with more than one copy. */
    data class RestrictedCopies(override val cardName: String, val have: Int) : DeckIssue

    data class OutsideColorIdentity(override val cardName: String) : DeckIssue

    /** Cards whose legality is unknown: Scryfall has not been asked yet, or does not know them. */
    data class UnverifiedCards(val cardNames: List<String>) : DeckIssue {
        override val severity: IssueSeverity get() = IssueSeverity.WARNING
    }
}

data class DeckValidation(val issues: List<DeckIssue> = emptyList()) {
    val errors: List<DeckIssue> get() = issues.filter { it.severity == IssueSeverity.ERROR }
    val warnings: List<DeckIssue> get() = issues.filter { it.severity == IssueSeverity.WARNING }
    val isClean: Boolean get() = issues.isEmpty()

    /** The issues about one card, found by the same identity the deck uses. */
    fun issuesOf(cardName: String): List<DeckIssue> {
        val key = CardNames.identityKey(cardName)
        return issues.filter { issue -> issue.cardName?.let { CardNames.identityKey(it) == key } == true }
    }
}

/** What a format asks of the size and the command zone of a deck; `null` means "not checked". */
data class FormatRules(
    /** The main deck has at least so many cards (constructed). */
    val minimumMainDeck: Int? = null,
    /** Commanders, signature spells and the main deck hold exactly so many cards. */
    val exactDeckSize: Int? = null,
    /** The sideboard, with the companion, holds at most so many cards. */
    val maximumSideboard: Int? = null,
    val commanders: IntRange? = null,
    val needsSignatureSpell: Boolean = false,
    /** Every card has to fit the color identity of the commanders. */
    val usesColorIdentity: Boolean = false,
) {
    companion object {
        private val CONSTRUCTED = FormatRules(minimumMainDeck = 60, maximumSideboard = 15)
        private val COMMANDER = FormatRules(exactDeckSize = 100, commanders = 1..2, usesColorIdentity = true)

        /** Paper rules: Brawl has 60 cards. Explorer's legality is not in Scryfall, but its size is known. */
        fun of(format: DeckFormat): FormatRules = when (format) {
            DeckFormat.STANDARD, DeckFormat.PIONEER, DeckFormat.MODERN, DeckFormat.LEGACY,
            DeckFormat.VINTAGE, DeckFormat.PAUPER, DeckFormat.HISTORIC, DeckFormat.TIMELESS,
            DeckFormat.ALCHEMY, DeckFormat.EXPLORER, DeckFormat.PREMODERN, DeckFormat.OLD_SCHOOL,
            DeckFormat.PENNY_DREADFUL,
            -> CONSTRUCTED
            DeckFormat.COMMANDER, DeckFormat.PAUPER_COMMANDER, DeckFormat.DUEL_COMMANDER, DeckFormat.PREDH -> COMMANDER
            DeckFormat.OATHBREAKER -> FormatRules(
                exactDeckSize = 60,
                commanders = 1..1,
                needsSignatureSpell = true,
                usesColorIdentity = true,
            )
            DeckFormat.STANDARD_BRAWL -> FormatRules(exactDeckSize = 60, commanders = 1..2, usesColorIdentity = true)
            DeckFormat.BRAWL -> FormatRules(exactDeckSize = 60, commanders = 1..2, usesColorIdentity = true)
            DeckFormat.GLADIATOR -> FormatRules(exactDeckSize = 100)
            DeckFormat.OTHER -> FormatRules()
        }
    }
}

/**
 * Checks a deck against the rules of its format: size, copies, legality and color identity.
 * Pure function over what the cards say: a card without data from Scryfall cannot be checked and
 * is reported as such instead of being passed as fine.
 */
object DeckValidator {

    /** Sections whose cards are cards of the game; tokens, attractions and the like are not. */
    private val PLAYED_BOARDS = setOf(
        DeckBoard.COMMANDER,
        DeckBoard.COMPANION,
        DeckBoard.SIGNATURE_SPELLS,
        DeckBoard.MAIN,
        DeckBoard.SIDEBOARD,
    )

    fun validate(format: DeckFormat, cards: List<DeckCard>): DeckValidation {
        val rules = FormatRules.of(format)
        val played = cards.filter { it.board in PLAYED_BOARDS && it.quantity > 0 }
        val deckLevel = buildList {
            addAll(sizeIssues(rules, played))
            addAll(commandZoneIssues(rules, played))
        }
        val cardLevel = buildList {
            addAll(copyIssues(format, played))
            addAll(legalityIssues(format, played))
            if (rules.usesColorIdentity) addAll(colorIdentityIssues(played))
        }.sortedBy { it.cardName?.lowercase() }
        val unverified = unverifiedIssue(format, played)
        return DeckValidation(deckLevel + cardLevel + listOfNotNull(unverified))
    }

    private fun List<DeckCard>.count(vararg boards: DeckBoard): Int =
        filter { it.board in boards }.sumOf { it.quantity }

    private fun sizeIssues(rules: FormatRules, cards: List<DeckCard>): List<DeckIssue> = buildList {
        rules.minimumMainDeck?.let { minimum ->
            val have = cards.count(DeckBoard.MAIN)
            if (have < minimum) add(DeckIssue.TooFewCards(have, minimum))
        }
        rules.exactDeckSize?.let { expected ->
            val have = cards.count(DeckBoard.COMMANDER, DeckBoard.SIGNATURE_SPELLS, DeckBoard.MAIN)
            if (have != expected) add(DeckIssue.WrongDeckSize(have, expected))
        }
        rules.maximumSideboard?.let { maximum ->
            val have = cards.count(DeckBoard.SIDEBOARD, DeckBoard.COMPANION)
            if (have > maximum) add(DeckIssue.SideboardTooLarge(have, maximum))
        }
    }

    private fun commandZoneIssues(rules: FormatRules, cards: List<DeckCard>): List<DeckIssue> = buildList {
        rules.commanders?.let { range ->
            val have = cards.count(DeckBoard.COMMANDER)
            if (have !in range) add(DeckIssue.WrongCommanderCount(have, range.first, range.last))
        }
        if (rules.needsSignatureSpell) {
            val have = cards.count(DeckBoard.SIGNATURE_SPELLS)
            if (have != 1) add(DeckIssue.WrongSignatureSpellCount(have))
        }
    }

    private fun copyIssues(format: DeckFormat, cards: List<DeckCard>): List<DeckIssue> {
        val counted = cards.filter { it.board != DeckBoard.COMPANION || !CopyLimits.isSingleton(format) }
        return counted.groupBy { CardNames.identityKey(it.card.name) }.values.mapNotNull { entries ->
            val card = entries.first().card
            val have = entries.sumOf { it.quantity }
            val maximum = CopyLimits.of(format, card.name, card.typeLine, card.oracleText) ?: return@mapNotNull null
            // A restricted card has its own, clearer message.
            val isRestricted = card.legalities[format] == Legality.RESTRICTED
            if (have > maximum && !isRestricted) DeckIssue.TooManyCopies(card.name, have, maximum) else null
        }
    }

    private fun legalityIssues(format: DeckFormat, cards: List<DeckCard>): List<DeckIssue> {
        if (ScryfallFormats.key(format) == null) return emptyList()
        return cards.groupBy { CardNames.identityKey(it.card.name) }.values.mapNotNull { entries ->
            val card = entries.first().card
            val legality = card.legalities[format] ?: return@mapNotNull null
            val have = entries.sumOf { it.quantity }
            when {
                !legality.isPlayable -> DeckIssue.NotLegal(card.name, legality)
                legality == Legality.RESTRICTED && have > 1 -> DeckIssue.RestrictedCopies(card.name, have)
                else -> null
            }
        }
    }

    private fun colorIdentityIssues(cards: List<DeckCard>): List<DeckIssue> {
        val commanders = cards.filter { it.board == DeckBoard.COMMANDER }.map { it.card }
        // Without the data of every commander the identity is not known.
        if (commanders.isEmpty() || commanders.any { it.typeLine == null }) return emptyList()
        val identity: Set<MtgColor> = commanders.flatMapTo(mutableSetOf()) { it.colorIdentity }
        return cards
            .filter { it.board == DeckBoard.MAIN || it.board == DeckBoard.SIGNATURE_SPELLS }
            .map { it.card }
            .filter { it.typeLine != null && !identity.containsAll(it.colorIdentity) }
            .distinctBy { CardNames.identityKey(it.name) }
            .map { DeckIssue.OutsideColorIdentity(it.name) }
    }

    private fun unverifiedIssue(format: DeckFormat, cards: List<DeckCard>): DeckIssue? {
        if (ScryfallFormats.key(format) == null) return null
        val names = cards.map { it.card }.filterNot(Card::hasLegalities)
            .distinctBy { CardNames.identityKey(it.name) }
            .map { it.name }
            .sortedBy { it.lowercase() }
        return names.takeIf { it.isNotEmpty() }?.let(DeckIssue::UnverifiedCards)
    }
}

private fun Card.hasLegalities(): Boolean = legalities.isNotEmpty()
