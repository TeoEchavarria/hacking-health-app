package com.samsung.android.health.sdk.sample.healthdiary.data.room.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Entity for storing daily step counts received from the watch.
 * This is the PRIMARY source of truth for steps (direct from watch).
 *
 * `source` / `provider` distinguish records that originated from a wearable
 * (via OpenWearables unified API) from records that came directly from the
 * paired smartwatch. Defaults preserve backward compatibility with v15 rows.
 */
@Entity(tableName = "watch_steps")
data class WatchStepsEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    /** ISO date format: "2026-03-14" */
    val date: String,

    /** Total step count for the day */
    val steps: Int,

    /** Daily goal as reported by the wearable, if any. */
    val goal: Int? = null,

    /** Human-friendly source name (e.g. "Garmin Forerunner 265", "watch"). */
    val source: String = "watch",

    /** Stable provider identifier (e.g. "garmin", "apple_health", "watch"). */
    val provider: String = "watch",

    /** Data quality marker (LOW / MEDIUM / HIGH). */
    val dataQuality: String = "HIGH",

    /** Timestamp when this record was last updated */
    val updatedAt: Long = System.currentTimeMillis(),

    /** Timestamp when this was synced to backend */
    val syncedAt: Long? = null
)

/**
 * Entity for storing heart rate samples received from the watch.
 */
@Entity(tableName = "watch_heart_rate")
data class WatchHeartRateEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    
    /** Heart rate in beats per minute */
    val bpm: Int,
    
    /** Measurement timestamp from watch */
    val measurementTimestamp: Long,
    
    /** Accuracy level: UNKNOWN, LOW, MEDIUM, HIGH */
    val accuracy: String = "UNKNOWN",
    
    /** Timestamp when this record was received */
    val receivedAt: Long = System.currentTimeMillis(),
    
    /** Timestamp when this was synced to backend */
    val syncedAt: Long? = null
)

/**
 * Entity for storing sleep data received from the watch or from a connected
 * wearable via the OpenWearables unified API.
 *
 * All stage / duration values are stored in MINUTES (normalized upstream).
 * Null on any stage means "not reported by provider" — never assume 0.
 * Timestamps are stored as ISO-8601 strings with offset to preserve timezone.
 */
@Entity(tableName = "watch_sleep")
data class WatchSleepEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    /** ISO date format: "2026-03-14" */
    val date: String,

    /** Total sleep duration in minutes */
    val sleepMinutes: Int,

    /** Deep-sleep minutes, when reported. */
    val deepMinutes: Int? = null,

    /** Light-sleep minutes, when reported. */
    val lightMinutes: Int? = null,

    /** REM minutes, when reported. */
    val remMinutes: Int? = null,

    /** Awake minutes during the session, when reported. */
    val awakeMinutes: Int? = null,

    /** Provider-reported sleep score (0..100), when available. */
    val score: Int? = null,

    /** Sleep onset timestamp as ISO-8601 with offset (e.g. "2026-03-14T23:10:00-05:00"). */
    val startTime: String? = null,

    /** Wake timestamp as ISO-8601 with offset. */
    val endTime: String? = null,

    /** True if this session is classified as a nap. */
    val isNap: Boolean = false,

    /** Human-friendly source name. */
    val source: String = "watch",

    /** Stable provider identifier. */
    val provider: String = "watch",

    /** Data quality marker (LOW / MEDIUM / HIGH). */
    val dataQuality: String = "HIGH",

    /** Timestamp when this record was last updated */
    val updatedAt: Long = System.currentTimeMillis(),

    /** Timestamp when this was synced to backend */
    val syncedAt: Long? = null
)

/**
 * Entity for storing daily health summaries received from watch.
 * Contains aggregated data for a full day.
 */
@Entity(tableName = "watch_daily_summary")
data class WatchDailySummaryEntity(
    @PrimaryKey
    val date: String, // ISO date format: "2026-03-14"
    
    val steps: Int,
    val sleepMinutes: Int?,
    val avgHeartRate: Int?,
    val minHeartRate: Int?,
    val maxHeartRate: Int?,
    val heartRateSampleCount: Int,
    
    /** JSON array of HeartRateSample for detailed data */
    val heartRateSamplesJson: String?,
    
    /** Timestamp from watch when summary was created */
    val syncTimestamp: Long,
    
    /** Timestamp when this record was received on phone */
    val receivedAt: Long = System.currentTimeMillis(),
    
    /** Timestamp when this was synced to backend */
    val syncedToBackendAt: Long? = null
)
