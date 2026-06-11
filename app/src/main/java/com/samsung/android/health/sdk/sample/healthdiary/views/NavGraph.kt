package com.samsung.android.health.sdk.sample.healthdiary.views

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.compose.runtime.remember
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavType
import com.samsung.android.health.sdk.sample.healthdiary.activity.LoginActivity
import com.samsung.android.health.sdk.sample.healthdiary.repository.DocumentRepository
import kotlinx.coroutines.launch

sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Profile : Screen("profile")
    object Logs : Screen("logs")
    object Settings : Screen("settings")
    object WatchOnboarding : Screen("watch_onboarding")
    object HeartRateHistory : Screen("heart_rate_history")
    object StepsHistory : Screen("steps_history")
    object SleepHistory : Screen("sleep_history")
    object BPHistory : Screen("bp_history")
    data class BPHistoryForPatient(val patientId: String) : Screen("bp_history/$patientId") {
        companion object { const val ROUTE = "bp_history/{patientId}" }
    }
    object OpenWearables : Screen("open_wearables")
    object AddMedication : Screen("add_medication")
    data class AddMedicationForPatient(val patientId: String) : Screen("add_medication/$patientId")
    data class EditMedication(val medicationId: String) : Screen("edit_medication/$medicationId") {
        companion object { const val ROUTE = "edit_medication/{medicationId}" }
    }
    object SandboxGallery : Screen("sandbox_gallery")
    object SharedMap : Screen("shared_map")
}

@Composable
fun NavGraph() {
    val navController = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val documentRepository = DocumentRepository(context)
    
    // Check for deep-link intent (e.g., from notification)
    val activity = remember { 
        (context as? androidx.activity.ComponentActivity)
    }
    LaunchedEffect(Unit) {
        activity?.intent?.let { intent ->
            if (intent.getBooleanExtra("open_bp_history", false)) {
                // If a patient_id is attached (caregiver notification), open
                // that patient's history. Otherwise default to the user's own.
                val targetPatientId = intent.getStringExtra("patient_id")
                if (!targetPatientId.isNullOrBlank()) {
                    navController.navigate(Screen.BPHistoryForPatient(targetPatientId).route)
                } else {
                    navController.navigate(Screen.BPHistory.route)
                }
                // Consume the extras so they don't re-trigger on recomposition
                intent.removeExtra("open_bp_history")
                intent.removeExtra("patient_id")
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            scope.launch {
                documentRepository.saveDocument(it)
                // Optionally navigate to logs or show snackbar
                navController.navigate(Screen.Logs.route)
            }
        }
    }

    NavHost(navController = navController, startDestination = Screen.Home.route) {
        composable(Screen.Home.route) {
            MainScaffold(
                onNavigateToSettings = { navController.navigate(Screen.WatchOnboarding.route) },
                onNavigateToProfile = { navController.navigate(Screen.Profile.route) },
                onNavigateToHeartRateHistory = { navController.navigate(Screen.HeartRateHistory.route) },
                onNavigateToBPHistory = { patientId ->
                    if (patientId.isNullOrBlank()) {
                        navController.navigate(Screen.BPHistory.route)
                    } else {
                        navController.navigate(Screen.BPHistoryForPatient(patientId).route)
                    }
                },
                onNavigateToStepsHistory = { navController.navigate(Screen.StepsHistory.route) },
                onNavigateToSleepHistory = { navController.navigate(Screen.SleepHistory.route) },
                onNavigateToAddMedication = { navController.navigate(Screen.AddMedication.route) },
                onNavigateToEditMedication = { medicationId ->
                    navController.navigate(Screen.EditMedication(medicationId).route)
                },
                // "Reto Diario" hidden per product decision (cognitive games removed).
                // onNavigateToDailyChallenge = { navController.navigate(Screen.DailyChallenge.route) },
                onNavigateToSharedMap = { navController.navigate(Screen.SharedMap.route) },
                onLogout = {
                    // Navigate to LoginActivity and clear task stack
                    val intent = Intent(context, LoginActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    context.startActivity(intent)
                    // Finish current activity
                    activity?.finish()
                }
            )
        }
        
        // Profile Screen
        composable(Screen.Profile.route) {
            ProfileScreen(
                onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                onNavigateToNotifications = { 
                    // TODO: Navigate to notifications screen when implemented
                },
                onNavigateToSecurity = { 
                    // TODO: Navigate to security screen when implemented
                },
                onNavigateToLogs = { navController.navigate(Screen.Settings.route) },
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        composable(Screen.Logs.route) {
            LogsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        composable(Screen.Settings.route) {
            SettingsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        // Watch Onboarding Screen
        composable(Screen.WatchOnboarding.route) {
            com.samsung.android.health.sdk.sample.healthdiary.wearable.ui.WatchOnboardingScreen(
                onComplete = { navController.popBackStack() },
                onSkip = { navController.popBackStack() }
            )
        }
        
        // OpenWearables Health Connect Screen
        composable(Screen.OpenWearables.route) {
            OpenWearablesScreen()
        }
        
        // Health Metric History Screens
        composable(Screen.HeartRateHistory.route) {
            HeartRateHistoryScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        composable(Screen.StepsHistory.route) {
            StepsHistoryScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        composable(Screen.SleepHistory.route) {
            SleepHistoryScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        composable(Screen.BPHistory.route) {
            BloodPressureHistoryScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // Caregiver view of a specific patient's BP history.
        composable(
            route = Screen.BPHistoryForPatient.ROUTE,
            arguments = listOf(
                navArgument("patientId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val pid = backStackEntry.arguments?.getString("patientId")
            BloodPressureHistoryScreen(
                onNavigateBack = { navController.popBackStack() },
                patientId = pid
            )
        }

        // Add Medication Screen
        composable(Screen.AddMedication.route) {
            AddMedicationScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        // Add Medication for Patient (caregiver mode)
        composable(
            route = "add_medication/{patientId}",
            arguments = listOf(
                navArgument("patientId") {
                    type = NavType.StringType
                }
            )
        ) { backStackEntry ->
            val patientId = backStackEntry.arguments?.getString("patientId")
            AddMedicationScreen(
                onNavigateBack = { navController.popBackStack() },
                patientId = patientId
            )
        }

        // Edit existing medication (swipe-right gesture on a reminder card)
        composable(
            route = Screen.EditMedication.ROUTE,
            arguments = listOf(
                navArgument("medicationId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val mid = backStackEntry.arguments?.getString("medicationId")
            AddMedicationScreen(
                onNavigateBack = { navController.popBackStack() },
                medicationId = mid
            )
        }
        
        // Sandbox Gallery - Debug only (route always registered for navigation stability)
        composable(Screen.SandboxGallery.route) {
            if (com.samsung.android.health.sdk.sample.healthdiary.BuildConfig.DEBUG) {
                SandboxGalleryScreen(
                    onNavigateBack = { navController.popBackStack() }
                )
            } else {
                // In release builds, navigate back if someone somehow reaches this route
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    navController.popBackStack()
                }
            }
        }
        
        // Shared Map Screen
        composable(Screen.SharedMap.route) {
            SharedMapScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
