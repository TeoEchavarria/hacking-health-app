package com.samsung.android.health.sdk.sample.healthdiary.repository

import com.samsung.android.health.sdk.sample.healthdiary.api.OpenWearablesApiService
import com.samsung.android.health.sdk.sample.healthdiary.api.models.OwSource
import com.samsung.android.health.sdk.sample.healthdiary.api.models.PaginatedResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.TimeSeriesSample
import com.samsung.android.health.sdk.sample.healthdiary.data.room.dao.WatchHealthDao
import com.samsung.android.health.sdk.sample.healthdiary.data.room.entity.WatchStepsEntity
import com.samsung.android.health.sdk.sample.healthdiary.utils.TokenManager
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.time.LocalDate

/**
 * Repository-level tests focused on response parsing, error mapping, and the
 * promise that no failure mode leaves the cache untouched. We mock the API
 * service and DAO so the tests are pure-JVM and run under `./gradlew test`.
 */
class StepsRepositoryTest {

    private lateinit var api: OpenWearablesApiService
    private lateinit var dao: WatchHealthDao
    private lateinit var repo: StepsRepository

    @Before
    fun setUp() {
        api = mockk()
        dao = mockk(relaxed = true)
        repo = StepsRepository(api, dao)

        // Stub TokenManager to look like a signed-in user.
        mockkObject(TokenManager)
        every { TokenManager.getOpenWearablesUserId() } returns "user-123"
        every { TokenManager.getOpenWearablesAccessToken() } returns "test-token"
    }

    @After
    fun tearDown() {
        unmockkObject(TokenManager)
    }

    @Test
    fun `refreshRange returns NoWearableConnected when credentials missing`() = runTest {
        every { TokenManager.getOpenWearablesUserId() } returns null

        val result = repo.refreshRange(LocalDate.parse("2026-03-01"), LocalDate.parse("2026-03-07"))

        assertTrue(result is OpenWearablesResult.Failure)
        assertTrue(
            (result as OpenWearablesResult.Failure).error is OpenWearablesError.NoWearableConnected
        )
    }

    @Test
    fun `refreshRange persists normalized samples into the cache`() = runTest {
        val sample = TimeSeriesSample(
            timestamp = "2026-03-14T00:00:00-05:00",
            value = 8421.0,
            goal = 10000,
            source = OwSource(provider = "garmin", deviceModel = "Venu 3")
        )
        coEvery {
            api.getTimeseries(any(), any(), any(), any(), any(), any(), any(), any())
        } returns Response.success(PaginatedResponse(data = listOf(sample), hasMore = false))

        coEvery { dao.getStepsForDateAndProvider(any(), any()) } returns null

        val result = repo.refreshRange(
            LocalDate.parse("2026-03-14"),
            LocalDate.parse("2026-03-14")
        )

        assertTrue(result is OpenWearablesResult.Success)
        coVerify(exactly = 1) {
            dao.insertSteps(match<WatchStepsEntity> {
                it.steps == 8421 &&
                    it.goal == 10000 &&
                    it.provider == "garmin" &&
                    it.source == "Venu 3"
            })
        }
    }

    @Test
    fun `refreshRange maps HTTP 401 to AuthExpired`() = runTest {
        coEvery {
            api.getTimeseries(any(), any(), any(), any(), any(), any(), any(), any())
        } returns Response.error<PaginatedResponse<TimeSeriesSample>>(
            401,
            "".toResponseBody("application/json".toMediaType())
        )

        coEvery { dao.getStepsInRangeForProvider(any(), any(), any()) } returns emptyList()

        val result = repo.refreshRange(
            LocalDate.parse("2026-03-01"),
            LocalDate.parse("2026-03-07")
        )

        assertTrue(result is OpenWearablesResult.Failure)
        assertEquals(
            OpenWearablesError.AuthExpired,
            (result as OpenWearablesResult.Failure).error
        )
    }

    @Test
    fun `refreshRange paginates until hasMore is false`() = runTest {
        val pageOne = PaginatedResponse(
            data = listOf(
                TimeSeriesSample(timestamp = "2026-03-01T00:00:00Z", value = 1.0,
                    source = OwSource(provider = "garmin"))
            ),
            cursor = "page-2",
            hasMore = true
        )
        val pageTwo = PaginatedResponse(
            data = listOf(
                TimeSeriesSample(timestamp = "2026-03-02T00:00:00Z", value = 2.0,
                    source = OwSource(provider = "garmin"))
            ),
            cursor = null,
            hasMore = false
        )

        coEvery {
            api.getTimeseries(any(), any(), any(), any(), any(), any(), null, any())
        } returns Response.success(pageOne)

        coEvery {
            api.getTimeseries(any(), any(), any(), any(), any(), any(), "page-2", any())
        } returns Response.success(pageTwo)

        coEvery { dao.getStepsForDateAndProvider(any(), any()) } returns null

        val result = repo.refreshRange(
            LocalDate.parse("2026-03-01"),
            LocalDate.parse("2026-03-02")
        )

        assertTrue(result is OpenWearablesResult.Success)
        assertEquals(2, (result as OpenWearablesResult.Success).data.size)
    }
}
