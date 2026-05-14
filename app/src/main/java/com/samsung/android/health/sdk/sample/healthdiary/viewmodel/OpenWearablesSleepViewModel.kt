package com.samsung.android.health.sdk.sample.healthdiary.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.samsung.android.health.sdk.sample.healthdiary.data.domain.SleepData
import com.samsung.android.health.sdk.sample.healthdiary.repository.OpenWearablesError
import com.samsung.android.health.sdk.sample.healthdiary.repository.OpenWearablesResult
import com.samsung.android.health.sdk.sample.healthdiary.repository.SleepRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

sealed class OpenWearablesSleepUiState {
    object Loading : OpenWearablesSleepUiState()
    object NoWearable : OpenWearablesSleepUiState()
    object Reconnect : OpenWearablesSleepUiState()
    data class Offline(val cached: List<SleepData>) : OpenWearablesSleepUiState()
    data class Stale(val data: List<SleepData>, val lastUpdateMillis: Long) : OpenWearablesSleepUiState()
    /**
     * Provider only reports total duration (no stages). UI should hide the
     * stage breakdown and show an explanatory note.
     */
    data class DurationOnly(val data: List<SleepData>, val lastUpdateMillis: Long) : OpenWearablesSleepUiState()
    data class Ready(val data: List<SleepData>, val lastUpdateMillis: Long) : OpenWearablesSleepUiState()
    data class Error(val message: String, val cached: List<SleepData>) : OpenWearablesSleepUiState()
}

@HiltViewModel
class OpenWearablesSleepViewModel @Inject constructor(
    private val sleepRepository: SleepRepository
) : ViewModel() {

    private val _state = MutableStateFlow<OpenWearablesSleepUiState>(OpenWearablesSleepUiState.Loading)
    val state: StateFlow<OpenWearablesSleepUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh(daysBack: Int = 30) {
        viewModelScope.launch {
            _state.value = OpenWearablesSleepUiState.Loading
            val end = LocalDate.now()
            val start = end.minusDays(daysBack.toLong() - 1)

            when (val result = sleepRepository.refreshRange(start, end)) {
                is OpenWearablesResult.Success -> {
                    val withoutStages = result.data.all { it.stages.isEmpty }
                    _state.value = if (withoutStages && result.data.isNotEmpty()) {
                        OpenWearablesSleepUiState.DurationOnly(result.data, result.lastUpdatedEpochMillis)
                    } else {
                        OpenWearablesSleepUiState.Ready(result.data, result.lastUpdatedEpochMillis)
                    }
                }
                is OpenWearablesResult.Failure -> {
                    _state.value = mapFailure(result.error, result.cached.orEmpty())
                }
            }
        }
    }

    private fun mapFailure(
        error: OpenWearablesError,
        cached: List<SleepData>
    ): OpenWearablesSleepUiState = when (error) {
        is OpenWearablesError.NoWearableConnected -> OpenWearablesSleepUiState.NoWearable
        is OpenWearablesError.AuthExpired -> OpenWearablesSleepUiState.Reconnect
        is OpenWearablesError.Offline -> OpenWearablesSleepUiState.Offline(cached)
        is OpenWearablesError.DataStale -> OpenWearablesSleepUiState.Stale(cached, error.lastUpdateEpochMillis)
        is OpenWearablesError.ProviderUnsupported ->
            OpenWearablesSleepUiState.Error("Provider does not support ${error.feature}", cached)
        is OpenWearablesError.Network ->
            OpenWearablesSleepUiState.Error("Network error (${error.httpCode ?: "?"})", cached)
        is OpenWearablesError.Unknown ->
            OpenWearablesSleepUiState.Error(error.throwable.message ?: "Unknown error", cached)
    }
}
