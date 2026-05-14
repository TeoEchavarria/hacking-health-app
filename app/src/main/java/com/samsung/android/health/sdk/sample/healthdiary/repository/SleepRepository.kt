package com.samsung.android.health.sdk.sample.healthdiary.repository

import android.util.Log
import com.samsung.android.health.sdk.sample.healthdiary.api.OpenWearablesApiService
import com.samsung.android.health.sdk.sample.healthdiary.api.models.PaginatedResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.SleepSessionResponse
import com.samsung.android.health.sdk.sample.healthdiary.data.domain.DataQuality
import com.samsung.android.health.sdk.sample.healthdiary.data.domain.SleepData
import com.samsung.android.health.sdk.sample.healthdiary.data.domain.SleepStages
import com.samsung.android.health.sdk.sample.healthdiary.data.room.dao.WatchHealthDao
import com.samsung.android.health.sdk.sample.healthdiary.data.room.entity.WatchSleepEntity
import com.samsung.android.health.sdk.sample.healthdiary.util.DataNormalizer
import com.samsung.android.health.sdk.sample.healthdiary.utils.TokenManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sleep data is fetched as discrete sessions (one row per nap / main night).
 * The repository does **not** silently merge naps + main sleep — that decision
 * lives in the UI/aggregation layer. Multiple sessions per day are returned
 * separately, ordered chronologically.
 */
interface SleepRepositoryContract {
    suspend fun refreshRange(startDate: LocalDate, endDate: LocalDate): OpenWearablesResult<List<SleepData>>
    fun observeRange(startDate: LocalDate, endDate: LocalDate, provider: String? = null): Flow<List<SleepData>>
    suspend fun getCached(date: LocalDate, provider: String? = null): List<SleepData>
}

@Singleton
class SleepRepository @Inject constructor(
    private val api: OpenWearablesApiService,
    private val watchHealthDao: WatchHealthDao
) : SleepRepositoryContract {

    companion object {
        private const val TAG = "SleepRepository"
        private const val STALE_THRESHOLD_MS = 48L * 60 * 60 * 1000  // 48h
        private const val CACHE_RETENTION_DAYS = 30
        private const val PAGE_LIMIT = 100
        private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
        private val ISO_OFFSET: DateTimeFormatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME
    }

    override suspend fun refreshRange(
        startDate: LocalDate,
        endDate: LocalDate
    ): OpenWearablesResult<List<SleepData>> = withContext(Dispatchers.IO) {
        val userId = TokenManager.getOpenWearablesUserId()
        val token = TokenManager.getOpenWearablesAccessToken()
        if (userId.isNullOrBlank() || token.isNullOrBlank()) {
            return@withContext OpenWearablesResult.Failure(
                error = OpenWearablesError.NoWearableConnected,
                cached = loadCached(startDate, endDate)
            )
        }

        val collected = mutableListOf<SleepSessionResponse>()
        var cursor: String? = null

        try {
            do {
                val response = api.getSleepSessions(
                    authorization = "Bearer $token",
                    userId = userId,
                    startDate = startDate.format(DATE_FORMAT),
                    endDate = endDate.format(DATE_FORMAT),
                    cursor = cursor,
                    limit = PAGE_LIMIT
                )

                if (!response.isSuccessful) {
                    return@withContext handleHttpFailure(response.code(), startDate, endDate)
                }

                val page: PaginatedResponse<SleepSessionResponse> = response.body() ?: PaginatedResponse()
                collected.addAll(page.data)
                cursor = if (page.hasMore) page.cursor else null
            } while (cursor != null)
        } catch (io: IOException) {
            Log.w(TAG, "Offline / network error: ${io.message}")
            return@withContext OpenWearablesResult.Failure(
                OpenWearablesError.Offline,
                loadCached(startDate, endDate)
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Unexpected error refreshing sleep", t)
            return@withContext OpenWearablesResult.Failure(
                OpenWearablesError.Unknown(t),
                loadCached(startDate, endDate)
            )
        }

        val zone = ZoneId.systemDefault()
        val normalized = collected.mapNotNull { DataNormalizer.normalizeSleep(it, zone) }

        persist(normalized)
        pruneOldRows(normalized.map { it.provider }.toSet())

        val now = System.currentTimeMillis()
        val isStale = collected.isNotEmpty() && normalized.maxOfOrNull { it.endTime.toEpochSecond() * 1000 }
            ?.let { now - it > STALE_THRESHOLD_MS } == true

        return@withContext if (isStale && normalized.isNotEmpty()) {
            OpenWearablesResult.Failure(OpenWearablesError.DataStale(now), normalized)
        } else {
            OpenWearablesResult.Success(normalized, now)
        }
    }

    override fun observeRange(
        startDate: LocalDate,
        endDate: LocalDate,
        provider: String?
    ): Flow<List<SleepData>> {
        val resolved = provider ?: "watch"
        return watchHealthDao.getSleepInRangeForProviderFlow(
            startDate.format(DATE_FORMAT),
            endDate.format(DATE_FORMAT),
            resolved
        ).map { rows -> rows.mapNotNull { it.toDomainOrNull() } }
    }

    override suspend fun getCached(date: LocalDate, provider: String?): List<SleepData> =
        withContext(Dispatchers.IO) {
            val isoDate = date.format(DATE_FORMAT)
            val rows = if (provider == null) {
                knownProviders().flatMap { watchHealthDao.getAllSleepForDateAndProvider(isoDate, it) }
            } else {
                watchHealthDao.getAllSleepForDateAndProvider(isoDate, provider)
            }
            rows.mapNotNull { it.toDomainOrNull() }
        }

    // ---------- internals ----------

    private suspend fun loadCached(start: LocalDate, end: LocalDate): List<SleepData> {
        val rows = mutableListOf<WatchSleepEntity>()
        for (provider in knownProviders()) {
            rows.addAll(
                watchHealthDao.getSleepInRangeForProvider(
                    start.format(DATE_FORMAT),
                    end.format(DATE_FORMAT),
                    provider
                )
            )
        }
        return rows.mapNotNull { it.toDomainOrNull() }
    }

    private fun knownProviders(): List<String> =
        listOf("watch", "garmin", "oura", "whoop", "apple_health", "samsung", "google", "unknown")

    private suspend fun persist(data: List<SleepData>) {
        val now = System.currentTimeMillis()
        for (item in data) {
            // Replace by composite key (date + startTime + provider) — sessions are immutable
            // once finalized so we just upsert.
            val isoDate = item.date.format(DATE_FORMAT)
            val existing = watchHealthDao
                .getAllSleepForDateAndProvider(isoDate, item.provider)
                .firstOrNull { it.startTime == item.startTime.format(ISO_OFFSET) }

            val entity = WatchSleepEntity(
                id = existing?.id ?: 0,
                date = isoDate,
                sleepMinutes = item.totalMinutes,
                deepMinutes = item.stages.deepMinutes,
                lightMinutes = item.stages.lightMinutes,
                remMinutes = item.stages.remMinutes,
                awakeMinutes = item.stages.awakeMinutes,
                score = item.score,
                startTime = item.startTime.format(ISO_OFFSET),
                endTime = item.endTime.format(ISO_OFFSET),
                isNap = item.isNap,
                source = item.source,
                provider = item.provider,
                dataQuality = item.dataQuality.name,
                updatedAt = now,
                syncedAt = existing?.syncedAt
            )
            watchHealthDao.insertSleep(entity)
        }
    }

    private suspend fun pruneOldRows(providers: Set<String>) {
        val cutoff = LocalDate.now().minusDays(CACHE_RETENTION_DAYS.toLong()).format(DATE_FORMAT)
        providers.forEach { watchHealthDao.deleteOldSleepForProvider(cutoff, it) }
    }

    private suspend fun handleHttpFailure(
        code: Int,
        start: LocalDate,
        end: LocalDate
    ): OpenWearablesResult<List<SleepData>> {
        val cached = loadCached(start, end)
        val error = when (code) {
            401 -> OpenWearablesError.AuthExpired
            in 500..599 -> OpenWearablesError.Network(code, "Server error")
            else -> OpenWearablesError.Network(code, "HTTP $code")
        }
        return OpenWearablesResult.Failure(error, cached)
    }
}

/* ----------------------- Entity → Domain ----------------------- */

private fun WatchSleepEntity.toDomainOrNull(): SleepData? {
    val start = startTime?.let { runCatching { ZonedDateTime.parse(it) }.getOrNull() }
    val end = endTime?.let { runCatching { ZonedDateTime.parse(it) }.getOrNull() }
    val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null

    // Build stages preserving null semantics (never silently convert to 0).
    val stages = SleepStages(
        deepMinutes = deepMinutes,
        lightMinutes = lightMinutes,
        remMinutes = remMinutes,
        awakeMinutes = awakeMinutes
    )

    val quality = runCatching { DataQuality.valueOf(dataQuality) }.getOrDefault(DataQuality.MEDIUM)

    // Sessions without start/end can't be rendered as a timeline so they are dropped.
    val s = start ?: return null
    val e = end ?: return null

    return SleepData(
        date = parsedDate,
        totalMinutes = sleepMinutes,
        stages = stages,
        score = score,
        startTime = s,
        endTime = e,
        source = source,
        provider = provider,
        isNap = isNap,
        dataQuality = quality
    )
}
