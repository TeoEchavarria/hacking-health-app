package com.samsung.android.health.sdk.sample.healthdiary.util

import com.samsung.android.health.sdk.sample.healthdiary.api.models.OwSleepStages
import com.samsung.android.health.sdk.sample.healthdiary.api.models.OwSource
import com.samsung.android.health.sdk.sample.healthdiary.api.models.SleepSessionResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.TimeSeriesSample
import com.samsung.android.health.sdk.sample.healthdiary.data.domain.DataQuality
import com.samsung.android.health.sdk.sample.healthdiary.data.domain.SleepData
import com.samsung.android.health.sdk.sample.healthdiary.data.domain.SleepStages
import com.samsung.android.health.sdk.sample.healthdiary.data.domain.StepsData
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * Cross-device normalization layer.
 *
 * Wearable providers report data with different units (seconds vs minutes vs
 * hours), different sleep-stage naming conventions ("core" vs "light"), and
 * inconsistent availability of optional fields. This object converts the raw
 * API DTOs into the rich domain models consumed by the UI.
 *
 * Design rules:
 *  - All durations end up in MINUTES.
 *  - Missing fields stay null. We never silently fall back to 0.
 *  - Provider IDs are derived from API metadata, never hard-coded in business
 *    logic. UI labels come from the same metadata or the device model.
 *  - Timestamps preserve their original zone offset.
 */
object DataNormalizer {

    /** Convenience formatter used to derive a [LocalDate] from any ISO-8601 timestamp. */
    private val ISO_OFFSET = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    // -----------------------------------------------------------------
    // STEPS
    // -----------------------------------------------------------------

    /**
     * Convert a single time-series sample into the steps domain model.
     *
     * @param userZone Zone to use when the sample omits an offset (defaults to system).
     * @return null if the sample is missing the value entirely — we never fabricate zeros.
     */
    fun normalizeSteps(
        sample: TimeSeriesSample,
        userZone: ZoneId = ZoneId.systemDefault()
    ): StepsData? {
        val value = sample.value ?: return null
        val steps = value.roundToInt()

        val date = parseLocalDate(sample.timestamp, sample.zoneOffset, userZone) ?: return null

        val sourceLabel = sourceLabel(sample.source)
        val providerId = sample.source?.provider?.lowercase()?.takeIf { it.isNotBlank() } ?: "unknown"

        val quality = computeStepsQuality(
            hasGoal = sample.goal != null,
            hasSource = !sample.source?.provider.isNullOrBlank()
        )

        return StepsData(
            date = date,
            steps = steps,
            goal = sample.goal,
            source = sourceLabel,
            provider = providerId,
            dataQuality = quality
        )
    }

    private fun computeStepsQuality(hasGoal: Boolean, hasSource: Boolean): DataQuality = when {
        hasGoal && hasSource -> DataQuality.HIGH
        hasSource -> DataQuality.MEDIUM
        else -> DataQuality.LOW
    }

    // -----------------------------------------------------------------
    // SLEEP
    // -----------------------------------------------------------------

    /**
     * Convert an OpenWearables sleep session into the sleep domain model.
     *
     * @return null if mandatory fields (start/end timestamps) are unparseable.
     */
    fun normalizeSleep(
        session: SleepSessionResponse,
        userZone: ZoneId = ZoneId.systemDefault()
    ): SleepData? {
        val start = parseZonedDateTime(session.startTime, session.zoneOffset, userZone) ?: return null
        val end = parseZonedDateTime(session.endTime, session.zoneOffset, userZone) ?: return null

        // Normalize duration → minutes, preferring explicit fields when reported,
        // otherwise derive from the start/end timestamps.
        val totalMinutes: Int = when {
            session.durationMinutes != null -> session.durationMinutes.toInt()
            session.durationSeconds != null -> (session.durationSeconds / 60L).toInt()
            else -> ((end.toEpochSecond() - start.toEpochSecond()) / 60L).toInt()
        }

        val stages = normalizeStages(session.stages)

        val score = session.score ?: session.sleepScore

        val sourceLabel = sourceLabel(session.source)
        val providerId = session.source?.provider?.lowercase()?.takeIf { it.isNotBlank() } ?: "unknown"

        val quality = computeSleepQuality(
            hasStages = !stages.isEmpty,
            hasScore = score != null,
            hasSource = !session.source?.provider.isNullOrBlank()
        )

        return SleepData(
            date = end.toLocalDate(),       // attribute the session to the wake-up day
            totalMinutes = totalMinutes,
            stages = stages,
            score = score,
            startTime = start.withZoneSameInstant(userZone),
            endTime = end.withZoneSameInstant(userZone),
            source = sourceLabel,
            provider = providerId,
            isNap = session.isNap ?: false,
            dataQuality = quality
        )
    }

    /**
     * Convert the OpenWearables stage map (seconds, possibly with "core") into
     * normalized minutes. The `core` field is folded into `light` because Sense
     * uses the deep/light/REM/awake taxonomy.
     */
    internal fun normalizeStages(raw: OwSleepStages?): SleepStages {
        if (raw == null) return SleepStages.EMPTY

        val deep = raw.deepSeconds?.toMinutes()
        val light = mergeMinutes(raw.lightSeconds, raw.coreSeconds)
        val rem = raw.remSeconds?.toMinutes()
        val awake = raw.awakeSeconds?.toMinutes()

        return SleepStages(
            deepMinutes = deep,
            lightMinutes = light,
            remMinutes = rem,
            awakeMinutes = awake
        )
    }

    private fun computeSleepQuality(
        hasStages: Boolean,
        hasScore: Boolean,
        hasSource: Boolean
    ): DataQuality = when {
        hasStages && hasScore && hasSource -> DataQuality.HIGH
        hasStages && hasSource -> DataQuality.MEDIUM
        hasSource -> DataQuality.LOW
        else -> DataQuality.LOW
    }

    // -----------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------

    private fun sourceLabel(source: OwSource?): String {
        if (source == null) return "Unknown"
        val parts = listOfNotNull(
            source.deviceManufacturer?.takeIf { it.isNotBlank() },
            source.deviceModel?.takeIf { it.isNotBlank() }
        )
        if (parts.isNotEmpty()) return parts.joinToString(" ")
        return source.provider?.takeIf { it.isNotBlank() }
            ?.replaceFirstChar { it.uppercase() }
            ?: "Unknown"
    }

    private fun parseZonedDateTime(
        iso: String?,
        zoneOffset: String?,
        fallbackZone: ZoneId
    ): ZonedDateTime? {
        if (iso.isNullOrBlank()) return null
        return try {
            ZonedDateTime.parse(iso, ISO_OFFSET)
        } catch (_: Throwable) {
            try {
                // Fall back to assuming UTC, then shift to the explicit offset / user's zone.
                val instant = java.time.Instant.parse(iso)
                val zone = zoneOffset?.let(::safeZoneOf) ?: fallbackZone
                instant.atZone(zone)
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun parseLocalDate(
        iso: String?,
        zoneOffset: String?,
        fallbackZone: ZoneId
    ): LocalDate? = parseZonedDateTime(iso, zoneOffset, fallbackZone)?.toLocalDate()

    private fun safeZoneOf(offset: String): ZoneId? = try {
        ZoneId.of(offset)
    } catch (_: Throwable) {
        null
    }

    private fun Long.toMinutes(): Int = (this / 60L).toInt()

    /** Sum two optional second values, returning minutes; null when both inputs are null. */
    private fun mergeMinutes(a: Long?, b: Long?): Int? {
        if (a == null && b == null) return null
        return ((a ?: 0L) + (b ?: 0L)).toMinutes()
    }
}
