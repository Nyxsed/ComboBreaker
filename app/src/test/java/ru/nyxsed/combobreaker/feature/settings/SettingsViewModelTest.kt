package ru.nyxsed.combobreaker.feature.settings

import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveAppSettingsUseCase
import ru.nyxsed.combobreaker.core.model.AppSettings
import ru.nyxsed.combobreaker.core.model.ThemeMode
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.testutil.FakeSettingsRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule

class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeSettingsRepository()

    // Created inside tests, after MainDispatcherRule has replaced Dispatchers.Main.
    private fun createViewModel() = SettingsViewModel(ObserveAppSettingsUseCase(repository), repository)

    @Test
    fun `selected theme is persisted and shown`() = runTest {
        val viewModel = createViewModel()
        viewModel.uiState.test {
            assertEquals(UiState.Success(AppSettings()), awaitItem().settings)

            viewModel.onThemeModeSelected(ThemeMode.DARK)

            assertEquals(UiState.Success(AppSettings(themeMode = ThemeMode.DARK)), awaitItem().settings)
        }
    }

    @Test
    fun `failed write is reported once`() = runTest {
        repository.writeFailure = AppError.Storage
        val viewModel = createViewModel()

        viewModel.uiState.test {
            awaitItem()
            viewModel.onDynamicColorChanged(false)
            assertEquals(AppError.Storage, awaitItem().actionError)

            viewModel.onActionErrorShown()
            assertNull(awaitItem().actionError)
        }
    }
}
