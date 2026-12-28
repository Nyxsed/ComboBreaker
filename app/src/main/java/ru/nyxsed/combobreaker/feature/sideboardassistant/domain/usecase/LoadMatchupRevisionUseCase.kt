package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase

import kotlinx.coroutines.flow.first
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.MatchGameRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupCommentRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.model.MatchupSideboardChange
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CurrentPlanCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchComment
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupRevision
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.RequestParameters
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SideboardAssistantMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiMatchupRepository
import java.time.Clock
import javax.inject.Inject

/**
 * The parameters of a request for a new plan of a saved matchup: its opponent, its current plan and
 * advice, and every comment the player wrote about its matches. Comments of other matchups are
 * never part of it.
 */
class LoadMatchupRevisionUseCase @Inject constructor(
    private val matchupRepository: MatchupRepository,
    private val commentRepository: MatchupCommentRepository,
    private val gameRepository: MatchGameRepository,
    private val aiMatchups: AiMatchupRepository,
    private val clock: Clock,
) {
    /** Fails with an [AppException]; `NotFound` if this deck has no such matchup. */
    suspend operator fun invoke(deckId: Long, matchupId: Long): RequestParameters {
        val plan = when (val result = matchupRepository.getMatchup(matchupId)) {
            is AppResult.Failure -> throw AppException(result.error)
            is AppResult.Success -> result.data.takeIf { it.matchup.deckId == deckId }
                ?: throw AppException(AppError.NotFound)
        }
        // What an earlier AI request knew about the opponent; the assistant works without it.
        val description = runCatching { aiMatchups.observeDeckInfo(deckId).first()[matchupId] }
            .getOrNull()?.opponentDescription.orEmpty()
        val comments = commentRepository.observeComments(matchupId).first().map {
            MatchComment(it.createdAt.atZone(clock.zone).toLocalDate().toString(), it.text)
        }
        val seenInGame2 = when (val result = gameRepository.seenCardsInGame2(matchupId)) {
            is AppResult.Success -> result.data
            is AppResult.Failure -> throw AppException(result.error)
        }
        return RequestParameters(
            mode = SideboardAssistantMode.DIRECT_MATCHUP,
            opponentName = plan.matchup.opponentName,
            opponentDescription = description,
            revision = MatchupRevision(
                matchupId = matchupId,
                currentPlan = PlayOrder.entries.map { plan.case(it) },
                comments = comments,
                seenInGame2 = seenInGame2,
            ),
        )
    }

    private fun MatchupPlan.case(order: PlayOrder) = CurrentPlanCase(
        playOrder = order,
        cardsIn = cardsIn(order).map { it.line() },
        cardsOut = cardsOut(order).map { it.line() },
        advice = matchup.notes(order).orEmpty(),
    )

    private fun MatchupSideboardChange.line() = "$quantity x ${card.name}"
}
