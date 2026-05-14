package com.samsung.android.health.sdk.sample.healthdiary.api.models

import com.google.gson.annotations.SerializedName

// =====================================================================
// OpenWearables unified-API response models.
//
// Mirror the schema served by https://hh-openwearables.fly.dev
//   - GET /api/v1/users/{user_id}/timeseries  (steps & other series)
//   - GET /api/v1/users/{user_id}/events/sleep (sleep sessions)
//
// All fields whose presence is provider-dependent are nullable on purpose.
// The repositories convert these into rich domain models — see DataNormalizer.
// =====================================================================

/** Generic paginated wrapper used by every list endpoint. */
data class PaginatedResponse<T>(
    @SerializedName("data") val data: List<T> = emptyList(),
    @SerializedName("cursor") val cursor: String? = null,
    @SerializedName("has_more") val hasMore: Boolean = false
)

/** Source / device metadata attached to every sample. */
data class OwSource(
    @SerializedName("provider") val provider: String? = null,
    @SerializedName("device_model") val deviceModel: String? = null,
    @SerializedName("device_manufacturer") val deviceManufacturer: String? = null,
    @SerializedName("app_id") val appId: String? = null
)

// ---------- Time-series (steps) ----------

/**
 * Single time-series sample.
 *
 * For daily-resolution steps queries `value` is the day total and `timestamp`
 * is the start-of-day in the user's local timezone (the offset is communicated
 * via `zoneOffset`).
 */
data class TimeSeriesSample(
    @SerializedName("timestamp") val timestamp: String,
    @SerializedName("zone_offset") val zoneOffset: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("value") val value: Double? = null,
    @SerializedName("unit") val unit: String? = null,
    @SerializedName("goal") val goal: Int? = null,
    @SerializedName("source") val source: OwSource? = null
)

// ---------- Sleep sessions ----------

data class OwSleepStages(
    @SerializedName("deep_seconds") val deepSeconds: Long? = null,
    @SerializedName("light_seconds") val lightSeconds: Long? = null,
    @SerializedName("rem_seconds") val remSeconds: Long? = null,
    @SerializedName("awake_seconds") val awakeSeconds: Long? = null,
    // Some providers (e.g. Oura) use "core" instead of "light"
    @SerializedName("core_seconds") val coreSeconds: Long? = null
)

data class OwSleepStageInterval(
    @SerializedName("stage") val stage: String? = null,
    @SerializedName("start_time") val startTime: String? = null,
    @SerializedName("end_time") val endTime: String? = null
)

data class SleepSessionResponse(
    @SerializedName("id") val id: String? = null,
    @SerializedName("start_time") val startTime: String,
    @SerializedName("end_time") val endTime: String,
    @SerializedName("zone_offset") val zoneOffset: String? = null,
    @SerializedName("source") val source: OwSource? = null,
    @SerializedName("duration_seconds") val durationSeconds: Long? = null,
    /** Some providers send minutes directly. */
    @SerializedName("duration_minutes") val durationMinutes: Long? = null,
    @SerializedName("efficiency_percent") val efficiencyPercent: Double? = null,
    @SerializedName("score") val score: Int? = null,
    @SerializedName("sleep_score") val sleepScore: Int? = null,
    @SerializedName("stages") val stages: OwSleepStages? = null,
    @SerializedName("sleep_stage_intervals") val stageIntervals: List<OwSleepStageInterval>? = null,
    @SerializedName("is_nap") val isNap: Boolean? = null
)
