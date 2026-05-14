package com.samsung.android.health.sdk.sample.healthdiary.util

import com.samsung.android.health.sdk.sample.healthdiary.api.models.OwSleepStages
import com.samsung.android.health.sdk.sample.healthdiary.api.models.OwSource
import com.samsung.android.health.sdk.sample.healthdiary.api.models.SleepSessionResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.TimeSeriesSample
import com.samsung.android.health.sdk.sample.healthdiary.data.domain.DataQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * Unit tests for the cross-device normalization layer.
 *
 * Each test pretends to be a different real-world wearable response so we can
 * pin down behavior for providers with quirky payloads (Garmin / Oura / Whoop).
 */
class DataNormalizerTest {

    private val zone = ZoneId.of("America/Bogota")

    // -------- STEPS --------

    @Test
    fun `normalizeSteps with full source and goal returns HIGH quality`() {
        val sample = TimeSeriesSample(
            timestamp = "2026-03-14T00:00:00-05:00",
            zoneOffset = "-05:00",
            type = "steps",
            value = 8421.0,
            unit = "count",
            goal = 10000,
            source = OwSource(provider = "garmin", deviceModel = "Forerunner 265")
        )

        val result = DataNormalizer.normalizeSteps(sample, zone)

        assertNotNull(result)
        assertEquals(8421, result!!.steps)
        assertEquals(10000, result.goal)
        assertEquals("garmin", result.provider)
        assertEquals("Forerunner 265", result.source)
        assertEquals(DataQuality.HIGH, result.dataQuality)
    }

    @Test
    fun `normalizeSteps with no goal returns MEDIUM quality and null goal`() {
        val sample = TimeSeriesSample(
            timestamp = "2026-03-14T00:00:00-05:00",
            value = 5000.0,
            source = OwSource(provider = "whoop")
        )

        val result = DataNormalizer.normalizeSteps(sample, zone)

        assertNotNull(result)
        assertNull("Goal must remain null when provider omits it", result!!.goal)
        assertEquals(DataQuality.MEDIUM, result.dataQuality)
    }

    @Test
    fun `normalizeSteps with missing value returns null instead of zero`() {
        val sample = TimeSeriesSample(timestamp = "2026-03-14T00:00:00Z", value = null)

        val result = DataNormalizer.normalizeSteps(sample, zone)

        assertNull("Never fall back to 0 for missing data", result)
    }

    @Test
    fun `normalizeSteps with fractional value rounds to nearest integer`() {
        val sample = TimeSeriesSample(
            timestamp = "2026-03-14T00:00:00Z",
            value = 1234.6
        )
        val result = DataNormalizer.normalizeSteps(sample, zone)
        assertEquals(1235, result!!.steps)
    }

    // -------- SLEEP STAGES --------

    @Test
    fun `normalizeSleep converts seconds to minutes`() {
        val session = SleepSessionResponse(
            startTime = "2026-03-14T23:00:00-05:00",
            endTime = "2026-03-15T07:00:00-05:00",
            durationSeconds = 28800,  // 8h in seconds
            stages = OwSleepStages(
                deepSeconds = 7200,   // 120m
                lightSeconds = 18000, // 300m
                remSeconds = 4500,    // 75m
                awakeSeconds = 900    // 15m
            ),
            source = OwSource(provider = "garmin", deviceModel = "Venu 3"),
            isNap = false
        )

        val result = DataNormalizer.normalizeSleep(session, zone)

        assertNotNull(result)
        assertEquals(480, result!!.totalMinutes)
        assertEquals(120, result.stages.deepMinutes)
        assertEquals(300, result.stages.lightMinutes)
        assertEquals(75, result.stages.remMinutes)
        assertEquals(15, result.stages.awakeMinutes)
        assertFalse(result.isNap)
    }

    @Test
    fun `normalizeSleep folds core-stage into light-stage`() {
        // Oura reports "core" instead of "light"
        val stages = OwSleepStages(
            deepSeconds = 3600,
            coreSeconds = 12000,     // ← should be merged into lightMinutes
            remSeconds = 1800,
            awakeSeconds = 600
        )

        val normalized = DataNormalizer.normalizeStages(stages)

        assertEquals(60, normalized.deepMinutes)
        assertEquals(200, normalized.lightMinutes) // 12000s = 200m
        assertEquals(30, normalized.remMinutes)
        assertEquals(10, normalized.awakeMinutes)
    }

    @Test
    fun `normalizeSleep with no stages returns empty stages and LOW quality`() {
        // Some providers (Whoop free tier) only report total duration.
        val session = SleepSessionResponse(
            startTime = "2026-03-14T23:00:00-05:00",
            endTime = "2026-03-15T06:30:00-05:00",
            durationSeconds = 27000,
            stages = null,
            source = OwSource(provider = "whoop")
        )

        val result = DataNormalizer.normalizeSleep(session, zone)

        assertNotNull(result)
        assertTrue("Stages must be empty when provider omits them", result!!.stages.isEmpty)
        assertNull(result.stages.deepMinutes)
        assertEquals(DataQuality.LOW, result.dataQuality)
    }

    @Test
    fun `normalizeSleep prefers duration_minutes when reported`() {
        val session = SleepSessionResponse(
            startTime = "2026-03-14T23:00:00-05:00",
            endTime = "2026-03-15T07:00:00-05:00",
            durationMinutes = 455,    // explicit minutes wins over seconds derivation
            durationSeconds = 28800,
            source = OwSource(provider = "samsung")
        )

        val result = DataNormalizer.normalizeSleep(session, zone)

        assertEquals(455, result!!.totalMinutes)
    }

    @Test
    fun `normalizeSleep score falls back to sleep_score when score absent`() {
        val session = SleepSessionResponse(
            startTime = "2026-03-14T23:00:00-05:00",
            endTime = "2026-03-15T07:00:00-05:00",
            score = null,
            sleepScore = 82,
            stages = OwSleepStages(deepSeconds = 3600),
            source = OwSource(provider = "oura")
        )

        val result = DataNormalizer.normalizeSleep(session, zone)

        assertEquals(82, result!!.score)
    }

    @Test
    fun `normalizeSleep preserves timezone offset`() {
        val session = SleepSessionResponse(
            startTime = "2026-03-14T22:00:00-05:00",
            endTime = "2026-03-15T06:00:00-05:00",
            source = OwSource(provider = "garmin")
        )

        val result = DataNormalizer.normalizeSleep(session, zone)

        assertEquals(zone, result!!.startTime.zone)
        // Wake hour in Bogota local time should be 06:00
        assertEquals(6, result.endTime.hour)
    }

    @Test
    fun `normalizeSleep with unparseable timestamps returns null`() {
        val session = SleepSessionResponse(
            startTime = "not-a-date",
            endTime = "also-not-a-date",
            source = OwSource(provider = "garmin")
        )

        val result = DataNormalizer.normalizeSleep(session, zone)

        assertNull(result)
    }

    // -------- DATA QUALITY MATRIX --------

    @Test
    fun `data quality is HIGH only when source stages and score all present`() {
        val full = SleepSessionResponse(
            startTime = "2026-03-14T23:00:00Z",
            endTime = "2026-03-15T07:00:00Z",
            score = 85,
            stages = OwSleepStages(deepSeconds = 60),
            source = OwSource(provider = "oura")
        )
        assertEquals(DataQuality.HIGH, DataNormalizer.normalizeSleep(full, zone)!!.dataQuality)

        val noScore = full.copy(score = null, sleepScore = null)
        assertEquals(DataQuality.MEDIUM, DataNormalizer.normalizeSleep(noScore, zone)!!.dataQuality)

        val noStages = full.copy(stages = null)
        assertEquals(DataQuality.LOW, DataNormalizer.normalizeSleep(noStages, zone)!!.dataQuality)
    }
}
