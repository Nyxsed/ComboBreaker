package ru.nyxsed.combobreaker.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.AppStorageInfo
import ru.nyxsed.combobreaker.core.domain.repository.AppStorageRepository
import javax.inject.Inject

data class StorageUiState(
    val info: AppStorageInfo? = null,
    val isLoading: Boolean = false,
    val isClearing: Boolean = false,
    val error: AppError? = null,
)

/** Sizes of the card images cache and the database, and clearing of the cache. */
@HiltViewModel
class StorageViewModel @Inject constructor(
    private val repository: AppStorageRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(StorageUiState())
    val uiState: StateFlow<StorageUiState> = _uiState.asStateFlow()

    init {
        loadInfo()
    }

    fun onClearImages() {
        if (_uiState.value.isClearing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isClearing = true) }
            when (val result = repository.clearCardImages()) {
                is AppResult.Success -> loadInfoAsClear()
                is AppResult.Failure -> _uiState.update { it.copy(isClearing = false, error = result.error) }
            }
        }
    }

    fun onErrorShown() {
        _uiState.update { it.copy(error = null) }
    }

    private fun loadInfo() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            when (val result = repository.info()) {
                is AppResult.Success -> _uiState.update { it.copy(info = result.data, isLoading = false) }
                is AppResult.Failure -> _uiState.update { it.copy(isLoading = false, error = result.error) }
            }
        }
    }

    private suspend fun loadInfoAsClear() {
        when (val result = repository.info()) {
            is AppResult.Success -> _uiState.update {
                it.copy(info = result.data, isClearing = false)
            }
            is AppResult.Failure -> _uiState.update {
                it.copy(isClearing = false, error = result.error)
            }
        }
    }
}
