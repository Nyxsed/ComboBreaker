package ru.nyxsed.combobreaker.feature.settings

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.usecase.ObserveThemeSettingsUseCase
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import ru.nyxsed.combobreaker.core.model.ThemeMode
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.testutil.FakeAppThemeRepository
import ru.nyxsed.combobreaker.testutil.MainDispatcherRule

@OptIn(ExperimentalCoroutinesApi::class)
class AppearanceViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAppThemeRepository()

    // Created inside tests, after MainDispatcherRule has replaced Dispatchers.Main.
    private fun TestScope.viewModel(handle: SavedStateHandle = SavedStateHandle()): AppearanceViewModel {
        val viewModel = AppearanceViewModel(handle, ObserveThemeSettingsUseCase(repository), repository)
        viewModel.uiState.launchIn(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
        return viewModel
    }

    private val AppearanceViewModel.applied get() = (uiState.value.settings as UiState.Success).data

    @Test
    fun `looking at a theme does not apply it`() = runTest {
        val viewModel = viewModel()
        assertEquals(AppTheme.MOXFIELD, viewModel.uiState.value.shownTheme)
        assertFalse(viewModel.uiState.value.canApply)

        viewModel.onThemePreview(AppTheme.CYBERPUNK)

        assertEquals(AppTheme.CYBERPUNK, viewModel.uiState.value.shownTheme)
        assertTrue(viewModel.uiState.value.canApply)
        assertEquals(AppThemeSettings(), viewModel.applied)

        viewModel.onApply()

        assertEquals(AppTheme.CYBERPUNK, viewModel.applied.theme)
        assertFalse(viewModel.uiState.value.canApply)
    }

    @Test
    fun `the previewed theme survives the process`() = runTest {
        val handle = SavedStateHandle()
        viewModel(handle).onThemePreview(AppTheme.STARDUST)

        val restored = viewModel(SavedStateHandle(mapOf("previewed_theme" to handle.get<String>("previewed_theme"))))

        assertEquals(AppTheme.STARDUST, restored.uiState.value.shownTheme)
    }

    @Test
    fun `light or dark is chosen apart from the theme`() = runTest {
        val viewModel = viewModel()

        viewModel.onThemeModeSelected(ThemeMode.DARK)

        assertEquals(AppThemeSettings(themeMode = ThemeMode.DARK), viewModel.applied)
    }

    @Test
    fun `failed write is reported once and keeps the old theme`() = runTest {
        repository.writeFailure = AppError.Storage
        val viewModel = viewModel()

        viewModel.onThemePreview(AppTheme.STARDUST)
        viewModel.onApply()

        assertEquals(AppError.Storage, viewModel.uiState.value.actionError)
        assertEquals(AppTheme.MOXFIELD, viewModel.applied.theme)
        viewModel.onActionErrorShown()
        assertNull(viewModel.uiState.value.actionError)
    }
}
