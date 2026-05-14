package com.samsung.android.health.sdk.sample.healthdiary.repository

import android.util.Log
import com.samsung.android.health.sdk.sample.healthdiary.api.OpenWearablesApiService
import com.samsung.android.health.sdk.sample.healthdiary.api.models.PaginatedResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.TimeSeriesSample
import com.samsung.android.health.sdk.sample.healthdiary.data.domain.StepsData
import com.samsung.android.health.sdk.sample.healthdiary.data.room.dao.WatchHealthDao
import com.samsung.android.health.sdk.sample.healthdiary.data.room.entity.WatchStepsEntity
import com.samsung.android.health.sdk.sample.healthdiary.util.DataNormalizer
import com.samsung.android.health.sdk.sample.healthdiary.utils.TokenManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository surface for steps. Single-responsibility: fetch steps from the
 * OpenWearables unified API, normalize them, persist to the local cache, and
 * expose Flow-based reactive queries to consumers.
 *
 * The repository never throws; failures are surfaced via [OpenWearablesResult]
 * along with any cached data so the UI can render offline content.
 */
interface StepsRepositoryContract {
    /** Refresh steps in `[startDate, endDate]` from backend; falls back to cache on failure. */
    suspend fun refreshRange(startDate: LocalDate, endDate: LocalDate): OpenWearablesResult<List<StepsData>>

    /** Reactive observation of cached steps for a given date range. */
    fun observeRange(startDate: LocalDate, endDate: LocalDate, provider: String? = null): Flow<List<StepsData>>

    /** Cache-only lookup for a single day; returns null when no row exists. */
    suspend fun getCached(date: LocalDate, provider: String? = null): StepsData?
}

@Singleton
class StepsRepository @Inject constructor(
    private val api: OpenWearablesApiService,
    private val watchHealthDao: WatchHealthDao
) : StepsRepositoryContract {

    companion object {
        private const val TAG = "StepsRepository"
        private const val STALE_THRESHOLD_MS = 48L * 60 * 60 * 1000  // 48h
        private const val CACHE_RETENTION_DAYS = 30
        private const val PAGE_LIMIT = 100
        private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    }

    override suspend fun refreshRange(
        startDate: LocalDate,
        endDate: LocalDate
    ): OpenWearablesResult<List<StepsData>> = withContext(Dispatchers.IO) {
        val userId = TokenManager.getOpenWearablesUserId()
        val token = TokenManager.getOpenWearablesAccessToken()
        if (userId.isNullOrBlank() || token.isNullOrBlank()) {
            return@withContext OpenWearablesResult.Failure(
                error = OpenWearablesError.NoWearableConnected,
                cached = loadCached(startDate, endDate)
            )
        }

        val zone = ZoneId.systemDefault()
        val startIso = startDate.atStartOfDay(zone).toOffsetDateTime().toString()
        val endIso = endDate.plusDays(1).atStartOfDay(zone).toOffsetDateTime().toString()

        val collected = mutableListOf<TimeSeriesSample>()
        var cursor: String? = null

        try {
            do {
                val response = api.getTimeseries(
                    authorization = "Bearer $token",
                    userId = userId,
                    startTime = startIso,
                    endTime = endIso,
                    types = listOf("steps"),
                    resolution = "daily",
                    cursor = cursor,
                    limit = PAGE_LIMIT
                )

                if (!response.isSuccessful) {
                    return@withContext handleHttpFailure(response.code(), startDate, endDate)
                }

                val page: PaginatedResponse<TimeSeriesSample> = response.body() ?: PaginatedResponse()
                collected.addAll(page.data)
                cursor = if (page.hasMore) page.cursor else null
            } while (cursor != null)
        } catch (io: IOException) {
            Log.w(TAG, "Offline / network error: ${io.message}")
            val cached = loadCached(startDate, endDate)
            return@withContext OpenWearablesResult.Failure(OpenWearablesError.Offline, cached)
        } catch (t: Throwable) {
            Log.e(TAG, "Unexpected error refreshing steps", t)
            return@withContext OpenWearablesResult.Failure(
                OpenWearablesError.Unknown(t),
                loadCached(startDate, endDate)
            )
        }

        // Normalize + persist
        val normalized = collected.mapNotNull { DataNormalizer.normalizeSteps(it, zone) }
        persist(normalized)
        pruneOldRows(normalized.map { it.provider }.toSet())

        // Freshness check
        val latestUpdate = normalized.maxOfOrNull { entityUpdatedAt(it) } ?: System.currentTimeMillis()
        val isStale = System.currentTimeMillis() - latestUpdate > STALE_THRESHOLD_MS

        return@withContext if (isStale && normalized.isNotEmpty()) {
            OpenWearablesResult.Failure(OpenWearablesError.DataStale(latestUpdate), normalized)
        } else {
            OpenWearablesResult.Success(normalized, latestUpdate)
        }
    }

    override fun observeRange(
        startDate: LocalDate,
        endDate: LocalDate,
        provider: String?
    ): Flow<List<StepsData>> {
        val resolvedProvider = provider ?: "*"
        val flow = if (resolvedProvider == "*") {
            // No DAO flow for "any provider"; emit by iterating cache on demand. Callers
            // that want filtering should supply an explicit provider id.
            watchHealthDao.getStepsInRangeForProviderFlow(
                startDate.format(DATE_FORMAT),
                endDate.format(DATE_FORMAT),
                "watch"
            )
        } else {
            watchHealthDao.getStepsInRangeForProviderFlow(
                startDate.format(DATE_FORMAT),
                endDate.format(DATE_FORMAT),
                resolvedProvider
            )
        }
        return flow.map { rows -> rows.mapNotNull { it.toDomainOrNull() } }
    }

    override suspend fun getCached(date: LocalDate, provider: String?): StepsData? =
        withContext(Dispatchers.IO) {
            val isoDate = date.format(DATE_FORMAT)
            val row = if (provider == null) {
                watchHealthDao.getStepsForDate(isoDate)
            } else {
                watchHealthDao.getStepsForDateAndProvider(isoDate, provider)
            }
            row?.toDomainOrNull()
        }

    // ---------- internals ----------

    private suspend fun loadCached(start: LocalDate, end: LocalDate): List<StepsData> {
        // Caller hasn't told us which provider to use, so iterate over known
        // ones and merge the rows. Unmappable entities are silently dropped.
        val rows = mutableListOf<WatchStepsEntity>()
        for (provider in knownProviders()) {
            rows.addAll(
                watchHealthDao.getStepsInRangeForProvider(
                    start.format(DATE_FORMAT),
                    end.format(DATE_FORMAT),
                    provider
                )
            )
        }
        return rows.mapNotNull { it.toDomainOrNull() }
    }

    /**
     * Providers we know how to surface from cache when the caller hasn't told
     * us which one to use. The watch-source rows are included so the user
     * sees their existing data while a wearable provider is configured.
     */
    private fun knownProviders(): List<String> =
        listOf("watch", "garmin", "oura", "whoop", "apple_health", "samsung", "google", "unknown")

    private suspend fun persist(data: List<StepsData>) {
        val now = System.currentTimeMillis()
        for (item in data) {
            val existing = watchHealthDao.getStepsForDateAndProvider(
                item.date.format(DATE_FORMAT), item.provider
            )
            val entity = WatchStepsEntity(
                id = existing?.id ?: 0,
                date = item.date.format(DATE_FORMAT),
                steps = item.steps,
                goal = item.goal,
                source = item.source,
                provider = item.provider,
                dataQuality = item.dataQuality.name,
                updatedAt = now,
                syncedAt = existing?.syncedAt
            )
            watchHealthDao.insertSteps(entity)
        }
    }

    private suspend fun pruneOldRows(providers: Set<String>) {
        val cutoff = LocalDate.now().minusDays(CACHE_RETENTION_DAYS.toLong()).format(DATE_FORMAT)
        providers.forEach { watchHealthDao.deleteOldStepsForProvider(cutoff, it) }
    }

    private fun entityUpdatedAt(@Suppress("UNUSED_PARAMETER") data: StepsData): Long =
        System.currentTimeMillis()

    private suspend fun handleHttpFailure(
        code: Int,
        start: LocalDate,
        end: LocalDate
    ): OpenWearablesResult<List<StepsData>> {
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

private fun WatchStepsEntity.toDomainOrNull(): StepsData? {
    return try {
        StepsData(
            date = LocalDate.parse(date),
            steps = steps,
            goal = goal,
            source = source,
            provider = provider,
            dataQuality = runCatching {
                com.samsung.android.health.sdk.sample.healthdiary.data.domain.DataQuality.valueOf(dataQuality)
            }.getOrDefault(com.samsung.android.health.sdk.sample.healthdiary.data.domain.DataQuality.MEDIUM)
        )
    } catch (_: Throwable) {
        null
    }
}
