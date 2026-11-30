package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.ui.RetryTrigger
import ru.nyxsed.combobreaker.core.ui.UiState
import ru.nyxsed.combobreaker.core.ui.asUiState
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderSettings
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.AIProviderType
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.CostCurrency
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.AiSettingsRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKey
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.ApiKeyStore
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.AiProviderAccessUseCase
import java.io.IOException
import javax.inject.Inject

/** What is stored. The keys themselves never reach the screen. */
data class AiSettingsData(
    val settings: AIProviderSettings,
    val storedKeys: Set<AIProviderType>,
) {
    val hasKey: Boolean get() = settings.provider in storedKeys
}

sealed interface ConnectionCheck {
    data object NotChecked : ConnectionCheck
    data object Checking : ConnectionCheck
    data object Accepted : ConnectionCheck
    data class Failed(val error: LLMError) : ConnectionCheck
}

/** The models of the chosen service, as last received. */
data class ModelList(
    val provider: AIProviderType? = null,
    val models: List<LLMModel> = emptyList(),
    val isLoading: Boolean = false,
    val error: LLMError? = null,
)

enum class AiSettingsMessage {
    /** The key could not be encrypted or written. */
    KEY_NOT_SAVED,
    NOT_SAVED,
}

data class AiSettingsUiState(
    val data: UiState<AiSettingsData> = UiState.Loading,
    val providers: List<AIProviderType> = emptyList(),
    val connection: ConnectionCheck = ConnectionCheck.NotChecked,
    val modelList: ModelList = ModelList(),
    val message: AiSettingsMessage? = null,
)

@HiltViewModel
class AiSettingsViewModel @Inject constructor(
    private val repository: AiSettingsRepository,
    private val keys: ApiKeyStore,
    private val access: AiProviderAccessUseCase,
) : ViewModel() {

    private val local = MutableStateFlow(AiSettingsUiState(providers = access.types))
    private val retryTrigger = RetryTrigger()
    private val data = retryTrigger.restartable {
        combine(repository.settings, keys.storedKeys, ::AiSettingsData).asUiState()
    }
    private var connectionJob: Job? = null
    private var modelsJob: Job? = null

    val uiState: StateFlow<AiSettingsUiState> =
        combine(data, local) { data, local -> local.copy(data = data) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    private fun current(): AiSettingsData? = (uiState.value.data as? UiState.Success)?.data

    private fun change(change: (AIProviderSettings) -> AIProviderSettings) {
        viewModelScope.launch { store(change) }
    }

    private suspend fun store(change: (AIProviderSettings) -> AIProviderSettings) {
        try {
            repository.update(change)
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            local.update { it.copy(message = AiSettingsMessage.NOT_SAVED) }
        }
    }

    fun onApiAllowedChange(isAllowed: Boolean) = change { it.copy(isApiAllowed = isAllowed) }

    /** @param provider `null` leaves only the manual mode. */
    fun onProviderChange(provider: AIProviderType?) {
        forgetResults()
        change { it.copy(provider = provider) }
    }

    fun onKeySave(text: String) {
        val provider = current()?.settings?.provider ?: return
        val key = text.trim()
        if (key.isEmpty()) return
        forgetResults()
        viewModelScope.launch {
            if (!keys.save(provider, ApiKey(key))) {
                local.update { it.copy(message = AiSettingsMessage.KEY_NOT_SAVED) }
            }
        }
    }

    fun onKeyDelete() {
        val provider = current()?.settings?.provider ?: return
        forgetResults()
        viewModelScope.launch { keys.delete(provider) }
    }

    /** What was received with another key or from another service says nothing about this one. */
    private fun forgetResults() {
        connectionJob?.cancel()
        modelsJob?.cancel()
        local.update { it.copy(connection = ConnectionCheck.NotChecked, modelList = ModelList()) }
    }

    fun onCheckConnection() {
        val provider = current()?.settings?.provider ?: return
        connectionJob?.cancel()
        local.update { it.copy(connection = ConnectionCheck.Checking) }
        connectionJob = viewModelScope.launch {
            val result = when (val answer = access.checkConnection(provider)) {
                is LLMResult.Success -> ConnectionCheck.Accepted
                is LLMResult.Failure -> ConnectionCheck.Failed(answer.error)
            }
            local.update { it.copy(connection = result) }
        }
    }

    fun onRefreshModels() {
        val provider = current()?.settings?.provider ?: return
        modelsJob?.cancel()
        local.update { it.copy(modelList = it.modelList.copy(provider = provider, isLoading = true, error = null)) }
        modelsJob = viewModelScope.launch {
            when (val answer = access.listModels(provider)) {
                is LLMResult.Failure -> local.update {
                    it.copy(modelList = it.modelList.copy(isLoading = false, error = answer.error))
                }
                is LLMResult.Success -> {
                    local.update { it.copy(modelList = ModelList(provider, answer.value)) }
                    // What the service says about the chosen model may have changed.
                    store { settings ->
                        val chosen = settings.models[provider]?.id
                        val fresh = answer.value.firstOrNull { it.id == chosen }
                        if (fresh == null) settings else settings.copy(models = settings.models + (provider to fresh))
                    }
                }
            }
        }
    }

    fun onModelChosen(model: LLMModel) {
        val provider = current()?.settings?.provider ?: return
        change { it.copy(models = it.models + (provider to model)) }
    }

    /** A model typed by hand; the list's description is used if it has one. */
    fun onModelIdEntered(id: String) {
        val provider = current()?.settings?.provider ?: return
        val unlisted = access.unlistedModel(provider, id) ?: return
        val listed = local.value.modelList.models.firstOrNull { it.id == unlisted.id }
        onModelChosen(listed ?: unlisted)
    }

    fun onWebSearchChange(isAllowed: Boolean) = change { it.copy(isWebSearchAllowed = isAllowed) }

    fun onOutputPreferenceChange(preference: ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.OutputPreference) =
        change { it.copy(outputPreference = preference) }

    fun onMaxOutputTokensChange(tokens: Int) = change {
        it.copy(
            maxOutputTokens = tokens.coerceIn(
                AIProviderSettings.MIN_OUTPUT_TOKENS,
                AIProviderSettings.MAX_OUTPUT_TOKENS,
            ),
        )
    }

    /** @param temperature `null` keeps the model's default. */
    fun onTemperatureChange(temperature: Double?) = change {
        it.copy(temperature = temperature?.coerceIn(0.0, 2.0))
    }

    fun onCostCurrencyChange(currency: CostCurrency) = change { it.copy(costCurrency = currency) }

    /** @param rate `null` or not a positive number leaves no rate. */
    fun onRubPerUsdChange(rate: Double?) = change {
        it.copy(rubPerUsd = rate?.takeIf { value -> value > 0 && value.isFinite() })
    }

    fun onMessageShown() = local.update { it.copy(message = null) }

    fun onRetry() = retryTrigger.retry()
}
