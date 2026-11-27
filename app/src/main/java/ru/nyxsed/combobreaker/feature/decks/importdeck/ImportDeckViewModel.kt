package ru.nyxsed.combobreaker.feature.decks.importdeck

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportInputKind
import ru.nyxsed.combobreaker.core.domain.integration.ImportWarning
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.usecase.DeckImportRequest
import ru.nyxsed.combobreaker.core.domain.usecase.ImportDeckUseCase
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.feature.decks.navigation.ImportDeckRoute
import javax.inject.Inject

data class ImportDeckUiState(
    val mode: ImportInputKind = ImportInputKind.LINK,
    val link: String = "",
    val text: String = "",
    val name: String = "",
    val format: DeckFormat = DeckFormat.OTHER,
    /** Re-import of an existing deck: the mode is fixed to the deck's original source. */
    val isUpdate: Boolean = false,
    /** Loading the existing deck to prefill the form (update only). */
    val isLoadingDeck: Boolean = false,
    /** Error that prevents showing the form at all (e.g. the deck to update was deleted). */
    val loadError: AppError? = null,
    val isImporting: Boolean = false,
    /** The link was taken from the clipboard and its import started by itself. */
    val isFromClipboard: Boolean = false,
    val error: AppError? = null,
    /** Set when the deck is saved; the screen shows warnings (if any) and navigates on. */
    val result: ImportResult? = null,
) {
    val input: String get() = if (mode == ImportInputKind.LINK) link else text
    val canSubmit: Boolean get() = !isImporting && !isLoadingDeck && loadError == null && input.isNotBlank()
}

data class ImportResult(
    val deckId: Long,
    val warnings: List<ImportWarning>,
    val matchupsNeedingReview: List<String> = emptyList(),
) {
    /** The user should read something before moving on. */
    val needsAttention: Boolean get() = warnings.isNotEmpty() || matchupsNeedingReview.isNotEmpty()
}

@HiltViewModel
class ImportDeckViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val importDeck: ImportDeckUseCase,
    private val deckRepository: DeckRepository,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<ImportDeckRoute>()
    private val targetDeckId: Long? = route.deckId

    private val _uiState = MutableStateFlow(ImportDeckUiState(isUpdate = targetDeckId != null))
    val uiState: StateFlow<ImportDeckUiState> = _uiState.asStateFlow()

    init {
        val clipboardLink = route.clipboardLink
        when {
            targetDeckId != null -> prefillFromDeck(targetDeckId)
            clipboardLink != null -> importFromClipboard(clipboardLink)
        }
    }

    private fun importFromClipboard(link: String) {
        // Only once: a screen restored after the process died must not import the deck again.
        val isStarted = savedStateHandle.get<Boolean>(CLIPBOARD_STARTED) == true
        _uiState.update { it.copy(link = link, isFromClipboard = !isStarted) }
        if (!isStarted) {
            savedStateHandle[CLIPBOARD_STARTED] = true
            onSubmit()
        }
    }

    fun onModeChange(mode: ImportInputKind) {
        if (!_uiState.value.isUpdate) _uiState.update { it.copy(mode = mode, error = null) }
    }

    fun onLinkChange(value: String) = _uiState.update { it.copy(link = value, error = null) }

    fun onTextChange(value: String) = _uiState.update { it.copy(text = value, error = null) }

    fun onNameChange(value: String) = _uiState.update { it.copy(name = value, error = null) }

    fun onFormatChange(format: DeckFormat) = _uiState.update { it.copy(format = format) }

    fun onSubmit() {
        val state = _uiState.value
        if (!state.canSubmit) return
        _uiState.update { it.copy(isImporting = true, error = null) }
        viewModelScope.launch {
            val result = importDeck(
                DeckImportRequest(
                    kind = state.mode,
                    input = state.input,
                    // Link sources provide name and format themselves.
                    name = state.name.takeIf { state.mode == ImportInputKind.TEXT },
                    format = state.format.takeIf { state.mode == ImportInputKind.TEXT },
                    targetDeckId = targetDeckId,
                ),
            )
            _uiState.update {
                when (result) {
                    is AppResult.Success -> it.copy(
                        isImporting = false,
                        result = ImportResult(
                            result.data.deckId,
                            result.data.warnings,
                            result.data.matchupsNeedingReview,
                        ),
                    )
                    is AppResult.Failure -> it.copy(isImporting = false, error = result.error)
                }
            }
        }
    }

    private fun prefillFromDeck(deckId: Long) {
        _uiState.update { it.copy(isLoadingDeck = true) }
        viewModelScope.launch {
            val deck = try {
                deckRepository.observeDeck(deckId).first()
            } catch (e: AppException) {
                _uiState.update { it.copy(isLoadingDeck = false, loadError = e.error) }
                return@launch
            }
            _uiState.update { state ->
                if (deck == null) {
                    state.copy(isLoadingDeck = false, loadError = AppError.NotFound)
                } else {
                    val isLink = deck.source.type == DeckSourceType.MOXFIELD
                    state.copy(
                        isLoadingDeck = false,
                        mode = if (isLink) ImportInputKind.LINK else ImportInputKind.TEXT,
                        link = if (isLink) deck.source.externalUrl.orEmpty() else "",
                        name = deck.name,
                        format = deck.format,
                    )
                }
            }
        }
    }

    private companion object {
        const val CLIPBOARD_STARTED = "clipboard_import_started"
    }
}
