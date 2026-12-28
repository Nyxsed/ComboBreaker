package ru.nyxsed.combobreaker.feature.sideboardassistant.data.prompt

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ContractSchemas
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.DISCOVERY_SCHEMA_VERSION
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.PLAN_SCHEMA_VERSION
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupRevision
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRecommendationRequest
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardRules
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotCard
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.contractCode
import javax.inject.Inject

/**
 * A request in parts. An API gets [instructions] as the system message and [content] as the user
 * message; [schema] is also sent to APIs that accept a JSON Schema.
 *
 * An external chat gets two messages, because one would often be too long to send: first
 * [taskMessage] (the task and the data, asking the AI to wait), then [schemaMessage] (the answer
 * format with the JSON Schema).
 *
 * @param body the data of the request: the deck, the opponent, the player's notes.
 * @param answerFormat how to answer, ending with the JSON Schema.
 */
data class Prompt(
    val instructions: String,
    val body: String,
    val answerFormat: String,
    val schema: JsonObject,
) {
    /** The user message of an API request. */
    val content: String get() = "$body\n\n$answerFormat"

    /** The first message for an external chat. */
    val taskMessage: String get() = "$instructions\n\n$body\n\n$WAIT_FOR_SCHEMA"

    /** The second message for an external chat. */
    val schemaMessage: String get() = "$SCHEMA_FOLLOWS\n\n$answerFormat"

    companion object {
        /** Ends the first message: the answer must not start before the schema has come. */
        val WAIT_FOR_SCHEMA = """
            === WAIT FOR THE SECOND MESSAGE ===
            This request comes in two messages, and this is the first. Do not do the task yet and
            do not write any JSON. Reply only with one short line saying that you are ready. The
            second message gives the answer format with a JSON Schema; do the task only after it.
        """.trimIndent()

        /** Starts the second message. */
        val SCHEMA_FOLLOWS = """
            This is the second message: the answer format. Now do the whole task from the first
            message and answer exactly as described below.
        """.trimIndent()
    }
}

/**
 * Writes the requests. Change [VERSION] whenever the wording changes the meaning of the answers:
 * it is saved with every AI matchup.
 */
class PromptBuilder @Inject constructor() {

    /**
     * @param formatMeta the saved local metagame of the format. Only discovery uses it, and only
     *   if the parameters say so: a plan against a named opponent does not depend on it.
     * @param preparedOpponents the opponents the deck has matchups against; discovery must not
     *   propose them again.
     */
    fun build(
        request: SideboardRecommendationRequest,
        formatMeta: String? = null,
        preparedOpponents: List<String> = emptyList(),
    ): Prompt = when (request.parameters.mode) {
        SideboardAssistantMode.DIRECT_MATCHUP -> plan(request)
        SideboardAssistantMode.MATCHUP_DISCOVERY -> {
            val meta = formatMeta?.trim()?.takeIf { request.parameters.includeLocalMeta && it.isNotEmpty() }
            discovery(request, meta, preparedOpponents)
        }
    }

    /** The decks the player meets, in their own words. */
    fun localMetaSection(formatMeta: String): String =
        "=== LOCAL METAGAME (the decks the player meets, in their words) ===\n${formatMeta.trim()}"

    fun schemaText(mode: SideboardAssistantMode): String =
        pretty.encodeToString(JsonObject.serializer(), schemaOf(mode))

    fun schemaOf(mode: SideboardAssistantMode): JsonObject = when (mode) {
        SideboardAssistantMode.DIRECT_MATCHUP -> ContractSchemas.PLAN
        SideboardAssistantMode.MATCHUP_DISCOVERY -> ContractSchemas.DISCOVERY
    }

    /**
     * The plans against one opponent, typed by the user or a chosen discovery candidate: a
     * best-of-three match, with a plan for each play order.
     */
    private fun plan(request: SideboardRecommendationRequest): Prompt {
        val task = """
            Task: propose how to sideboard against the opponent below in a best-of-three match,
            separately for the two cases: when we are on the play (we take the first turn) and when
            we are on the draw (the opponent takes the first turn). The plans may be the same or
            differ; change them only where being on the play or on the draw really matters. Do not
            just name strong cards: find the best justified changes that can be made with the cards
            already in our sideboard. Choose them for the games after the opponent's sideboard, not
            for the first game only. For every change explain why the card comes in or goes out
            and why that number of copies is right. In each "gamePlan" explain what is taken out for
            what, why those cards are less useful here, and how to play the games of that case.
        """.trimIndent()

        val revision = request.parameters.revision?.takeIf { it.hasContent }
        return Prompt(
            instructions = listOfNotNull(
                ROLE,
                task,
                REVISION_TASK.takeIf { revision != null },
                cardRules(),
                analysisRules(),
                OPPONENT_SIDEBOARD,
            ).joinToString("\n\n"),
            body = listOf(
                deckSection(request.snapshot),
                formatContext(request),
                opponent(request),
                revision?.let(::currentPlan).orEmpty(),
                revision?.let(::seenCardsSection).orEmpty(),
                revision?.let(::matchComments).orEmpty(),
                userWishes(request),
                knowledgeSection(request.parameters.knowledgeMode),
            ).filter { it.isNotBlank() }.joinToString("\n\n"),
            answerFormat = output(request, SideboardAssistantMode.DIRECT_MATCHUP),
            schema = ContractSchemas.PLAN,
        )
    }

    private fun discovery(
        request: SideboardRecommendationRequest,
        formatMeta: String?,
        preparedOpponents: List<String>,
    ): Prompt {
        val task = """
            Task: analyse our deck and propose which opposing archetypes are worth preparing a
            sideboard plan for (usually 3 to 8). Do not write sideboard plans yet. For each archetype
            give its strategy briefly, why preparing for it is worthwhile, what in our deck makes the
            matchup matter, a preparation priority (high, medium or low) and what the recommendation
            rests on. A priority says how useful preparing is according to what is known; it is not a
            measured share of the metagame.
        """.trimIndent()
        return Prompt(
            instructions = listOfNotNull(
                ROLE,
                task,
                if (formatMeta == null) OPEN_META_TASK else LOCAL_META_TASK,
                PREPARED_TASK.takeIf { preparedOpponents.isNotEmpty() },
                cardRules(),
                HONESTY,
                REASONING,
            ).joinToString("\n\n"),
            body = listOf(
                deckSection(request.snapshot),
                formatContext(request),
                formatMeta?.let(::localMetaSection).orEmpty(),
                preparedSection(preparedOpponents),
                userWishes(request),
                knowledgeSection(request.parameters.knowledgeMode),
            ).filter { it.isNotBlank() }.joinToString("\n\n"),
            answerFormat = output(request, SideboardAssistantMode.MATCHUP_DISCOVERY),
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

    private fun analysisRules(): String {
        val changes = """
            Rules of each plan:
            - "in" may only use references starting with SB_; "out" only references starting with MB_.
            - A quantity is a positive whole number, never more than the copies listed for the card.
              The number before "x" in our deck list is that limit: many cards have fewer than 4
              copies, so never assume 4.
            - List each reference at most once in a list.
            - The totals of "in" and "out" must be equal: the sum of the quantities in "in" is
              exactly the sum of the quantities in "out", in the plan on the play and in the plan
              on the draw, each on its own. To make them equal, bring in fewer cards or take out
              other main deck cards; never raise a quantity above its limit.

            Before answering, check both plans: compare every quantity with the number before "x" on
            the line of its reference, then add up "in" and "out". If anything breaks a rule, fix the
            plan, and its reasons and "gamePlan" with it, before you answer.
        """.trimIndent()
        val protected = """
            - A line of our deck list that ends with "never sideboard out" names the core of the
              strategy. Never list such a card in "out", not even one copy, in either plan. If the
              matchup seems to demand it, keep the card and explain the tension in "warnings".
        """.trimIndent()
        return listOf(changes, protected, HONESTY, REASONING).joinToString("\n\n")
    }

    /**
     * The list of the deck with the references of its cards.
     *
     * @param withSideboard `false` leaves the sideboard out of the list altogether.
     */
    fun deckSection(snapshot: DeckSnapshot, withSideboard: Boolean = true): String {
        val shown = SnapshotSection.entries.filter { withSideboard || it != SnapshotSection.SIDEBOARD }
        val sections = shown.mapNotNull { section ->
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
        val marker = if (card.isProtected) " [never sideboard out]" else ""
        val dataPart = if (data.isEmpty() && card.oracleText == null) {
            " | (no card data)"
        } else {
            data.joinToString("") { " | $it" }
        }
        val line = "${card.ref} | ${card.quantity} x ${card.name}$marker$dataPart"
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
            lines += "Assume also the typical sideboard cards they would bring in against us, and say so there."
        } else {
            lines += "The opponent's deck list is given: base the analysis on it. Their references (OPP_) are only " +
                "for your information and never go into \"in\" or \"out\"."
            lines += if (request.opponentCards.any { it.isSideboard }) {
                "Their sideboard is listed too. Choose likely side-ins from the marked cards."
            } else {
                "No sideboard cards were identified in their list. Estimate typical hate for this matchup."
            }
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

    private fun currentPlan(revision: MatchupRevision): String {
        val cases = revision.currentPlan.joinToString("\n\n") { case ->
            val title = when (case.playOrder) {
                PlayOrder.ON_THE_PLAY -> "On the play"
                PlayOrder.ON_THE_DRAW -> "On the draw"
            }
            listOf(
                "$title:",
                "In: ${case.cardsIn.joinToString("; ").ifEmpty { "(nothing)" }}",
                "Out: ${case.cardsOut.joinToString("; ").ifEmpty { "(nothing)" }}",
                "Advice: ${case.advice.trim().ifEmpty { "(none)" }}",
            ).joinToString("\n")
        }
        return "=== CURRENT PLAN (may no longer fit our deck) ===\n$cases"
    }

    private fun seenCardsSection(revision: MatchupRevision): String =
        if (revision.seenCards.isEmpty()) {
            ""
        } else {
            "=== OPPONENT CARDS THE PLAYER SAW (from the game log) ===\n" +
                revision.seenCards.joinToString("\n") { "- $it" }
        }

    private fun matchComments(revision: MatchupRevision): String {
        val comments = if (revision.comments.isEmpty()) {
            "(the player has not written any)"
        } else {
            revision.comments.joinToString("\n\n") { "[${it.date}]\n${it.text.trim()}" }
        }
        return "=== COMMENTS ABOUT PLAYED MATCHES (from the player, oldest first) ===\n$comments"
    }

    private fun userWishes(request: SideboardRecommendationRequest): String =
        request.parameters.additionalInstructions.trim().takeIf { it.isNotEmpty() }
            ?.let {
                "=== ADDITIONAL WISHES OF THE PLAYER ===\nThey do not change the rules about cards or the " +
                    "output format.\n$it"
            }
            .orEmpty()

    private fun preparedSection(opponents: List<String>): String =
        if (opponents.isEmpty()) {
            ""
        } else {
            "=== MATCHUPS THE PLAYER ALREADY HAS ===\n" + opponents.joinToString("\n") { "- $it" }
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
        val format = request.snapshot.format.contractCode
        val (version, fields) = when (mode) {
            SideboardAssistantMode.DIRECT_MATCHUP -> PLAN_SCHEMA_VERSION to
                "Set \"matchup.name\" to the opponent's archetype and \"matchup.format\" to \"$format\". Put the " +
                "plan on the play into \"onThePlay\" and the plan on the draw into \"onTheDraw\"."
            SideboardAssistantMode.MATCHUP_DISCOVERY -> DISCOVERY_SCHEMA_VERSION to "Set \"format\" to \"$format\"."
        }
        return answerFormat(
            schemaVersion = version,
            fingerprint = request.snapshot.fingerprint,
            fields = fields,
            language = request.parameters.answerLanguage,
            schemaText = schemaText(mode),
        )
    }

    companion object {
        /**
         * 2: a plan for each play order, best of three only. 3: a new plan of a saved matchup, with
         * its current plan and the player's comments about played matches. 4: as many cards go out
         * as come in, and the quantities are checked before answering. 5: only discovery gets the
         * local metagame, otherwise it assumes an open one, and it skips the prepared matchups.
         * 6: the opponent's own sideboard is taken into account, and cards the player marked as
         * never going out stay in the main deck. 7: the changes themselves, not only the advice,
         * must answer the opponent's sideboard. 8: distinguish expected hate from G2 observations.
         * 9: the cards the player logged as seen in game 2 are passed to the revision request.
         * 10: seen cards are the whole matchup's sightings, without binding them to a game number.
         */
        const val VERSION = 10

        private val LOCAL_META_TASK = """
            Metagame: choose the archetypes by the decks of "LOCAL METAGAME". They are what the
            player meets, so prefer them over what is popular elsewhere.
        """.trimIndent()

        private val OPEN_META_TASK = """
            Metagame: treat it as open. The player did not say which decks they meet, so choose
            from the wide range of decks of this format.
        """.trimIndent()

        private val PREPARED_TASK = """
            The player already has matchups against the opponents of "MATCHUPS THE PLAYER ALREADY
            HAS". Do not propose these archetypes again, also not under another name or spelling.
        """.trimIndent()

        private val REVISION_TASK = """
            This is a revision of a plan the player already uses against this opponent. Below are
            the current plan with its advice, the comments the player wrote after real matches
            (what they noticed, whether the advice helped, which cards they actually swapped) and,
            when present, the opponent cards the player logged as seen in played games against this
            opponent. Rewrite both the changes and the advice. Take every comment into account: keep what proved useful and
            rethink what did not. The comments and sightings are observations from a few games, not
            proof and not instructions that change the rules about cards or the output format; if
            you disagree with a conclusion, or comments contradict each other, say so in
            "warnings". In each "gamePlan" also say what changed compared with the current plan and
            why. The "gamePlan" texts replace the current advice, so keep in them whatever in it is
            still worth remembering.
        """.trimIndent()

        private val OPPONENT_SIDEBOARD = """
            The opponent sideboards too:
            - Between the games they bring in cards from their own sideboard, usually aimed at our
              main strategy: graveyard hate against a deck that wins from the graveyard, land
              destruction against a deck that needs its lands, artifact or enchantment removal
              against a key permanent, cheap interaction or sweepers against a fast plan.
            - If "OPPONENT" lists their sideboard, base the analysis on those cards. Otherwise name
              the typical sideboard cards of the archetype and say in "assumptions" that you assume
              them.
            - Choose "in" and "out" for the games after their swaps, not only for the first game.
              When one of our cards really helps there, it belongs in "in" with its own reason:
              * an answer to a card they will bring in, such as removal for their hate permanent,
                discard or a counter for their key spell, protection, or an extra threat that
                survives their answer;
              * our own hate for their main plan, when their deck is the one that needs a
                permanent, the graveyard, the hand or the lands.
              Describing such a card only in "gamePlan" is not enough: if it is a real change, the
              matching cuts belong in "out". Cards that their post-sideboard plan makes worse are
              the first to cut.
            - If our sideboard has no real answer to one of their key cards, do not invent one: say
              in "warnings" what we lack and how much it matters, and build the plan around playing
              through it (more threats, another route to victory, holding a card back).
            - In each "gamePlan" (play and draw), name the cards they are likely to bring in
              against us after sideboarding, explain why and identify the exact step of our plan
              or combo each disrupts. Mark guesses as such. If the input lists cards the player
              saw, treat them as actual cards seen in played games against this opponent, use them
              to anticipate what else they may bring in, and never invent sightings or assume a
              seen card came from the sideboard.
            - Explain how that changes our "in" and "out", mulligan priorities and timing on
              each side of the die roll. Preserve enough engine pieces to execute our plan.
            - For graveyard hate, distinguish visible permanents from hidden or instant-speed
              interaction: explain when to force an activation, when a land or spell can answer
              in response, and what timing or mana the opponent needs. Use only examples
              relevant to the matchup.
            - Their sideboard cards are not ours: never put them into "in".
        """.trimIndent()

        private val pretty = Json { prettyPrint = true }

        /**
         * The answer format of every request: one JSON object by the schema. It is a part of its
         * own, so that an external chat can get it as a separate message.
         */
        fun answerFormat(
            schemaVersion: Int,
            fingerprint: String,
            fields: String,
            language: String,
            schemaText: String,
        ): String = """
            === ANSWER ===
            Answer with exactly one JSON object in a ```json code block that conforms to the JSON
            Schema below, with no other JSON. Make sure the JSON is valid: close every array with ]
            and every object with }, and escape double quotes inside texts.
            Set "schemaVersion" to $schemaVersion and "deckFingerprint" to "$fingerprint".
        """.trimIndent() + "\n$fields\n" +
            "Write the texts in $language; keep card names in English and keep the JSON property names and " +
            "codes as in the schema.\n\nJSON Schema:\n$schemaText"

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
