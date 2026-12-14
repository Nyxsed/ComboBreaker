package ru.nyxsed.combobreaker.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.repository.AppStorageRepository
import ru.nyxsed.combobreaker.core.model.AppStorageInfo
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule

class StorageViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeStorageRepository()

    @Test
    fun `loads the sizes when created`() {
        val viewModel = StorageViewModel(repository)

        val state = viewModel.uiState.value
        assertEquals(AppStorageInfo(1024, 2048), state.info)
        assertFalse(state.isLoading)
        assertFalse(state.isClearing)
        assertNull(state.error)
    }

    @Test
    fun `clearing images removes them and reloads the sizes`() {
        val viewModel = StorageViewModel(repository)

        viewModel.onClearImages()

        assertEquals(1, repository.clearCalls)
        assertEquals(2, repository.infoCalls)
        assertEquals(0L, viewModel.uiState.value.info?.cardImagesBytes)
        assertEquals(2048L, viewModel.uiState.value.info?.databaseBytes)
        assertFalse(viewModel.uiState.value.isClearing)
    }

    @Test
    fun `a failed clear shows an error and keeps the sizes`() {
        repository.clearFailure = AppError.Storage
        val viewModel = StorageViewModel(repository)

        viewModel.onClearImages()

        assertEquals(AppError.Storage, viewModel.uiState.value.error)
        assertEquals(1024L, viewModel.uiState.value.info?.cardImagesBytes)
        assertFalse(viewModel.uiState.value.isClearing)

        viewModel.onErrorShown()
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `a failed load shows an error`() {
        repository.infoFailure = AppError.Unknown
        val viewModel = StorageViewModel(repository)

        assertEquals(AppError.Unknown, viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.isLoading)
        assertNull(viewModel.uiState.value.info)
    }

    private class FakeStorageRepository : AppStorageRepository {
        var info = AppStorageInfo(cardImagesBytes = 1024, databaseBytes = 2048)
        var infoFailure: AppError? = null
        var clearFailure: AppError? = null
        var infoCalls = 0
        var clearCalls = 0

        override suspend fun info(): AppResult<AppStorageInfo> {
            infoCalls++
            return infoFailure?.let { AppResult.Failure(it) } ?: AppResult.Success(info)
        }

        override suspend fun clearCardImages(): AppResult<Unit> {
            clearCalls++
            return clearFailure?.let { AppResult.Failure(it) } ?: run {
                info = info.copy(cardImagesBytes = 0)
                AppResult.Success(Unit)
            }
        }
    }
}
