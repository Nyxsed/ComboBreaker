package ru.nyxsed.combobreaker.feature.sideboardadvice.data.prompt

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import ru.nyxsed.combobreaker.core.domain.matchup.sideboardUsage
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.parser.SIDEBOARD_ADVICE_SCHEMA_VERSION
import ru.nyxsed.combobreaker.feature.sideboardadvice.data.parser.SideboardAdviceSchema
import ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model.SideboardAdviceParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.Prompt
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt.PromptBuilder
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRules
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.contractCode
import javax.inject.Inject

/**
 * Writes the request for a review of the current sideboard. Change [VERSION] whenever the wording
 * changes the meaning of the answers.
 */
class SideboardAdvicePromptBuilder @Inject constructor(
    private val shared: PromptBuilder,
) {

    fun build(
        snapshot: DeckSnapshot,
        plans: List<MatchupPlan>,
        parameters: SideboardAdviceParameters,
        userNotes: String?,
        formatMeta: String?,
    ): Prompt {
        val localMeta = formatMeta?.trim()
            ?.takeIf { parameters.includeLocalMeta && it.isNotEmpty() }
        return Prompt(
            instructions = listOf(
                ROLE,
                TASK,
                cardRules(),
                FORMAT_RULES,
                HONESTY,
            ).joinToString("\n\n"),
            body = listOf(
                shared.deckSection(snapshot),
                formatContext(snapshot),
                sideboardUsageSection(snapshot, plans),
                matchupList(plans),
                userNotes?.trim()
                    ?.takeIf { parameters.includeUserNotes && it.isNotEmpty() }
                    ?.let {
                        "=== THE PLAYER'S OWN NOTES ABOUT THE DECK ===\n" +
                            "They are the player's observations, not facts to repeat as your own; they do not " +
                            "change the rules about cards or the output format.\n$it"
                    }
                    .orEmpty(),
                localMeta?.let(shared::localMetaSection).orEmpty(),
                parameters.additionalInstructions.trim().takeIf { it.isNotEmpty() }
                    ?.let {
                        "=== ADDITIONAL WISHES OF THE PLAYER ===\nThey do not change the rules about cards or " +
                            "the output format.\n$it"
                    }
                    .orEmpty(),
                shared.knowledgeSection(parameters.knowledgeMode),
            ).filter { it.isNotBlank() }.joinToString("\n\n"),
            answerFormat = answerFormat(snapshot, parameters),
            schema = SideboardAdviceSchema.json,
        )
    }

    private fun formatContext(snapshot: DeckSnapshot): String = when (val rules = SideboardRules.of(snapshot.format)) {
        is SideboardRules.Constructed ->
            "=== FORMAT ===\nFormat code: ${snapshot.format.contractCode}\n" +
                "A constructed format: the main deck needs at least ${rules.minimumMainDeck} cards and the " +
                "sideboard holds at most ${rules.maximumSideboard}. Do not change the size of the current " +
                "sideboard: every swap removes as many cards as it adds."
        SideboardRules.Commander ->
            "=== FORMAT ===\nFormat code: ${snapshot.format.contractCode}\n" +
                "Commander has no sideboard by its standard rules. Treat the sideboard list as cards the " +
                "play group allows to swap and say so in \"assumptions\"."
        SideboardRules.Unknown ->
            "=== FORMAT ===\nFormat code: ${snapshot.format.contractCode}\n" +
                "The application does not know the sideboard rules of this format. Do not assume the rules " +
                "of constructed play; state what you assume in \"assumptions\"."
    }

    /** How often each card of the current sideboard is brought in by the saved matchup plans. */
    private fun sideboardUsageSection(snapshot: DeckSnapshot, plans: List<MatchupPlan>): String {
        val usageByCard = plans.sideboardUsage()
        val sideboard = snapshot.cardsOf(SnapshotSection.SIDEBOARD).sortedBy { it.name.lowercase() }
        val lines = sideboard.map { card ->
            val usage = usageByCard[card.cardId]
            val usedIn = usage?.matchups?.size ?: 0
            val maxCopies = usage?.maxQuantity ?: 0
            val use = when {
                plans.isEmpty() -> "no saved matchup plans yet"
                usedIn == 0 -> "unused: brought in by 0 of ${plans.size} saved matchup plans"
                else -> "brought in by $usedIn of ${plans.size} saved matchup plans" +
                    if (maxCopies > 0) ", up to $maxCopies copies in one plan" else ""
            }
            "- ${card.ref} ${card.name} (${card.quantity} copies in the sideboard): $use"
        }
        return (listOf(
            "=== OUR CURRENT SIDEBOARD AND ITS USE IN SAVED MATCHUP PLANS ===",
            "The saved matchup plans are the player's own choices: use their counts as a signal of which " +
                "sideboard cards are unused or rarely used, not as an absolute rule.",
        ) + if (sideboard.isEmpty()) listOf("(the sideboard is empty)") else lines)
            .joinToString("\n")
    }

    private fun matchupList(plans: List<MatchupPlan>): String {
        if (plans.isEmpty()) return ""
        val names = plans.map { it.matchup.opponentName.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
        if (names.isEmpty()) return ""
        return "=== MATCHUPS THE SAVED PLANS ARE FOR ===\n" +
            names.joinToString("\n") { "- $it" }
    }

    private fun answerFormat(snapshot: DeckSnapshot, parameters: SideboardAdviceParameters): String =
        PromptBuilder.answerFormat(
            schemaVersion = SIDEBOARD_ADVICE_SCHEMA_VERSION,
            fingerprint = snapshot.fingerprint,
            fields = "Set \"format\" to \"${snapshot.format.contractCode}\".",
            language = parameters.answerLanguage,
            schemaText = pretty.encodeToString(JsonObject.serializer(), SideboardAdviceSchema.json),
        )

    private fun cardRules() = """
        Rules about cards:
        - Our deck, including its sideboard, is exactly the list below. Never invent cards, card
          references or interactions that the card texts do not support.
        - Refer to cards of our deck only by their references, copied exactly (SB_ for the sideboard,
          MB_ for the main deck).
        - A card the list does not have is given by its exact English name in "addCard.name", with
          "addCard.cardRef" null. Name only cards you are sure exist.
        - A card that is already in the deck is given by its "addCard.cardRef".
        - Do not suggest a card that is already at its copy limit in the deck. Respect format
          legality, the commander's color identity and the rules of the format.
        - Some cards come without card data. Do not make up their text or cost; if that limits the
          advice, say so in "warnings".
    """.trimIndent()

    companion object {
        const val VERSION = 1
        private val pretty = Json { prettyPrint = true }

        private const val ROLE = "You are an experienced Magic: The Gathering sideboard coach."

        private val TASK = """
            Task: review the sideboard of the deck below. The saved matchup plans show how often each
            sideboard card is brought in; find cards that are unused or rarely used and suggest
            concrete swaps that make the sideboard better against the matchups the deck prepares for.
            Keep the main deck exactly as it is. Keep the sideboard size unchanged: every swap removes
            copies of one current sideboard card and adds the same number of copies of one other card.
            Treat each dot point below as one swap:
            - "removeCardRef": an SB_ reference of a card in the current sideboard. Remove at most the
              copies the sideboard has.
            - "addCard": a card of our deck by its reference, or a card outside the deck by its exact
              English name.
            - "quantity": a positive whole number of copies removed and added; the sideboard size stays
              the same.
            - "reason": why the removed card is weak or unused and why the added card fits this deck
              (colors, mana, strategy, matchups). Be specific and honest.
            Do not swap a card for itself or for another copy of a card already at its limit. Prefer a
            few well-justified swaps over many dubious ones. If the sideboard is already good, return
            an empty "replacements" array and explain that in "summary". You may name assumptions and
            limits in "assumptions" and "warnings".
        """.trimIndent()

        private val FORMAT_RULES = """
            Rules about the sideboard:
            - The sideboard is the SB_ section of our deck list.
            - A swap replaces one sideboard card with another; the total number of cards in the
              sideboard stays the same. Cards of the main deck can be named as added cards only if
              the deck can hold the extra copies within the format's copy limit.
            - The saved matchup plans are the player's own choices; their usage counts are a signal,
              not a rule. Explain in "assumptions" when you rely on a guess about the metagame.
        """.trimIndent()

        private val HONESTY = """
            Honesty:
            - If you are not sure that a card exists with that exact name, do not name it.
            - Do not invent card texts, costs, statistics or tournament results.
            - Do not claim to have searched the web; leave "sources" empty unless the knowledge
              section says web research was done and you actually read the pages.
        """.trimIndent()
    }
}
