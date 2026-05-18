package com.samsung.android.health.sdk.sample.healthdiary.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.samsung.android.health.sdk.sample.healthdiary.api.RetrofitClient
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
    private val bpApi = RetrofitClient.bloodPressureApiService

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
     * to show the current user's own data from the local DB.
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
     * Load BP readings: from API if a patient ID is set, otherwise locally.
     */
    private fun loadReadings() {
        val pid = patientId
        if (pid != null) {
            loadFromApi(pid)
        } else {
            loadFromLocalDb()
        }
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
                val response = bpApi.getPatientBloodPressureReadings(
                    token = "Bearer $token",
                    patientId = pid,
                    days = DEFAULT_DAYS,
                    limit = 500
                )

                val readings = response.readings.map { item ->
                    val classification = BloodPressureClassification.classifyBloodPressure(
                        item.systolic, item.diastolic
                    )
                    val ts = parseTimestamp(item.timestamp)
                    BPHistoryReading(
                        id = item.id,
                        systolic = item.systolic,
                        diastolic = item.diastolic,
                        pulse = item.pulse,
                        timestamp = ts,
                        formattedTime = timeFormat.format(Date(ts)),
                        formattedDate = dateFormat.format(Date(ts)),
                        classification = classification.stage,
                        classificationLabel = classification.label,
                        severity = classification.severity,
                        isCrisis = item.crisisFlag
                    )
                }

                val trend = if (readings.size >= 2) calculateTrend(readings) else null

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    readings = readings,
                    trendData = trend,
                    patientName = response.patientName,
                    isCaregiverView = true,
                    error = null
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
