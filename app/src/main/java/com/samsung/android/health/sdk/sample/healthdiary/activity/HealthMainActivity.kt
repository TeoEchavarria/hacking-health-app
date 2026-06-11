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
import androidx.compose.runtime.remember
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
import com.samsung.android.health.sdk.sample.healthdiary.utils.AppConstants
import com.samsung.android.health.sdk.sample.healthdiary.utils.TokenManager
import com.samsung.android.health.sdk.sample.healthdiary.utils.SessionInitializer
import com.samsung.android.health.sdk.sample.healthdiary.utils.resolveException
import com.samsung.android.health.sdk.sample.healthdiary.utils.showErrorToast
import com.samsung.android.health.sdk.sample.healthdiary.utils.showToast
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
        
        // (Training reminder scheduler removed in v1 — fitness/training feature deleted.)

        // Wearable (Wear OS) services — gated behind FEATURE_WEARABLE. v1 has no
        // watch emitting, so we skip the persistent watch service and the
        // connection monitor. Flip the flag in config/FeatureFlags.kt to re-enable;
        // the manifest-declared wearable services stay in place but inert.
        if (com.samsung.android.health.sdk.sample.healthdiary.config.FeatureFlags.FEATURE_WEARABLE) {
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
        } // end FEATURE_WEARABLE gate
        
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
                        // Role-based UI fork: patients (adultos mayores) get the
                        // simplified voice-first screen; caregivers (and unknown
                        // role) get the full caregiver UI. Computed once per
                        // activity creation — role changes restart this activity.
                        val isPatient = remember { isPatientRole() }
                        if (isPatient) {
                            com.samsung.android.health.sdk.sample.healthdiary.views.patient.PatientApp()
                        } else {
                            NavGraph()

                            // Update Dialog (caregiver UI only)
                            val updateViewModel: UpdateViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
                            UpdateDialog(
                                viewModel = updateViewModel,
                                onDismiss = { /* Dialog handles dismiss internally or we can do something here */ }
                            )
                        }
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

        observeSyncState()
        requestRuntimePermissions()
    }

    /**
     * Decide which UI to show after login.
     *
     * Patients (adultos mayores) get the simplified voice-first screen
     * ([com.samsung.android.health.sdk.sample.healthdiary.views.patient.PatientApp]);
     * caregivers — and any unknown/none role — get the full caregiver UI
     * ([com.samsung.android.health.sdk.sample.healthdiary.views.NavGraph]).
     *
     * Primary source is the backend-derived role cached by [SessionInitializer]
     * (from GET /pairing/me). It falls back to the locally selected role when
     * the backend role isn't known yet (e.g. right after first role selection,
     * before relationships finish loading).
     */
    private fun isPatientRole(): Boolean {
        // A dedicated build flavor can hard-lock the role (separate
        // caregiver/patient APKs). "auto" defers to the backend-derived role.
        when (BuildConfig.APP_ROLE) {
            "patient" -> return true
            "caregiver" -> return false
        }
        return when (SessionInitializer.getUserRole()) {
            "patient" -> true
            "caregiver" -> false
            else -> com.samsung.android.health.sdk.sample.healthdiary.data.domain.UserRole
                .getFromPreferences(this) ==
                com.samsung.android.health.sdk.sample.healthdiary.data.domain.UserRole.PATIENT
        }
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
        // Health-sensor permissions are only relevant to the patient (who wears
        // the watch / shares health data). The caregiver build never asks for them.
        if (BuildConfig.APP_ROLE != "caregiver") {
            if (checkSelfPermission(android.Manifest.permission.BODY_SENSORS) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED) {
                permissionsNeeded.add(android.Manifest.permission.BODY_SENSORS)
            }
            if (checkSelfPermission(android.Manifest.permission.ACTIVITY_RECOGNITION) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED) {
                permissionsNeeded.add(android.Manifest.permission.ACTIVITY_RECOGNITION)
            }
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

        // OpenWearables (Health Connect) lifecycle — patient only. The caregiver
        // never connects health data, so we don't drive the SDK (which is what
        // prompts for Health Connect permissions).
        if (BuildConfig.APP_ROLE != "caregiver") {
            openWearablesViewModel.setActivity(this)
            openWearablesViewModel.onForeground()
        }
    }

    override fun onStop() {
        super.onStop()

        // OpenWearables (Health Connect) lifecycle — patient only (see onResume).
        if (BuildConfig.APP_ROLE != "caregiver") {
            openWearablesViewModel.onBackground()
            openWearablesViewModel.setActivity(null)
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

}
