package com.samsung.android.health.sdk.sample.healthdiary.api.models

import com.google.gson.annotations.SerializedName

/**
 * DTOs for the /caregiver/... endpoints (caregiver-only read API).
 *
 * Contract reference: src/domains/caregiver/routes.py in the API.
 * Authorization is enforced server-side via require_caregiver_access.
 */

// =============================================================================
// GET /caregiver/patients
// =============================================================================

data class CaregiverPatientSummary(
    @SerializedName("patient_id") val patientId: String,
    @SerializedName("name") val name: String? = null,
    @SerializedName("profile_picture") val profilePicture: String? = null,
    @SerializedName("pairing_id") val pairingId: String? = null,
    @SerializedName("activated_at") val activatedAt: Long? = null,
)

data class CaregiverPatientsListResponse(
    @SerializedName("patients") val patients: List<CaregiverPatientSummary> = emptyList(),
    @SerializedName("count") val count: Int = 0,
)

/**
 * Embedded patient projection returned by every /caregiver/patients/{id}/... endpoint.
 * Only ever exposes safe fields — no email/password/tokens.
 */
data class CaregiverPatientProjection(
    @SerializedName("patient_id") val patientId: String,
    @SerializedName("name") val name: String? = null,
    @SerializedName("profile_picture") val profilePicture: String? = null,
)

// =============================================================================
// GET /caregiver/patients/{id}/history/bp
// =============================================================================

data class CaregiverBpReading(
    @SerializedName("id") val id: String? = null,
    @SerializedName("systolic") val systolic: Int? = null,
    @SerializedName("diastolic") val diastolic: Int? = null,
    @SerializedName("pulse") val pulse: Int? = null,
    @SerializedName("timestamp") val timestamp: String? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("source") val source: String? = null,
    @SerializedName("stage") val stage: String? = null,
    @SerializedName("severity") val severity: String? = null,
    @SerializedName("crisis_flag") val crisisFlag: Boolean = false,
)

data class CaregiverBpHistoryResponse(
    @SerializedName("patient") val patient: CaregiverPatientProjection,
    @SerializedName("readings") val readings: List<CaregiverBpReading> = emptyList(),
    @SerializedName("count") val count: Int = 0,
)

// =============================================================================
// GET /caregiver/patients/{id}/history/steps
// =============================================================================

data class CaregiverStepsRecord(
    @SerializedName("date") val date: String? = null,
    @SerializedName("value") val value: Int? = null,
    @SerializedName("timestamp") val timestamp: Long? = null,
    @SerializedName("source") val source: String? = null,
)

data class CaregiverStepsHistoryResponse(
    @SerializedName("patient") val patient: CaregiverPatientProjection,
    @SerializedName("user_id") val userId: String? = null,
    @SerializedName("type") val type: String = "steps",
    @SerializedName("records") val records: List<CaregiverStepsRecord> = emptyList(),
)

// =============================================================================
// GET /caregiver/patients/{id}/history/sleep
// =============================================================================

data class CaregiverSleepRecord(
    @SerializedName("date") val date: String? = null,
    @SerializedName("value") val value: Int? = null,
    @SerializedName("total_minutes") val totalMinutes: Int? = null,
    @SerializedName("total_hours") val totalHours: Double? = null,
    @SerializedName("timestamp") val timestamp: Long? = null,
    @SerializedName("source") val source: String? = null,
)

data class CaregiverSleepHistoryResponse(
    @SerializedName("patient") val patient: CaregiverPatientProjection,
    @SerializedName("user_id") val userId: String? = null,
    @SerializedName("type") val type: String = "sleep",
    @SerializedName("records") val records: List<CaregiverSleepRecord> = emptyList(),
)

// =============================================================================
// GET /caregiver/patients/{id}/history/summary  (30-day rolling aggregates)
// =============================================================================

data class CaregiverWindow(
    @SerializedName("from") val from: String? = null,
    @SerializedName("to") val to: String? = null,
    @SerializedName("days") val days: Int = 30,
)

data class CaregiverBpAggregate(
    @SerializedName("avg_systolic") val avgSystolic: Double? = null,
    @SerializedName("avg_diastolic") val avgDiastolic: Double? = null,
    @SerializedName("readings_count") val readingsCount: Int = 0,
)

data class CaregiverStepsAggregate(
    @SerializedName("total") val total: Int = 0,
    @SerializedName("daily_average") val dailyAverage: Double = 0.0,
    @SerializedName("days_with_data") val daysWithData: Int = 0,
)

data class CaregiverSleepAggregate(
    @SerializedName("avg_minutes") val avgMinutes: Double? = null,
    @SerializedName("avg_hours") val avgHours: Double? = null,
    @SerializedName("days_with_data") val daysWithData: Int = 0,
)

data class CaregiverSummaryResponse(
    @SerializedName("patient") val patient: CaregiverPatientProjection,
    @SerializedName("user_id") val userId: String? = null,
    @SerializedName("window") val window: CaregiverWindow = CaregiverWindow(),
    @SerializedName("blood_pressure") val bloodPressure: CaregiverBpAggregate = CaregiverBpAggregate(),
    @SerializedName("steps") val steps: CaregiverStepsAggregate = CaregiverStepsAggregate(),
    @SerializedName("sleep") val sleep: CaregiverSleepAggregate = CaregiverSleepAggregate(),
)
