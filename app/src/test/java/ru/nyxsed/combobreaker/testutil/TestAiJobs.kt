package ru.nyxsed.combobreaker.testutil

import kotlinx.coroutines.CoroutineScope
import ru.nyxsed.combobreaker.core.background.ForegroundBackgroundWork
import ru.nyxsed.combobreaker.core.domain.background.AiNotice
import ru.nyxsed.combobreaker.core.domain.background.AiNotifier
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.domain.usecase.SaveMatchupUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.validator.SideboardRecommendationValidator
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobs
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.SideboardAiRunner
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiMatchupRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.AutoSaveAiMatchupUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.GenerateAiAnswerUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObservePreparedOpponentsUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ReadDiscoveryAnswerUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ReadPlanAnswerUseCase
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.SaveAiMatchupUseCase

class RecordingNotifier : AiNotifier {
    val notices = mutableListOf<AiNotice>()

    override fun notify(notice: AiNotice) {
        notices += notice
    }
}

fun testAiJobs(scope: CoroutineScope) = AiJobs(scope, ForegroundBackgroundWork {}, TestData.CLOCK)

/** The parts of the sideboard assistant that outlive its screen, wired as in the app. */
class TestSideboardAi(
    scope: CoroutineScope,
    decks: DeckRepository,
    matchups: MatchupRepository,
    ai: AiMatchupRepository,
    generate: GenerateAiAnswerUseCase,
) {
    private val parser = AiResponseParser()
    private val validator = SideboardRecommendationValidator()
    private val observeSnapshot = ObserveDeckSnapshotUseCase(decks)
    private val saveMatchup = SaveMatchupUseCase(decks, matchups)

    val jobs = testAiJobs(scope)
    val notifier = RecordingNotifier()
    val readPlan = ReadPlanAnswerUseCase(parser, validator, TestData.CLOCK)
    val readDiscovery = ReadDiscoveryAnswerUseCase(parser, validator, TestData.CLOCK)
    val saveAiMatchup = SaveAiMatchupUseCase(observeSnapshot, validator, saveMatchup, ai)
    val autoSave = AutoSaveAiMatchupUseCase(
        matchups, observeSnapshot, saveAiMatchup, saveMatchup, ai, TestData.CLOCK,
    )
    val runner = SideboardAiRunner(
        jobs, scope, generate, parser, readPlan, readDiscovery, observeSnapshot,
        ObservePreparedOpponentsUseCase(matchups), autoSave, notifier, TestData.CLOCK,
    )
}
