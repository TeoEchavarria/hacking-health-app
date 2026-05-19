package com.samsung.android.health.sdk.sample.healthdiary.api

import com.samsung.android.health.sdk.sample.healthdiary.api.models.CaregiverBpHistoryResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.CaregiverPatientsListResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.CaregiverSleepHistoryResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.CaregiverStepsHistoryResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.CaregiverSummaryResponse
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit interface for /caregiver/... endpoints.
 *
 * All endpoints are GET-only (caregivers are read-only by design) and require
 * the caller to be an authenticated caregiver with an ACTIVE pairing for the
 * target patient. Otherwise the server returns 403 (or 404 for unknown
 * patient).
 *
 * Backend reference: src/domains/caregiver/routes.py
 */
interface CaregiverApiService {

    /** List the patients actively paired with the authenticated caregiver. */
    @GET("/caregiver/patients")
    suspend fun listMyPatients(
        @Header("Authorization") authorization: String,
    ): Response<CaregiverPatientsListResponse>

    /** Blood-pressure raw readings for a paired patient. */
    @GET("/caregiver/patients/{patientId}/history/bp")
    suspend fun getBpHistory(
        @Header("Authorization") authorization: String,
        @Path("patientId") patientId: String,
        @Query("date_from") dateFrom: String? = null,
        @Query("date_to") dateTo: String? = null,
        @Query("limit") limit: Int = 30,
    ): Response<CaregiverBpHistoryResponse>

    /** Daily steps history for a paired patient. */
    @GET("/caregiver/patients/{patientId}/history/steps")
    suspend fun getStepsHistory(
        @Header("Authorization") authorization: String,
        @Path("patientId") patientId: String,
        @Query("date_from") dateFrom: String? = null,
        @Query("date_to") dateTo: String? = null,
        @Query("limit") limit: Int = 30,
    ): Response<CaregiverStepsHistoryResponse>

    /** Daily sleep history (value in minutes) for a paired patient. */
    @GET("/caregiver/patients/{patientId}/history/sleep")
    suspend fun getSleepHistory(
        @Header("Authorization") authorization: String,
        @Path("patientId") patientId: String,
        @Query("date_from") dateFrom: String? = null,
        @Query("date_to") dateTo: String? = null,
        @Query("limit") limit: Int = 30,
    ): Response<CaregiverSleepHistoryResponse>

    /** 30-day rolling aggregated summary for a paired patient. */
    @GET("/caregiver/patients/{patientId}/history/summary")
    suspend fun getSummary(
        @Header("Authorization") authorization: String,
        @Path("patientId") patientId: String,
    ): Response<CaregiverSummaryResponse>
}
