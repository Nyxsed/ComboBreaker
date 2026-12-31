package ru.nyxsed.combobreaker.feature.sideboardadvice.domain.model

import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.KnowledgeMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestCost
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SnapshotSection
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin

/** What the player may choose before asking for sideboard advice. */
@Serializable
data class SideboardAdviceParameters(
    val knowledgeMode: KnowledgeMode = KnowledgeMode.MODEL_KNOWLEDGE,
    val additionalInstructions: String = "",
    /** Send the player's notes about the deck along. */
    val includeUserNotes: Boolean = true,
    /** Send the saved local metagame of the format along. */
    val includeLocalMeta: Boolean = true,
    /** Language the model is asked to write its texts in, e.g. `Russian`. */
    val answerLanguage: String = "English",
)

/** An answer as received; kept as it is and read again, like the assistant's answers. */
@Serializable
data class SideboardAdviceResponse(
    val text: String,
    val answer: StoredAdviceAnswer,
)

@Serializable
data class StoredAdviceAnswer(
    val interaction: AIInteractionMode,
    val provider: AIProviderType? = null,
    val model: String? = null,
    val receivedAtMillis: Long,
    val citations: List<ResearchSource> = emptyList(),
    val searchPerformed: Boolean = false,
    val usedUserNotes: Boolean = false,
    val usedLocalMeta: Boolean = false,
    /** What the API request cost; kept only for this visit. */
    val cost: RequestCost? = null,
)

/** Where a card of a suggested swap comes from. */
enum class AdviceCardOrigin {
    /** A card of the deck. */
    IN_DECK,
    /** A card outside the deck whose name was found in the card database. */
    EXTERNAL_VERIFIED,
    /** A card outside the deck whose name the card database did not answer for. */
    EXTERNAL_UNVERIFIED,
}

data class AdviceCard(
    val name: String,
    /** Its reference in the deck when it is a card of the deck. */
    val ref: String? = null,
    val cardId: Long? = null,
    val section: SnapshotSection? = null,
    val origin: AdviceCardOrigin,
    val pageUrl: String? = null,
) {
    val isExternal: Boolean get() = origin != AdviceCardOrigin.IN_DECK
}

/** One suggested swap: [quantity] copies of [remove] out, the same number of [add] in. */
data class SideboardReplacement(
    val remove: AdviceCard,
    val add: AdviceCard,
    val quantity: Int,
    val reason: String,
)

data class SideboardAdviceGeneration(
    val interaction: AIInteractionMode,
    val provider: AIProviderType? = null,
    val model: String? = null,
    val createdAtMillis: Long,
    val promptVersion: Int,
    val deckFingerprint: String,
    val knowledgeMode: KnowledgeMode,
    val usedWebResearch: Boolean = false,
    val usedUserNotes: Boolean = false,
    val usedLocalMeta: Boolean = false,
)

sealed interface AdviceError {
    data class UnsupportedSchemaVersion(val version: Int) : AdviceError
    data class FingerprintMismatch(val expected: String, val found: String) : AdviceError
    data class FormatMismatch(val expected: String, val found: String) : AdviceError
    data object EmptySummary : AdviceError
}

sealed interface AdviceIssue {
    data class UnknownCard(val ref: String) : AdviceIssue
    data class NotInSideboard(val name: String) : AdviceIssue
    data class WrongSection(val name: String) : AdviceIssue
    data class TooManyRemoved(val name: String, val requested: Int, val available: Int) : AdviceIssue
    data class SameCard(val name: String) : AdviceIssue
    data class OverCopyLimit(val name: String, val limit: Int) : AdviceIssue
    data class CardNotFound(val name: String) : AdviceIssue
    data class NotLegal(val name: String) : AdviceIssue
    data class OutsideColorIdentity(val name: String) : AdviceIssue
    data object UnclearCard : AdviceIssue
    data object EmptyReason : AdviceIssue
    data object MissingQuantity : AdviceIssue
}

data class RejectedReplacement(
    val removeCardRef: String,
    val addCardLabel: String,
    val issue: AdviceIssue,
)

sealed interface AdviceWarning {
    data class UnverifiedCards(val count: Int) : AdviceWarning
}

data class SideboardAdvice(
    val deckId: Long,
    val deckName: String,
    val format: DeckFormat,
    val deckFingerprint: String,
    val summary: String,
    val replacements: List<SideboardReplacement>,
    val assumptions: List<String>,
    val warnings: List<String>,
    val sources: List<ResearchSource>,
    val sourceOrigin: SourceOrigin,
    val generation: SideboardAdviceGeneration,
)

/** @param advice what passed the checks; `null` when [errors] block the whole answer. */
data class SideboardAdviceValidation(
    val advice: SideboardAdvice? = null,
    val errors: List<AdviceError> = emptyList(),
    val rejected: List<RejectedReplacement> = emptyList(),
    val warnings: List<AdviceWarning> = emptyList(),
) {
    val isValid: Boolean get() = advice != null && errors.isEmpty()
}
