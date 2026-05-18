/*
 * Copyright (C) 2024 Samsung Electronics Co., Ltd. All rights reserved
 */
package com.samsung.android.health.sdk.sample.healthdiary.activity

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.databinding.DataBindingUtil
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import android.view.LayoutInflater
import com.samsung.android.health.sdk.sample.healthdiary.R
import com.samsung.android.health.sdk.sample.healthdiary.config.ConfigInitializer
import com.samsung.android.health.sdk.sample.healthdiary.databinding.HealthMainBinding
import com.samsung.android.health.sdk.sample.healthdiary.databinding.ItemHealthMetricCardBinding
import com.samsung.android.health.sdk.sample.healthdiary.entries.HealthMetricCardUiState
import com.samsung.android.health.sdk.sample.healthdiary.utils.AppConstants
import com.samsung.android.health.sdk.sample.healthdiary.utils.TokenManager
import com.samsung.android.health.sdk.sample.healthdiary.utils.SessionInitializer
import com.samsung.android.health.sdk.sample.healthdiary.utils.resolveException
import com.samsung.android.health.sdk.sample.healthdiary.utils.showErrorToast
import com.samsung.android.health.sdk.sample.healthdiary.utils.showToast
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.HealthMainViewModel
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.HealthViewModelFactory
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.OpenWearablesViewModel
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.SyncViewModel
import com.samsung.android.health.sdk.sample.healthdiary.views.NavGraph
import com.samsung.android.sdk.health.data.helper.SdkVersion
import com.samsung.android.sdk.health.data.permission.AccessType
import com.samsung.android.sdk.health.data.permission.Permission
import com.samsung.android.sdk.health.data.request.DataTypes
import kotlinx.coroutines.launch
import com.samsung.android.health.sdk.sample.healthdiary.utils.TelemetryLogger
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.google.gson.Gson
import androidx.work.ExistingPeriodicWorkPolicy
import com.samsung.android.health.sdk.sample.healthdiary.BuildConfig
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.samsung.android.health.sdk.sample.healthdiary.update.worker.UpdateWorker
import com.samsung.android.health.sdk.sample.healthdiary.worker.HealthSyncWorker
import com.samsung.android.health.sdk.sample.healthdiary.worker.SyncPollingWorker
import com.samsung.android.health.sdk.sample.healthdiary.worker.TokenRefreshWorker
import java.util.concurrent.TimeUnit
import com.samsung.android.health.sdk.sample.healthdiary.update.ui.UpdateDialog
import com.samsung.android.health.sdk.sample.healthdiary.update.ui.UpdateViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class HealthMainActivity : AppCompatActivity() {

    private val healthMainViewModel: HealthMainViewModel by viewModels()
    private lateinit var syncViewModel: SyncViewModel
    private val openWearablesViewModel: OpenWearablesViewModel by viewModels()
    private val debugGson = Gson()

    companion object {
        private const val REQUEST_CODE_HEALTH_PERMISSIONS = 1001
    }

    // #region agent log
    private fun debugLog(hypothesisId: String, message: String, data: Map<String, Any?> = emptyMap()) {
        // Debug logging - only outputs to Logcat in debug builds
        if (BuildConfig.DEBUG) {
            try {
                val payload = mapOf(
                    "sessionId" to "debug-session",
                    "runId" to "pre-fix",
                    "hypothesisId" to hypothesisId,
                    "location" to "HealthMainActivity.kt",
                    "message" to message,
                    "data" to data,
                    "timestamp" to System.currentTimeMillis()
                )
                Log.d("DebugLog", debugGson.toJson(payload))
            } catch (_: Exception) {
                // best-effort logging only
            }
        }
    }
    // #endregion

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Initialize app configuration (habits, routines, etc.)
        ConfigInitializer.initialize(this)
        
        // Schedule background update check
        val updateRequest = PeriodicWorkRequestBuilder<UpdateWorker>(24, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(applicationContext).enqueueUniquePeriodicWork(
            "UpdateCheck",
            ExistingPeriodicWorkPolicy.KEEP,
            updateRequest
        )
        
        // Schedule periodic health data sync (every 15 min)
        HealthSyncWorker.schedule(applicationContext)
        
        // Start polling for on-demand sync requests from caregivers (every 1 min)
        SyncPollingWorker.start(applicationContext)

        // Verificar autenticación antes de continuar
        // #region agent log
        debugLog("H1", "HealthMainActivity.onCreate entry")
        // #endregion
        TokenManager.initialize(this)
        SessionInitializer.initialize(this)
        // #region agent log
        debugLog("H1", "TokenManager and SessionInitializer initialized")
        // #endregion
        
        // Check session validity with sliding session support
        if (TokenManager.isSessionExpired()) {
            // #region agent log
            debugLog("H1", "Session expired (no token, 30+ days inactive, or token expired without refresh)")
            // #endregion
            val intent = Intent(this, LoginActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
            return
        }
        
        // Update last activity timestamp for sliding session
        TokenManager.updateLastActivity()
        // #region agent log
        debugLog("H1", "Last activity updated for sliding session")
        // #endregion
        
        // If token is expired but we have a refresh token, trigger immediate refresh
        if (TokenManager.isTokenExpired() && !TokenManager.getRefreshToken().isNullOrBlank()) {
            // #region agent log
            debugLog("H1", "Token expired but refresh token available, triggering proactive refresh")
            // #endregion
            TokenRefreshWorker.triggerNow(applicationContext)
        }
        
        // Schedule proactive token refresh worker (keeps session alive for 30+ days)
        TokenRefreshWorker.schedule(applicationContext)

        // Ensure the current FCM token is registered with the backend.
        // `onNewToken` only fires on rotation/first install, so we proactively
        // sync the token here so caregivers reliably receive push notifications.
        com.samsung.android.health.sdk.sample.healthdiary.service.HealthMessagingService
            .registerCurrentTokenWithBackend(applicationContext)
        
        // Load caregiver-patient relationships (non-blocking)
        // This ensures the relationship persists and is restored on login
        lifecycleScope.launch {
            try {
                if (SessionInitializer.shouldRefreshRelationships()) {
                    debugLog("H1.5", "Loading relationships from backend...")
                    val success = SessionInitializer.loadRelationships()
                    debugLog("H1.5", "Relationships loaded", mapOf("success" to success))
                } else {
                    debugLog("H1.5", "Using cached relationships", 
                        mapOf("role" to SessionInitializer.getUserRole()))
                }
            } catch (e: Exception) {
                Log.e("HealthMainActivity", "Failed to load relationships", e)
                debugLog("H1.5", "Relationship loading failed", mapOf("error" to e.message))
            }
        }

        try {
            val factory = HealthViewModelFactory(this)
            syncViewModel = ViewModelProvider(this, factory)[SyncViewModel::class.java]
            // #region agent log
            debugLog("H2", "ViewModels initialized")
            // #endregion
        } catch (e: Exception) {
            // #region agent log
            debugLog("H2", "ViewModel init failed", mapOf("error" to e.javaClass.simpleName))
            // #endregion
            throw e
        }

        // Trigger flush of offline sensor data
        try {
            com.samsung.android.health.sdk.sample.healthdiary.data.repository.SensorRepository(applicationContext).scheduleUpload()
            // #region agent log
            debugLog("H3", "SensorRepository.scheduleUpload completed")
            // #endregion
        } catch (e: Exception) {
            // #region agent log
            debugLog("H3", "SensorRepository.scheduleUpload failed", mapOf("error" to e.javaClass.simpleName))
            // #endregion
            throw e
        }
        
        // Initialize upload resilience systems
        try {
            com.samsung.android.health.sdk.sample.healthdiary.worker.UploadHealthMonitor.initialize(applicationContext)
            com.samsung.android.health.sdk.sample.healthdiary.worker.UploadScheduler.ensurePeriodicSafetyNet(applicationContext)
            com.samsung.android.health.sdk.sample.healthdiary.worker.UploadWatchdog.start(applicationContext)
            Log.d("HealthMainActivity", "Upload resilience systems initialized")
            // #region agent log
            debugLog("H3", "Upload resilience systems initialized")
            // #endregion
        } catch (e: Exception) {
            // #region agent log
            debugLog("H3", "Upload resilience systems init failed", mapOf("error" to e.javaClass.simpleName))
            // #endregion
            throw e
        }
        
        // Initialize training reminder scheduler
        try {
            com.samsung.android.health.sdk.sample.healthdiary.training.TrainingReminderScheduler(applicationContext).scheduleAllReminders()
            Log.d("HealthMainActivity", "Training reminders scheduled")
            // #region agent log
            debugLog("H4", "Training reminders scheduled")
            // #endregion
        } catch (e: Exception) {
            // Do not crash the app if scheduling fails (e.g., missing exact alarm permission).
            debugLog("H4", "Training reminders scheduling failed", mapOf("error" to e.javaClass.simpleName))
            showToast(this, getString(R.string.training_reminder_permission_required))
        }

        // Start PhoneWearableService for persistent watch communication
        try {
            val serviceIntent = Intent(this, com.samsung.android.health.sdk.sample.healthdiary.wearable.PhoneWearableService::class.java)
            startForegroundService(serviceIntent)
            Log.d("HealthMainActivity", "PhoneWearableService started from MainActivity")
            // #region agent log
            debugLog("H4", "PhoneWearableService started")
            // #endregion
        } catch (e: Exception) {
            // #region agent log
            debugLog("H4", "PhoneWearableService start failed", mapOf("error" to e.javaClass.simpleName))
            // #endregion
            throw e
        }
        
        // Initialize DeviceConnectionMonitor for real-time connection state tracking
        try {
            com.samsung.android.health.sdk.sample.healthdiary.wearable.DeviceConnectionMonitor.initialize(applicationContext)
            Log.d("HealthMainActivity", "DeviceConnectionMonitor initialized")
            // #region agent log
            debugLog("H4", "DeviceConnectionMonitor initialized")
            // #endregion
        } catch (e: Exception) {
            // #region agent log
            debugLog("H4", "DeviceConnectionMonitor init failed", mapOf("error" to e.javaClass.simpleName))
            // #endregion
            // Non-fatal: app can still function without real-time monitoring
            Log.w("HealthMainActivity", "DeviceConnectionMonitor initialization failed", e)
        }
        
        // Log app startup to TelemetryLogger
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val timestamp = sdf.format(Date())
        TelemetryLogger.log(
            "PHONE",
            "App Started",
            "[$timestamp] Health Diary app initialized. Waiting for watch data. Upload interval: 3 minutes."
        )

        // Set Compose Content
        try {
            setContent {
                com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = Color.White
                    ) {
                        NavGraph()
                        
                        // Update Dialog
                        val updateViewModel: UpdateViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
                        UpdateDialog(
                            viewModel = updateViewModel,
                            onDismiss = { /* Dialog handles dismiss internally or we can do something here */ }
                        )
                    }
                }
            }
            // #region agent log
            debugLog("H5", "setContent completed")
            // #endregion
        } catch (e: Exception) {
            // #region agent log
            debugLog("H5", "setContent failed", mapOf("error" to e.javaClass.simpleName))
            // #endregion
            throw e
        }

        /** Show toast on exception occurrence **/

        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                healthMainViewModel.exceptionResponse.collect { exception ->
                    if(exception.message != "Default"){
                        showErrorToast(this@HealthMainActivity, exception)
                        resolveException(exception, this@HealthMainActivity)
                    }
                }
            }
        }

        collectResponse()
        observeSyncState()
        requestRuntimePermissions()
    }

    /**
     * Request POST_NOTIFICATIONS (Android 13+) and BODY_SENSORS at runtime,
     * so the app can display watch-based health alerts as local OS notifications.
     */
    private fun requestRuntimePermissions() {
        val permissionsNeeded = mutableListOf<String>()

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED) {
                permissionsNeeded.add(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (checkSelfPermission(android.Manifest.permission.BODY_SENSORS) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED) {
            permissionsNeeded.add(android.Manifest.permission.BODY_SENSORS)
        }
        if (checkSelfPermission(android.Manifest.permission.ACTIVITY_RECOGNITION) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED) {
            permissionsNeeded.add(android.Manifest.permission.ACTIVITY_RECOGNITION)
        }

        if (permissionsNeeded.isNotEmpty()) {
            requestPermissions(permissionsNeeded.toTypedArray(), REQUEST_CODE_HEALTH_PERMISSIONS)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_HEALTH_PERMISSIONS) {
            val notifIdx = permissions.indexOf(android.Manifest.permission.POST_NOTIFICATIONS)
            if (notifIdx != -1 && grantResults[notifIdx] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                Log.i("HealthMainActivity", "POST_NOTIFICATIONS permission granted")
            }
        }
    }

    private fun checkBatteryOptimizations() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            val packageName = packageName
            val pm = getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                val intent = Intent().apply {
                    action = android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                    data = android.net.Uri.parse("package:$packageName")
                }
                startActivity(intent)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        healthMainViewModel.refreshMetricCards()
        
        // OpenWearables SDK lifecycle
        openWearablesViewModel.setActivity(this)
        openWearablesViewModel.onForeground()
    }

    override fun onStop() {
        super.onStop()
        healthMainViewModel.setDefaultValueToExceptionResponse()
        
        // OpenWearables SDK lifecycle
        openWearablesViewModel.onBackground()
        openWearablesViewModel.setActivity(null)
    }

    private fun launchRespectiveActivity(activityId: Int) {
        val intent = when (activityId) {
            AppConstants.NUTRITION_ACTIVITY -> Intent(this, NutritionActivity::class.java)
            AppConstants.STEP_ACTIVITY -> Intent(this, StepActivity::class.java)
            AppConstants.HEART_RATE_ACTIVITY -> Intent(this, HeartRateActivity::class.java)
            AppConstants.SLEEP_ACTIVITY -> Intent(this, SleepActivity::class.java)
            AppConstants.EXERCISE_ACTIVITY -> Intent(this, ExerciseActivity::class.java)
            AppConstants.EXERCISE_LOCATION_ACTIVITY -> Intent(this, ExerciseLocationActivity::class.java)
            AppConstants.SKIN_TEMPERATURE_ACTIVITY -> Intent(this, SkinTemperatureActivity::class.java)
            AppConstants.BLOOD_OXYGEN_ACTIVITY -> Intent(this, BloodOxygenActivity::class.java)
            AppConstants.ACTIVITY_SUMMARY_ACTIVITY -> Intent(this, ActivitySummaryActivity::class.java)
            AppConstants.FLOORS_CLIMBED_ACTIVITY -> Intent(this, FloorsClimbedActivity::class.java)
            AppConstants.BLOOD_GLUCOSE_ACTIVITY -> Intent(this, BloodGlucoseActivity::class.java)
            AppConstants.BLOOD_PRESSURE_ACTIVITY -> Intent(this, BloodPressureActivity::class.java)
            AppConstants.BODY_COMPOSITION_ACTIVITY -> Intent(this, BodyCompositionActivity::class.java)
            AppConstants.SLEEP_GOAL_ACTIVITY -> Intent(this, SleepGoalActivity::class.java)
            AppConstants.STEPS_GOAL_ACTIVITY -> Intent(this, StepsGoalActivity::class.java)
            AppConstants.ACTIVE_CALORIES_GOAL_ACTIVITY -> Intent(this, ActiveCaloriesGoalActivity::class.java)
            AppConstants.ACTIVE_TIME_GOAL_ACTIVITY -> Intent(this, ActiveTimeGoalActivity::class.java)
            AppConstants.WATER_INTAKE_ACTIVITY -> Intent(this, WaterIntakeActivity::class.java)
            AppConstants.WATER_INTAKE_GOAL_ACTIVITY -> Intent(this, WaterIntakeGoalActivity::class.java)
            AppConstants.NUTRITION_GOAL_ACTIVITY -> Intent(this, NutritionGoalActivity::class.java)
            AppConstants.ENERGY_SCORE_ACTIVITY -> Intent(this, EnergyScoreActivity::class.java)
            AppConstants.USER_PROFILE_ACTIVITY -> Intent(this, UserProfileActivity::class.java)
            AppConstants.BODY_TEMPERATURE_ACTIVITY -> Intent(this, BodyTemperatureActivity::class.java)
            else -> null
        }
        if (intent != null) {
            startActivity(intent)
        }
    }
    
    private fun showSyncDialog() {
        val options = arrayOf(
            getString(R.string.sync_all),
            getString(R.string.sync_health),
            getString(R.string.sync_food)
        )
        
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(getString(R.string.sync_data))
            .setItems(options) { _, which ->
                when (which) {
                    0 -> syncViewModel.syncAll()
                    1 -> syncViewModel.syncHealth()
                    2 -> syncViewModel.syncFood()
                }
            }
            .setNegativeButton(getString(R.string.ok), null)
            .show()
    }
    
    private fun observeSyncState() {
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                syncViewModel.syncState.collect { state ->
                    when (state) {
                        is SyncViewModel.SyncState.Idle -> {
                            // Do nothing
                        }
                        is SyncViewModel.SyncState.Loading -> {
                            showToast(this@HealthMainActivity, getString(R.string.sync_in_progress))
                        }
                        is SyncViewModel.SyncState.Success -> {
                            val response = state.response
                            val message = buildString {
                                append(getString(R.string.sync_success))
                                append("\n")
                                append(getString(R.string.sync_items_health, response.syncedItems.health))
                                append("\n")
                                append(getString(R.string.sync_items_food, response.syncedItems.food))
                            }
                            showToast(this@HealthMainActivity, message)
                            syncViewModel.resetState()
                        }
                        is SyncViewModel.SyncState.Error -> {
                            val errorMsg = state.message
                            showToast(this@HealthMainActivity, "${getString(R.string.sync_error)}: $errorMsg")
                            syncViewModel.resetState()
                        }
                    }
                }
            }
        }
    }

    private fun collectResponse() {
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                /**  Handle response of permission request */
                healthMainViewModel.permissionResponse.collect { result ->
                    if (result.first == AppConstants.SUCCESS) {
                        launchRespectiveActivity(result.second)
                    } else if (result.first != AppConstants.WAITING) {
                        showToast(this@HealthMainActivity, result.first)
                    }
                    healthMainViewModel.resetPermissionResponse()
                }
            }
        }
    }
}
