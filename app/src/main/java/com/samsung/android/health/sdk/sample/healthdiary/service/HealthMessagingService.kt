package com.samsung.android.health.sdk.sample.healthdiary.service

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.samsung.android.health.sdk.sample.healthdiary.api.RetrofitClient
import com.samsung.android.health.sdk.sample.healthdiary.utils.TokenManager
import com.samsung.android.health.sdk.sample.healthdiary.utils.VitalsNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Firebase Cloud Messaging service for receiving push notifications.
 * 
 * Handles:
 * - Vitals alerts from backend (blood pressure alerts, heart rate alerts)
 * - Caregiver notifications when linked patients have health events
 * - Token refresh and registration with backend
 * 
 * NOTE: Requires google-services.json from Firebase Console to be placed
 * in the app/ directory for FCM to work properly.
 */
class HealthMessagingService : FirebaseMessagingService() {
    
    companion object {
        private const val TAG = "HealthMessaging"
        
        // Data keys from backend push notifications
        private const val KEY_TYPE = "type"
        private const val KEY_ALERT_TYPE = "alert_type"
        private const val KEY_PATIENT_ID = "patient_id"
        private const val KEY_PATIENT_NAME = "patient_name"
        private const val KEY_SEVERITY = "severity"
    }
    
    /**
     * Called when a new FCM token is generated.
     * This happens on first app launch and when the token is rotated.
     */
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.i(TAG, "🔑 New FCM token generated: ${token.take(20)}...")
        
        // Send the new token to our backend
        sendTokenToServer(token)
    }
    
    /**
     * Called when a message is received from FCM.
     * 
     * Messages can be:
     * - Notification messages: Displayed automatically when app is in background
     * - Data messages: Always delivered to this handler (used for custom handling)
     */
    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        
        Log.i(TAG, "📬 FCM message received from: ${message.from}")
        Log.d(TAG, "📊 Data payload: ${message.data}")
        
        // Handle data payload (always delivered)
        if (message.data.isNotEmpty()) {
            handleDataMessage(message.data)
        }
        
        // Handle notification payload (only when app is in foreground)
        message.notification?.let { notification ->
            Log.d(TAG, "📢 Notification: ${notification.title} - ${notification.body}")
            
            // Show notification using our helper
            VitalsNotificationHelper.showPushNotification(
                context = applicationContext,
                title = notification.title ?: "Health Alert",
                body = notification.body ?: "",
                alertType = message.data[KEY_ALERT_TYPE],
                data = message.data
            )
        }
    }
    
    /**
     * Handle data-only messages from the backend.
     * These are used for custom notification handling.
     */
    private fun handleDataMessage(data: Map<String, String>) {
        val messageType = data[KEY_TYPE]
        val alertType = data[KEY_ALERT_TYPE]
        val patientId = data[KEY_PATIENT_ID]
        val patientName = data[KEY_PATIENT_NAME]
        val severity = data[KEY_SEVERITY]
        
        Log.i(TAG, "🔔 Handling data message: type=$messageType, alertType=$alertType, severity=$severity")
        
        when (messageType) {
            "health_alert" -> handleHealthAlert(data)
            "caregiver_alert" -> handleCaregiverAlert(data)
            else -> {
                // Generic alert handling
                val title = data["title"] ?: "Health Alert"
                val body = data["body"] ?: "New health notification"
                
                VitalsNotificationHelper.showPushNotification(
                    context = applicationContext,
                    title = title,
                    body = body,
                    alertType = alertType,
                    data = data
                )
            }
        }
    }
    
    /**
     * Handle health alerts (direct patient notifications).
     */
    private fun handleHealthAlert(data: Map<String, String>) {
        val title = data["title"] ?: "Health Alert"
        val body = data["body"] ?: "Check your vitals"
        val alertType = data[KEY_ALERT_TYPE]
        
        Log.i(TAG, "❤️ Health alert: $alertType")
        
        VitalsNotificationHelper.showPushNotification(
            context = applicationContext,
            title = title,
            body = body,
            alertType = alertType,
            data = data
        )
    }
    
    /**
     * Handle caregiver alerts (notifications about linked patients).
     */
    private fun handleCaregiverAlert(data: Map<String, String>) {
        val patientName = data[KEY_PATIENT_NAME] ?: "Your patient"
        val alertType = data[KEY_ALERT_TYPE]
        val title = data["title"] ?: "$patientName - Health Alert"
        val body = data["body"] ?: "Check $patientName's health status"
        
        Log.i(TAG, "👨‍⚕️ Caregiver alert for patient: $patientName, type: $alertType")
        
        VitalsNotificationHelper.showPushNotification(
            context = applicationContext,
            title = title,
            body = body,
            alertType = alertType,
            data = data
        )
    }
    
    /**
     * Send the FCM token to our backend for storage.
     * This enables the backend to send push notifications to this device.
     */
    private fun sendTokenToServer(token: String) {
        val authToken = TokenManager.getToken()
        if (authToken == null) {
            Log.w(TAG, "⚠️ No auth token, cannot register FCM token with backend")
            return
        }
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val response = RetrofitClient.userApiService.updateFcmToken(
                    token = "Bearer $authToken",
                    body = mapOf("fcm_token" to token)
                )
                
                if (response.isSuccessful) {
                    Log.i(TAG, "✅ FCM token registered with backend")
                } else {
                    Log.e(TAG, "❌ Failed to register FCM token: ${response.code()}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ Error registering FCM token", e)
            }
        }
    }
}
