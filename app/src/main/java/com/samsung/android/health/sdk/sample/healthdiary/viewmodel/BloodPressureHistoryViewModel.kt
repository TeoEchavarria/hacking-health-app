package com.samsung.android.health.sdk.sample.healthdiary.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
    val error: String? = null
)

/**
 * ViewModel for Blood Pressure History screen.
 * 
 * Displays all BP readings from local database with:
 * - Classification (normal, elevated, hypertension stages)
 * - Trend analysis (improving, stable, worsening)
 * - Statistics (average, min, max)
 */
class BloodPressureHistoryViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "BPHistoryViewModel"
    }

    private val bloodPressureDao = AppDatabase.getDatabase(application).bloodPressureReadingDao()
    
    private val _uiState = MutableStateFlow(BloodPressureHistoryUiState())
    val uiState: StateFlow<BloodPressureHistoryUiState> = _uiState.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale("es", "ES"))

    init {
        loadReadings()
    }

    /**
     * Load BP readings from local database.
     */
    private fun loadReadings() {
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

                val trend = if (readings.size >= 2) {
                    calculateTrend(readings)
                } else null

                _uiState.value = BloodPressureHistoryUiState(
                    isLoading = false,
                    isRefreshing = false,
                    readings = readings,
                    trendData = trend
                )
                
                Log.d(TAG, "Loaded ${readings.size} BP readings, trend: ${trend?.trend ?: "N/A"}")
            }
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
