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
    val times: List<String> = listOf("08:00"),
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
                    val loaded = med.scheduledTimes().ifEmpty { listOf(med.time.ifBlank { "08:00" }) }
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        name = med.name,
                        dosage = med.dosage,
                        times = loaded,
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
        // Backward-compat helper: replace first time entry.
        val newTimes = _uiState.value.times.toMutableList()
        if (newTimes.isEmpty()) newTimes.add(value) else newTimes[0] = value
        _uiState.value = _uiState.value.copy(
            times = newTimes,
            timeError = null
        )
    }

    /** Replace the time at [index] with [value]. */
    fun updateTimeAt(index: Int, value: String) {
        val newTimes = _uiState.value.times.toMutableList()
        if (index in newTimes.indices) {
            newTimes[index] = value
            _uiState.value = _uiState.value.copy(times = newTimes, timeError = null)
        }
    }

    /** Add a new reminder time slot. */
    fun addTime(value: String = "08:00") {
        val newTimes = _uiState.value.times + value
        _uiState.value = _uiState.value.copy(times = newTimes, timeError = null)
    }

    /** Remove the reminder time at [index]. Keeps at least one slot. */
    fun removeTimeAt(index: Int) {
        val current = _uiState.value.times
        if (current.size <= 1) return
        val newTimes = current.toMutableList().also { it.removeAt(index) }
        _uiState.value = _uiState.value.copy(times = newTimes, timeError = null)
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

        // Validate every time entry (HH:MM)
        val timePattern = Regex("^([01]?\\d|2[0-3]):([0-5]\\d)\$")
        val cleaned = current.times.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) {
            _uiState.value = _uiState.value.copy(timeError = "Añade al menos un horario")
            isValid = false
        } else if (cleaned.any { !timePattern.matches(it) }) {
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
            val sanitizedTimes = current.times
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .sorted()

            val result = if (current.isEditMode && current.medicationId != null) {
                medicationRepository.updateMedication(
                    medicationId = current.medicationId,
                    name = current.name.trim(),
                    dosage = current.dosage.trim(),
                    times = sanitizedTimes,
                    instructions = current.instructions.trim(),
                    medicationType = current.medicationType
                )
            } else {
                medicationRepository.createMedication(
                    name = current.name.trim(),
                    dosage = current.dosage.trim(),
                    times = sanitizedTimes,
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
