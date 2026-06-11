package com.samsung.android.health.sdk.sample.healthdiary.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.samsung.android.health.sdk.sample.healthdiary.api.models.TakeMedicationBatchItem
import com.samsung.android.health.sdk.sample.healthdiary.repository.MedicationRepository
import com.samsung.android.health.sdk.sample.healthdiary.utils.TextToSpeechHelper
import com.samsung.android.health.sdk.sample.healthdiary.voice.AudioRecordingService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Sub-flow (B): confirmar tomas por voz por franja.
 *
 * El paciente dice "ya me tomé las de la mañana"; el backend interpreta el
 * audio (POST /medications/parse-take-voice) y devuelve los medicamentos de
 * esa franja aún no registrados hoy. La app los lee de vuelta (pantalla + voz)
 * y, tras la confirmación del paciente, registra las tomas con /take-batch.
 *
 * Nunca registra sin confirmación explícita; el paciente puede des-marcar.
 */
class MedicationTakeVoiceViewModel(app: Application) : AndroidViewModel(app) {

    companion object { private const val TAG = "MedTakeVoiceVM" }

    private val audioService = AudioRecordingService(app)
    private val repo = MedicationRepository(app)
    private val tts = TextToSpeechHelper(app)

    data class Item(
        val medicationId: String,
        val name: String,
        val dosage: String,
        val scheduledTime: String,
        val checked: Boolean = true,
    )

    data class UiState(
        val isRecording: Boolean = false,
        val isProcessing: Boolean = false,
        val showConfirm: Boolean = false,
        val transcription: String = "",
        val franja: String? = null,
        val items: List<Item> = emptyList(),
        val noPending: Boolean = false,
        val error: String? = null,
        val successMessage: String? = null,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    fun startListening() {
        _uiState.value = UiState(isRecording = true)
        val started = audioService.startRecording()
        if (!started) {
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
            val result = repo.parseTakeVoice(file)
            audioService.deleteRecordedFile()
            result.onSuccess { resp ->
                Log.i(TAG, "intent=${resp.intent} franja=${resp.franja} conf=${resp.confidence} meds=${resp.medications.size}")
                when {
                    resp.intent != "confirm_take" || resp.franja == null -> {
                        _uiState.value = UiState(
                            transcription = resp.transcription,
                            error = "No entendí qué tomas confirmar. Intenta de nuevo, por ejemplo: \"ya me tomé las de la mañana\".",
                        )
                    }
                    resp.medications.isEmpty() -> {
                        _uiState.value = UiState(
                            transcription = resp.transcription,
                            franja = resp.franja,
                            noPending = true,
                        )
                        speak(listOf("No tienes pastillas pendientes en ${franjaLabel(resp.franja)}."))
                    }
                    else -> {
                        val items = resp.medications.map {
                            Item(it.medicationId, it.name, it.dosage, it.scheduledTime, checked = true)
                        }
                        _uiState.value = UiState(
                            showConfirm = true,
                            transcription = resp.transcription,
                            franja = resp.franja,
                            items = items,
                        )
                        readBack(resp.franja, items)
                    }
                }
            }.onFailure { e ->
                _uiState.value = UiState(error = e.message ?: "No se pudo procesar el audio.")
            }
        }
    }

    fun toggleItem(medicationId: String, scheduledTime: String) {
        _uiState.value = _uiState.value.copy(
            items = _uiState.value.items.map {
                if (it.medicationId == medicationId && it.scheduledTime == scheduledTime) it.copy(checked = !it.checked) else it
            }
        )
    }

    fun confirm() {
        val checked = _uiState.value.items.filter { it.checked }
        if (checked.isEmpty()) { dismiss(); return }
        _uiState.value = _uiState.value.copy(isProcessing = true)
        viewModelScope.launch {
            val items = checked.map { TakeMedicationBatchItem(medicationId = it.medicationId, scheduledTime = it.scheduledTime) }
            repo.takeMedicationBatch(items).onSuccess {
                tts.stop()
                speak(listOf("Listo. Registré tus tomas."))
                _uiState.value = UiState(successMessage = "Registré ${checked.size} toma(s). ¡Bien hecho!")
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(isProcessing = false, error = e.message ?: "No se pudo registrar la toma.")
            }
        }
    }

    fun dismiss() {
        tts.stop()
        _uiState.value = UiState()
    }

    private fun franjaLabel(f: String?): String = when (f) {
        "morning" -> "la mañana"
        "midday" -> "la tarde"
        "night" -> "la noche"
        "all" -> "todo el día"
        else -> "esa franja"
    }

    private fun readBack(franja: String, items: List<Item>) {
        val phrases = mutableListOf("Entendí tus pastillas de ${franjaLabel(franja)}.")
        phrases += items.map { it.name }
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
