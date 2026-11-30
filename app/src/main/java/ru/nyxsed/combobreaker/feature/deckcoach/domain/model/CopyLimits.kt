package ru.nyxsed.combobreaker.feature.deckcoach.domain.model

import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRules

/** How many copies of one card a deck of a format may hold. */
object CopyLimits {

    private val SINGLETON = setOf(
        DeckFormat.COMMANDER,
        DeckFormat.PAUPER_COMMANDER,
        DeckFormat.DUEL_COMMANDER,
        DeckFormat.OATHBREAKER,
        DeckFormat.PREDH,
        DeckFormat.BRAWL,
        DeckFormat.STANDARD_BRAWL,
        DeckFormat.GLADIATOR,
    )

    private val BASIC_LANDS = listOf("Plains", "Island", "Swamp", "Mountain", "Forest")
        .flatMap { listOf(it, "Snow-Covered $it") }
        .plus(listOf("Wastes", "Snow-Covered Wastes"))
        .map(CardNames::normalize)
        .toSet()

    fun isSingleton(format: DeckFormat): Boolean = format in SINGLETON

    /**
     * How many cards an alternative sideboard of a deck may hold, or `null` if none is asked for.
     * Where the app does not know the rules of a format, the current sideboard sets the size.
     */
    fun alternativeSideboardSize(format: DeckFormat, currentSideboard: Int): Int? = when {
        isSingleton(format) -> null
        else -> when (val rules = SideboardRules.of(format)) {
            is SideboardRules.Constructed -> rules.maximumSideboard
            SideboardRules.Commander -> null
            SideboardRules.Unknown -> currentSideboard.takeIf { it > 0 }
        }
    }

    /**
     * @return the most copies of the card, or `null` if there is no limit the app can rely on:
     * basic lands, cards whose text allows more, and a format the app does not know.
     */
    fun of(format: DeckFormat, name: String, typeLine: String?, oracleText: String?): Int? {
        val isBasic = CardNames.normalize(name) in BASIC_LANDS || typeLine?.startsWith("Basic ") == true
        val allowsMore = oracleText?.contains("deck can have any number", ignoreCase = true) == true ||
            oracleText?.contains("deck can have up to", ignoreCase = true) == true
        return when {
            isBasic || allowsMore || format == DeckFormat.OTHER -> null
            format in SINGLETON -> 1
            else -> 4
        }
    }
}
