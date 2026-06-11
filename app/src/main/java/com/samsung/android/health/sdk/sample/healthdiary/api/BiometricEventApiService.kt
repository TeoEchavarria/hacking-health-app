package com.samsung.android.health.sdk.sample.healthdiary.api

import com.samsung.android.health.sdk.sample.healthdiary.api.models.BiometricEventsResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.BiometricEventsUnreadCountResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.ManualAlertRequest
import com.samsung.android.health.sdk.sample.healthdiary.api.models.ManualAlertResponse
import retrofit2.Response
import retrofit2.http.*

/**
 * API service for biometric events (Vitals notifications).
 * 
 * All endpoints require Authorization header with Bearer token.
 * Events are automatically marked as read when fetched.
 */
interface BiometricEventApiService {
    
    /**
     * Get biometric events for the current user.
     * 
     * Returns events where the user is either patient or caregiver.
     * Calling this endpoint marks returned events as read.
     * 
     * @param authorization Bearer token
     * @param limit Events per page (default 20, max 100)
     * @param page Page number (1-indexed)
     * @return Paginated list of biometric events
     */
    @GET("/events/me")
    suspend fun getEvents(
        @Header("Authorization") authorization: String,
        @Query("limit") limit: Int = 20,
        @Query("page") page: Int = 1
    ): Response<BiometricEventsResponse>
    
    /**
     * Get unread events count for the current user.
     * 
     * @param authorization Bearer token
     * @return Count of unread events
     */
    @GET("/events/me/unread-count")
    suspend fun getUnreadCount(
        @Header("Authorization") authorization: String
    ): Response<BiometricEventsUnreadCountResponse>

    /**
     * Create a manual/emergency alert (the patient "Urgencia" button).
     *
     * The backend registers a MANUAL_ALERT event and notifies the paired
     * caregiver via push automatically.
     */
    @POST("/events/manual-alert")
    suspend fun createManualAlert(
        @Header("Authorization") authorization: String,
        @Body request: ManualAlertRequest
    ): Response<ManualAlertResponse>
}
