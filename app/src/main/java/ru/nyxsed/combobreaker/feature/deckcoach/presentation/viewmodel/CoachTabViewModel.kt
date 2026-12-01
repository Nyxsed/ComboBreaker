package ru.nyxsed.combobreaker.feature.deckcoach.presentation.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJob
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobKind
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobState
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.jobs.AiJobs
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.SavedDeckCoachReport
import ru.nyxsed.combobreaker.feature.deckcoach.domain.repository.DeckCoachRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.DeckSnapshot
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ObserveDeckSnapshotUseCase
import javax.inject.Inject

/** @param reports the saved analyses of the deck, newest first. */
data class CoachTabData(
    val snapshot: DeckSnapshot,
    val reports: List<SavedDeckCoachReport>,
)

data class CoachTabUiState(
    val content: UiState<CoachTabData> = UiState.Loading,
    /** An earlier analysis chosen to read; `null` for the newest. */
    val selectedId: Long? = null,
    /** The analyses of this deck being asked about, and those that failed. */
    val jobs: List<AiJob> = emptyList(),
) {
    private val data get() = (content as? UiState.Success)?.data

    val shown: SavedDeckCoachReport?
        get() = data?.reports?.let { reports -> reports.firstOrNull { it.id == selectedId } ?: reports.firstOrNull() }

    /** The shown analysis was made for another version of the deck. */
    val isOutdated: Boolean
        get() {
            val report = shown?.report ?: return false
            return report.deckFingerprint != data?.snapshot?.fingerprint
        }
}

/** The Coach tab of a deck. It only reads: nothing is asked of any AI from here. */
@HiltViewModel
class CoachTabViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    observeDeckSnapshot: ObserveDeckSnapshotUseCase,
    private val repository: DeckCoachRepository,
    private val aiJobs: AiJobs,
) : ViewModel() {

    val deckId: Long = checkNotNull(savedStateHandle[DECK_ID_ARGUMENT])

    private val selectedId = MutableStateFlow<Long?>(null)
    private val retryTrigger = RetryTrigger()

    private val content = retryTrigger.restartable {
        combine(observeDeckSnapshot(deckId), repository.observeReports(deckId), ::CoachTabData).asUiState()
    }

    val uiState: StateFlow<CoachTabUiState> =
        combine(content, selectedId, aiJobs.jobs) { content, selectedId, jobs ->
            CoachTabUiState(
                content,
                selectedId,
                // A finished one is left only until its screen has taken the result.
                jobs.filter { it.deckId == deckId && it.kind == AiJobKind.COACH && it.state !is AiJobState.Done },
            )
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CoachTabUiState())

    fun onVersionSelected(id: Long) {
        selectedId.value = id
    }

    /** The screen of a new analysis was opened: on return the newest one is shown. */
    fun onGenerate() {
        selectedId.value = null
    }

    /** Deletes the analysis; the newest of those left is shown then. */
    fun onDelete(id: Long) {
        selectedId.value = null
        viewModelScope.launch { repository.delete(id) }
    }

    fun onRetry() = retryTrigger.retry()

    fun onJobCancel(id: Long) = aiJobs.cancel(listOf(id))

    fun onJobHide(id: Long) = aiJobs.remove(id)

    private companion object {
        /** Argument name of the deck details route. */
        const val DECK_ID_ARGUMENT = "deckId"
    }
}
