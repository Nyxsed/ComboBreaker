package ru.nyxsed.combobreaker.feature.matchups.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.error.map
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardPlanValidator
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupCommentRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.domain.repository.MetagameRepository
import ru.nyxsed.combobreaker.core.domain.undo.PendingDeletionManager
import ru.nyxsed.combobreaker.core.domain.usecase.SaveMatchupUseCase
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.MatchupComment
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.core.model.textOf
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import ru.nyxsed.combobreaker.feature.matchups.navigation.MatchupEditorRoute
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiInfo
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.MatchupAiVersion
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiMatchupRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DeckSnapshotFactory
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.PendingAiDraftStore
import javax.inject.Inject

@HiltViewModel
class MatchupEditorViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val deckRepository: DeckRepository,
    private val matchupRepository: MatchupRepository,
    private val saveMatchup: SaveMatchupUseCase,
    private val aiMatchups: AiMatchupRepository,
    private val pendingAiDrafts: PendingAiDraftStore,
    private val commentRepository: MatchupCommentRepository,
    metagameRepository: MetagameRepository,
    private val pendingDeletions: PendingDeletionManager,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<MatchupEditorRoute>()
    val deckId: Long = route.deckId
    val matchupId: Long? = route.matchupId

    private val retryTrigger = RetryTrigger()

    /** AI information of an unsaved draft from the assistant; saved together with the matchup. */
    private var pendingAiInfo: MatchupAiInfo? = savedStateHandle.get<String>(KEY_AI_INFO)
        ?.let { runCatching { Json.decodeFromString<MatchupAiInfo>(it) }.getOrNull() }

    init {
        // Taken once; afterwards the draft lives in the saved state like any edit.
        val pending = route.aiDraft?.takeIf { draftFromSavedState() == null }?.let(pendingAiDrafts::take)
        if (pending != null) {
            pendingAiInfo = pending.info
            savedStateHandle[KEY_AI_INFO] = Json.encodeToString(MatchupAiInfo.serializer(), pending.info)
        }
        pending?.content?.let { content ->
            val selected = MatchupDraft(
                opponentName = content.opponentName,
                format = content.format,
                notes = content.notes.orEmpty(),
                lines = emptyList(),
                notesOnTheDraw = content.notesOnTheDraw.orEmpty(),
            ).withEntries(content.entries)
            savedStateHandle[KEY_DRAFT] = Json.encodeToString(MatchupDraft.serializer(), selected)
        }
    }

    private fun draftFromSavedState(): String? = savedStateHandle.get<String>(KEY_DRAFT)

    /** `null` until the matchup is loaded. Restored after process death. */
    private val draft = MutableStateFlow(
        savedStateHandle.get<String>(KEY_DRAFT)?.let { runCatching { Json.decodeFromString<MatchupDraft>(it) }.getOrNull() },
    )

    /** Everything except [MatchupEditorUiState.content]. */
    private val controls = MutableStateFlow(MatchupEditorUiState())

    /** Stored data the draft is compared and validated against. */
    private data class Stored(
        val original: MatchupDraft,
        val savedPlan: MatchupPlan?,
        val deckCards: List<DeckCard>,
        val aiInfo: MatchupAiInfo?,
        val aiVersions: List<MatchupAiVersion>,
        val deckFingerprint: String,
    )

    /** The saved state the draft is compared to; replaced when an older AI version is restored. */
    private val originalDraft = MutableStateFlow<MatchupDraft?>(null)

    private val stored = retryTrigger.restartable {
        flow {
            val deck = deckRepository.observeDeck(deckId).first() ?: throw AppException(AppError.NotFound)
            val plan = matchupId?.let { loadPlan(it) }
            val saved = plan?.let(MatchupDraft::of) ?: MatchupDraft.empty(deck.format)
            originalDraft.value = saved
            draft.compareAndSet(null, saved)
            val versions = if (matchupId == null) {
                flowOf(emptyList<MatchupAiVersion>())
            } else {
                aiMatchups.observeVersions(matchupId).catch { emit(emptyList()) }
            }
            emitAll(
                combine(
                    deckRepository.observeDeck(deckId),
                    deckRepository.observeDeckCards(deckId),
                    // Without it only the information card is missing.
                    aiMatchups.observeDeckInfo(deckId).catch { emit(emptyMap()) },
                    versions,
                    originalDraft.filterNotNull(),
                ) { current, cards, aiInfo, aiVersions, original ->
                    if (current == null) throw AppException(AppError.NotFound)
                    Stored(
                        original = original,
                        savedPlan = plan,
                        deckCards = cards,
                        // A regenerated draft of a saved matchup brings newer information.
                        aiInfo = pendingAiInfo ?: matchupId?.let(aiInfo::get),
                        aiVersions = if (pendingAiInfo != null) {
                            emptyList()
                        } else {
                            aiVersions.filter { it.info?.pending == null }
                        },
                        deckFingerprint = DeckSnapshotFactory.fingerprint(current.format, cards),
                    )
                },
            )
        }.asUiState()
    }

    private val content = combine(stored, draft) { stored, draft ->
        when (stored) {
            is UiState.Success -> if (draft == null) UiState.Loading else UiState.Success(stored.data.toContent(draft))
            is UiState.Error -> stored
            UiState.Loading, UiState.Empty -> UiState.Loading
        }
    }

    // A new matchup has no comments yet.
    private val comments = retryTrigger.restartable {
        if (matchupId == null) {
            flowOf(emptyList())
        } else {
            commentRepository.observeComments(matchupId).catch { failure ->
                controls.update { it.copy(error = (failure as? AppException)?.error ?: AppError.Unknown) }
                emit(emptyList())
            }
        }
    }

    // Only a new matchup gets the suggestion; without it everything else works.
    private val metagames = retryTrigger.restartable {
        if (matchupId == null) {
            metagameRepository.observeMetagames().catch { emit(emptyList()) }
        } else {
            flowOf(emptyList())
        }
    }

    val uiState: StateFlow<MatchupEditorUiState> =
        combine(content, controls, comments, metagames) { content, controls, comments, metagames ->
            val format = (content as? UiState.Success)?.data?.draft?.format
            controls.copy(content = content, comments = comments, localMeta = format?.let(metagames::textOf))
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MatchupEditorUiState())

    fun onRetry() = retryTrigger.retry()

    fun onOrderSelected(order: PlayOrder) = controls.update { it.copy(selectedOrder = order) }

    fun onActionSelected(action: SideboardAction) = controls.update { it.copy(selectedAction = action) }

    fun onOpponentNameChange(value: String) = editDraft { it.copy(opponentName = value) }

    fun onFormatChange(format: DeckFormat) = editDraft { it.copy(format = format) }

    /** The advice of the selected play order. */
    fun onNotesChange(value: String) = editDraft { it.withNotes(controls.value.selectedOrder, value) }

    /** Adds one copy, never above what the deck section has. */
    fun onIncrement(row: SideboardRow) = editDraft { draft ->
        val current = draft.quantityOf(row.playOrder, row.cardId, row.action)
        if (!row.isProtected && current < row.available) {
            draft.withQuantity(row.playOrder, row.cardId, row.action, current + 1)
        } else {
            draft
        }
    }

    fun onDecrement(row: SideboardRow) = editDraft { draft ->
        val current = draft.quantityOf(row.playOrder, row.cardId, row.action)
        draft.withQuantity(row.playOrder, row.cardId, row.action, (current - 1).coerceAtLeast(0))
    }

    /** Lowers or removes entries that no longer fit the deck (explicit user action). */
    fun onFitToDeck() {
        viewModelScope.launch {
            val cards = try {
                deckRepository.observeDeckCards(deckId).first()
            } catch (e: AppException) {
                controls.update { it.copy(error = e.error) }
                return@launch
            }
            editDraft { it.withEntries(SideboardPlanValidator.fitToDeck(it.entries, cards)) }
        }
    }

    fun onSave() {
        val current = draft.value ?: return
        if (controls.value.isSaving) return
        controls.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val content = MatchupContent(
                deckId = deckId,
                opponentName = current.opponentName,
                format = current.format,
                notes = current.notes,
                notesOnTheDraw = current.notesOnTheDraw,
                entries = current.entries,
            )
            val aiInfo = pendingAiInfo
            val result = if (aiInfo != null) {
                aiMatchups.saveWithInfo(aiInfo, replaceMatchupId = matchupId) { saveMatchup(matchupId, content) }
            } else {
                saveMatchup(matchupId, content)
            }
            controls.update {
                when (result) {
                    is AppResult.Success -> it.copy(isSaving = false, isFinished = true)
                    is AppResult.Failure -> it.copy(isSaving = false, error = result.error)
                }
            }
        }
    }

    /** Makes an older AI generation the current plan; comments and games stay as they are. */
    fun onRestoreVersion(versionId: Long) {
        val id = matchupId ?: return
        if (controls.value.isSaving) return
        val content = (uiState.value.content as? UiState.Success)?.data ?: return
        if (content.isDirty) return
        controls.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val result = aiMatchups.activateVersion(versionId) { restored ->
                saveMatchup(id, restored).map { }
            }
            if (result is AppResult.Success) {
                (matchupRepository.getMatchup(id) as? AppResult.Success)?.data?.let { plan ->
                    val restored = MatchupDraft.of(plan)
                    originalDraft.value = restored
                    draft.value = restored
                    savedStateHandle[KEY_DRAFT] = Json.encodeToString(MatchupDraft.serializer(), restored)
                }
            }
            controls.update {
                when (result) {
                    is AppResult.Success -> it.copy(isSaving = false)
                    is AppResult.Failure -> it.copy(isSaving = false, error = result.error)
                }
            }
        }
    }

    fun onToggleLocalMeta() = controls.update { it.copy(isLocalMetaShown = !it.isLocalMetaShown) }

    fun onToggleComments() = controls.update { it.copy(areCommentsShown = !it.areCommentsShown) }

    fun onCommentEdit(comment: MatchupComment) =
        controls.update { it.copy(commentEdit = CommentEdit(comment.id, comment.text)) }

    fun onCommentEditChange(text: String) =
        controls.update { it.copy(commentEdit = it.commentEdit?.copy(text = text)) }

    fun onCommentEditDismiss() = controls.update { it.copy(commentEdit = null) }

    fun onCommentEditSave() {
        val edit = controls.value.commentEdit?.takeIf { it.text.isNotBlank() } ?: return
        controls.update { it.copy(commentEdit = null) }
        changeComments { commentRepository.updateComment(edit.commentId, edit.text) }
    }

    fun onCommentDeleteRequest(comment: MatchupComment) =
        controls.update { it.copy(commentPendingDeletion = comment) }

    fun onCommentDeleteDismiss() = controls.update { it.copy(commentPendingDeletion = null) }

    fun onCommentDeleteConfirm() {
        val comment = controls.value.commentPendingDeletion ?: return
        onCommentDeleteDismiss()
        changeComments { commentRepository.deleteComment(comment.id) }
    }

    private fun changeComments(change: suspend () -> AppResult<Unit>) {
        viewModelScope.launch {
            val result = change()
            if (result is AppResult.Failure) controls.update { it.copy(error = result.error) }
        }
    }

    /** Copies the saved version; the UI offers it only when there are no unsaved changes. */
    fun onCopy(newOpponentName: String) {
        val id = matchupId ?: return
        viewModelScope.launch {
            val result = matchupRepository.copyMatchup(id, newOpponentName)
            controls.update {
                when (result) {
                    is AppResult.Success -> it.copy(copiedMatchupId = result.data)
                    is AppResult.Failure -> it.copy(error = result.error)
                }
            }
        }
    }

    fun onDeleteRequest() = controls.update { it.copy(isConfirmingDelete = true) }

    fun onDeleteDismiss() = controls.update { it.copy(isConfirmingDelete = false) }

    fun onDeleteConfirm() {
        val id = matchupId ?: return
        controls.update { it.copy(isConfirmingDelete = false) }
        val name = draft.value?.opponentName.orEmpty()
        pendingDeletions.scheduleMatchup(deckId, id, name) { matchupRepository.deleteMatchup(id) }
        controls.update { it.copy(isFinished = true) }
    }

    /** Back navigation: asks for confirmation if something would be lost. */
    fun onBack() {
        val isDirty = (uiState.value.content as? UiState.Success)?.data?.isDirty == true
        controls.update { if (isDirty) it.copy(isConfirmingDiscard = true) else it.copy(isFinished = true) }
    }

    fun onDiscardDismiss() = controls.update { it.copy(isConfirmingDiscard = false) }

    fun onDiscardConfirm() = controls.update { it.copy(isConfirmingDiscard = false, isFinished = true) }

    fun onErrorShown() = controls.update { it.copy(error = null) }

    private suspend fun loadPlan(id: Long): MatchupPlan =
        when (val result = matchupRepository.getMatchup(id)) {
            is AppResult.Failure -> throw AppException(result.error)
            is AppResult.Success -> result.data.takeIf { it.matchup.deckId == deckId }
                ?: throw AppException(AppError.NotFound)
        }

    private fun editDraft(change: (MatchupDraft) -> MatchupDraft) {
        val updated = change(draft.value ?: return)
        draft.value = updated
        savedStateHandle[KEY_DRAFT] = Json.encodeToString(updated)
        controls.update { it.copy(error = null) }
    }

    private fun Stored.toContent(draft: MatchupDraft): EditorContent {
        val validation = SideboardPlanValidator.validate(draft.entries, deckCards)
        return EditorContent(
            isNew = matchupId == null,
            draft = draft,
            rows = PlayOrder.entries
                .flatMap { order -> SideboardAction.entries.map { order to it } }
                .associateWith { (order, action) ->
                    buildRows(order, action, draft, deckCards, savedPlan, validation)
                },
            validation = validation,
            isDirty = draft != original,
            aiInfo = aiInfo,
            aiVersions = aiVersions,
            isAiInfoOutdated = aiInfo != null && aiInfo.generation.deckFingerprint != deckFingerprint,
            protectedOut = draft.lines
                .filter { it.action == SideboardAction.OUT && it.quantity > 0 }
                .mapNotNull { line ->
                    deckCards.firstOrNull { it.card.id == line.cardId && it.board == DeckBoard.MAIN && it.isProtected }
                        ?.card?.name
                }
                .distinct(),
        )
    }

    private companion object {
        const val KEY_AI_INFO = "ai_info"
        const val KEY_DRAFT = "matchup_draft"
    }
}
