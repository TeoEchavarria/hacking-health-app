package com.samsung.android.health.sdk.sample.healthdiary.utils

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.samsung.android.health.sdk.sample.healthdiary.HealthDiaryApp
import com.samsung.android.health.sdk.sample.healthdiary.R
import com.samsung.android.health.sdk.sample.healthdiary.activity.HealthMainActivity
import com.samsung.android.health.sdk.sample.healthdiary.api.models.BPClassificationResult
import com.samsung.android.health.sdk.sample.healthdiary.api.models.CrisisResult

/**
 * Helper for showing vitals-related notifications.
 * 
 * This class handles local notifications for:
 * - Blood pressure classification alerts
 * - Heart rate alerts
 * - Crisis detection notifications
 */
object VitalsNotificationHelper {
    
    private const val TAG = "VitalsNotification"
    
    // Notification IDs
    private const val NOTIFICATION_ID_BP = 5000
    private const val NOTIFICATION_ID_HR = 5001
    private const val NOTIFICATION_ID_CRISIS = 5002
    
    /**
     * Show a blood pressure notification based on classification.
     * 
     * Only shows notification for elevated or higher readings.
     * 
     * @param context Application context
     * @param classification The BP classification result
     * @param systolic Systolic reading (mmHg)
     * @param diastolic Diastolic reading (mmHg)
     */
    fun showBloodPressureNotification(
        context: Context,
        classification: BPClassificationResult,
        systolic: Int,
        diastolic: Int
    ) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        
        // Determine notification priority based on severity
        val priority = when (classification.severity) {
            "urgent" -> NotificationCompat.PRIORITY_MAX
            "high" -> NotificationCompat.PRIORITY_HIGH
            "moderate" -> NotificationCompat.PRIORITY_DEFAULT
            else -> NotificationCompat.PRIORITY_DEFAULT
        }
        
        // Build title and content based on classification
        val (title, content) = when (classification.stage) {
            "hypertensive_crisis" -> "⚠️ Crisis Hipertensiva Detectada" to 
                "Lectura de $systolic/$diastolic mmHg. Busca atención médica inmediata."
            "hypertension_stage_2" -> "Hipertensión Etapa 2" to 
                "Tu lectura de $systolic/$diastolic mmHg indica hipertensión severa."
            "hypertension_stage_1" -> "Hipertensión Etapa 1" to 
                "Tu lectura de $systolic/$diastolic mmHg está elevada."
            "elevated" -> "Presión Arterial Elevada" to 
                "Tu lectura de $systolic/$diastolic mmHg está ligeramente elevada."
            "normal" -> "Nueva Medición Registrada" to
                "Presión arterial: $systolic/$diastolic mmHg (normal). Toca para ver el histórico."
            else -> "Lectura de Presión Arterial" to 
                "Tu lectura es $systolic/$diastolic mmHg."
        }
        
        // Unique notification ID per timestamp so each measurement shows
        val notificationId = (NOTIFICATION_ID_BP + (System.currentTimeMillis() % 100000).toInt())
        
        // Create intent to open BP history screen
        val intent = Intent(context, HealthMainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_bp_history", true)
            putExtra("highlight_latest", true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(context, HealthDiaryApp.CHANNEL_VITALS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setPriority(priority)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .build()
        
        notificationManager.notify(notificationId, notification)
        Log.i(TAG, "Showed BP notification: $title (stage=${classification.stage})")
    }
    
    /**
     * Show a crisis notification (highest priority).
     * 
     * @param context Application context
     * @param crisisResult The crisis detection result
     * @param systolic Systolic reading (mmHg)
     * @param diastolic Diastolic reading (mmHg)
     */
    fun showCrisisNotification(
        context: Context,
        crisisResult: CrisisResult,
        systolic: Int?,
        diastolic: Int?
    ) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        
        val title: String
        val content: String
        when (crisisResult.type) {
            "hypertensive_crisis" -> {
                title = "🚨 EMERGENCIA: Crisis Hipertensiva"
                content = "Lectura de ${systolic ?: "?"}/${diastolic ?: "?"} mmHg. Busca ayuda médica AHORA."
            }
            "critical_tachycardia" -> {
                title = "🚨 EMERGENCIA: Taquicardia Crítica"
                content = "Frecuencia cardíaca críticamente elevada. Busca ayuda médica."
            }
            "critical_bradycardia" -> {
                title = "🚨 EMERGENCIA: Bradicardia Crítica"
                content = "Frecuencia cardíaca críticamente baja. Busca ayuda médica."
            }
            else -> {
                title = "⚠️ Alerta de Salud"
                content = crisisResult.body
            }
        }
        
        // Create intent to open BP history screen on crisis
        val intent = Intent(context, HealthMainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_bp_history", true)
            putExtra("highlight_latest", true)
            putExtra("crisis_detected", true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_CRISIS,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(context, HealthDiaryApp.CHANNEL_VITALS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setContentIntent(pendingIntent)
            .setAutoCancel(false)  // Don't auto-cancel crisis notifications
            .setOngoing(false)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)  // Show on lock screen
            .build()
        
        notificationManager.notify(NOTIFICATION_ID_CRISIS, notification)
        Log.i(TAG, "Showed CRISIS notification: ${crisisResult.type}")
    }
    
    /**
     * Show a notification from a push (FCM) message.
     * 
     * @param context Application context
     * @param title Notification title
     * @param body Notification body
     * @param alertType Type of alert (for determining priority)
     * @param data Additional data from the push message
     */
    fun showPushNotification(
        context: Context,
        title: String,
        body: String,
        alertType: String?,
        data: Map<String, String>?
    ) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        
        // Determine priority based on alert type
        val priority = when (alertType) {
            "hypertensive_crisis", "critical_tachycardia", "critical_bradycardia" -> 
                NotificationCompat.PRIORITY_MAX
            "persistent_stage_2" -> NotificationCompat.PRIORITY_HIGH
            else -> NotificationCompat.PRIORITY_DEFAULT
        }
        
        // Use a unique ID based on timestamp to allow multiple notifications
        val notificationId = System.currentTimeMillis().toInt()
        
        // Determine if this is a blood-pressure related alert (deep-link target).
        // The backend sends `alert_type` as the BiometricEventType, so we must
        // recognise the voice/watch measurement variants here too, otherwise
        // tapping the notification falls back to the generic Vitals screen
        // instead of opening the patient's BP history.
        val isBpAlert = alertType?.let {
            it.contains("hypertens", ignoreCase = true) ||
                it.contains("blood_pressure", ignoreCase = true) ||
                it.contains("bp", ignoreCase = true) ||
                it.equals("new_measurement", ignoreCase = true) ||
                it.equals("voice_measurement", ignoreCase = true) ||
                it.equals("watch_measurement", ignoreCase = true)
        } ?: false

        // Create intent to open app — deep link to BP history for BP alerts
        val intent = Intent(context, HealthMainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (isBpAlert) {
                putExtra("open_bp_history", true)
                putExtra("highlight_latest", true)
            } else {
                putExtra("open_vitals", true)
            }
            data?.get("patient_id")?.let { putExtra("patient_id", it) }
            data?.get("patient_name")?.let { putExtra("patient_name", it) }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        
        val notification = NotificationCompat.Builder(context, HealthDiaryApp.CHANNEL_VITALS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(priority)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .build()
        
        notificationManager.notify(notificationId, notification)
        Log.i(TAG, "Showed push notification: $title (alertType=$alertType)")
    }

    /**
     * Show a local anomaly notification for a routine watch metric that
     * deviated from the expected range (e.g. heart rate out of bounds,
     * extreme sleep duration). Triggered by on-device detection in
     * `WatchHealthIngestionRepository` — no server round-trip required.
     *
     * @param context Application context
     * @param title Short title (e.g. "Frecuencia cardíaca elevada")
     * @param body Detailed body (e.g. "Tu frecuencia cardíaca promedio fue de 112 bpm")
     * @param severity "critical" -> MAX priority, anything else -> HIGH
     */
    fun showLocalAnomalyNotification(
        context: Context,
        title: String,
        body: String,
        severity: String = "warning"
    ) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val priority = if (severity == "critical") {
            NotificationCompat.PRIORITY_MAX
        } else {
            NotificationCompat.PRIORITY_HIGH
        }

        val intent = Intent(context, HealthMainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_vitals", true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_HR,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, HealthDiaryApp.CHANNEL_VITALS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(priority)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .build()

        notificationManager.notify(NOTIFICATION_ID_HR, notification)
        Log.i(TAG, "Showed local anomaly notification: $title (severity=$severity)")
    }
}
