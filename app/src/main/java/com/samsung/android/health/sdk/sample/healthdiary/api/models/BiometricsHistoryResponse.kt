package com.samsung.android.health.sdk.sample.healthdiary.api.models

import com.google.gson.annotations.SerializedName

/**
 * Latest biometric values from the history.
 */
data class LatestBiometrics(
    val heartRate: Int? = null,
    val heartRateMin: Int? = null,
    val heartRateMax: Int? = null,
    val steps: Int? = null,
    val sleepMinutes: Int? = null,
    val sleepFormatted: String? = null
)

/**
 * Single biometric history entry.
 */
data class BiometricHistoryItem(
    val id: String,
    val type: String,  // "heart_rate", "steps", "sleep"
    val value: Int? = null,
    val date: String? = null,
    val timestamp: String? = null,
    val source: String = "unknown"
)

/**
 * Response for biometrics history endpoint.
 * GET /health/biometrics/{userId}
 * 
 * Used by caregivers to view full biometric history of their patients.
 */
data class BiometricsHistoryResponse(
    @SerializedName("isEmpty") val isEmpty: Boolean = true,
    val latest: LatestBiometrics? = null,
    val history: List<BiometricHistoryItem> = emptyList(),
    val count: Int = 0
) {
    /**
     * Check if has any heart rate data.
     */
    fun hasHeartRate(): Boolean = latest?.heartRate != null
    
    /**
     * Check if has any steps data.
     */
    fun hasSteps(): Boolean = latest?.steps != null
    
    /**
     * Check if has any sleep data.
     */
    fun hasSleep(): Boolean = latest?.sleepMinutes != null
    
    /**
     * Get formatted heart rate string.
     */
    fun getHeartRateDisplay(): String {
        return if (hasHeartRate()) {
            "${latest?.heartRate} BPM"
        } else {
            "Sin datos"
        }
    }
    
    /**
     * Get formatted steps string.
     */
    fun getStepsDisplay(): String {
        return if (hasSteps()) {
            "${latest?.steps} pasos"
        } else {
            "Sin datos"
        }
    }
    
    /**
     * Get formatted sleep string.
     */
    fun getSleepDisplay(): String {
        return if (hasSleep()) {
            latest?.sleepFormatted ?: "${latest?.sleepMinutes} min"
        } else {
            "Sin datos"
        }
    }
    
    /**
     * Get heart rate history items.
     */
    fun getHeartRateHistory(): List<BiometricHistoryItem> {
        return history.filter { it.type == "heart_rate" }
    }
    
    /**
     * Get steps history items.
     */
    fun getStepsHistory(): List<BiometricHistoryItem> {
        return history.filter { it.type == "steps" }
    }
    
    /**
     * Get sleep history items.
     */
    fun getSleepHistory(): List<BiometricHistoryItem> {
        return history.filter { it.type == "sleep" }
    }
}
