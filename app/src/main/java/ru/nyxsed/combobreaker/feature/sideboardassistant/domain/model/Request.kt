package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model

import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.PlayOrder

/*
 * What the assistant is asked for. Independent of any AI provider: the API and the manual mode
 * use the same requests. Enum constants are stored by name: never rename them.
 */

enum class SideboardAssistantMode {
    /** The user names the opponent. */
    DIRECT_MATCHUP,

    /** The model proposes which opponents to prepare for. */
    MATCHUP_DISCOVERY,
}

enum class AIInteractionMode { API, MANUAL }

enum class AIProviderType {
    GEMINI,
    OPENROUTER,
    DEEPSEEK,
    OPENCODE,

    /** Reserved for future providers; not offered yet. */
    CUSTOM,
}

enum class KnowledgeMode {
    /** Only what the model already knows. */
    MODEL_KNOWLEDGE,

    /** The model searches the web and reports its sources. */
    WEB_RESEARCH,
}

/** Sections of a snapshot with the prefix of their card references. */
enum class SnapshotSection(val refPrefix: String) {
    COMMANDER("CMD"),
    COMPANION("CP"),
    SIGNATURE_SPELL("SIG"),
    MAINBOARD("MB"),
    SIDEBOARD("SB"),
}

/**
 * One card of one section. [ref] is made by the app and is the only way a recommendation may point
 * to a card. Unknown data stays `null`; it is never guessed.
 */
data class SnapshotCard(
    val ref: String,
    val section: SnapshotSection,
    /** Local id of the card. */
    val cardId: Long,
    val name: String,
    val quantity: Int,
    val oracleId: String? = null,
    val typeLine: String? = null,
    val manaCost: String? = null,
    val manaValue: Double? = null,
    /** Color letters, e.g. `UG`. */
    val colors: String? = null,
    val oracleText: String? = null,
    /** Color identity letters; used to check cards suggested from outside the deck. */
    val colorIdentity: String? = null,
    /** The card must stay in the main deck: sideboard plans never take it out. */
    val isProtected: Boolean = false,
    /** The printing the deck lists, for the picture only; never sent to a model. */
    val printing: CardPrinting = CardPrinting.Unknown,
)

/** The deck as it was when the request was built. Tokens are not part of it. */
data class DeckSnapshot(
    val deckId: Long,
    val deckName: String,
    val format: DeckFormat,
    /** Version of the composition, see `DeckSnapshotFactory`. */
    val fingerprint: String,
    val cards: List<SnapshotCard>,
) {
    fun cardsOf(section: SnapshotSection): List<SnapshotCard> = cards.filter { it.section == section }

    fun card(ref: String): SnapshotCard? = cards.firstOrNull { it.ref == ref }
}

/** A line of the opponent's list given by the user. */
data class OpponentCard(
    val ref: String,
    val name: String,
    val quantity: Int,
    val isSideboard: Boolean,
)

/** The plan of one play order as the matchup has it now; cards are written as "2 x Name". */
@Serializable
data class CurrentPlanCase(
    val playOrder: PlayOrder,
    val cardsIn: List<String> = emptyList(),
    val cardsOut: List<String> = emptyList(),
    val advice: String = "",
)

/** A comment of the player about a played match; [date] is `yyyy-MM-dd`. */
@Serializable
data class MatchComment(val date: String, val text: String)

/** What a new plan of a saved matchup starts from. */
@Serializable
data class MatchupRevision(
    val matchupId: Long,
    val currentPlan: List<CurrentPlanCase> = emptyList(),
    val comments: List<MatchComment> = emptyList(),
    /** Opponent cards the player logged as seen in game 2; added in prompt version 9. */
    val seenInGame2: List<String> = emptyList(),
) {
    /** `false` for a matchup without a plan, comments or sightings: it is simply asked for. */
    val hasContent: Boolean
        get() = comments.isNotEmpty() || seenInGame2.isNotEmpty() ||
            currentPlan.any { it.cardsIn.isNotEmpty() || it.cardsOut.isNotEmpty() || it.advice.isNotBlank() }
}

/** The user's parameters of a request; what is stored while an external model is being asked. */
@Serializable
data class RequestParameters(
    val mode: SideboardAssistantMode = SideboardAssistantMode.DIRECT_MATCHUP,
    /** Opponent archetype (direct matchup). */
    val opponentName: String = "",
    /** Optional text list of the opponent's deck, as pasted. */
    val opponentDecklist: String = "",
    /** What a candidate chosen from discovery says about the opponent. */
    val opponentDescription: String = "",
    /**
     * Discovery only: choose the opponents by the saved local metagame of the format. Without it,
     * or without a saved one, the metagame is treated as open.
     */
    val includeLocalMeta: Boolean = true,
    val additionalInstructions: String = "",
    val knowledgeMode: KnowledgeMode = KnowledgeMode.MODEL_KNOWLEDGE,
    /** Language the model is asked to write its texts in, e.g. `Russian`. */
    val answerLanguage: String = "English",
    /** Set when a new plan of a saved matchup is asked for. */
    val revision: MatchupRevision? = null,
)

/** A complete request: the deck snapshot and the parameters. */
data class SideboardRecommendationRequest(
    val snapshot: DeckSnapshot,
    val parameters: RequestParameters,
    /** Parsed from [RequestParameters.opponentDecklist]; empty if none was given. */
    val opponentCards: List<OpponentCard> = emptyList(),
    /** Lines of the opponent's list that could not be read; they are sent as they are. */
    val unreadOpponentLines: List<String> = emptyList(),
)
