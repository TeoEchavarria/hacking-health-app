package com.samsung.android.health.sdk.sample.healthdiary.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.samsung.android.health.sdk.sample.healthdiary.api.models.Medication
import com.samsung.android.health.sdk.sample.healthdiary.repository.MedicationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Lista de medicamentos del propio paciente, para el popup "Medicamentos".
 *
 * Solo lee la lista (las altas/ediciones/bajas las hace [AddMedicationViewModel]
 * a través de la pantalla de formulario reutilizada). Se recarga cada vez que
 * se abre el popup para reflejar cambios recién guardados.
 */
class PatientMedicationsViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = MedicationRepository(app)

    data class UiState(
        val isLoading: Boolean = false,
        val medications: List<Medication> = emptyList(),
        val error: String? = null,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    fun load() {
        _uiState.value = _uiState.value.copy(isLoading = true, error = null)
        viewModelScope.launch {
            repo.getMedications().onSuccess { meds ->
                _uiState.value = UiState(isLoading = false, medications = meds)
            }.onFailure { e ->
                _uiState.value = UiState(isLoading = false, error = e.message ?: "No se pudieron cargar tus medicamentos.")
            }
        }
    }
}
