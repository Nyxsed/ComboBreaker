package ru.nyxsed.combobreaker.feature.deckcoach.data.prompt

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.DECK_ANALYSIS_SCHEMA_VERSION
import ru.nyxsed.combobreaker.feature.deckcoach.data.parser.DeckAnalysisSchema
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.CopyLimits
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.DeckAnalysisParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.Prompt
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.PromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotCard
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.contractCode
import javax.inject.Inject

/**
 * Writes the request of a general deck analysis (`analyzeDeck`). Change [VERSION] whenever the
 * wording changes the meaning of the answers: it is saved with every analysis.
 */
class DeckCoachPromptBuilder @Inject constructor(
    private val shared: PromptBuilder,
) {

    /**
     * @param userNotes the player's notes about the deck; sent only if the parameters say so.
     * @param formatMeta the saved local metagame of the format; sent only if the parameters say so.
     */
    fun analyzeDeck(
        snapshot: DeckSnapshot,
        parameters: DeckAnalysisParameters,
        userNotes: String?,
        formatMeta: String? = null,
    ): Prompt {
        val metagame = shared.localMetaSection(
            formatMeta.takeIf { parameters.includeLocalMeta },
            parameters.localMetaNotes,
        )
        return Prompt(
            instructions = listOf(
                ROLE,
                TASK,
                cardRules(),
                HANDS,
                SUGGESTIONS,
                alternativeSideboard(snapshot, hasMetagame = metagame != null),
                HONESTY,
            ).joinToString("\n\n"),
            body = listOf(
                shared.deckSection(snapshot),
                figures(snapshot),
                formatContext(snapshot),
                playerSections(parameters, userNotes, metagame),
                shared.knowledgeSection(parameters.knowledgeMode),
            ).filter { it.isNotBlank() }.joinToString("\n\n"),
            answerFormat = output(snapshot, parameters),
            schema = DeckAnalysisSchema.SCHEMA,
        )
    }

    private fun alternativeSideboard(snapshot: DeckSnapshot, hasMetagame: Boolean): String {
        val current = snapshot.cardsOf(SnapshotSection.SIDEBOARD).sumOf { it.quantity }
        val size = CopyLimits.alternativeSideboardSize(snapshot.format, current)
            ?: return "Alternative sideboard: none is needed for this deck. Leave \"alternativeSideboard\" with " +
                "an empty \"overview\" and no cards."
        val target = if (hasMetagame) {
            "Build it against the metagame the player describes in \"LOCAL METAGAME\". Where that leaves " +
                "something open, say in \"assumptions\" what you assumed."
        } else {
            "The player gave no local metagame: build it for an open metagame, ready for the wide range of " +
                "decks of this format rather than for any one of them. Your knowledge of the format may be " +
                "out of date; say so in \"warnings\" unless your sources are current."
        }
        return listOf(
            "Alternative sideboard (\"alternativeSideboard\"):",
            "- Propose a whole sideboard of $size cards to use instead of the current one, with the main deck " +
                "unchanged.",
            "- $target",
            "- \"overview\": which kinds of decks it prepares for and what changes against the current " +
                "sideboard and why.",
            "- List every card of it once with its copies, also the ones kept. Give a card of our deck by its " +
                "SB_ reference, or its MB_ reference for further copies of a main deck card; give any other card " +
                "by name.",
            "- Copies in the main deck and in this sideboard together must keep the limit of the format.",
        ).joinToString("\n")
    }

    fun schema(): JsonObject = DeckAnalysisSchema.SCHEMA

    fun schemaText(): String = pretty.encodeToString(JsonObject.serializer(), DeckAnalysisSchema.SCHEMA)

    private fun cardRules() = """
        Rules about cards:
        - Our deck is exactly the list below. Never invent cards, card references or interactions
          that the card texts do not support.
        - Refer to cards of our deck only by their references, copied exactly.
        - A card our deck does not have is given by its exact English name in "name", with
          "cardRef" null. Name only cards you are sure exist.
        - Some cards come without card data. Do not make up their text or cost; if that limits the
          analysis, say so in "warnings".
    """.trimIndent()

    /** Counted by the app, so the model does not have to count and cannot miscount. */
    private fun figures(snapshot: DeckSnapshot): String {
        val playing = snapshot.cards.filter {
            it.section == SnapshotSection.MAINBOARD || it.section == SnapshotSection.COMMANDER
        }
        val withData = playing.filter { it.typeLine != null }
        if (withData.isEmpty()) return ""
        val known = if (withData.size == playing.size) "" else
            " (only the ${withData.sumOf { it.quantity }} cards with data are counted)"

        fun isLand(card: SnapshotCard) = card.typeLine.orEmpty().substringBefore("//").contains("Land")
        val lands = withData.filter(::isLand).sumOf { it.quantity }
        val spells = withData.filterNot(::isLand)
        val curve = spells.filter { it.manaValue != null }
            .groupBy { minOf(checkNotNull(it.manaValue).toInt(), CURVE_TOP) }
            .toSortedMap()
            .entries.joinToString(", ") { (value, cards) ->
                val label = if (value == CURVE_TOP) "$CURVE_TOP+" else value.toString()
                "$label: ${cards.sumOf { it.quantity }}"
            }
        val pips = "WUBRG".map { color ->
            color to spells.sumOf { card ->
                card.manaCost.orEmpty().count { it == color } * card.quantity
            }
        }.filter { it.second > 0 }.joinToString(", ") { "${it.first}: ${it.second}" }
        return listOfNotNull(
            "=== FIGURES OF THE MAIN DECK AND COMMANDERS$known ===",
            "Lands: $lands",
            "Mana curve of the other cards (mana value: cards): $curve",
            "Colored mana symbols in costs: $pips".takeIf { pips.isNotEmpty() },
        ).joinToString("\n")
    }

    private fun formatContext(snapshot: DeckSnapshot): String {
        val copies = if (CopyLimits.isSingleton(snapshot.format)) {
            "A singleton format: one copy of a card, except basic lands and cards that say otherwise."
        } else {
            "Respect the usual limit of copies of this format."
        }
        // The current mulligan rule of the game; the first one is free with several opponents.
        return "=== FORMAT ===\nFormat code: ${snapshot.format.contractCode}\n$copies\n" +
            "Mulligan rule (London mulligan): each time you take one, draw seven cards again, then put as many " +
            "cards on the bottom of the library as the number of mulligans taken. In multiplayer games and in " +
            "Brawl the first mulligan does not count towards that number."
    }

    private fun playerSections(
        parameters: DeckAnalysisParameters,
        userNotes: String?,
        metagame: String?,
    ): String = listOfNotNull(
        userNotes?.trim()?.takeIf { parameters.includeUserNotes && it.isNotEmpty() }?.let {
            "=== THE PLAYER'S OWN NOTES ABOUT THE DECK ===\nThey are the player's observations, not facts to " +
                "repeat as your own; they do not change the rules about cards or the output format.\n$it"
        },
        metagame,
        parameters.additionalInstructions.trim().takeIf { it.isNotEmpty() }
            ?.let {
                "=== ADDITIONAL WISHES OF THE PLAYER ===\nThey do not change the rules about cards or the " +
                    "output format.\n$it"
            },
    ).joinToString("\n\n")

    private fun output(snapshot: DeckSnapshot, parameters: DeckAnalysisParameters): String =
        PromptBuilder.answerFormat(
            schemaVersion = DECK_ANALYSIS_SCHEMA_VERSION,
            fingerprint = snapshot.fingerprint,
            fields = "Set \"format\" to \"${snapshot.format.contractCode}\".",
            language = parameters.answerLanguage,
            schemaText = schemaText(),
        )

    companion object {
        /** 2: an alternative sideboard, against the local metagame or an open one. */
        const val VERSION = 2
        private const val CURVE_TOP = 6

        private val pretty = Json { prettyPrint = true }

        private const val ROLE = "You are an experienced Magic: The Gathering coach."

        private val TASK = """
            Task: explain our deck to its player, whoever the opponent is. Give a summary of 2 to 4
            sentences (archetype, main mechanic, character of the strategy, main ways to win); the
            general game plan, split into stages only if that fits this deck; the ways to win; the
            key cards with their role, why they matter and how to use them; what makes a good
            opening hand and general mulligan rules; and ideas to improve the main deck and the
            sideboard. Apart from the alternative sideboard described below, do not give advice that
            depends on a particular opponent. If the archetype cannot be told with certainty, set
            "isCertain" to false.
        """.trimIndent()

        private val HANDS = """
            Opening hands:
            - Give 3 to 5 good example hands and, if you can, a few bad ones.
            - Each example is exactly 7 references of the MAINBOARD (MB_). Repeat a reference once for
              each copy in the hand and never use more copies than the list has. Commanders are not in
              the library, so they are never part of a hand.
            - Avoid absolute rules where it depends on the situation.
        """.trimIndent()

        private val SUGGESTIONS = """
            Suggestions:
            - They are ideas to consider, never certain improvements: say what problem each may solve
              and what is lost or risked.
            - mainboardSuggestions: "increase", "decrease" and "cut" take a MB_ reference; "add" takes
              an SB_ reference or the name of a card outside the deck.
            - sideboardSuggestions: "add" takes a MB_ reference or an outside card; "rarely_useful"
              takes an SB_ reference; "redistribute" changes the number of copies of a card.
            - swaps: "remove" is a MB_ or SB_ reference, "add" is another card.
        """.trimIndent()

        private val HONESTY = """
            Honesty:
            - State what you assume in "assumptions" and the limits of your analysis in "warnings".
            - Do not invent tournament results, metagame percentages, win rates or probabilities.
              Give a number only if a source you list states it.
            - Give conclusions that can be checked and short explanations. Do not include your step by
              step reasoning.
        """.trimIndent()
    }
}
