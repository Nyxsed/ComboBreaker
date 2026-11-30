package ru.nyxsed.combobreaker.feature.metagame

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.MetagameRepository
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.textOf
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import javax.inject.Inject

data class MetagameDraft(
    val text: String,
    /** The stored text; empty if there is none. */
    val saved: String,
) {
    /** Surrounding blank space is not stored, so it is no change by itself. */
    val isDirty: Boolean get() = text.trim() != saved
}

data class MetagameEditorUiState(
    val format: DeckFormat,
    val content: UiState<MetagameDraft> = UiState.Loading,
    val isSaving: Boolean = false,
    val isConfirmingDiscard: Boolean = false,
    val error: AppError? = null,
    /** The editor is done (saved or discarded) and should close. */
    val isFinished: Boolean = false,
)

/** Writing the metagame of one format. Nothing is stored before the user saves. */
@HiltViewModel
class MetagameEditorViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: MetagameRepository,
) : ViewModel() {

    private val format = DeckFormat.valueOf(checkNotNull(savedStateHandle[FORMAT_ARGUMENT]))

    private val retryTrigger = RetryTrigger()

    /** The text being written, `null` until something is typed. Restored after process death. */
    private val typed = MutableStateFlow(savedStateHandle.get<String>(KEY_TEXT))

    private val controls = MutableStateFlow(MetagameEditorUiState(format))

    // Read once: saving closes the editor, so the stored text does not change under the draft.
    private val stored = retryTrigger.restartable {
        flow { emit(repository.observeMetagames().first().textOf(format).orEmpty()) }.asUiState()
    }

    private val content = combine(stored, typed) { stored, typed ->
        when (stored) {
            is UiState.Success -> UiState.Success(MetagameDraft(typed ?: stored.data, stored.data))
            is UiState.Error -> stored
            UiState.Loading, UiState.Empty -> UiState.Loading
        }
    }

    val uiState: StateFlow<MetagameEditorUiState> =
        combine(content, controls) { content, controls -> controls.copy(content = content) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MetagameEditorUiState(format))

    private val draft: MetagameDraft? get() = (uiState.value.content as? UiState.Success)?.data

    fun onTextChange(text: String) {
        typed.value = text
        savedStateHandle[KEY_TEXT] = text
        controls.update { it.copy(error = null) }
    }

    /** Adds pasted text after what is already written. */
    fun onPaste(clipboard: String) {
        val current = draft?.text ?: return
        val pasted = clipboard.trim()
        onTextChange(if (current.isBlank()) pasted else current.trimEnd() + "\n\n" + pasted)
    }

    fun onSave() {
        val current = draft?.takeIf { it.isDirty } ?: return
        if (controls.value.isSaving) return
        controls.update { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            val result = repository.saveMetagame(format, current.text)
            controls.update {
                when (result) {
                    is AppResult.Success -> it.copy(isSaving = false, isFinished = true)
                    is AppResult.Failure -> it.copy(isSaving = false, error = result.error)
                }
            }
        }
    }

    /** Back navigation: asks for confirmation if something would be lost. */
    fun onBack() {
        val isDirty = draft?.isDirty == true
        controls.update { if (isDirty) it.copy(isConfirmingDiscard = true) else it.copy(isFinished = true) }
    }

    fun onDiscardDismiss() = controls.update { it.copy(isConfirmingDiscard = false) }

    fun onDiscardConfirm() = controls.update { it.copy(isConfirmingDiscard = false, isFinished = true) }

    fun onErrorShown() = controls.update { it.copy(error = null) }

    fun onRetry() = retryTrigger.retry()

    private companion object {
        /** Argument name of `MetagameEditorRoute`. */
        const val FORMAT_ARGUMENT = "format"
        const val KEY_TEXT = "metagame_text"
    }
}
