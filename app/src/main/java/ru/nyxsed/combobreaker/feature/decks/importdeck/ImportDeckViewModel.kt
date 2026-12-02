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
import ru.nyxsed.combobreaker.core.domain.deck.DeckDiff
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportInputKind
import ru.nyxsed.combobreaker.core.domain.integration.ImportWarning
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.usecase.CardRefreshScope
import ru.nyxsed.combobreaker.core.domain.usecase.DeckImportOutcome
import ru.nyxsed.combobreaker.core.domain.usecase.DeckImportRequest
import ru.nyxsed.combobreaker.core.domain.usecase.ImportDeckUseCase
import ru.nyxsed.combobreaker.core.domain.usecase.PreparedImport
import ru.nyxsed.combobreaker.core.domain.usecase.RefreshCardDataUseCase
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.feature.decks.navigation.ImportDeckRoute
import ru.nyxsed.combobreaker.feature.decks.validation.DeckIssue
import ru.nyxsed.combobreaker.feature.decks.validation.DeckValidator
import ru.nyxsed.combobreaker.feature.photo.RecognizedCard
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
    /** An update that has been read but not saved: what it would change, for the user to confirm. */
    val pendingDiff: DeckDiff? = null,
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
    /** An update that found the deck as it was. */
    val isUnchanged: Boolean = false,
    /** What the updated deck breaks in its format; only for an update, and only the rule breaks. */
    val ruleIssues: List<DeckIssue> = emptyList(),
) {
    /** The user should read something before moving on. */
    val needsAttention: Boolean
        get() = warnings.isNotEmpty() || matchupsNeedingReview.isNotEmpty() || ruleIssues.isNotEmpty()
}

@HiltViewModel
class ImportDeckViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val importDeck: ImportDeckUseCase,
    private val refreshCardData: RefreshCardDataUseCase,
    private val deckRepository: DeckRepository,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<ImportDeckRoute>()
    private val targetDeckId: Long? = route.deckId

    /** The update waiting for the user's confirmation. */
    private var prepared: PreparedImport? = null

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

    /** Cards read from a photo join the text list, where they are checked and corrected before saving. */
    fun onPhotoCards(cards: List<RecognizedCard>) = _uiState.update { state ->
        if (state.isUpdate) return@update state
        val lines = cards.joinToString("\n") { "${it.quantity} ${it.name}" }
        val text = if (state.text.isBlank()) lines else state.text.trimEnd() + "\n" + lines
        state.copy(mode = ImportInputKind.TEXT, text = text, error = null)
    }

    fun onNameChange(value: String) = _uiState.update { it.copy(name = value, error = null) }

    fun onFormatChange(format: DeckFormat) = _uiState.update { it.copy(format = format) }

    fun onSubmit() {
        val state = _uiState.value
        if (!state.canSubmit) return
        _uiState.update { it.copy(isImporting = true, error = null) }
        viewModelScope.launch {
            val request = DeckImportRequest(
                kind = state.mode,
                input = state.input,
                // Link sources provide name and format themselves.
                name = state.name.takeIf { state.mode == ImportInputKind.TEXT },
                format = state.format.takeIf { state.mode == ImportInputKind.TEXT },
                targetDeckId = targetDeckId,
            )
            if (targetDeckId == null) {
                when (val result = importDeck(request)) {
                    is AppResult.Success -> finish(result.data, isUnchanged = false)
                    is AppResult.Failure -> fail(result.error)
                }
                return@launch
            }
            // An update is read first and saved only after the user has seen what it changes.
            when (val result = importDeck.prepare(request)) {
                is AppResult.Failure -> fail(result.error)
                is AppResult.Success -> {
                    val diff = result.data.diff
                    if (diff == null || diff.isEmpty) {
                        apply(result.data, isUnchanged = diff?.isEmpty == true)
                    } else {
                        prepared = result.data
                        _uiState.update { it.copy(isImporting = false, pendingDiff = diff) }
                    }
                }
            }
        }
    }

    fun onUpdateConfirm() {
        val ready = prepared ?: return
        prepared = null
        _uiState.update { it.copy(isImporting = true, pendingDiff = null) }
        viewModelScope.launch { apply(ready, isUnchanged = false) }
    }

    fun onUpdateDismiss() {
        prepared = null
        _uiState.update { it.copy(pendingDiff = null) }
    }

    private suspend fun apply(ready: PreparedImport, isUnchanged: Boolean) {
        when (val result = importDeck.apply(ready)) {
            is AppResult.Success -> finish(result.data, isUnchanged)
            is AppResult.Failure -> fail(result.error)
        }
    }

    private fun fail(error: AppError) = _uiState.update { it.copy(isImporting = false, error = error) }

    /**
     * The deck is saved. What Scryfall knows about its cards is added now; if that is not possible
     * the import still counts and the user is told.
     */
    private suspend fun finish(outcome: DeckImportOutcome, isUnchanged: Boolean) {
        val warnings = outcome.warnings + when (val refresh = refreshCardData(outcome.deckId, CardRefreshScope.MISSING_DATA)) {
            is AppResult.Success -> listOfNotNull(refresh.data.notFound.takeIf { it.isNotEmpty() }?.let(ImportWarning::CardsNotFound))
            is AppResult.Failure -> listOf(ImportWarning.CardDataUnavailable)
        }
        val ruleIssues = ruleIssuesOf(outcome.deckId)
        _uiState.update {
            it.copy(
                isImporting = false,
                result = ImportResult(outcome.deckId, warnings, outcome.matchupsNeedingReview, isUnchanged, ruleIssues),
            )
        }
    }

    /** Rule breaks of a deck that was just updated from its source; a new deck is not judged. */
    private suspend fun ruleIssuesOf(deckId: Long): List<DeckIssue> {
        if (targetDeckId == null) return emptyList()
        return try {
            val deck = deckRepository.observeDeck(deckId).first() ?: return emptyList()
            DeckValidator.validate(deck.format, deckRepository.observeDeckCards(deckId).first()).errors
        } catch (e: AppException) {
            emptyList()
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
