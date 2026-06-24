package com.samsung.android.health.sdk.sample.healthdiary.views.patient

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.samsung.android.health.sdk.sample.healthdiary.components.AiInteractionButton
import com.samsung.android.health.sdk.sample.healthdiary.components.BPVoiceFlow.BPVoiceFlowDialog
import com.samsung.android.health.sdk.sample.healthdiary.components.EmergencyButton
import com.samsung.android.health.sdk.sample.healthdiary.components.MedTakeConfirmSection
import com.samsung.android.health.sdk.sample.healthdiary.components.PatientMedicationsDialog
import com.samsung.android.health.sdk.sample.healthdiary.repository.BiometricEventRepository
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxBackground
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxOnSurfaceVariant
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxPrimary
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxSuccessDark
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.BloodPressureVoiceViewModel
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.HealthViewModelFactory
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.HomeViewModel
import com.samsung.android.health.sdk.sample.healthdiary.views.AddMedicationScreen
import com.samsung.android.health.sdk.sample.healthdiary.views.ProfileScreen
import com.samsung.android.health.sdk.sample.healthdiary.wearable.ui.WatchOnboardingActivity
import kotlinx.coroutines.launch

/**
 * Emergency phone number dialed by the "Urgencia" button.
 *
 * TODO(product): confirm the target market / number. "123" is Colombia's
 * single emergency line. Uses ACTION_DIAL (never auto-calls) so the elder
 * always confirms in the phone app.
 */
private const val EMERGENCY_NUMBER = "123"

/**
 * Interfaz simplificada del ADULTO MAYOR (paciente).
 *
 * Deliberadamente mínima y centrada en la voz:
 *  - "Escuchar": registrar la presión arterial hablando (reutiliza el flujo de
 *    voz existente, [BloodPressureVoiceViewModel] + [BPVoiceFlowDialog]).
 *  - "Conectar mi reloj": emparejar/configurar el wearable ([WatchOnboardingActivity]).
 *  - "Urgencia": botón prominente que avisa al cuidador y abre el marcador.
 *  - Avatar de perfil: el paciente ve quién lo cuida y su cuenta ([ProfileScreen]),
 *    donde también puede cerrar sesión.
 *
 * El cuidador usa la UI completa
 * ([com.samsung.android.health.sdk.sample.healthdiary.views.NavGraph]). La
 * bifurcación por rol ocurre en
 * [com.samsung.android.health.sdk.sample.healthdiary.activity.HealthMainActivity].
 */
@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PatientApp(
    homeViewModel: HomeViewModel = viewModel(),
    bpVoiceViewModel: BloodPressureVoiceViewModel = viewModel(
        factory = HealthViewModelFactory(LocalContext.current)
    )
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val emergencyRepository = remember { BiometricEventRepository(context) }

    val homeUiState by homeViewModel.uiState.collectAsState()
    val userName = homeUiState.userProfile.name.split(" ").firstOrNull() ?: ""

    val bpVoiceState by bpVoiceViewModel.uiState.collectAsState()

    val audioPermissionState = rememberPermissionState(Manifest.permission.RECORD_AUDIO)
    var pendingStartListening by remember { mutableStateOf(false) }
    var showEmergencyConfirm by remember { mutableStateOf(false) }
    var showProfile by remember { mutableStateOf(false) }

    // Medicamentos (sin voz): popup de lista + formulario de alta/edición.
    var showMedList by remember { mutableStateOf(false) }
    var showMedForm by remember { mutableStateOf(false) }
    var editMedId by remember { mutableStateOf<String?>(null) }

    // Start listening once the microphone permission has been granted.
    LaunchedEffect(audioPermissionState.status.isGranted, pendingStartListening) {
        if (audioPermissionState.status.isGranted && pendingStartListening) {
            pendingStartListening = false
            bpVoiceViewModel.startListening()
        }
    }

    if (showMedForm) {
        // Alta/edición de medicamento — reutiliza el mismo formulario que el
        // cuidador (con autocompletado del nombre). El back del sistema vuelve
        // al popup de la lista en vez de salir de la app.
        BackHandler {
            showMedForm = false
            showMedList = true
        }
        AddMedicationScreen(
            onNavigateBack = {
                showMedForm = false
                showMedList = true
            },
            medicationId = editMedId
        )
    } else if (showProfile) {
        // Patient view of their profile: who is caring for them, account, logout.
        ProfileScreen(
            onNavigateBack = { showProfile = false }
        )
    } else {
        val showBPDialog = bpVoiceState.isListening ||
            bpVoiceState.isUploading ||
            bpVoiceState.isParsing ||
            bpVoiceState.showLowConfidenceDialog ||
            bpVoiceState.showCrisisDialog ||
            bpVoiceState.showSuccessDialog ||
            bpVoiceState.error != null

        Scaffold(
            containerColor = SandboxBackground,
            topBar = {
                TopAppBar(
                    title = {},
                    navigationIcon = {
                        // Profile avatar: see caregiver info / account / logout.
                        IconButton(onClick = { showProfile = true }) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Perfil",
                                tint = SandboxPrimary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Medicamentos: ver, añadir y editar (sin voz). Verde, arriba,
                // con símbolo de pastilla.
                Button(
                    onClick = { showMedList = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SandboxSuccessDark)
                ) {
                    Icon(imageVector = Icons.Default.Medication, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Medicamentos",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                // "Escuchar" — primary voice action (record blood pressure).
                AiInteractionButton(
                    userName = userName,
                    isListening = bpVoiceState.isListening,
                    onTap = {
                        if (audioPermissionState.status.isGranted) {
                            bpVoiceViewModel.startListening()
                        } else {
                            pendingStartListening = true
                            audioPermissionState.launchPermissionRequest()
                        }
                    }
                )

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "Pulsa el botón y di tu presión.\n" +
                        "Por ejemplo: \"Mi presión es 120 sobre 80\".",
                    style = MaterialTheme.typography.titleMedium,
                    color = SandboxOnSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.weight(1f))

                // Wearable setup lives in the patient UI (the watch is worn by the elder).
                // Hidden in v1 behind FEATURE_WEARABLE (config/FeatureFlags.kt).
                if (com.samsung.android.health.sdk.sample.healthdiary.config.FeatureFlags.FEATURE_WEARABLE) {
                OutlinedButton(
                    onClick = {
                        val intent = Intent(context, WatchOnboardingActivity::class.java).apply {
                            putExtra(WatchOnboardingActivity.EXTRA_FROM_SETTINGS, true)
                        }
                        context.startActivity(intent)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Watch,
                        contentDescription = null,
                        tint = SandboxPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Conectar mi reloj",
                        fontWeight = FontWeight.SemiBold
                    )
                }
                } // end FEATURE_WEARABLE gate

                Spacer(modifier = Modifier.height(12.dp))

                // "Confirmar mis tomas" — sin voz: abre una pantalla grande con
                // las pendientes de la franja actual, las lee en voz alta y
                // registra la toma con un único botón grande "Confirmar".
                MedTakeConfirmSection()

                Spacer(modifier = Modifier.height(12.dp))

                // Prominent emergency action.
                EmergencyButton(
                    label = "URGENCIA",
                    onClick = { showEmergencyConfirm = true }
                )

                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        // Reuses the existing, robust BP voice flow (record → transcribe →
        // validate → confirm → save). No changes to the flow itself.
        if (showBPDialog) {
            BPVoiceFlowDialog(
                state = bpVoiceState,
                onDismiss = { bpVoiceViewModel.resetState() },
                onRetry = { bpVoiceViewModel.retryMeasurement() },
                onConfirm = { bpVoiceViewModel.confirmAndSubmit() },
                onEditValues = { s, d, p -> bpVoiceViewModel.editValues(s, d, p) },
                onOpenLanguageSettings = { bpVoiceViewModel.openLanguageSettings() },
                onStopRecording = { bpVoiceViewModel.stopRecording() }
            )
        }

        if (showEmergencyConfirm) {
            AlertDialog(
                onDismissRequest = { showEmergencyConfirm = false },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                title = { Text("¿Necesitas ayuda urgente?", fontWeight = FontWeight.Bold) },
                text = { Text("Se avisará a tu cuidador y se abrirá el teléfono para llamar a urgencias ($EMERGENCY_NUMBER).") },
                confirmButton = {
                    TextButton(onClick = {
                        showEmergencyConfirm = false
                        // Notify the caregiver(s) in the background — this must never
                        // block the call, which is the priority in an emergency.
                        scope.launch {
                            emergencyRepository.sendManualAlert(
                                message = "🚨 Botón de urgencia activado"
                            )
                        }
                        // Open the dialer (ACTION_DIAL never auto-calls).
                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$EMERGENCY_NUMBER"))
                        context.startActivity(intent)
                    }) {
                        Text("Llamar", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showEmergencyConfirm = false }) { Text("Cancelar") }
                }
            )
        }

        // Popup "Medicamentos": lista de los actuales + añadir/editar (sin voz).
        if (showMedList) {
            PatientMedicationsDialog(
                onAdd = {
                    showMedList = false
                    editMedId = null
                    showMedForm = true
                },
                onEdit = { id ->
                    showMedList = false
                    editMedId = id
                    showMedForm = true
                },
                onDismiss = { showMedList = false }
            )
        }
    }
}
