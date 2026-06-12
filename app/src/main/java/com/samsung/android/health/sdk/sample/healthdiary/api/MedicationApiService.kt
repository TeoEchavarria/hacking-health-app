package com.samsung.android.health.sdk.sample.healthdiary.api

import com.samsung.android.health.sdk.sample.healthdiary.api.models.*
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.*

/**
 * API service for managing medications and reminders.
 * 
 * All endpoints require Authorization header with Bearer token.
 * Operations are scoped to the authenticated user.
 */
interface MedicationApiService {
    
    /**
     * Get all medications for the current user.
     * 
     * @param authorization Bearer token
     * @param includeInactive Include inactive medications (default false)
     * @param patientId Optional patient ID for caregivers viewing patient's medications
     * @return List of medications sorted by time
     */
    @GET("/medications")
    suspend fun getMedications(
        @Header("Authorization") authorization: String,
        @Query("include_inactive") includeInactive: Boolean = false,
        @Query("patient_id") patientId: String? = null
    ): Response<List<Medication>>
    
    /**
     * Create a new medication reminder.
     * 
     * @param authorization Bearer token
     * @param request Medication creation request
     * @return Created medication
     */
    @POST("/medications")
    suspend fun createMedication(
        @Header("Authorization") authorization: String,
        @Body request: MedicationCreateRequest
    ): Response<Medication>
    
    /**
     * Create a new medication reminder for a patient (caregiver mode).
     * 
     * @param authorization Bearer token
     * @param patientId ID of the patient
     * @param request Medication creation request
     * @return Created medication
     */
    @POST("/medications/patient/{patientId}")
    suspend fun createMedicationForPatient(
        @Header("Authorization") authorization: String,
        @Path("patientId") patientId: String,
        @Body request: MedicationCreateRequest
    ): Response<Medication>
    
    /**
     * Get a specific medication.
     * 
     * @param authorization Bearer token
     * @param medicationId ID of the medication
     * @return Medication details
     */
    @GET("/medications/{medicationId}")
    suspend fun getMedication(
        @Header("Authorization") authorization: String,
        @Path("medicationId") medicationId: String
    ): Response<Medication>
    
    /**
     * Update an existing medication.
     * 
     * @param authorization Bearer token
     * @param medicationId ID of the medication
     * @param request Update request with fields to modify
     * @return Updated medication
     */
    @PUT("/medications/{medicationId}")
    suspend fun updateMedication(
        @Header("Authorization") authorization: String,
        @Path("medicationId") medicationId: String,
        @Body request: MedicationUpdateRequest
    ): Response<Medication>
    
    /**
     * Delete a medication (soft delete).
     * 
     * @param authorization Bearer token
     * @param medicationId ID of the medication
     * @return Success message
     */
    @DELETE("/medications/{medicationId}")
    suspend fun deleteMedication(
        @Header("Authorization") authorization: String,
        @Path("medicationId") medicationId: String
    ): Response<MedicationMessageResponse>
    
    /**
     * Record that a medication was taken.
     * 
     * @param authorization Bearer token
     * @param request Take medication request
     * @return Take record
     */
    @POST("/medications/take")
    suspend fun takeMedication(
        @Header("Authorization") authorization: String,
        @Body request: TakeMedicationRequest
    ): Response<MedicationTake>

    /**
     * Record multiple medications as taken in a single batched call.
     *
     * Backend fires ONE batched event for the caregiver instead of one
     * notification per pill. Intended for confirming a grouped alarm.
     */
    @POST("/medications/take-batch")
    suspend fun takeMedicationBatch(
        @Header("Authorization") authorization: String,
        @Body request: TakeMedicationBatchRequest
    ): Response<TakeMedicationBatchResponse>
    
    /**
     * Remove a medication take record.
     * 
     * @param authorization Bearer token
     * @param medicationId ID of the medication
     * @param date Date of the take to remove (YYYY-MM-DD)
     * @return Success message
     */
    @DELETE("/medications/untake/{medicationId}")
    suspend fun untakeMedication(
        @Header("Authorization") authorization: String,
        @Path("medicationId") medicationId: String,
        @Query("date") date: String,
        @Query("scheduledTime") scheduledTime: String? = null
    ): Response<MedicationMessageResponse>
    
    /**
     * Get all medications with their take status for a specific date.
     * 
     * @param authorization Bearer token
     * @param date Date to check (YYYY-MM-DD). Defaults to today.
     * @param patientId Optional patient ID for caregivers viewing patient's status
     * @return List of medications with take status
     */
    @GET("/medications/today/status")
    suspend fun getTodayStatus(
        @Header("Authorization") authorization: String,
        @Query("date") date: String? = null,
        @Query("patient_id") patientId: String? = null
    ): Response<List<MedicationWithTakes>>
    
    /**
     * Get monthly adherence report.
     * 
     * Returns statistics about medication adherence for a specific month.
     * 
     * @param authorization Bearer token
     * @param year Year of the report
     * @param month Month of the report (1-12)
     * @param patientId Optional patient ID for caregivers viewing patient's report
     * @return Monthly report with adherence statistics
     */
    @GET("/medications/report/monthly")
    suspend fun getMonthlyReport(
        @Header("Authorization") authorization: String,
        @Query("year") year: Int,
        @Query("month") month: Int,
        @Query("patient_id") patientId: String? = null
    ): Response<MonthlyReportResponse>
    
    /**
     * Get calendar events for a month.
     * 
     * Returns daily medication takes for calendar visualization.
     * 
     * @param authorization Bearer token
     * @param year Year
     * @param month Month (1-12)
     * @param patientId Optional patient ID for caregivers viewing patient's calendar
     * @return List of calendar events for each day
     */
    @GET("/medications/calendar/events")
    suspend fun getCalendarEvents(
        @Header("Authorization") authorization: String,
        @Query("year") year: Int,
        @Query("month") month: Int,
        @Query("patient_id") patientId: String? = null
    ): Response<List<CalendarEvent>>

    /**
     * Confirmar tomas por voz (sub-flujo B).
     *
     * Sube un audio del paciente ("ya me tomé las de la mañana"); el backend
     * lo interpreta y devuelve los medicamentos pendientes de esa franja para
     * que la app los lea de vuelta y el paciente confirme. NO registra tomas.
     */
    @Multipart
    @POST("/medications/parse-take-voice")
    suspend fun parseTakeVoice(
        @Header("Authorization") authorization: String,
        @Part audio: MultipartBody.Part
    ): Response<VoiceTakeIntentResponse>

    /**
     * Registrar medicamento por voz (sub-flujo A).
     *
     * Sube un audio ("agregar losartán 50 mg cada 12 horas"); el backend extrae
     * nombre/dosis/frecuencia y valida el nombre contra el catálogo de fármacos.
     * Devuelve todo para confirmar. NO crea el medicamento.
     */
    @Multipart
    @POST("/medications/parse-voice")
    suspend fun parseMedicationVoice(
        @Header("Authorization") authorization: String,
        @Part audio: MultipartBody.Part
    ): Response<VoiceMedicationParseResponse>
}
