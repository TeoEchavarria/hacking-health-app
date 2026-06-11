package com.samsung.android.health.sdk.sample.healthdiary.activity

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxTheme
import com.samsung.android.health.sdk.sample.healthdiary.views.PatientPairingScreen
import com.samsung.android.health.sdk.sample.healthdiary.wearable.ui.WatchOnboardingActivity
import dagger.hilt.android.AndroidEntryPoint

/**
 * Activity for patient pairing flow.
 * 
 * Patient generates and displays 6-digit code for caregiver to enter.
 * Polls backend every 3 seconds to detect when caregiver uses the code.
 * On success, navigates to main health dashboard.
 */
@AndroidEntryPoint
class PatientPairingActivity : ComponentActivity() {
    
    companion object {
        private const val TAG = "PatientPairingActivity"
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        Log.i(TAG, "PatientPairingActivity started")
        
        setContent {
            SandboxTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PatientPairingScreen(
                        onPairingSuccess = { pairingId, caregiverId, caregiverName ->
                            Log.i(TAG, "Pairing successful - ID: $pairingId, Caregiver: $caregiverName ($caregiverId)")
                            handlePairingSuccess(pairingId, caregiverId, caregiverName)
                        },
                        onBack = {
                            Log.i(TAG, "User cancelled pairing")
                            finish()
                        },
                        onSkip = {
                            Log.i(TAG, "User skipped pairing (testing mode)")
                            navigateToWatchOnboarding()
                        }
                    )
                }
            }
        }
    }
    
    /**
     * Handle successful pairing and navigate to watch onboarding.
     * After pairing with caregiver, patient needs to connect Galaxy Watch.
     */
    private fun handlePairingSuccess(pairingId: String, caregiverId: String, caregiverName: String) {
        // TODO: Save pairing info to local preferences if needed
        
        // Navigate to watch onboarding (patient needs to connect Galaxy Watch).
        // In v1 (FEATURE_WEARABLE off) skip the watch screen and go straight to Home.
        val onboardingTarget = if (com.samsung.android.health.sdk.sample.healthdiary.config.FeatureFlags.FEATURE_WEARABLE)
            WatchOnboardingActivity::class.java else HealthMainActivity::class.java
        val intent = Intent(this, onboardingTarget).apply {
            // Clear back stack
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK

            // Pass caregiver info
            putExtra("PAIRED_CAREGIVER_ID", caregiverId)
            putExtra("PAIRED_CAREGIVER_NAME", caregiverName)
            putExtra("PAIRING_ID", pairingId)
        }
        
        startActivity(intent)
        finish()
    }
    
    /**
     * Navigate to watch onboarding without pairing (testing mode).
     */
    private fun navigateToWatchOnboarding() {
        // v1 (FEATURE_WEARABLE off): no watch onboarding → go straight to Home.
        val target = if (com.samsung.android.health.sdk.sample.healthdiary.config.FeatureFlags.FEATURE_WEARABLE)
            WatchOnboardingActivity::class.java else HealthMainActivity::class.java
        val intent = Intent(this, target).apply {
            // Clear back stack
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        
        startActivity(intent)
        finish()
    }
}
