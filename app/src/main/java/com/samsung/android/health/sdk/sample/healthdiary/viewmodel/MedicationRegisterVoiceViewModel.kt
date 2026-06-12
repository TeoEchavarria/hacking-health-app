package com.samsung.android.health.sdk.sample.healthdiary.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.samsung.android.health.sdk.sample.healthdiary.api.models.DrugCandidate
import com.samsung.android.health.sdk.sample.healthdiary.repository.MedicationRepository
import com.samsung.android.health.sdk.sample.healthdiary.utils.TextToSpeechHelper
import com.samsung.android.health.sdk.sample.healthdiary.voice.AudioRecordingService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Sub-flow (A): register a NEW medication by voice.
 *
 * The patient/caregiver says e.g. "agregar losartán 50 miligramos cada 12 horas";
 * the backend transcribes, extracts {name, dosage, frequency, times} and
 * VALIDATES the name against the drug catalog (CUM Colombia → CIMA España).
 * The app reads the result back (screen + voice), lets the user edit / pick a
 * verified candidate, and only creates the medication on explicit confirmation.
 */
class MedicationRegisterVoiceViewModel(app: Application) : AndroidViewModel(app) {

    companion object { private const val TAG = "MedRegisterVoiceVM" }

    private val audioService = AudioRecordingService(app)
    private val repo = MedicationRepository(app)
    private val tts = TextToSpeechHelper(app)

    data class UiState(
        val isRecording: Boolean = false,
        val isProcessing: Boolean = false,
        val showConfirm: Boolean = false,
        val transcription: String = "",
        val name: String = "",
        val dosage: String = "",
        val times: List<String> = emptyList(),
        val matched: Boolean = false,
        val activeIngredient: String? = null,
        val candidates: List<DrugCandidate> = emptyList(),
        val error: String? = null,
        val successMessage: String? = null,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    fun startListening() {
        _uiState.value = UiState(isRecording = true)
        if (!audioService.startRecording()) {
            _uiState.value = UiState(error = "No se pudo iniciar la grabación. Revisa el permiso de micrófono.")
        }
    }

    fun stopAndProcess() {
        if (!_uiState.value.isRecording) return
        _uiState.value = _uiState.value.copy(isRecording = false, isProcessing = true)

        val file = audioService.stopRecording()
        if (file == null || !file.exists() || file.length() == 0L) {
            _uiState.value = UiState(error = "No se grabó audio. Intenta de nuevo.")
            return
        }

        viewModelScope.launch {
            val result = repo.parseMedicationVoice(file)
            audioService.deleteRecordedFile()
            result.onSuccess { r ->
                Log.i(TAG, "name=${r.name} matched=${r.matched} source=${r.source} conf=${r.confidence}")
                if (r.name.isNullOrBlank()) {
                    _uiState.value = UiState(
                        transcription = r.transcription,
                        error = "No entendí el medicamento. Intenta de nuevo, por ejemplo: \"agregar losartán 50 miligramos cada 12 horas\".",
                    )
                    return@onSuccess
                }
                val displayName = r.canonicalName ?: r.name
                val times = r.times.ifEmpty { listOf("08:00") }
                _uiState.value = UiState(
                    showConfirm = true,
                    transcription = r.transcription,
                    name = displayName,
                    dosage = r.dosage,
                    times = times,
                    matched = r.matched,
                    activeIngredient = r.activeIngredient,
                    candidates = r.candidates,
                )
                readBack(displayName, r.dosage, r.frequencyText)
            }.onFailure { e ->
                _uiState.value = UiState(error = e.message ?: "No se pudo procesar el audio.")
            }
        }
    }

    fun setName(value: String) { _uiState.value = _uiState.value.copy(name = value) }

    fun setDosage(value: String) { _uiState.value = _uiState.value.copy(dosage = value) }

    fun pickCandidate(c: DrugCandidate) {
        _uiState.value = _uiState.value.copy(name = c.name, matched = true, activeIngredient = c.activeIngredient)
    }

    fun removeTime(t: String) {
        _uiState.value = _uiState.value.copy(times = _uiState.value.times.filter { it != t })
    }

    fun confirm() {
        val s = _uiState.value
        if (s.name.isBlank()) {
            _uiState.value = s.copy(error = "Falta el nombre del medicamento.")
            return
        }
        val times = s.times.ifEmpty { listOf("08:00") }
        _uiState.value = s.copy(isProcessing = true)
        viewModelScope.launch {
            repo.createMedication(name = s.name, dosage = s.dosage, times = times).onSuccess {
                tts.stop()
                speak(listOf("Listo. Guardé ${s.name}."))
                _uiState.value = UiState(successMessage = "Medicamento guardado: ${s.name}")
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(isProcessing = false, error = e.message ?: "No se pudo guardar el medicamento.")
            }
        }
    }

    fun dismiss() {
        tts.stop()
        _uiState.value = UiState()
    }

    private fun readBack(name: String, dosage: String, frequency: String) {
        val phrases = mutableListOf("Entendí: $name")
        if (dosage.isNotBlank()) phrases += dosage
        if (frequency.isNotBlank()) phrases += frequency
        phrases += "¿Es correcto?"
        speak(phrases)
    }

    private fun speak(phrases: List<String>) {
        if (tts.isReady()) tts.speakWords(phrases, repetitions = 1)
    }

    override fun onCleared() {
        audioService.destroy()
        tts.release()
        super.onCleared()
    }
}
