package com.samsung.android.health.sdk.sample.healthdiary.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.samsung.android.health.sdk.sample.healthdiary.repository.MedicationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * UI state for Add Medication form.
 */
data class AddMedicationUiState(
    val name: String = "",
    val dosage: String = "",
    val time: String = "08:00",
    val instructions: String = "",
    val medicationType: String = "pill", // "pill" or "injection"
    val isLoading: Boolean = false,
    val error: String? = null,
    val isSuccess: Boolean = false,
    val nameError: String? = null,
    val timeError: String? = null,
    val isEditMode: Boolean = false,
    val medicationId: String? = null,
    val isDeleting: Boolean = false,
    val isDeleted: Boolean = false
)

/**
 * ViewModel for Add Medication screen.
 * 
 * Handles form validation and medication creation.
 */
class AddMedicationViewModel(
    application: Application
) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "AddMedicationViewModel"
    }

    private val medicationRepository = MedicationRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(AddMedicationUiState())
    val uiState: StateFlow<AddMedicationUiState> = _uiState.asStateFlow()

    // Optional: patient ID when caregiver is creating medication for patient
    private var targetPatientId: String? = null

    /**
     * Set if creating medication for a patient (caregiver mode).
     */
    fun setPatientId(patientId: String?) {
        targetPatientId = patientId
    }

    /**
     * Load an existing medication for editing.
     * Idempotent — guarded so it doesn't reload on every recomposition.
     */
    fun loadMedicationForEdit(medicationId: String) {
        val current = _uiState.value
        if (current.medicationId == medicationId && current.isEditMode) return

        _uiState.value = current.copy(
            isLoading = true,
            isEditMode = true,
            medicationId = medicationId,
            error = null
        )
        viewModelScope.launch {
            val result = medicationRepository.getMedicationById(medicationId)
            result.fold(
                onSuccess = { med ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        name = med.name,
                        dosage = med.dosage,
                        time = med.time,
                        instructions = med.instructions,
                        medicationType = med.medicationType.lowercase()
                    )
                },
                onFailure = { e ->
                    Log.e(TAG, "Error loading medication for edit", e)
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = e.message ?: "Error al cargar el medicamento"
                    )
                }
            )
        }
    }

    // Form field updates
    fun updateName(value: String) {
        _uiState.value = _uiState.value.copy(
            name = value,
            nameError = null
        )
    }

    fun updateDosage(value: String) {
        _uiState.value = _uiState.value.copy(dosage = value)
    }

    fun updateTime(value: String) {
        _uiState.value = _uiState.value.copy(
            time = value,
            timeError = null
        )
    }

    fun updateInstructions(value: String) {
        _uiState.value = _uiState.value.copy(instructions = value)
    }

    fun updateMedicationType(value: String) {
        _uiState.value = _uiState.value.copy(medicationType = value)
    }

    /**
     * Validate form fields.
     * @return true if valid, false otherwise
     */
    private fun validateForm(): Boolean {
        var isValid = true
        val current = _uiState.value

        // Validate name
        if (current.name.isBlank()) {
            _uiState.value = _uiState.value.copy(nameError = "El nombre es obligatorio")
            isValid = false
        }

        // Validate time format (HH:MM)
        val timePattern = Regex("^([01]?\\d|2[0-3]):([0-5]\\d)\$")
        if (!timePattern.matches(current.time)) {
            _uiState.value = _uiState.value.copy(timeError = "Formato inválido. Usa HH:MM")
            isValid = false
        }

        return isValid
    }

    /**
     * Submit the form. Creates a new medication, or updates an existing one
     * when the view-model is in edit mode.
     */
    fun createMedication() {
        if (!validateForm()) {
            return
        }

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true,
                error = null
            )

            val current = _uiState.value

            val result = if (current.isEditMode && current.medicationId != null) {
                medicationRepository.updateMedication(
                    medicationId = current.medicationId,
                    name = current.name.trim(),
                    dosage = current.dosage.trim(),
                    time = current.time,
                    instructions = current.instructions.trim(),
                    medicationType = current.medicationType
                )
            } else {
                medicationRepository.createMedication(
                    name = current.name.trim(),
                    dosage = current.dosage.trim(),
                    time = current.time,
                    instructions = current.instructions.trim(),
                    medicationType = current.medicationType,
                    patientId = targetPatientId
                )
            }

            result.fold(
                onSuccess = { medication ->
                    Log.i(TAG, "Medication saved: ${medication.name}")
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isSuccess = true
                    )
                },
                onFailure = { error ->
                    Log.e(TAG, "Error saving medication: ${error.message}")
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = error.message ?: "Error al guardar el medicamento"
                    )
                }
            )
        }
    }

    /**
     * Delete the medication currently being edited.
     */
    fun deleteMedication() {
        val current = _uiState.value
        val id = current.medicationId ?: return
        viewModelScope.launch {
            _uiState.value = current.copy(isDeleting = true, error = null)
            val result = medicationRepository.deleteMedication(id)
            result.fold(
                onSuccess = {
                    _uiState.value = _uiState.value.copy(
                        isDeleting = false,
                        isDeleted = true
                    )
                },
                onFailure = { e ->
                    Log.e(TAG, "Error deleting medication", e)
                    _uiState.value = _uiState.value.copy(
                        isDeleting = false,
                        error = e.message ?: "Error al eliminar el medicamento"
                    )
                }
            )
        }
    }

    /**
     * Clear error message.
     */
    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    /**
     * Reset form to initial state.
     */
    fun resetForm() {
        _uiState.value = AddMedicationUiState()
        targetPatientId = null
    }
}
