package ru.nyxsed.combobreaker.feature.deckcoach.domain.model

import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIInteractionMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestCost
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource

/** An answer as received; kept as it is and read again, like the assistant's answers. */
@Serializable
data class CoachResponse(
    val text: String,
    val answer: StoredAnswerInfo,
)

@Serializable
data class StoredAnswerInfo(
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
