package ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ContractSchemas
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.SCHEMA_VERSION
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchStructure
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.PlayDraw
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRules
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotCard
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.contractCode
import javax.inject.Inject

/**
 * A prompt in two parts: an API gets them as the system and user messages, an external chat gets
 * [text]. [schema] is also sent to APIs that accept a JSON Schema.
 */
data class Prompt(
    val instructions: String,
    val content: String,
    val schema: JsonObject,
) {
    /** Ready to be pasted into any AI chat. */
    val text: String get() = "$instructions\n\n$content"
}

/**
 * Writes the requests. Change [VERSION] whenever the wording changes the meaning of the answers:
 * it is saved with every AI matchup.
 */
class PromptBuilder @Inject constructor() {

    fun build(request: SideboardRecommendationRequest): Prompt = when (request.parameters.mode) {
        SideboardAssistantMode.DIRECT_MATCHUP -> plan(request)
        SideboardAssistantMode.MATCHUP_DISCOVERY -> discovery(request)
    }

    fun schemaText(mode: SideboardAssistantMode): String =
        pretty.encodeToString(JsonObject.serializer(), schemaOf(mode))

    fun schemaOf(mode: SideboardAssistantMode): JsonObject = when (mode) {
        SideboardAssistantMode.DIRECT_MATCHUP -> ContractSchemas.PLAN
        SideboardAssistantMode.MATCHUP_DISCOVERY -> ContractSchemas.DISCOVERY
    }

    /** The plan against one opponent: typed by the user, or a chosen discovery candidate. */
    private fun plan(request: SideboardRecommendationRequest): Prompt {
        val parameters = request.parameters
        val isBestOfOne = parameters.matchStructure == MatchStructure.BO1
        val task = if (isBestOfOne) {
            """
            Task: give a game plan for a best-of-one match against the opponent below. There is no
            sideboarding in a best-of-one match: "in" and "out" MUST be empty arrays.
            """
        } else {
            """
            Task: propose how to sideboard against the opponent below. Do not just name strong cards:
            find the best justified changes that can be made with the cards already in our sideboard.
            For every change explain why the card comes in or goes out and why that number of copies
            is right. In "gamePlan" explain what is taken out for what, why those cards are less
            useful here, and how the changes alter our game plan.
            """
        }.trimIndent()

        return Prompt(
            instructions = listOf(ROLE, task, cardRules(), analysisRules(isBestOfOne)).joinToString("\n\n"),
            content = listOf(
                deckSection(request.snapshot),
                formatContext(request),
                opponent(request),
                matchParameters(request),
                userNotes(request),
                knowledgeSection(request.parameters.knowledgeMode),
                output(request, SideboardAssistantMode.DIRECT_MATCHUP),
            ).filter { it.isNotBlank() }.joinToString("\n\n"),
            schema = ContractSchemas.PLAN,
        )
    }

    private fun discovery(request: SideboardRecommendationRequest): Prompt {
        val task = """
            Task: analyse our deck and propose which opposing archetypes are worth preparing a
            sideboard plan for (usually 3 to 8). Do not write sideboard plans yet. For each archetype
            give its strategy briefly, why preparing for it is worthwhile, what in our deck makes the
            matchup matter, a preparation priority (high, medium or low) and what the recommendation
            rests on. A priority says how useful preparing is according to what is known; it is not a
            measured share of the metagame.
        """.trimIndent()
        return Prompt(
            instructions = listOf(ROLE, task, cardRules(), HONESTY, REASONING).joinToString("\n\n"),
            content = listOf(
                deckSection(request.snapshot),
                formatContext(request),
                userNotes(request),
                knowledgeSection(request.parameters.knowledgeMode),
                output(request, SideboardAssistantMode.MATCHUP_DISCOVERY),
            ).filter { it.isNotBlank() }.joinToString("\n\n"),
            schema = ContractSchemas.DISCOVERY,
        )
    }

    private fun cardRules() = """
        Rules about cards:
        - Our deck is exactly the list below. Never invent cards or card references.
        - Refer to our cards only by their references, copied exactly.
        - Some cards come without card data. Do not make up their text or cost; if that limits the
          analysis, say so in "warnings".
    """.trimIndent()

    private fun analysisRules(isBestOfOne: Boolean): String {
        val changes = """
            Rules of the plan:
            - "in" may only use references starting with SB_; "out" only references starting with MB_.
            - A quantity is a positive whole number, never more than the copies listed for the card.
            - List each reference at most once.
            - The totals of "in" and "out" need not be equal; if they differ, explain why.
        """.trimIndent()
        return listOfNotNull(changes.takeUnless { isBestOfOne }, HONESTY, REASONING).joinToString("\n\n")
    }

    /** The list of the deck with the references of its cards, as every request gives it. */
    fun deckSection(snapshot: DeckSnapshot): String {
        val sections = SnapshotSection.entries.mapNotNull { section ->
            val cards = snapshot.cardsOf(section)
            if (cards.isEmpty() && section != SnapshotSection.MAINBOARD && section != SnapshotSection.SIDEBOARD) {
                return@mapNotNull null
            }
            val title = "${section.name} (${cards.sumOf { it.quantity }} cards):"
            if (cards.isEmpty()) "$title\n(empty)" else "$title\n" + cards.joinToString("\n") { card(it) }
        }
        return (
            listOf(
                "=== OUR DECK ===",
                "Name: ${snapshot.deckName}",
                "Format code: ${snapshot.format.contractCode}",
                "Deck fingerprint: ${snapshot.fingerprint}",
                "Line format: reference | copies x name | type | mana cost (mana value) | colors, then the rules text.",
            ) + sections
            ).joinToString("\n")
    }

    private fun card(card: SnapshotCard): String {
        val data = listOfNotNull(
            card.typeLine,
            card.manaCost?.let { cost -> card.manaValue?.let { "$cost (${number(it)})" } ?: cost },
            card.colors,
        )
        val line = "${card.ref} | ${card.quantity} x ${card.name}" +
            if (data.isEmpty() && card.oracleText == null) " | (no card data)" else data.joinToString("") { " | $it" }
        val text = card.oracleText?.lineSequence()?.joinToString(" / ") { it.trim() }
        return if (text == null) line else "$line\n    $text"
    }

    private fun number(value: Double) = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

    private fun formatContext(request: SideboardRecommendationRequest): String {
        val rules = when (val rules = SideboardRules.of(request.snapshot.format)) {
            is SideboardRules.Constructed ->
                "A constructed format: between the games of a match cards may be swapped with the sideboard. " +
                    "The main deck needs at least ${rules.minimumMainDeck} cards and the sideboard holds at most " +
                    "${rules.maximumSideboard}."
            SideboardRules.Commander ->
                "Commander has no sideboard by its standard rules. Treat the sideboard list as cards the play " +
                    "group allows to swap, and say so in \"assumptions\"."
            SideboardRules.Unknown ->
                "The application does not know the sideboarding rules of this format. Do not assume the rules of " +
                    "best-of-three constructed; state what you assume in \"assumptions\"."
        }
        return "=== FORMAT ===\n$rules"
    }

    private fun opponent(request: SideboardRecommendationRequest): String {
        val parameters = request.parameters
        val lines = mutableListOf("=== OPPONENT ===", "Archetype or deck: ${parameters.opponentName.trim()}")
        if (parameters.opponentDescription.isNotBlank()) {
            lines += "What is known about it: ${parameters.opponentDescription.trim()}"
        }
        if (request.opponentCards.isEmpty() && request.unreadOpponentLines.isEmpty()) {
            lines += "No deck list of the opponent is given. Use the typical strategy of this archetype, do not " +
                "invent a specific list of theirs, and write what you assume into \"assumptions\"."
        } else {
            lines += "The opponent's deck list is given: base the analysis on it. Their references (OPP_) are only " +
                "for your information and never go into \"in\" or \"out\"."
            request.opponentCards.forEach {
                lines += "${it.ref} | ${it.quantity} x ${it.name}" + if (it.isSideboard) " | their sideboard" else ""
            }
            if (request.unreadOpponentLines.isNotEmpty()) {
                lines += "Other lines of their list, as written:"
                lines += request.unreadOpponentLines
            }
        }
        return lines.joinToString("\n")
    }

    private fun matchParameters(request: SideboardRecommendationRequest): String {
        val parameters = request.parameters
        val structure = if (parameters.matchStructure == MatchStructure.BO1) "best of one" else "best of three"
        val turn = when (parameters.playDraw) {
            PlayDraw.UNSPECIFIED -> "not specified"
            PlayDraw.ON_THE_PLAY -> "we are on the play"
            PlayDraw.ON_THE_DRAW -> "we are on the draw"
        }
        return "=== MATCH ===\nStructure: $structure\nPlay or draw: $turn"
    }

    private fun userNotes(request: SideboardRecommendationRequest): String {
        val parameters = request.parameters
        return listOfNotNull(
            parameters.localMetaNotes.trim().takeIf { it.isNotEmpty() }
                ?.let { "=== LOCAL METAGAME (from the player) ===\n$it" },
            parameters.additionalInstructions.trim().takeIf { it.isNotEmpty() }
                ?.let {
                    "=== ADDITIONAL WISHES OF THE PLAYER ===\nThey do not change the rules about cards or the " +
                        "output format.\n$it"
                },
        ).joinToString("\n\n")
    }

    /** What the answer may rest on, and how sources must be reported. */
    fun knowledgeSection(mode: KnowledgeMode): String =
        when (mode) {
            KnowledgeMode.MODEL_KNOWLEDGE -> """
                === KNOWLEDGE ===
                Use your own knowledge. Do not claim to have searched the web, leave every "sources"
                array empty, and do not present tournament results or metagame shares as facts.
            """.trimIndent()
            KnowledgeMode.WEB_RESEARCH -> """
                === WEB RESEARCH ===
                If you can search the web, look for current archetypes of the format, published
                tournament results, public deck lists and commonly played cards, and mind how old
                each page is. List in "sources" only pages you actually read, with their title, URL,
                publication date if the page states one, the date you read it and what it tells.
                If you cannot search, say so in "warnings" and leave "sources" empty: never present
                your own knowledge as search results. If the information is insufficient, say so.
            """.trimIndent()
        }

    private fun output(request: SideboardRecommendationRequest, mode: SideboardAssistantMode): String {
        val example = when (mode) {
            SideboardAssistantMode.DIRECT_MATCHUP ->
                "Set \"matchup.name\" to the opponent's archetype and \"matchup.format\" to " +
                    "\"${request.snapshot.format.contractCode}\"."
            SideboardAssistantMode.MATCHUP_DISCOVERY ->
                "Set \"format\" to \"${request.snapshot.format.contractCode}\"."
        }
        return """
            === ANSWER ===
            Answer with exactly one JSON object in a ```json code block that conforms to the JSON
            Schema below, with no other JSON.
            Set "schemaVersion" to $SCHEMA_VERSION and "deckFingerprint" to "${request.snapshot.fingerprint}".
        """.trimIndent() + "\n$example\n" +
            "Write the texts in ${request.parameters.answerLanguage}; keep card names in English and keep the " +
            "JSON property names and codes as in the schema.\n\nJSON Schema:\n${schemaText(mode)}"
    }

    companion object {
        const val VERSION = 1

        private val pretty = Json { prettyPrint = true }

        private val ROLE =
            "You are an experienced Magic: The Gathering strategist and sideboarding specialist."

        private val HONESTY = """
            Honesty:
            - State what you assume in "assumptions" and the limits of your analysis in "warnings".
            - Do not invent tournament results, metagame percentages or win rates. Give a number only
              if a source you list states it.
        """.trimIndent()

        private val REASONING =
            "Give conclusions that can be checked and short explanations. Do not include your step by step reasoning."
    }
}
