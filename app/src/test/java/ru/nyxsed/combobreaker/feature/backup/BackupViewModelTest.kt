package ru.nyxsed.combobreaker.feature.backup

import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupContents
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupPreview
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupProblem
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupResult
import ru.nyxsed.combobreaker.feature.backup.domain.model.CreatedBackup
import ru.nyxsed.combobreaker.feature.backup.domain.model.DuplicateDecks
import ru.nyxsed.combobreaker.feature.backup.domain.model.ImportReport
import ru.nyxsed.combobreaker.feature.backup.domain.repository.BackupFiles
import ru.nyxsed.combobreaker.feature.backup.domain.repository.BackupRepository
import ru.nyxsed.combobreaker.feature.backup.presentation.BackupOutcome
import ru.nyxsed.combobreaker.feature.backup.presentation.BackupViewModel
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule

class BackupViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val contents = BackupContents(2, 1, 1)

    private class FakeRepository(private val contents: BackupContents) : BackupRepository {
        val imports = mutableListOf<Pair<String, DuplicateDecks>>()
        var gate: CompletableDeferred<Unit>? = null
        var creations = 0

        override suspend fun create(): BackupResult<CreatedBackup> {
            creations++
            gate?.await()
            return BackupResult.Success(CreatedBackup("backup text", contents))
        }

        override suspend fun preview(text: String): BackupResult<BackupPreview> =
            if (text == "bad") {
                BackupResult.Failure(BackupProblem.NotABackup)
            } else {
                BackupResult.Success(BackupPreview(1, contents, duplicateDecks = 1))
            }

        override suspend fun import(text: String, duplicates: DuplicateDecks): BackupResult<ImportReport> {
            imports += text to duplicates
            return BackupResult.Success(ImportReport(contents, 0))
        }
    }

    private class FakeFiles : BackupFiles {
        val files = mutableMapOf("in" to "chosen text", "wrong" to "bad")
        var canWrite = true

        override suspend fun read(uri: String): BackupResult<String> =
            files[uri]?.let { BackupResult.Success(it) } ?: BackupResult.Failure(BackupProblem.FileAccess)

        override suspend fun write(uri: String, text: String): BackupResult<Unit> {
            if (!canWrite) return BackupResult.Failure(BackupProblem.FileAccess)
            files[uri] = text
            return BackupResult.Success(Unit)
        }
    }

    private val repository = FakeRepository(contents)
    private val files = FakeFiles()
    private val viewModel = BackupViewModel(repository, files)

    private val state get() = viewModel.uiState.value

    @Test
    fun `the backup is written to the chosen file`() {
        viewModel.onExportTargetChosen("out")

        assertEquals("backup text", files.files["out"])
        assertEquals(BackupOutcome.Exported(contents), state.outcome)
    }

    @Test
    fun `a file that cannot be written is reported`() {
        files.canWrite = false

        viewModel.onExportTargetChosen("out")

        assertEquals(BackupOutcome.Failed(BackupProblem.FileAccess), state.outcome)
    }

    @Test
    fun `a second operation does not start while one runs`() {
        val gate = CompletableDeferred<Unit>()
        repository.gate = gate

        viewModel.onExportTargetChosen("first")
        viewModel.onExportTargetChosen("second")
        assertTrue(state.isBusy)
        gate.complete(Unit)

        assertEquals(1, repository.creations)
        assertNull(files.files["second"])
    }

    @Test
    fun `nothing is imported before the confirmation, which uses the choice about duplicates`() {
        viewModel.onImportFileChosen("in")
        assertEquals(1, state.preview!!.duplicateDecks)
        assertEquals(DuplicateDecks.SKIP, state.duplicates)
        assertTrue(repository.imports.isEmpty())

        viewModel.onDuplicatesChange(DuplicateDecks.ADD_COPY)
        viewModel.onImportConfirm()
        viewModel.onImportConfirm()

        assertEquals(listOf("chosen text" to DuplicateDecks.ADD_COPY), repository.imports)
        assertNull(state.preview)
        assertEquals(BackupOutcome.Imported(ImportReport(contents, 0)), state.outcome)
    }

    @Test
    fun `a dismissed file is not imported`() {
        viewModel.onImportFileChosen("in")
        viewModel.onImportDismiss()
        viewModel.onImportConfirm()

        assertNull(state.preview)
        assertTrue(repository.imports.isEmpty())
    }

    @Test
    fun `a wrong or unreadable file shows why`() {
        viewModel.onImportFileChosen("wrong")
        assertEquals(BackupOutcome.Failed(BackupProblem.NotABackup), state.outcome)

        viewModel.onImportFileChosen("missing")
        assertEquals(BackupOutcome.Failed(BackupProblem.FileAccess), state.outcome)
        assertNull(state.preview)
    }
}
