package ru.nyxsed.combobreaker.feature.backup.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupContents
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupPreview
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupProblem
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupResult
import ru.nyxsed.combobreaker.feature.backup.domain.model.DuplicateDecks
import ru.nyxsed.combobreaker.feature.backup.domain.model.ImportReport
import ru.nyxsed.combobreaker.feature.backup.domain.repository.BackupFiles
import ru.nyxsed.combobreaker.feature.backup.domain.repository.BackupRepository
import javax.inject.Inject

/** What the last operation ended with. */
sealed interface BackupOutcome {
    data class Exported(val contents: BackupContents) : BackupOutcome
    data class Imported(val report: ImportReport) : BackupOutcome
    data class Failed(val problem: BackupProblem) : BackupOutcome
}

data class BackupUiState(
    val isBusy: Boolean = false,
    /** A chosen file that waits for the user's confirmation. */
    val preview: BackupPreview? = null,
    val duplicates: DuplicateDecks = DuplicateDecks.SKIP,
    val outcome: BackupOutcome? = null,
)

/** Saving a backup to a file and adding the content of one, which is shown first. */
@HiltViewModel
class BackupViewModel @Inject constructor(
    private val repository: BackupRepository,
    private val files: BackupFiles,
) : ViewModel() {

    private val state = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = state.asStateFlow()

    /** The text of the file of the preview. Choosing again is enough if the process is stopped. */
    private var chosenText: String? = null

    /** The user picked where to save the backup. */
    fun onExportTargetChosen(uri: String) = run {
        when (val created = repository.create()) {
            is BackupResult.Failure -> failed(created.problem)
            is BackupResult.Success -> when (val written = files.write(uri, created.value.text)) {
                is BackupResult.Failure -> failed(written.problem)
                is BackupResult.Success -> BackupUiState(outcome = BackupOutcome.Exported(created.value.contents))
            }
        }
    }

    /** The user picked a file to import. Nothing is changed before the confirmation. */
    fun onImportFileChosen(uri: String) = run {
        chosenText = null
        when (val read = files.read(uri)) {
            is BackupResult.Failure -> failed(read.problem)
            is BackupResult.Success -> when (val preview = repository.preview(read.value)) {
                is BackupResult.Failure -> failed(preview.problem)
                is BackupResult.Success -> {
                    chosenText = read.value
                    BackupUiState(preview = preview.value)
                }
            }
        }
    }

    fun onDuplicatesChange(duplicates: DuplicateDecks) = state.update { it.copy(duplicates = duplicates) }

    fun onImportConfirm() {
        val text = chosenText ?: return
        val duplicates = state.value.duplicates
        if (state.value.preview == null) return
        run {
            chosenText = null
            when (val result = repository.import(text, duplicates)) {
                is BackupResult.Failure -> failed(result.problem)
                is BackupResult.Success -> BackupUiState(outcome = BackupOutcome.Imported(result.value))
            }
        }
    }

    fun onImportDismiss() {
        chosenText = null
        state.update { BackupUiState() }
    }

    private fun failed(problem: BackupProblem) = BackupUiState(outcome = BackupOutcome.Failed(problem))

    /** One operation at a time. */
    private fun run(operation: suspend () -> BackupUiState) {
        if (state.value.isBusy) return
        state.value = BackupUiState(isBusy = true)
        viewModelScope.launch { state.value = operation() }
    }
}
