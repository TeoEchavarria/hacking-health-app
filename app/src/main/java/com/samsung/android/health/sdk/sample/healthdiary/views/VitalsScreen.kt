package com.samsung.android.health.sdk.sample.healthdiary.views

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.samsung.android.health.sdk.sample.healthdiary.api.models.BiometricEventType
import com.samsung.android.health.sdk.sample.healthdiary.components.*
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.*
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.LinkedPatient
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.VitalsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Vitals Screen - Monitoring & Notifications
 * 
 * NEW design focused on:
 * - Urgent health alerts
 * - GPS location tracking
 * - Recent notifications
 * - Day summary
 * - **Caregiver mode**: View linked patient's alerts
 * 
 * Note: Biometric data available in CalendarScreen (Calendar - Análisis Biométrico)
 */
@Composable
fun VitalsScreen(
    onNavigateToTracking: () -> Unit = {},
    onNavigateToBiometrics: () -> Unit = {},
    onNavigateToBPHistory: (patientId: String?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val viewModel = remember { VitalsViewModel(context) }
    val uiState by viewModel.uiState.collectAsState()
    
    // Stop polling when leaving the screen
    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopPolling()
        }
    }
    
    // Show error message
    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.clearError()
        }
    }
    
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Caregiver Mode Header
        if (uiState.isCaregiverMode) {
            CaregiverModeHeader(
                selectedPatient = uiState.selectedPatient,
                linkedPatients = uiState.linkedPatients,
                lastRefreshTime = uiState.lastRefreshTime,
                onPatientSelected = { viewModel.selectPatient(it) },
                onRefresh = { viewModel.refreshPatientData() },
                onViewBPHistory = {
                    uiState.selectedPatient?.let { onNavigateToBPHistory(it.patientId) }
                }
            )
        }
        
        // 1. Urgent Alert Banner (conditional)
        uiState.currentAlert?.let { alert ->
            AlertBannerCard(
                alert = alert,
                onViewClick = {
                    Toast.makeText(context, "Ver detalles de alerta", Toast.LENGTH_SHORT).show()
                },
                onDismiss = { viewModel.dismissAlert() }
            )
        }
        
        // 2. Map Preview Card — shared-location preview, hidden in v1 behind
        // FEATURE_LOCATION_SHARE (config/FeatureFlags.kt).
        if (com.samsung.android.health.sdk.sample.healthdiary.config.FeatureFlags.FEATURE_LOCATION_SHARE) {
            MapPreviewCard(
                location = uiState.lastLocation,
                onClick = {
                    onNavigateToTracking()
                    Toast.makeText(context, "Abrir mapa completo", Toast.LENGTH_SHORT).show()
                }
            )
        }
        
        // 3. Notifications Section
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Section header with unread badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Últimas Notificaciones",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = SandboxPrimary
                    )
                    // Unread badge
                    if (uiState.unreadEventsCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SandboxPrimary
                        ) {
                            Text(
                                text = if (uiState.unreadEventsCount > 99) "99+" else uiState.unreadEventsCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = androidx.compose.ui.graphics.Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                // Refresh button
                IconButton(
                    onClick = { viewModel.refreshBiometricEvents() }
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Actualizar",
                        tint = SandboxPrimary
                    )
                }
            }
            
            // Loading skeleton
            if (uiState.isLoading && uiState.biometricEvents.isEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    repeat(3) {
                        BiometricEventSkeleton()
                    }
                }
            }
            // Empty state
            else if (uiState.biometricEvents.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Sin notificaciones aún",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SandboxSecondary
                    )
                }
            }
            // Events list
            else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val eventsToShow = if (uiState.showAllEvents) uiState.biometricEvents
                                       else uiState.biometricEvents.take(5)
                    eventsToShow.forEach { event ->
                        BiometricEventItem(
                            event = event,
                            isCaregiverMode = uiState.isCaregiverMode,
                            onClick = {
                                // Voice/watch measurements -> open BP history with latest reading.
                                // Other event types fall back to a quick toast for now.
                                when (event.type) {
                                    BiometricEventType.VOICE_MEASUREMENT,
                                    BiometricEventType.WATCH_MEASUREMENT -> onNavigateToBPHistory(
                                        // Caregiver: open the patient's history;
                                        // patient: pass null to load local data.
                                        if (uiState.isCaregiverMode) uiState.selectedPatient?.patientId else null
                                    )
                                    else -> Toast.makeText(
                                        context,
                                        event.message,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )
                    }
                }
            }
            
            // "Ver más" / "Cargar más" button
            val showVerMas = !uiState.showAllEvents && uiState.biometricEvents.size > 5
            val showCargarMas = uiState.showAllEvents && uiState.hasMoreEvents
            if (showVerMas || showCargarMas) {
                TextButton(
                    onClick = { viewModel.showMoreEvents() },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = if (showCargarMas) "Cargar más" else "Ver más",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = SandboxPrimary
                    )
                }
            }
        }
        
        // Loading indicator
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}

/**
 * Header shown in caregiver mode with patient info and refresh button.
 * Shows a static display of the patient being viewed (no dropdown).
 */
@Composable
private fun CaregiverModeHeader(
    selectedPatient: LinkedPatient?,
    linkedPatients: List<LinkedPatient>,
    lastRefreshTime: Long,
    onPatientSelected: (LinkedPatient) -> Unit,
    onRefresh: () -> Unit,
    onViewBPHistory: () -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Mode indicator
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Modo Cuidador",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            
            if (linkedPatients.isEmpty()) {
                // No linked patients
                Text(
                    text = "No tienes pacientes vinculados",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                )
            } else {
                // Patient info row (static, no dropdown)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Patient name display
                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Viendo datos de",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        )
                        Text(
                            text = selectedPatient?.patientName ?: "Sin paciente seleccionado",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    
                    // Refresh button
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Actualizar",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                
                // Last refresh time
                if (lastRefreshTime > 0) {
                    val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                    Text(
                        text = "Última actualización: ${timeFormat.format(Date(lastRefreshTime))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f)
                    )
                }

                // Action: open patient's BP history (caregiver-facing)
                if (selectedPatient != null) {
                    TextButton(
                        onClick = onViewBPHistory,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Ver historial de presión arterial",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
