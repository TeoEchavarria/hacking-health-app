package com.samsung.android.health.sdk.sample.healthdiary

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.openwearables.health.sdk.OpenWearablesHealthSDK
import com.openwearables.health.sdk.OWLogLevel
import com.samsung.android.health.sdk.sample.healthdiary.config.ConfigInitializer
import com.samsung.android.health.sdk.sample.healthdiary.medication.MedicationSyncWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class HealthDiaryApp : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory

    companion object {
        const val CHANNEL_VITALS = "vitals_alerts"
        const val CHANNEL_MEDICATION = "medication_reminder"
        const val CHANNEL_MEDICATION_ALARM = "medication_alarm"
    }

    override fun onCreate() {
        super.onCreate()
        // Initialize all configuration modules early in app lifecycle
        // This ensures config is available for Services, BroadcastReceivers, etc.
        ConfigInitializer.initialize(this)
        
        // Create notification channels
        createNotificationChannels()
        
        // Initialize OpenWearables SDK
        initializeOpenWearablesSDK()

        // Sync medications and schedule grouped alarms (one-shot + periodic safety net).
        MedicationSyncWorker.enqueueOnce(this)
        MedicationSyncWorker.enqueuePeriodic(this)
    }
    
    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(NotificationManager::class.java)
            
            // Vitals alerts channel (high priority for health alerts)
            val vitalsChannel = NotificationChannel(
                CHANNEL_VITALS,
                "Vitals Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Critical health alerts for blood pressure and heart rate"
                enableVibration(true)
                enableLights(true)
            }
            notificationManager.createNotificationChannel(vitalsChannel)
            
            Log.i("HealthDiaryApp", "Created notification channel: $CHANNEL_VITALS")

            // Medication reminders channel (heads-up for scheduled pill alarms)
            val medicationChannel = NotificationChannel(
                CHANNEL_MEDICATION,
                "Recordatorios de medicamentos",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alarmas agrupadas para tomar tus medicamentos a tiempo"
                enableVibration(true)
                enableLights(true)
            }
            notificationManager.createNotificationChannel(medicationChannel)
            Log.i("HealthDiaryApp", "Created notification channel: $CHANNEL_MEDICATION")

            // Medication ALARM channel — rings like a clock alarm (alarm sound on
            // the ALARM stream + vibration) for the full-screen pill reminder.
            // It is a SEPARATE channel id so its alarm sound/importance take
            // effect even on devices where the older medication_reminder channel
            // already exists (channels are immutable once created).
            val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val alarmAudioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val medicationAlarmChannel = NotificationChannel(
                CHANNEL_MEDICATION_ALARM,
                "Alarma de medicamentos",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Suena como alarma cuando es hora de tomar un medicamento"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 700, 600, 700, 600)
                enableLights(true)
                setSound(alarmSound, alarmAudioAttributes)
                setBypassDnd(true)
            }
            notificationManager.createNotificationChannel(medicationAlarmChannel)
            Log.i("HealthDiaryApp", "Created notification channel: $CHANNEL_MEDICATION_ALARM")
        }
    }
    
    private fun initializeOpenWearablesSDK() {
        try {
            val sdk = OpenWearablesHealthSDK.initialize(this)
            
            // Configure log level based on build type
            sdk.logLevel = if (BuildConfig.DEBUG) OWLogLevel.DEBUG else OWLogLevel.NONE
            
            // Set up log listener
            sdk.logListener = { message ->
                Log.d("OpenWearablesSDK", message)
            }
            
            // Set up auth error listener
            sdk.authErrorListener = { statusCode, message ->
                Log.e("OpenWearablesSDK", "Auth error ($statusCode): $message")
            }
            
            // Configure with OpenWearables server host
            // Production: https://hh-openwearables.fly.dev
            // For local: http://10.0.2.2:8000 (emulator) or http://localhost:8000
            val owHost = "https://hh-openwearables.fly.dev"
            val shouldAutoRestore = sdk.configure(owHost)
            
            Log.i("HealthDiaryApp", "OpenWearables SDK initialized with host: $owHost (autoRestore=$shouldAutoRestore)")
        } catch (e: Exception) {
            Log.e("HealthDiaryApp", "Failed to initialize OpenWearables SDK", e)
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
