package com.samsung.android.health.sdk.sample.healthdiary.repository

import android.content.Context
import android.util.Log
import com.samsung.android.health.sdk.sample.healthdiary.api.RetrofitClient
import com.samsung.android.health.sdk.sample.healthdiary.api.models.BiometricEvent
import com.samsung.android.health.sdk.sample.healthdiary.api.models.BiometricEventsResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.ManualAlertRequest
import com.samsung.android.health.sdk.sample.healthdiary.utils.AuthEventBus
import com.samsung.android.health.sdk.sample.healthdiary.utils.TokenManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Repository for managing biometric events (Vitals notifications).
 * 
 * Provides operations to fetch biometric events and unread count.
 * Events are displayed in the "Últimas Notificaciones" section of Vitals.
 */
class BiometricEventRepository(private val context: Context) {
    
    companion object {
        private const val TAG = "BiometricEventRepo"
    }
    
    private val apiService = RetrofitClient.biometricEventApiService
    
    /**
     * Get biometric events for the current user.
     * 
     * Returns events where user is either patient or caregiver.
     * Calling this automatically marks events as read on the server.
     * 
     * @param limit Events per page (default 20)
     * @param page Page number (1-indexed)
     * @param isCaregiverMode Whether the user is viewing as caregiver
     * @return Result containing paginated events or error
     */
    suspend fun getEvents(
        limit: Int = 20,
        page: Int = 1,
        isCaregiverMode: Boolean = false
    ): Result<BiometricEventsResponse> = withContext(Dispatchers.IO) {
        try {
            val token = TokenManager.getToken()
            if (token.isNullOrEmpty()) {
                Log.e(TAG, "No auth token available")
                return@withContext Result.failure(Exception("No has iniciado sesión"))
            }
            
            val response = apiService.getEvents(
                authorization = "Bearer $token",
                limit = limit,
                page = page
            )
            
            if (response.isSuccessful && response.body() != null) {
                val eventsResponse = response.body()!!
                Log.i(TAG, "Fetched ${eventsResponse.events.size} biometric events (page $page)")
                Result.success(eventsResponse)
            } else {
                handleError(response.code(), response.errorBody()?.string())
            }
        } catch (e: Exception) {
            handleException(e, "obtener eventos biométricos")
        }
    }
    
    /**
     * Get unread events count for the current user.
     * 
     * @return Result containing unread count or error
     */
    suspend fun getUnreadCount(): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val token = TokenManager.getToken()
            if (token.isNullOrEmpty()) {
                Log.e(TAG, "No auth token available")
                return@withContext Result.failure(Exception("No has iniciado sesión"))
            }
            
            val response = apiService.getUnreadCount(
                authorization = "Bearer $token"
            )
            
            if (response.isSuccessful && response.body() != null) {
                val count = response.body()!!.count
                Log.i(TAG, "Unread events count: $count")
                Result.success(count)
            } else {
                handleError(response.code(), response.errorBody()?.string())
            }
        } catch (e: Exception) {
            handleException(e, "obtener conteo de no leídos")
        }
    }
    
    /**
     * Send a manual/emergency alert ("Urgencia" button).
     *
     * The backend creates a MANUAL_ALERT event and pushes it to the paired
     * caregiver. This should be fired in the background and must never block
     * the emergency phone call.
     *
     * @param message Optional human-readable message
     * @param severity "info" | "warning" | "critical" (default critical)
     */
    suspend fun sendManualAlert(
        message: String? = null,
        severity: String = "critical"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val token = TokenManager.getToken()
            if (token.isNullOrEmpty()) {
                Log.e(TAG, "No auth token available")
                return@withContext Result.failure(Exception("No has iniciado sesión"))
            }

            val response = apiService.createManualAlert(
                authorization = "Bearer $token",
                request = ManualAlertRequest(message = message, severity = severity)
            )

            if (response.isSuccessful) {
                Log.i(TAG, "Manual alert sent successfully")
                Result.success(Unit)
            } else {
                handleError(response.code(), response.errorBody()?.string())
            }
        } catch (e: Exception) {
            handleException(e, "enviar alerta de urgencia")
        }
    }

    /**
     * Convert API response to domain models.
     * 
     * @param response API response
     * @param viewerIsCaregiver Whether current user is viewing as caregiver
     * @return List of BiometricEvent domain models
     */
    fun mapToEvents(
        response: BiometricEventsResponse,
        viewerIsCaregiver: Boolean
    ): List<BiometricEvent> {
        return response.events.mapNotNull { event ->
            try {
                BiometricEvent.fromResponse(event, viewerIsCaregiver)
            } catch (e: Exception) {
                Log.e(TAG, "Skipping malformed biometric event id=${event.id}: ${e.message}")
                null
            }
        }
    }
    
    // =====================
    // Error Handling
    // =====================
    
    private fun <T> handleError(code: Int, errorBody: String?): Result<T> {
        Log.e(TAG, "API error: $code - $errorBody")
        
        return when (code) {
            401 -> {
                // Trigger logout for unauthorized
                AuthEventBus.handleUnauthorized()
            }
            403 -> Result.failure(Exception("No tienes permiso para acceder a estos datos"))
            404 -> Result.failure(Exception("No se encontraron eventos"))
            500 -> Result.failure(Exception("Error del servidor. Por favor intenta más tarde."))
            else -> Result.failure(Exception("Error al cargar eventos: $code"))
        }
    }
    
    private fun <T> handleException(e: Exception, action: String): Result<T> {
        Log.e(TAG, "Exception during $action", e)
        
        val message = when {
            e.message?.contains("Unable to resolve host") == true ||
            e.message?.contains("No address associated") == true ||
            e.message?.contains("Network is unreachable") == true -> {
                "Sin conexión a internet. Verifica tu conexión y vuelve a intentar."
            }
            e.message?.contains("timeout") == true -> {
                "La conexión tardó demasiado. Por favor intenta de nuevo."
            }
            else -> {
                "Error al $action: ${e.localizedMessage ?: "Error desconocido"}"
            }
        }
        
        return Result.failure(Exception(message))
    }
}
