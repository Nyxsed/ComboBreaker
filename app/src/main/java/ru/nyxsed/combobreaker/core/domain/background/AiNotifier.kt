package ru.nyxsed.combobreaker.core.domain.background

/** How a request that ran in the background ended, for telling the user. */
sealed interface AiNotice {
    /** The plan against [opponent] is saved as a matchup. */
    data class MatchupReady(val opponent: String) : AiNotice

    /** @param isEmptyCreated an empty matchup was left to regenerate later. */
    data class MatchupFailed(val opponent: String, val isEmptyCreated: Boolean) : AiNotice

    /** The proposed opponents wait on the screen of the assistant. */
    data class OpponentsProposed(val count: Int) : AiNotice

    /** The screen was left, so empty matchups were made of the proposals. */
    data class EmptyMatchupsCreated(val count: Int) : AiNotice

    data object DiscoveryFailed : AiNotice

    data class AnalysisReady(val deckName: String) : AiNotice

    data class AnalysisFailed(val deckName: String) : AiNotice
}

interface AiNotifier {
    /** Does nothing if the user does not allow notifications. */
    fun notify(notice: AiNotice)
}
