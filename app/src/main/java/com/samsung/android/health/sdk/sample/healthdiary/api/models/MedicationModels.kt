package com.samsung.android.health.sdk.sample.healthdiary.api.models

import com.google.gson.annotations.SerializedName

// =========================================
// Medication Models
// =========================================

/**
 * Tipo de medicamento
 */
enum class MedicationType {
    @SerializedName("pill")
    PILL,
    @SerializedName("injection")
    INJECTION
}

/**
 * Modelo de medicamento
 */
data class Medication(
    @SerializedName("id")
    val id: String,
    @SerializedName("userId")
    val userId: String,
    @SerializedName("name")
    val name: String,
    @SerializedName("dosage")
    val dosage: String,
    @SerializedName("time")
    val time: String, // HH:MM (legacy / first scheduled time)
    @SerializedName("times")
    val times: List<String>? = null, // Lista de horarios HH:MM
    @SerializedName("instructions")
    val instructions: String,
    @SerializedName("medicationType")
    val medicationType: String, // "pill" o "injection"
    @SerializedName("isActive")
    val isActive: Boolean,
    @SerializedName("createdAt")
    val createdAt: String? = null,
    @SerializedName("updatedAt")
    val updatedAt: String? = null
) {
    /**
     * Obtiene el tipo de medicamento como enum
     */
    fun getMedicationTypeEnum(): MedicationType {
        return when (medicationType.lowercase()) {
            "injection" -> MedicationType.INJECTION
            else -> MedicationType.PILL
        }
    }

    /**
     * Devuelve siempre una lista de horarios (con fallback al campo legacy).
     */
    fun scheduledTimes(): List<String> {
        val list = times?.filter { it.isNotBlank() }
        if (!list.isNullOrEmpty()) return list
        return if (time.isNotBlank()) listOf(time) else emptyList()
    }
}

/**
 * Request para crear un medicamento
 */
data class MedicationCreateRequest(
    @SerializedName("name")
    val name: String,
    @SerializedName("dosage")
    val dosage: String = "",
    @SerializedName("time")
    val time: String? = null,
    @SerializedName("times")
    val times: List<String>? = null,
    @SerializedName("instructions")
    val instructions: String = "",
    @SerializedName("medicationType")
    val medicationType: String = "pill"
)

/**
 * Request para actualizar un medicamento
 */
data class MedicationUpdateRequest(
    @SerializedName("name")
    val name: String? = null,
    @SerializedName("dosage")
    val dosage: String? = null,
    @SerializedName("time")
    val time: String? = null,
    @SerializedName("times")
    val times: List<String>? = null,
    @SerializedName("instructions")
    val instructions: String? = null,
    @SerializedName("medicationType")
    val medicationType: String? = null,
    @SerializedName("isActive")
    val isActive: Boolean? = null
)

/**
 * Registro de toma de medicamento
 */
data class MedicationTake(
    @SerializedName("id")
    val id: String,
    @SerializedName("medicationId")
    val medicationId: String,
    @SerializedName("userId")
    val userId: String,
    @SerializedName("takenAt")
    val takenAt: String,
    @SerializedName("date")
    val date: String, // YYYY-MM-DD
    @SerializedName("scheduledTime")
    val scheduledTime: String? = null, // "HH:MM" — horario al que corresponde
    @SerializedName("notes")
    val notes: String? = null,
    @SerializedName("createdAt")
    val createdAt: String? = null
)

/**
 * Request para registrar toma de medicamento
 */
data class TakeMedicationRequest(
    @SerializedName("medicationId")
    val medicationId: String,
    @SerializedName("notes")
    val notes: String? = null,
    @SerializedName("takenAt")
    val takenAt: String? = null, // ISO datetime
    @SerializedName("scheduledTime")
    val scheduledTime: String? = null // "HH:MM" — slot específico que se fulfilla
)

/**
 * Un item dentro de un request de toma en batch
 */
data class TakeMedicationBatchItem(
    @SerializedName("medicationId")
    val medicationId: String,
    @SerializedName("scheduledTime")
    val scheduledTime: String? = null,
    @SerializedName("notes")
    val notes: String? = null
)

/**
 * Request para registrar la toma de varios medicamentos a la vez.
 * Usado por la confirmación de la alarma agrupada.
 */
data class TakeMedicationBatchRequest(
    @SerializedName("medications")
    val medications: List<TakeMedicationBatchItem>,
    @SerializedName("takenAt")
    val takenAt: String? = null,
    @SerializedName("scheduledTime")
    val scheduledTime: String? = null
)

/**
 * Respuesta del endpoint de toma en batch.
 */
data class TakeMedicationBatchResponse(
    @SerializedName("takes")
    val takes: List<MedicationTake>,
    @SerializedName("count")
    val count: Int
)

/**
 * Medicamento con sus tomas del día
 */
data class MedicationWithTakes(
    @SerializedName("medication")
    val medication: Medication,
    @SerializedName("takes")
    val takes: List<MedicationTake>,
    @SerializedName("isTakenToday")
    val isTakenToday: Boolean
)

/**
 * Estadísticas mensuales por medicamento
 */
data class MonthlyMedicationStats(
    @SerializedName("medicationId")
    val medicationId: String,
    @SerializedName("medicationName")
    val medicationName: String,
    @SerializedName("totalDays")
    val totalDays: Int,
    @SerializedName("daysTaken")
    val daysTaken: Int,
    @SerializedName("adherencePercentage")
    val adherencePercentage: Float,
    @SerializedName("dailyTakes")
    val dailyTakes: Map<String, Int> // {date: count}
)

/**
 * Reporte mensual de adherencia
 */
data class MonthlyReportResponse(
    @SerializedName("userId")
    val userId: String,
    @SerializedName("month")
    val month: String, // "YYYY-MM"
    @SerializedName("year")
    val year: Int,
    @SerializedName("monthName")
    val monthName: String,
    @SerializedName("medications")
    val medications: List<MonthlyMedicationStats>,
    @SerializedName("overallAdherence")
    val overallAdherence: Float
)

/**
 * Eventos del calendario por día
 */
data class CalendarEvent(
    @SerializedName("date")
    val date: String, // "YYYY-MM-DD"
    @SerializedName("hasMedication")
    val hasMedication: Boolean,
    @SerializedName("medicationsTaken")
    val medicationsTaken: Int,
    @SerializedName("totalMedications")
    val totalMedications: Int
)

/**
 * Mensaje de respuesta genérico
 */
data class MedicationMessageResponse(
    @SerializedName("message")
    val message: String
)

/**
 * Un slot (medicamento + horario) pendiente de una franja, devuelto por
 * /medications/parse-take-voice para que el paciente confirme la toma por voz.
 */
data class VoiceTakeMedicationItem(
    @SerializedName("medicationId")
    val medicationId: String,
    @SerializedName("name")
    val name: String,
    @SerializedName("dosage")
    val dosage: String = "",
    @SerializedName("scheduledTime")
    val scheduledTime: String // "HH:MM"
)

/**
 * Respuesta de /medications/parse-take-voice: interpretación del audio de
 * confirmación de tomas por voz ("ya me tomé las de la mañana"). No registra
 * nada; devuelve los medicamentos pendientes de la franja para confirmar.
 */
data class VoiceTakeIntentResponse(
    @SerializedName("transcription")
    val transcription: String = "",
    @SerializedName("intent")
    val intent: String = "unknown", // "confirm_take" | "unknown"
    @SerializedName("franja")
    val franja: String? = null, // "morning" | "midday" | "night" | "all"
    @SerializedName("confidence")
    val confidence: String = "low", // "high" | "low"
    @SerializedName("medications")
    val medications: List<VoiceTakeMedicationItem> = emptyList()
)

/**
 * Un medicamento candidato del catálogo verificado (CUM Colombia / CIMA España).
 */
data class DrugCandidate(
    @SerializedName("name")
    val name: String,
    @SerializedName("activeIngredient")
    val activeIngredient: String = "",
    @SerializedName("source")
    val source: String = "" // "co" | "es"
)

/**
 * Respuesta de /medications/parse-voice: datos extraídos para REGISTRAR un
 * medicamento nuevo por voz + validación del nombre contra el catálogo. No
 * guarda nada; la app lo lee de vuelta y confirma antes de crear.
 */
data class VoiceMedicationParseResponse(
    @SerializedName("transcription")
    val transcription: String = "",
    @SerializedName("name")
    val name: String? = null,
    @SerializedName("dosage")
    val dosage: String = "",
    @SerializedName("frequencyText")
    val frequencyText: String = "",
    @SerializedName("times")
    val times: List<String> = emptyList(),
    @SerializedName("confidence")
    val confidence: String = "low",
    @SerializedName("matched")
    val matched: Boolean = false,
    @SerializedName("canonicalName")
    val canonicalName: String? = null,
    @SerializedName("activeIngredient")
    val activeIngredient: String? = null,
    @SerializedName("source")
    val source: String? = null, // "co" | "es"
    @SerializedName("candidates")
    val candidates: List<DrugCandidate> = emptyList()
)
