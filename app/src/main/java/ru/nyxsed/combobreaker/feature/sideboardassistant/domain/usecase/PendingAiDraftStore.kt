package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hands an unsaved draft from the assistant to the matchup editor. The editor takes it once and
 * keeps it in its own saved state; nothing is written to the database before the user saves.
 */
@Singleton
class PendingAiDraftStore @Inject constructor() {
    private val drafts = ConcurrentHashMap<String, MatchupFromDraft>()

    fun put(draft: MatchupFromDraft): String = UUID.randomUUID().toString().also { drafts[it] = draft }

    fun take(token: String): MatchupFromDraft? = drafts.remove(token)
}
