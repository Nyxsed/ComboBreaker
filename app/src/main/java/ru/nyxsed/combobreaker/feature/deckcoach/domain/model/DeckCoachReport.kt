package ru.nyxsed.combobreaker.feature.deckcoach.domain.model

import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin

/*
 * The general knowledge about one version of a deck, independent of any opponent. Only what the
 * app has checked is stored. Names and copies are kept in the report, so an analysis of an older
 * version stays readable after the deck changed. Stored as JSON: a new field needs a default.
 * Knows nothing about any AI service.
 */

/** A card of the analysed deck. */
@Serializable
data class CardMention(
    /** The reference of the snapshot the analysis was made with. */
    val ref: String,
    val cardId: Long,
    val name: String,
    val section: SnapshotSection,
    /** Copies in that section. */
    val copies: Int,
)

/** Whether a card outside the deck was found in the card database. */
enum class ExternalCheck {
    /** The database was not reached: the name may be wrong. */
    UNVERIFIED,

    /** The card exists, is legal in the format and fits the commander's colors. */
    VERIFIED,
}

/** A card the deck does not have. */
@Serializable
data class ExternalCard(
    val name: String,
    val check: ExternalCheck = ExternalCheck.UNVERIFIED,
    val oracleId: String? = null,
    val typeLine: String? = null,
    /** The card's page in the database that confirmed it. */
    val pageUrl: String? = null,
)

/** A card a suggestion speaks about: one of the deck, or one from outside it. Exactly one is set. */
@Serializable
data class SuggestedCard(
    val inDeck: CardMention? = null,
    val external: ExternalCard? = null,
) {
    val name: String get() = inDeck?.name ?: external?.name.orEmpty()
}

@Serializable
data class Archetype(
    val name: String,
    /** `false` when the classification is a guess and must be shown as one. */
    val isCertain: Boolean,
)

@Serializable
data class PlanStage(val title: String, val text: String)

@Serializable
data class WinCondition(
    val title: String,
    val description: String,
    val cards: List<CardMention> = emptyList(),
)

@Serializable
data class KeyCard(
    val card: CardMention,
    /** Copies of the card in the whole deck. */
    val copies: Int,
    val role: String,
    val importance: String,
    val usage: String,
)

@Serializable
data class HandGuidelines(
    val landCount: String,
    val principles: List<String>,
)

/** An example of a seven card hand; a card appears once for each of its copies. */
@Serializable
data class GoodHand(
    val cards: List<CardMention>,
    val explanation: String,
    val firstTurns: String,
    val keepReason: String,
)

@Serializable
data class BadHand(
    val cards: List<CardMention>,
    val problem: String,
    /** When it may be kept after all; empty if never. */
    val keepIf: String,
)

/** General mulligan rules. Rules that depend on an opponent belong to a matchup. */
@Serializable
data class MulliganStrategy(
    val keep: List<String>,
    val mulligan: List<String>,
    val valuableCards: List<CardMention>,
    val riskyKeeps: List<String>,
)

/** An idea about the main deck. */
enum class SuggestionKind {
    ADD,
    INCREASE,
    DECREASE,
    CUT,
}

/** Copies of a main deck card taken out to make room. */
@Serializable
data class ReplacedCard(val card: CardMention, val quantity: Int)

/** An idea to consider. The deck is never changed by the app. */
@Serializable
data class CardSuggestion(
    val kind: SuggestionKind,
    val card: SuggestedCard,
    val quantity: Int? = null,
    val reason: String,
    val tradeoffs: String = "",
    /** For [SuggestionKind.ADD] and [SuggestionKind.INCREASE]: what goes out instead. */
    val replaces: List<ReplacedCard> = emptyList(),
)

/** One card of a [ProposedSideboard]. */
@Serializable
data class ProposedCard(
    val card: SuggestedCard,
    val quantity: Int,
    val reason: String,
    /** Copies of the card in the current sideboard; counted by the app, the AI does not see it. */
    val copiesInSideboard: Int = 0,
)

/** A whole sideboard proposed instead of the current one, for the same main deck. */
@Serializable
data class ProposedSideboard(
    val overview: String,
    val cards: List<ProposedCard>,
    /** The most cards this sideboard may hold; the checks may have left fewer. */
    val size: Int,
) {
    val cardCount: Int get() = cards.sumOf { it.quantity }
}

/** The sideboards an analysis is asked for. */
data class RequestedSideboards(
    /** For an open metagame: every format with a sideboard gets it. */
    val open: Boolean,
    /** For the local metagame: only if the player has written one for the format. */
    val local: Boolean,
) {
    companion object {
        fun of(format: DeckFormat, hasLocalMeta: Boolean): RequestedSideboards {
            val hasSideboard = CopyLimits.sideboardSize(format) != null
            return RequestedSideboards(open = hasSideboard, local = hasSideboard && hasLocalMeta)
        }
    }
}

/** How an analysis was produced. Never contains keys or other secrets. */
@Serializable
data class DeckCoachGeneration(
    val interaction: AIInteractionMode,
    /** `null` in the manual mode: the app does not know which AI was used. */
    val provider: AIProviderType? = null,
    val model: String? = null,
    val createdAtMillis: Long,
    val promptVersion: Int,
    val deckFingerprint: String,
    val knowledgeMode: KnowledgeMode,
    /** The provider reported that a web search was made. Never true in the manual mode. */
    val usedWebResearch: Boolean = false,
    /** The player's own notes about the deck were part of the request. */
    val usedUserNotes: Boolean = false,
    /** The request carried the local metagame of the format, to build a sideboard against it. */
    val usedLocalMeta: Boolean = false,
)

@Serializable
data class DeckCoachReport(
    val deckId: Long,
    val deckName: String,
    val format: DeckFormat,
    val deckFingerprint: String,
    val summary: String,
    val archetype: Archetype,
    val gamePlan: String,
    val stages: List<PlanStage> = emptyList(),
    val winConditions: List<WinCondition> = emptyList(),
    val keyCards: List<KeyCard> = emptyList(),
    val handGuidelines: HandGuidelines,
    val goodHands: List<GoodHand> = emptyList(),
    val badHands: List<BadHand> = emptyList(),
    val mulligan: MulliganStrategy,
    val mainboardSuggestions: List<CardSuggestion> = emptyList(),
    /** `null` if the format has no sideboard, nothing passed the checks or the analysis is older. */
    val openSideboard: ProposedSideboard? = null,
    /** Like [openSideboard]; also `null` without a local metagame. */
    val localSideboard: ProposedSideboard? = null,
    /** Further advice of the AI. The player's own notes are never part of it. */
    val notes: List<String> = emptyList(),
    val assumptions: List<String> = emptyList(),
    val warnings: List<String> = emptyList(),
    val sources: List<ResearchSource> = emptyList(),
    val sourceOrigin: SourceOrigin = SourceOrigin.NONE,
    val generation: DeckCoachGeneration,
)

/** A saved analysis. */
data class SavedDeckCoachReport(val id: Long, val report: DeckCoachReport)

/** What the player chooses for a general analysis. */
@Serializable
data class DeckAnalysisParameters(
    val knowledgeMode: KnowledgeMode = KnowledgeMode.MODEL_KNOWLEDGE,
    val additionalInstructions: String = "",
    /** Send the player's notes about the deck along. */
    val includeUserNotes: Boolean = true,
    /** Language the model is asked to write its texts in, e.g. `Russian`. */
    val answerLanguage: String = "English",
)
