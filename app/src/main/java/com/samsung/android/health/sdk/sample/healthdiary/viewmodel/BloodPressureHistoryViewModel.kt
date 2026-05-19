package com.samsung.android.health.sdk.sample.healthdiary.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.samsung.android.health.sdk.sample.healthdiary.api.RetrofitClient
import com.samsung.android.health.sdk.sample.healthdiary.data.domain.UserRole
import com.samsung.android.health.sdk.sample.healthdiary.data.room.AppDatabase
import com.samsung.android.health.sdk.sample.healthdiary.data.room.entity.BloodPressureReadingEntity
import com.samsung.android.health.sdk.sample.healthdiary.health.classification.BloodPressureClassification
import com.samsung.android.health.sdk.sample.healthdiary.utils.TokenManager
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

/**
 * Data class representing a single BP reading for display in history.
 */
data class BPHistoryReading(
    val id: String,
    val systolic: Int,
    val diastolic: Int,
    val pulse: Int?,
    val timestamp: Long,
    val formattedTime: String,
    val formattedDate: String,
    val classification: String,
    val classificationLabel: String,
    val severity: String,
    val isCrisis: Boolean
)

/**
 * Trend analysis data for BP readings.
 */
data class BPTrendData(
    val averageSystolic: Int,
    val averageDiastolic: Int,
    val minSystolic: Int,
    val maxSystolic: Int,
    val minDiastolic: Int,
    val maxDiastolic: Int,
    val readingsCount: Int,
    val trend: String,  // "improving", "stable", "worsening"
    val trendDescription: String
)

/**
 * UI State for Blood Pressure History screen.
 */
data class BloodPressureHistoryUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val readings: List<BPHistoryReading> = emptyList(),
    val trendData: BPTrendData? = null,
    val error: String? = null,
    val patientName: String? = null,
    val isCaregiverView: Boolean = false
)

/**
 * ViewModel for Blood Pressure History screen.
 *
 * - Patient mode (default): reads from local Room database.
 * - Caregiver mode: when [setPatientId] is called with a non-null ID, the
 *   readings are fetched from `GET /health/patient/{patientId}/blood-pressure-readings`.
 */
class BloodPressureHistoryViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "BPHistoryViewModel"
        private const val DEFAULT_DAYS = 30
    }

    private val bloodPressureDao = AppDatabase.getDatabase(application).bloodPressureReadingDao()
    private val pairingDao = AppDatabase.getDatabase(application).pairingDao()
    private val caregiverApi = RetrofitClient.caregiverApiService
    private val appContext = application.applicationContext

    private val _uiState = MutableStateFlow(BloodPressureHistoryUiState())
    val uiState: StateFlow<BloodPressureHistoryUiState> = _uiState.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale("es", "ES"))
    private val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)

    /** Patient ID when viewing as caregiver. Null for patient self-view. */
    private var patientId: String? = null

    init {
        loadReadings()
    }

    /**
     * Set the patient whose history should be displayed. Use null (default)
     * to show the current user's own data.
     *
     * Special case: when the current user is a caregiver and [patientId]
     * is null, the ViewModel auto-resolves the first linked patient from
     * the local pairings DB and shows that patient's history. This means
     * every entry point to "Historial PA" (Calendar, dashboard chips,
     * notifications, etc.) just works for caregivers without each caller
     * having to remember to pass the patient id.
     */
    fun setPatientId(patientId: String?) {
        if (this.patientId == patientId) return
        this.patientId = patientId
        _uiState.value = _uiState.value.copy(
            isCaregiverView = patientId != null,
            isLoading = true,
            error = null,
            readings = emptyList(),
            trendData = null,
        )
        loadReadings()
    }

    /**
     * Load BP readings:
     *   - explicit patientId set            → fetch via caregiver API
     *   - local DB has an active caregiver
     *     pairing (regardless of role pref) → resolve first linked patient + API
     *   - otherwise                          → local Room DB
     *
     * We deliberately do NOT rely solely on `UserRole.getFromPreferences`
     * because users authenticated through OAuth often skip the local
     * role-selection screen — yet they still have active caregiver
     * pairings synced to the local Room DB from the backend. Checking the
     * pairings table directly is the most reliable "am I a caregiver"
     * signal we have on the device.
     */
    private fun loadReadings() {
        val pid = patientId
        if (pid != null) {
            loadFromApi(pid)
        } else {
            // Resolve in a coroutine because the pairings check is async.
            viewModelScope.launch { tryResolveCaregiverOrLoadLocal() }
        }
    }

    private suspend fun tryResolveCaregiverOrLoadLocal() {
        // 1. The local pairings table is the source of truth for "do I
        //    monitor any patients on this device?". This works even when
        //    UserRole pref is unset (OAuth users).
        val pairings = try {
            pairingDao.getCaregiverPatients().first()
        } catch (e: Exception) {
            Log.w(TAG, "Could not read caregiver pairings; falling back to local DB", e)
            emptyList()
        }
        val firstPatient = pairings.firstOrNull { !it.patientId.isNullOrBlank() }

        // 2. Either pref says caregiver, or we found a real caregiver pairing.
        val rolePrefIsCaregiver =
            UserRole.getFromPreferences(appContext) == UserRole.CAREGIVER

        Log.d(
            TAG,
            "Caregiver detection: rolePref=$rolePrefIsCaregiver " +
                    "activePairings=${pairings.size} " +
                    "firstPatientId=${firstPatient?.patientId}"
        )

        if (firstPatient?.patientId != null) {
            Log.d(
                TAG,
                "Auto-resolved patient '${firstPatient.patientName}' " +
                        "(${firstPatient.patientId}) for caregiver view"
            )
            patientId = firstPatient.patientId
            _uiState.value = _uiState.value.copy(
                isCaregiverView = true,
                patientName = firstPatient.patientName,
            )
            loadFromApi(firstPatient.patientId)
            return
        }

        if (rolePrefIsCaregiver) {
            // Caregiver per pref but no pairings synced yet.
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                isRefreshing = false,
                error = "Aún no tienes pacientes vinculados",
                isCaregiverView = true,
            )
            Log.w(TAG, "Caregiver per pref has no active pairings yet")
            return
        }

        // 3. Genuine patient self-view.
        loadFromLocalDb()
    }

    private fun loadFromLocalDb() {
        viewModelScope.launch {
            val userId = TokenManager.getUserIdFromToken()
            if (userId == null) {
                _uiState.value = BloodPressureHistoryUiState(
                    isLoading = false,
                    error = "Usuario no autenticado"
                )
                return@launch
            }

            bloodPressureDao.getReadingsForUser(userId).collect { entities ->
                Log.d(TAG, "Received ${entities.size} BP readings from database")

                val readings = entities.map { entity ->
                    val classification = BloodPressureClassification.classifyBloodPressure(
                        entity.systolic, entity.diastolic
                    )

                    BPHistoryReading(
                        id = entity.idempotencyKey,
                        systolic = entity.systolic,
                        diastolic = entity.diastolic,
                        pulse = entity.pulse,
                        timestamp = entity.createdAt,
                        formattedTime = timeFormat.format(Date(entity.createdAt)),
                        formattedDate = dateFormat.format(Date(entity.createdAt)),
                        classification = classification.stage,
                        classificationLabel = classification.label,
                        severity = classification.severity,
                        isCrisis = entity.crisisFlag
                    )
                }

                val trend = if (readings.size >= 2) calculateTrend(readings) else null

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    readings = readings,
                    trendData = trend,
                    error = null
                )

                Log.d(TAG, "Loaded ${readings.size} BP readings, trend: ${trend?.trend ?: "N/A"}")
            }
        }
    }

    private fun loadFromApi(pid: String) {
        viewModelScope.launch {
            val token = TokenManager.getToken()
            if (token.isNullOrBlank()) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = "Sesión expirada"
                )
                return@launch
            }
            try {
                val httpResponse = caregiverApi.getBpHistory(
                    authorization = "Bearer $token",
                    patientId = pid,
                    limit = 100,
                )
                if (!httpResponse.isSuccessful) {
                    val msg = when (httpResponse.code()) {
                        401 -> "Sesión expirada"
                        403 -> "No tienes permiso para ver el historial de este paciente"
                        404 -> "Paciente no encontrado"
                        else -> "Error ${httpResponse.code()} al cargar el historial"
                    }
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = msg,
                    )
                    return@launch
                }
                val response = httpResponse.body()
                if (response == null) {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = "Respuesta vacía del servidor",
                    )
                    return@launch
                }

                val readings = response.readings.mapNotNull { item ->
                    val sys = item.systolic ?: return@mapNotNull null
                    val dia = item.diastolic ?: return@mapNotNull null
                    val classification = BloodPressureClassification.classifyBloodPressure(sys, dia)
                    val ts = parseTimestamp(item.timestamp ?: "")
                    BPHistoryReading(
                        id = item.id ?: "${ts}_${sys}_${dia}",
                        systolic = sys,
                        diastolic = dia,
                        pulse = item.pulse,
                        timestamp = ts,
                        formattedTime = timeFormat.format(Date(ts)),
                        formattedDate = dateFormat.format(Date(ts)),
                        classification = item.stage ?: classification.stage,
                        classificationLabel = classification.label,
                        severity = item.severity ?: classification.severity,
                        isCrisis = item.crisisFlag,
                    )
                }

                val trend = if (readings.size >= 2) calculateTrend(readings) else null

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    readings = readings,
                    trendData = trend,
                    patientName = response.patient.name,
                    isCaregiverView = true,
                    error = null,
                )
                Log.d(TAG, "Loaded ${readings.size} caregiver BP readings for patient $pid")
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching patient BP readings", e)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = e.message ?: "No se pudo cargar el historial"
                )
            }
        }
    }

    private fun parseTimestamp(iso: String): Long {
        if (iso.isBlank()) return System.currentTimeMillis()
        return try {
            // Try ISO 8601 with millis or timezone. Strip the 'Z' / offset and
            // parse the local-time part for display purposes only.
            val trimmed = iso.substringBefore('.').substringBefore('+').trimEnd('Z')
            isoFormat.parse(trimmed)?.time ?: System.currentTimeMillis()
        } catch (e: Exception) {
            System.currentTimeMillis()
        }
    }

    /**
     * Calculate trend from BP readings.
     * Compares recent readings vs older readings to determine direction.
     */
    private fun calculateTrend(readings: List<BPHistoryReading>): BPTrendData {
        val avgSys = readings.map { it.systolic }.average().toInt()
        val avgDia = readings.map { it.diastolic }.average().toInt()
        
        // Compare last 5 readings vs previous 5 (or available)
        val recent = readings.take(5)
        val older = readings.drop(5).take(5)
        
        val trendDirection = if (older.isNotEmpty()) {
            val recentAvgSys = recent.map { it.systolic }.average()
            val olderAvgSys = older.map { it.systolic }.average()
            
            when {
                recentAvgSys < olderAvgSys - 5 -> "improving"
                recentAvgSys > olderAvgSys + 5 -> "worsening"
                else -> "stable"
            }
        } else "stable"
        
        val trendDesc = when (trendDirection) {
            "improving" -> "📉 Tu presión está mejorando"
            "worsening" -> "📈 Tu presión está aumentando - consulta a tu médico"
            else -> "➡️ Tu presión está estable"
        }
        
        return BPTrendData(
            averageSystolic = avgSys,
            averageDiastolic = avgDia,
            minSystolic = readings.minOf { it.systolic },
            maxSystolic = readings.maxOf { it.systolic },
            minDiastolic = readings.minOf { it.diastolic },
            maxDiastolic = readings.maxOf { it.diastolic },
            readingsCount = readings.size,
            trend = trendDirection,
            trendDescription = trendDesc
        )
    }

    /**
     * Refresh readings from database.
     */
    fun refresh() {
        _uiState.value = _uiState.value.copy(isRefreshing = true)
        loadReadings()
    }
}
