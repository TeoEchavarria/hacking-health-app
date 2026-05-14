package com.samsung.android.health.sdk.sample.healthdiary.data.domain

import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * Normalized sleep stages, all values in minutes.
 *
 * Any individual stage may be null when the provider does not report it
 * (e.g. some Garmin watches only report total sleep). Never assume 0 — null
 * communicates "not reported", which is different from "reported as zero".
 */
data class SleepStages(
    val deepMinutes: Int?,
    val lightMinutes: Int?,
    val remMinutes: Int?,
    val awakeMinutes: Int?
) {
    /** True when every stage is null — provider only reported total duration. */
    val isEmpty: Boolean
        get() = deepMinutes == null && lightMinutes == null &&
                remMinutes == null && awakeMinutes == null

    companion object {
        val EMPTY = SleepStages(null, null, null, null)
    }
}

/**
 * Normalized sleep session for a single wearable source.
 *
 * Durations are always expressed in minutes regardless of what the provider
 * reported (seconds, hours, etc. are normalized upstream). Timestamps are
 * stored as [ZonedDateTime] so timezone is preserved for the UI layer.
 */
data class SleepData(
    /** Local-date label for the session (typically the wake-up day). */
    val date: LocalDate,

    /** Total sleep duration in minutes. */
    val totalMinutes: Int,

    /** Per-stage breakdown — see [SleepStages]. */
    val stages: SleepStages,

    /** Provider-reported sleep score on a 0..100 scale. Null when unsupported. */
    val score: Int?,

    /** Sleep onset timestamp with original zone offset preserved. */
    val startTime: ZonedDateTime,

    /** Sleep wake timestamp with original zone offset preserved. */
    val endTime: ZonedDateTime,

    /** Human-friendly source name (e.g. "Oura Ring Gen3"). */
    val source: String,

    /** Stable provider identifier (e.g. "oura", "whoop", "garmin"). */
    val provider: String,

    /** True if this session was classified as a nap by the provider. */
    val isNap: Boolean,

    /** Completeness classification — see [DataQuality]. */
    val dataQuality: DataQuality
)
