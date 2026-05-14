package com.samsung.android.health.sdk.sample.healthdiary.data.domain

import java.time.LocalDate

/**
 * Normalized daily steps record for a single wearable source.
 *
 * Cross-device normalized — units are always step counts. Goal and source
 * information come from the provider when available; never fall back to 0
 * for missing values, use null instead.
 */
data class StepsData(
    /** Date this aggregate represents in the user's local timezone. */
    val date: LocalDate,

    /** Total step count for the day. Non-null because steps without a count is meaningless. */
    val steps: Int,

    /** Daily goal as reported by the wearable, if provided. Null when the provider does not expose a goal. */
    val goal: Int?,

    /** Human-friendly source name (e.g. "Garmin Forerunner 265", "Apple Watch Series 9"). */
    val source: String,

    /** Stable provider identifier (e.g. "garmin", "apple_health", "samsung"). */
    val provider: String,

    /** Completeness classification — see [DataQuality]. */
    val dataQuality: DataQuality
)
