package com.samsung.android.health.sdk.sample.healthdiary.api.models

import com.google.gson.annotations.SerializedName

/**
 * Type of biometric event.
 */
enum class BiometricEventType {
    @SerializedName("voice_measurement")
    VOICE_MEASUREMENT,
    
    @SerializedName("heart_rate_alert")
    HEART_RATE_ALERT,
    
    @SerializedName("steps_summary")
    STEPS_SUMMARY,
    
    @SerializedName("sleep_summary")
    SLEEP_SUMMARY,
    
    @SerializedName("watch_measurement")
    WATCH_MEASUREMENT,
    
    @SerializedName("manual_alert")
    MANUAL_ALERT,

    @SerializedName("medication_taken")
    MEDICATION_TAKEN,

    @SerializedName("medication_missed")
    MEDICATION_MISSED
}

/**
 * Severity level for biometric events.
 */
enum class EventSeverity {
    @SerializedName("info")
    INFO,
    
    @SerializedName("warning")
    WARNING,
    
    @SerializedName("critical")
    CRITICAL
}

/**
 * Single biometric event from the API.
 */
data class BiometricEventResponse(
    @SerializedName("id")
    val id: String,
    
    @SerializedName("patient_id")
    val patientId: String,
    
    @SerializedName("caregiver_id")
    val caregiverId: String?,
    
    @SerializedName("type")
    val type: BiometricEventType?,
    
    @SerializedName("severity")
    val severity: EventSeverity?,
    
    @SerializedName("payload")
    val payload: Map<String, Any>?,
    
    @SerializedName("message")
    val message: String?,
    
    @SerializedName("read_by_patient")
    val readByPatient: Boolean,
    
    @SerializedName("read_by_caregiver")
    val readByCaregiver: Boolean,
    
    @SerializedName("recorded_at")
    val recordedAt: Long,
    
    @SerializedName("created_at")
    val createdAt: Long,
    
    @SerializedName("patient_name")
    val patientName: String?,
    
    @SerializedName("patient_profile_picture")
    val patientProfilePicture: String?
)

/**
 * Paginated list of biometric events.
 */
data class BiometricEventsResponse(
    @SerializedName("events")
    val events: List<BiometricEventResponse>,
    
    @SerializedName("total")
    val total: Int,
    
    @SerializedName("page")
    val page: Int,
    
    @SerializedName("limit")
    val limit: Int,
    
    @SerializedName("has_more")
    val hasMore: Boolean
)

/**
 * Unread events count response.
 */
data class BiometricEventsUnreadCountResponse(
    @SerializedName("count")
    val count: Int
)

/**
 * Request body for POST /events/manual-alert (the patient "Urgencia" button).
 */
data class ManualAlertRequest(
    @SerializedName("message") val message: String? = null,
    @SerializedName("severity") val severity: String = "critical"
)

/**
 * Response for POST /events/manual-alert.
 */
data class ManualAlertResponse(
    @SerializedName("success") val success: Boolean = true,
    @SerializedName("event_id") val eventId: String? = null
)

/**
 * Domain model for biometric event used in UI.
 */
data class BiometricEvent(
    val id: String,
    val patientId: String,
    val caregiverId: String?,
    val type: BiometricEventType,
    val severity: EventSeverity,
    val message: String,
    val payload: Map<String, Any>?,
    val recordedAt: Long,
    val isRead: Boolean,
    val patientName: String?,
    val patientProfilePicture: String?
) {
    companion object {
        /**
         * Convert API response to domain model based on viewer's perspective.
         * 
         * @param response API response
         * @param viewerIsCaregiver Whether the current user is viewing as caregiver
         */
        fun fromResponse(response: BiometricEventResponse, viewerIsCaregiver: Boolean): BiometricEvent {
            return BiometricEvent(
                id = response.id,
                patientId = response.patientId,
                caregiverId = response.caregiverId,
                type = response.type ?: BiometricEventType.MANUAL_ALERT,
                severity = response.severity ?: EventSeverity.INFO,
                message = response.message ?: "",
                payload = response.payload,
                recordedAt = response.recordedAt,
                isRead = if (viewerIsCaregiver) response.readByCaregiver else response.readByPatient,
                patientName = response.patientName,
                patientProfilePicture = response.patientProfilePicture
            )
        }
    }
}
