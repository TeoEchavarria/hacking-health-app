package com.samsung.android.health.sdk.sample.healthdiary.api

import com.samsung.android.health.sdk.sample.healthdiary.api.models.PaginatedResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.SleepSessionResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.TimeSeriesSample
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit binding for the OpenWearables unified read API.
 *
 * Base URL is set on a dedicated Retrofit instance (see [com.samsung.android.health.sdk.sample.healthdiary.di.NetworkModule]).
 * Authorization is attached by [com.samsung.android.health.sdk.sample.healthdiary.api.OpenWearablesAuthInterceptor]
 * (Bearer token sourced from TokenManager.getOpenWearablesAccessToken()).
 */
interface OpenWearablesApiService {

    /**
     * GET /api/v1/users/{user_id}/timeseries
     *
     * @param userId    OpenWearables user identifier.
     * @param startTime ISO-8601 start (inclusive).
     * @param endTime   ISO-8601 end (exclusive).
     * @param types     One or more series types — for steps pass `"steps"`.
     * @param resolution `"raw" | "1min" | "5min" | "15min" | "1hour" | "daily"`.
     * @param cursor    Pagination cursor returned by previous page.
     * @param limit     Page size (max 100).
     */
    @GET("api/v1/users/{user_id}/timeseries")
    suspend fun getTimeseries(
        @Header("Authorization") authorization: String,
        @Path("user_id") userId: String,
        @Query("start_time") startTime: String,
        @Query("end_time") endTime: String,
        @Query("types") types: List<String>,
        @Query("resolution") resolution: String = "daily",
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 50
    ): Response<PaginatedResponse<TimeSeriesSample>>

    /**
     * GET /api/v1/users/{user_id}/events/sleep
     */
    @GET("api/v1/users/{user_id}/events/sleep")
    suspend fun getSleepSessions(
        @Header("Authorization") authorization: String,
        @Path("user_id") userId: String,
        @Query("start_date") startDate: String,
        @Query("end_date") endDate: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 50
    ): Response<PaginatedResponse<SleepSessionResponse>>
}
