package com.samsung.android.health.sdk.sample.healthdiary.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.samsung.android.health.sdk.sample.healthdiary.data.domain.StepsData
import com.samsung.android.health.sdk.sample.healthdiary.repository.OpenWearablesError
import com.samsung.android.health.sdk.sample.healthdiary.repository.OpenWearablesResult
import com.samsung.android.health.sdk.sample.healthdiary.repository.StepsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/**
 * UI state for the OpenWearables steps screen.
 *
 * The state surfaces every edge case the repository layer can return so the
 * UI doesn't need to inspect raw errors:
 *  - [Loading]            initial fetch in progress.
 *  - [NoWearable]         user must connect a wearable.
 *  - [Reconnect]          token refresh failed — show reconnect CTA.
 *  - [Offline]            no network but cached rows are displayed.
 *  - [Stale]              data older than 48h, cached rows are displayed.
 *  - [Ready]              fresh data is being displayed.
 */
sealed class OpenWearablesStepsUiState {
    object Loading : OpenWearablesStepsUiState()
    object NoWearable : OpenWearablesStepsUiState()
    object Reconnect : OpenWearablesStepsUiState()
    data class Offline(val cached: List<StepsData>) : OpenWearablesStepsUiState()
    data class Stale(val data: List<StepsData>, val lastUpdateMillis: Long) : OpenWearablesStepsUiState()
    data class Ready(val data: List<StepsData>, val lastUpdateMillis: Long) : OpenWearablesStepsUiState()
    data class Error(val message: String, val cached: List<StepsData>) : OpenWearablesStepsUiState()
}

/**
 * ViewModel for the OpenWearables steps screen. Single responsibility — turn
 * repository results into a UI state. Date range is the last 30 days by default.
 */
@HiltViewModel
class OpenWearablesStepsViewModel @Inject constructor(
    private val stepsRepository: StepsRepository
) : ViewModel() {

    private val _state = MutableStateFlow<OpenWearablesStepsUiState>(OpenWearablesStepsUiState.Loading)
    val state: StateFlow<OpenWearablesStepsUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh(daysBack: Int = 30) {
        viewModelScope.launch {
            _state.value = OpenWearablesStepsUiState.Loading
            val end = LocalDate.now()
            val start = end.minusDays(daysBack.toLong() - 1)

            when (val result = stepsRepository.refreshRange(start, end)) {
                is OpenWearablesResult.Success -> {
                    _state.value = OpenWearablesStepsUiState.Ready(result.data, result.lastUpdatedEpochMillis)
                }
                is OpenWearablesResult.Failure -> {
                    _state.value = mapFailure(result.error, result.cached.orEmpty())
                }
            }
        }
    }

    private fun mapFailure(
        error: OpenWearablesError,
        cached: List<StepsData>
    ): OpenWearablesStepsUiState = when (error) {
        is OpenWearablesError.NoWearableConnected -> OpenWearablesStepsUiState.NoWearable
        is OpenWearablesError.AuthExpired -> OpenWearablesStepsUiState.Reconnect
        is OpenWearablesError.Offline -> OpenWearablesStepsUiState.Offline(cached)
        is OpenWearablesError.DataStale -> OpenWearablesStepsUiState.Stale(cached, error.lastUpdateEpochMillis)
        is OpenWearablesError.ProviderUnsupported ->
            OpenWearablesStepsUiState.Error("Provider does not support ${error.feature}", cached)
        is OpenWearablesError.Network ->
            OpenWearablesStepsUiState.Error("Network error (${error.httpCode ?: "?"})", cached)
        is OpenWearablesError.Unknown ->
            OpenWearablesStepsUiState.Error(error.throwable.message ?: "Unknown error", cached)
    }
}
