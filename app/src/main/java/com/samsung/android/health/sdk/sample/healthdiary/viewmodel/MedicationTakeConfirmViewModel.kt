package com.samsung.android.health.sdk.sample.healthdiary.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.samsung.android.health.sdk.sample.healthdiary.api.models.MedicationWithTakes
import com.samsung.android.health.sdk.sample.healthdiary.api.models.TakeMedicationBatchItem
import com.samsung.android.health.sdk.sample.healthdiary.repository.MedicationRepository
import com.samsung.android.health.sdk.sample.healthdiary.utils.TextToSpeechHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * "Confirmar mis tomas" SIN voz.
 *
 * Al pulsar el botón se cargan las pastillas pendientes de la franja actual
 * (mañana 05–11, tarde 12–17, noche 18–04). Se muestran en una pantalla grande
 * y una voz lee "Ok, confirmamos que te tomaste: …". El paciente confirma con
 * un único botón grande, que registra las tomas con /take-batch.
 *
 * Si no hay pendientes en la franja actual, cae a TODAS las pendientes de hoy
 * para que el botón siga siendo útil.
 */
class MedicationTakeConfirmViewModel(app: Application) : AndroidViewModel(app) {

    companion object { private const val TAG = "MedTakeConfirmVM" }

    private val repo = MedicationRepository(app)
    private val tts = TextToSpeechHelper(app)

    /** Un slot pendiente concreto (medicamento + horario) a confirmar. */
    data class PendingItem(
        val medicationId: String,
        val name: String,
        val dosage: String,
        val scheduledTime: String,
    )

    data class UiState(
        val visible: Boolean = false,
        val isLoading: Boolean = false,
        val items: List<PendingItem> = emptyList(),
        val franjaLabel: String = "",
        val isEmpty: Boolean = false,      // cargó pero no hay nada pendiente
        val isRegistering: Boolean = false,
        val successMessage: String? = null,
        val error: String? = null,
    )

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    /** Abre la pantalla y carga las pendientes de la franja actual. */
    fun load() {
        _uiState.value = UiState(visible = true, isLoading = true)
        viewModelScope.launch {
            val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            repo.getMedicationsWithTodayStatus(date = today).onSuccess { meds ->
                val franja = currentFranja()
                val pendingAll = pendingSlots(meds)
                val pendingNow = pendingAll.filter { franjaOf(it.scheduledTime) == franja }
                val items = if (pendingNow.isNotEmpty()) pendingNow else pendingAll
                if (items.isEmpty()) {
                    _uiState.value = UiState(visible = true, isEmpty = true, franjaLabel = franjaLabel(franja))
                    speak(listOf("No tienes pastillas pendientes ahora."))
                } else {
                    _uiState.value = UiState(
                        visible = true,
                        items = items,
                        franjaLabel = franjaLabel(franja),
                    )
                    readBack(items)
                }
            }.onFailure { e ->
                _uiState.value = UiState(visible = true, error = e.message ?: "No se pudieron cargar tus pastillas.")
            }
        }
    }

    /** Registra como tomadas todas las pastillas mostradas. */
    fun confirm() {
        val items = _uiState.value.items
        if (items.isEmpty()) { dismiss(); return }
        _uiState.value = _uiState.value.copy(isRegistering = true)
        viewModelScope.launch {
            val batch = items.map { TakeMedicationBatchItem(medicationId = it.medicationId, scheduledTime = it.scheduledTime) }
            repo.takeMedicationBatch(batch).onSuccess {
                tts.stop()
                speak(listOf("Listo. Registramos tus tomas."))
                _uiState.value = UiState(
                    visible = true,
                    successMessage = "¡Listo! Registramos ${items.size} toma(s).",
                )
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(
                    isRegistering = false,
                    error = e.message ?: "No se pudo registrar la toma.",
                )
            }
        }
    }

    fun dismiss() {
        tts.stop()
        _uiState.value = UiState()
    }

    // ---- helpers ----

    /** Aplana los medicamentos del día en slots aún no tomados. */
    private fun pendingSlots(meds: List<MedicationWithTakes>): List<PendingItem> {
        val result = mutableListOf<PendingItem>()
        meds.forEach { mwt ->
            val med = mwt.medication
            val times = med.scheduledTimes().ifEmpty { listOf(med.time) }.filter { it.isNotBlank() }
            val takenTimes = mwt.takes.mapNotNull { it.scheduledTime?.takeIf { t -> t.isNotBlank() } }.toMutableList()
            // Tomas legacy sin horario: consumen un slot cualquiera por orden.
            var legacyTakes = mwt.takes.count { it.scheduledTime.isNullOrBlank() }
            times.forEach { time ->
                val matchedBySlot = takenTimes.remove(time)
                val matchedByLegacy = !matchedBySlot && legacyTakes > 0
                if (matchedByLegacy) legacyTakes--
                if (!matchedBySlot && !matchedByLegacy) {
                    result += PendingItem(med.id, med.name, med.dosage, time)
                }
            }
        }
        return result.sortedBy { it.scheduledTime }
    }

    private fun currentFranja(): String = franjaOf(LocalTime.now().hour)

    private fun franjaOf(time: String): String {
        val hour = time.substringBefore(":").trim().toIntOrNull() ?: return "midday"
        return franjaOf(hour)
    }

    private fun franjaOf(hour: Int): String = when (hour) {
        in 5..11 -> "morning"
        in 12..17 -> "midday"
        else -> "night" // 18..23 y 0..4
    }

    private fun franjaLabel(f: String): String = when (f) {
        "morning" -> "la mañana"
        "midday" -> "la tarde"
        "night" -> "la noche"
        else -> "ahora"
    }

    private fun readBack(items: List<PendingItem>) {
        val phrases = mutableListOf("Ok. Confirmamos que te tomaste:")
        phrases += items.map { listOf(it.name, it.dosage).filter { s -> s.isNotBlank() }.joinToString(" ") }
        speak(phrases)
    }

    private fun speak(phrases: List<String>) {
        if (tts.isReady()) tts.speakWords(phrases, repetitions = 1)
    }

    override fun onCleared() {
        tts.release()
        super.onCleared()
    }
}
