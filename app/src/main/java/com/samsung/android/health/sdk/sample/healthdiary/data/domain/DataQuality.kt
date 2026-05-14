package com.samsung.android.health.sdk.sample.healthdiary.data.domain

/**
 * Data quality classification for records retrieved from wearables.
 *
 * Computed at the normalization layer based on field completeness:
 *  - HIGH:   all expected fields present and within plausible ranges.
 *  - MEDIUM: core fields present but some optional fields missing.
 *  - LOW:    only minimal data present (e.g. total duration without stages).
 *
 * UI consumers should use this hint to decide which visualization is appropriate
 * (e.g. hide stage breakdown when quality == LOW).
 */
enum class DataQuality {
    LOW,
    MEDIUM,
    HIGH
}
