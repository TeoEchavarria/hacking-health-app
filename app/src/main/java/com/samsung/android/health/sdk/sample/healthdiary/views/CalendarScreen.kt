package com.samsung.android.health.sdk.sample.healthdiary.views

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.samsung.android.health.sdk.sample.healthdiary.api.models.BiometricsHistoryResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.BiometricHistoryItem
import com.samsung.android.health.sdk.sample.healthdiary.api.models.PatientHealthSummaryResponse
import com.samsung.android.health.sdk.sample.healthdiary.api.models.MedicationWithTakes
import com.samsung.android.health.sdk.sample.healthdiary.components.*
import com.samsung.android.health.sdk.sample.healthdiary.model.DaySummary
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.*
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.BiometricAnalysisUiState
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.BiometricsViewModel
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.CalendarViewModel
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.CalendarEventStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Calendar Screen - Medical Calendar
 * 
 * Health calendar with:
 * - Monthly calendar view (dynamic)
 * - Medication reminders (from database)
 * - Upcoming appointments
 * - Biometric analysis summary
 * - Day summary
 */
@Composable
fun CalendarScreen(
    modifier: Modifier = Modifier,
    onNavigateToHeartRateHistory: () -> Unit = {},
    onNavigateToBPHistory: () -> Unit = {},
    onNavigateToAddMedication: () -> Unit = {},
    onNavigateToEditMedication: (medicationId: String) -> Unit = {},
    calendarViewModel: CalendarViewModel = viewModel()
) {
    val context = LocalContext.current
    val biometricsViewModel = remember { BiometricsViewModel(context) }
    val biometricState by calendarViewModel.biometricState.collectAsState()
    val biometricsUiState by biometricsViewModel.uiState.collectAsState()
    val medicationsState by calendarViewModel.medicationsState.collectAsState()
    val calendarState by calendarViewModel.calendarState.collectAsState()
    val dayMedicationsState by calendarViewModel.dayMedicationsState.collectAsState()
    
    // State for day medication history sheet
    var showDayHistorySheet by remember { mutableStateOf(false) }
    var selectedDay by remember { mutableStateOf<Int?>(null) }
    var selectedDateText by remember { mutableStateOf("") }
    var selectedDateStr by remember { mutableStateOf("") }
    
    // Generate today's date text
    val todayText = remember {
        val today = LocalDate.now()
        val dayOfWeek = today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale("es", "ES"))
            .replaceFirstChar { it.uppercase() }
        val dayOfMonth = today.dayOfMonth
        val month = today.month.getDisplayName(TextStyle.FULL, Locale("es", "ES"))
            .replaceFirstChar { it.uppercase() }
        "Hoy es $dayOfWeek, $dayOfMonth de $month"
    }
    
    // Convert calendar events to EventType map for CalendarGrid
    val calendarEvents: Map<Int, EventType> = remember(calendarState.calendarEvents) {
        calendarState.calendarEvents.mapNotNull { (day, status) ->
            when {
                // All medications taken
                status.totalMedications > 0 && status.medicationsTaken == status.totalMedications -> {
                    day to EventType.MEDICATION_COMPLETE
                }
                // Some medications pending
                status.totalMedications > 0 && status.medicationsTaken < status.totalMedications -> {
                    day to EventType.MEDICATION_PENDING
                }
                // Appointment
                status.hasAppointment -> {
                    day to EventType.APPOINTMENT
                }
                else -> null
            }
        }.toMap()
    }
    
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        // Header Section - COMMENTED OUT
        /*
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Calendario Médico",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = SandboxOnSurface
                    )
                    Text(
                        text = todayText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = SandboxOnSurfaceVariant
                    )
                }
            }
            
            // New Appointment Button
            Button(
                onClick = {
                    Toast.makeText(context, "Nueva cita - Próximamente", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SandboxPrimary
                ),
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(vertical = 16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Nueva Cita",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        */
        
        // Alert Banner (only if there's a critical alert from BiometricsViewModel)
        biometricsUiState.currentAlert?.let { alert ->
            AlertBannerCard(
                alert = alert,
                onViewClick = {
                    Toast.makeText(context, "Detalles de alerta próximamente", Toast.LENGTH_SHORT).show()
                },
                onDismiss = { biometricsViewModel.dismissAlert() }
            )
        }
        
        // Recordatorios Section (Medications from database)
        MedicationsSectionReal(
            medications = medicationsState.medications,
            isLoading = medicationsState.isLoading,
            error = medicationsState.error,
            isEditable = medicationsState.isEditable,
            onTakeSlot = { medicationId, scheduledTime ->
                calendarViewModel.takeMedication(medicationId, scheduledTime)
            },
            onUntakeSlot = { medicationId, scheduledTime ->
                calendarViewModel.untakeMedication(medicationId, scheduledTime)
            },
            // signature: (medicationId, scheduledTime?) — scheduledTime can be null
            // for legacy takes that were saved before per-slot tracking existed.
            
            onRefresh = { calendarViewModel.loadMedications() },
            onAddMedication = onNavigateToAddMedication,
            onEditMedication = onNavigateToEditMedication,
            onDeleteMedication = { medicationId ->
                calendarViewModel.deleteMedication(medicationId)
            }
        )
        
        /* CALENDAR GRID - COMMENTED OUT
        // Two Column Layout
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Left Column: Calendar + Medications
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Monthly Calendar
                CalendarGridDynamic(
                    month = calendarState.monthName,
                    currentDay = calendarState.currentDay,
                    daysInMonth = calendarState.daysInMonth,
                    startDayOffset = calendarState.startDayOffset,
                    eventsOnDays = calendarEvents,
                    onPreviousMonth = { calendarViewModel.previousMonth() },
                    onNextMonth = { calendarViewModel.nextMonth() },
                    onDayClick = { day ->
                        // Build date string
                        val year = calendarState.currentYear
                        val month = calendarState.currentMonth
                        val dateStr = String.format("%04d-%02d-%02d", year, month, day)
                        val monthName = calendarState.monthName.split(" ").firstOrNull() ?: ""
                        
                        selectedDay = day
                        selectedDateStr = dateStr
                        selectedDateText = "$day de $monthName"
                        
                        // Load medications for this date
                        calendarViewModel.loadMedicationsForDate(dateStr)
                        showDayHistorySheet = true
                    }
                )
                
                // Medications Section (from database)
                MedicationsSectionReal(
                    medications = medicationsState.medications,
                    isLoading = medicationsState.isLoading,
                    error = medicationsState.error,
                    isEditable = medicationsState.isEditable,
                    onMarkAsTaken = { medicationId, isTaken ->
                        if (isTaken) {
                            calendarViewModel.untakeMedication(medicationId)
                        } else {
                            calendarViewModel.takeMedication(medicationId)
                        }
                    },
                    onRefresh = { calendarViewModel.loadMedications() },
                    onAddMedication = onNavigateToAddMedication
                )
            }
        }
        */
        
        // Full Width Sections
        
        // Upcoming Appointment - COMMENTED OUT
        /*
        AppointmentHeroCard(
            appointmentType = "Chequeo de Cardiología",
            timeRange = "4:00 PM - 5:00 PM",
            doctorName = "Dr. Alejandro Méndez",
            location = "Centro Médico Sanitas",
            onNavigateClick = {
                Toast.makeText(context, "Abrir navegación", Toast.LENGTH_SHORT).show()
            },
            onMoreClick = {
                Toast.makeText(context, "Más opciones", Toast.LENGTH_SHORT).show()
            }
        )
        */
        
        // Wearable biometrics (heart rate / steps / sleep) — hidden in v1 behind
        // FEATURE_WEARABLE. BP history stays reachable from the Vitals tab.
        if (com.samsung.android.health.sdk.sample.healthdiary.config.FeatureFlags.FEATURE_WEARABLE) {
        // Biometric Analysis Section (Heart Rate only with history)
        BiometricAnalysisSection(
            state = biometricState,
            onRefresh = { calendarViewModel.refreshBiometricData() },
            onHeartRateClick = {
                // Navigate to heart rate history screen
                onNavigateToHeartRateHistory()
            },
            onBPHistoryClick = {
                // Navigate to blood pressure history screen
                onNavigateToBPHistory()
            }
        )
        
        // Day Summary - Shows Steps and Sleep from real data
        DaySummaryCard(
            summary = DaySummary(
                steps = biometricState.healthSummary?.steps?.total,
                sleepHours = biometricState.healthSummary?.sleep?.totalMinutes?.let { it / 60f },
                description = generateDaySummaryDescription(biometricState)
            )
        )
        } // end FEATURE_WEARABLE gate
        
        Spacer(modifier = Modifier.height(16.dp))
    }
    
    /* DAY MEDICATION HISTORY SHEET - COMMENTED OUT (depends on calendar selection)
    // Day Medication History Bottom Sheet
    if (showDayHistorySheet) {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val isToday = selectedDateStr == today
        
        DayMedicationHistorySheet(
            dateText = selectedDateText,
            medications = dayMedicationsState.medications,
            isLoading = dayMedicationsState.isLoading,
            isToday = isToday,
            isEditable = dayMedicationsState.isEditable,
            onDismiss = { showDayHistorySheet = false },
            onMarkAsTaken = { medicationId, currentlyTaken ->
                if (currentlyTaken) {
                    calendarViewModel.untakeMedicationForDate(medicationId, selectedDateStr)
                } else {
                    calendarViewModel.takeMedicationForDate(medicationId, selectedDateStr)
                }
            }
        )
    }
    */
}

/**
 * Medications Section (Real data from database)
 */
@Composable
private fun MedicationsSectionReal(
    medications: List<MedicationWithTakes>,
    isLoading: Boolean,
    error: String?,
    isEditable: Boolean = true,
    onTakeSlot: (medicationId: String, scheduledTime: String) -> Unit,
    onUntakeSlot: (medicationId: String, scheduledTime: String?) -> Unit,
    onRefresh: () -> Unit,
    onAddMedication: () -> Unit = {},
    onEditMedication: (String) -> Unit = {},
    onDeleteMedication: (String) -> Unit = {}
) {
    // Expand every medication into one row per scheduled slot so a med that
    // must be taken twice a day appears twice. Each slot tracks its own
    // taken-state so marking one does NOT hide the other.
    val slots = remember(medications) { medications.flatMap { it.toSlots() } }
    val pendingSlots = slots.filter { it.take == null }
    val takenSlots = slots.filter { it.take != null }
    var showTakenToday by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Medication,
                    contentDescription = null,
                    tint = SandboxPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Recordatorios",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Pending badge — counts pending *slots*, not medications
                val pending = pendingSlots.size
                if (pending > 0) {
                    Surface(
                        color = SandboxPrimaryFixed,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "$pending Pendiente${if (pending > 1) "s" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = SandboxPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
                
                // Add medication button
                IconButton(
                    onClick = onAddMedication,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Añadir medicamento",
                        tint = SandboxPrimary
                    )
                }
            }
        }
        
        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = SandboxPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            error != null -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SandboxErrorContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SandboxError
                        )
                        TextButton(onClick = onRefresh) {
                            Text("Reintentar", color = SandboxError)
                        }
                    }
                }
            }
            medications.isEmpty() -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SandboxSurfaceContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "💊",
                            fontSize = 32.sp
                        )
                        Text(
                            text = "Sin medicamentos",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = SandboxOnSurface
                        )
                        Text(
                            text = "Agrega tus medicamentos para recibir recordatorios",
                            style = MaterialTheme.typography.bodySmall,
                            color = SandboxOnSurfaceVariant
                        )
                    }
                }
            }
            else -> {
                // Pending slots — one card per scheduled time.
                pendingSlots.forEach { slot ->
                    val med = slot.medication
                    val medType = when (med.medicationType.lowercase()) {
                        "injection" -> MedicationType.INJECTION
                        else -> MedicationType.PILL
                    }

                    SwipeableMedicationReminderCard(
                        medicationId = med.id,
                        slotKey = slot.scheduledTime,
                        medicationName = med.name,
                        dosage = med.dosage,
                        time = slot.scheduledTime,
                        instructions = med.instructions,
                        medicationType = medType,
                        isTaken = false,
                        isEditable = isEditable,
                        onMarkAsTaken = { onTakeSlot(med.id, slot.scheduledTime) },
                        onEdit = { onEditMedication(med.id) },
                        onDelete = { onDeleteMedication(med.id) }
                    )
                }

                // "Ver tomadas de hoy" toggle + collapsed list of completed slots.
                if (takenSlots.isNotEmpty()) {
                    TextButton(
                        onClick = { showTakenToday = !showTakenToday },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (showTakenToday) {
                                "Ocultar tomadas de hoy (${takenSlots.size})"
                            } else {
                                "Ver tomadas de hoy (${takenSlots.size})"
                            },
                            color = SandboxPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (showTakenToday) {
                        takenSlots.forEach { slot ->
                            val med = slot.medication
                            val medType = when (med.medicationType.lowercase()) {
                                "injection" -> MedicationType.INJECTION
                                else -> MedicationType.PILL
                            }

                            SwipeableMedicationReminderCard(
                                medicationId = med.id,
                                slotKey = "${slot.scheduledTime}-taken",
                                medicationName = med.name,
                                dosage = med.dosage,
                                time = slot.scheduledTime,
                                instructions = med.instructions,
                                medicationType = medType,
                                isTaken = true,
                                isEditable = isEditable,
                                onMarkAsTaken = {
                                    // Use the take's stored scheduledTime; for legacy
                                    // takes (null) we let the backend fall back to
                                    // "delete most recent take of the day".
                                    onUntakeSlot(med.id, slot.take?.scheduledTime)
                                },
                                onEdit = { onEditMedication(med.id) },
                                onDelete = { onDeleteMedication(med.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * A single scheduled slot derived from a [MedicationWithTakes]. Each
 * medication produces one slot per entry in its `times` list (or a single
 * slot for legacy single-time meds), paired with the matching take record
 * if the user has already marked that specific slot as completed today.
 */
private data class MedicationSlot(
    val medication: com.samsung.android.health.sdk.sample.healthdiary.api.models.Medication,
    val scheduledTime: String,
    val take: com.samsung.android.health.sdk.sample.healthdiary.api.models.MedicationTake?
)

/**
 * Flatten a [MedicationWithTakes] into one [MedicationSlot] per scheduled
 * time of the day. Existing takes are matched to their slot by
 * `scheduledTime`; legacy takes without a slot are assigned in order so old
 * data still appears as completed.
 */
private fun MedicationWithTakes.toSlots(): List<MedicationSlot> {
    val med = medication
    val times = med.scheduledTimes().ifEmpty { listOf(med.time) }
    val takesByTime = takes
        .filter { !it.scheduledTime.isNullOrBlank() }
        .associateBy { it.scheduledTime!! }
    val legacyTakes = takes.filter { it.scheduledTime.isNullOrBlank() }.toMutableList()

    return times.map { time ->
        val matched = takesByTime[time]
            ?: legacyTakes.removeFirstOrNull()
        MedicationSlot(med, time, matched)
    }
}

/**
 * Dynamic Calendar Grid - supports dynamic month data
 */
@Composable
private fun CalendarGridDynamic(
    month: String,
    currentDay: Int,
    daysInMonth: Int,
    startDayOffset: Int,
    eventsOnDays: Map<Int, EventType>,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDayClick: (Int) -> Unit
) {
    CalendarGrid(
        month = month,
        currentDay = currentDay,
        daysInMonth = daysInMonth,
        startDayOffset = startDayOffset,
        eventsOnDays = eventsOnDays,
        onPreviousMonth = onPreviousMonth,
        onNextMonth = onNextMonth,
        onDayClick = onDayClick
    )
}

/**
 * Biometric Analysis Section
 * 
 * Shows health metrics from the patient's wearable device.
 * - Heart Rate: clickable to see 24h history
 * - Steps & Sleep: moved to Day Summary section
 * - Unavailable metrics: SpO2, Blood Pressure, Temperature (shown with device limitation message)
 */
@Composable
private fun BiometricAnalysisSection(
    state: BiometricAnalysisUiState,
    onRefresh: () -> Unit = {},
    onHeartRateClick: () -> Unit = {},
    onBPHistoryClick: () -> Unit = {}
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Análisis Biométrico",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = SandboxPrimary
                )
                if (state.patientName != null && state.role == "caregiver") {
                    Text(
                        text = "de ${state.patientName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SandboxSecondary
                    )
                }
            }
            Text(
                text = state.lastUpdatedText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = SandboxSecondary,
                letterSpacing = 1.2.sp,
                fontSize = 10.sp
            )
        }
        
        if (state.isLoading) {
            // Loading state
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = SandboxPrimary)
            }
        } else if (state.error != null) {
            // Error state
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SandboxErrorContainer)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = state.error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SandboxError
                    )
                    TextButton(onClick = onRefresh) {
                        Text("Reintentar", color = SandboxError)
                    }
                }
            }
        } else {
            val summary = state.healthSummary
            
            // Heart Rate - Clickable for history
            if (summary?.hasHeartRate() == true) {
                BiometricClickableCard(
                    icon = "💓",
                    metricName = "Frecuencia Cardíaca",
                    value = "${summary.heartRate.average} BPM",
                    status = when {
                        summary.heartRate.average!! > 100 -> BiometricStatus.WARNING
                        summary.heartRate.average < 50 -> BiometricStatus.WARNING
                        else -> BiometricStatus.OPTIMAL
                    },
                    statusLabel = when {
                        summary.heartRate.average > 100 -> "Alta"
                        summary.heartRate.average < 50 -> "Baja"
                        else -> "Normal"
                    },
                    trend = "Min: ${summary.heartRate.min} • Max: ${summary.heartRate.max}",
                    hint = "Toca para ver historial 24h",
                    backgroundColor = SandboxPrimaryFixed,
                    iconColor = SandboxPrimary,
                    onClick = onHeartRateClick
                )
            } else {
                BiometricUnavailableCard(
                    icon = "💓",
                    metricName = "Frecuencia Cardíaca",
                    reason = "Sin datos del reloj"
                )
            }
            
            // Blood Pressure section - available if user has voice-recorded readings
            if (state.hasBPReadings && state.latestBPReading != null) {
                Spacer(modifier = Modifier.height(8.dp))
                
                Text(
                    text = "MÉTRICAS DE VOZ",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = SandboxPrimary,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                
                BiometricClickableCard(
                    icon = "🩺",
                    metricName = "Presión Arterial",
                    value = "${state.latestBPReading.systolic}/${state.latestBPReading.diastolic}",
                    status = when (state.bpClassificationLabel) {
                        "Crisis" -> BiometricStatus.CRITICAL
                        "Hipertensión 2" -> BiometricStatus.WARNING
                        "Hipertensión 1" -> BiometricStatus.WARNING
                        "Elevada" -> BiometricStatus.WARNING
                        else -> BiometricStatus.OPTIMAL
                    },
                    statusLabel = state.bpClassificationLabel ?: "Normal",
                    trend = "Última medición registrada por voz",
                    hint = "Toca para ver historial",
                    backgroundColor = SandboxPrimaryFixed,
                    iconColor = SandboxPrimary,
                    onClick = onBPHistoryClick
                )
            }
            
            // Biometrics History Section (all roles with history data)
            if (state.biometricsHistory != null && !state.biometricsHistory.isEmpty) {
                Spacer(modifier = Modifier.height(16.dp))
                
                Text(
                    text = "HISTORIAL DE MEDICIONES",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = SandboxPrimary,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                
                BiometricsHistorySection(history = state.biometricsHistory)
            } else if (state.isLoadingHistory) {
                Spacer(modifier = Modifier.height(16.dp))
                
                Text(
                    text = "HISTORIAL DE MEDICIONES",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = SandboxPrimary,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = SandboxPrimary,
                        strokeWidth = 2.dp
                    )
                }
            }
            
            // Unavailable metrics - device limitation
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = "MÉTRICAS NO DISPONIBLES",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = SandboxSecondary,
                letterSpacing = 1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            
            BiometricUnavailableCard(
                icon = "🫁",
                metricName = "Oxígeno (SpO2)",
                reason = "NO DISPONIBLE PARA TU DISPOSITIVO"
            )
            
            // Blood Pressure unavailable only if no readings exist
            if (!state.hasBPReadings) {
                BiometricUnavailableCard(
                    icon = "🩺",
                    metricName = "Presión Arterial",
                    reason = "Usa el botón de voz para registrar"
                )
            }
            
            BiometricUnavailableCard(
                icon = "🌡️",
                metricName = "Temperatura",
                reason = "NO DISPONIBLE PARA TU DISPOSITIVO"
            )
        }
    }
}

/**
 * Card for unavailable biometric metrics.
 */
@Composable
private fun BiometricUnavailableCard(
    icon: String,
    metricName: String,
    reason: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = SandboxSurfaceContainer.copy(alpha = 0.5f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon container
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SandboxSurfaceContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = icon,
                    fontSize = 24.sp,
                    color = Color.Gray
                )
            }
            
            // Content
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = metricName.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = SandboxSecondary,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = SandboxSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Generate description for day summary based on health data
 */
private fun generateDaySummaryDescription(state: BiometricAnalysisUiState): String {
    val summary = state.healthSummary ?: return "Sin datos disponibles aún. Conecta tu reloj para ver tu resumen diario."
    
    val parts = mutableListOf<String>()
    
    // Heart rate status
    summary.heartRate.average?.let { hr ->
        parts.add(when {
            hr > 100 -> "Frecuencia cardíaca elevada"
            hr < 50 -> "Frecuencia cardíaca baja"
            else -> "Frecuencia cardíaca normal"
        })
    }
    
    // Steps status
    summary.steps.total?.let { steps ->
        parts.add(when {
            steps >= 10000 -> "Excelente actividad física"
            steps >= 5000 -> "Buena actividad física"
            steps >= 2000 -> "Actividad física moderada"
            else -> "Poca actividad física hoy"
        })
    }
    
    // Sleep status
    summary.sleep.totalMinutes?.let { minutes ->
        val hours = minutes / 60
        parts.add(when {
            hours >= 7 -> "Sueño reparador"
            hours >= 5 -> "Sueño regular"
            else -> "Sueño insuficiente"
        })
    }
    
    return if (parts.isNotEmpty()) {
        parts.joinToString(". ") + "."
    } else {
        "Estado general estable."
    }
}

/**
 * Biometrics History Section for Caregivers.
 * Shows the patient's biometric history from the last 30 days.
 */
@Composable
private fun BiometricsHistorySection(
    history: BiometricsHistoryResponse,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Latest values summary card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SandboxSurfaceContainer)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Últimos valores registrados",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = SandboxOnSurface
                )
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Heart Rate
                    HistoryMetricItem(
                        icon = "💓",
                        label = "FC",
                        value = history.getHeartRateDisplay(),
                        modifier = Modifier.weight(1f)
                    )
                    
                    // Steps
                    HistoryMetricItem(
                        icon = "👣",
                        label = "Pasos",
                        value = history.getStepsDisplay(),
                        modifier = Modifier.weight(1f)
                    )
                    
                    // Sleep
                    HistoryMetricItem(
                        icon = "😴",
                        label = "Sueño",
                        value = history.getSleepDisplay(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        
        // Recent history entries
        if (history.history.isNotEmpty()) {
            Text(
                text = "Registros recientes (${history.count})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = SandboxSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
            
            // Show last 5 entries
            history.history.take(5).forEach { item ->
                HistoryEntryItem(item = item)
            }
        }
    }
}

/**
 * Single metric item in history summary.
 */
@Composable
private fun HistoryMetricItem(
    icon: String,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = icon,
            fontSize = 20.sp
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SandboxSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = SandboxOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Single history entry item.
 */
@Composable
private fun HistoryEntryItem(
    item: BiometricHistoryItem,
    modifier: Modifier = Modifier
) {
    val (icon, typeLabel) = when (item.type) {
        "heart_rate" -> "💓" to "Frecuencia Cardíaca"
        "steps" -> "👣" to "Pasos"
        "sleep" -> "😴" to "Sueño"
        else -> "📊" to "Medición"
    }
    
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = icon,
                fontSize = 18.sp
            )
            
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = typeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = SandboxOnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.date ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = SandboxSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            
            Text(
                text = "${item.value ?: "-"}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = SandboxPrimary
            )
        }
    }
}

/**
 * Medication reminder card wrapped in a swipe-to-dismiss container.
 *
 * Gestures:
 * - Swipe right (start-to-end) → navigate to edit screen.
 * - Swipe left (end-to-start)  → ask for confirmation, then delete.
 *
 * Swipe gestures are only enabled when [isEditable] is true (i.e. the
 * current user owns this medication).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableMedicationReminderCard(
    medicationId: String,
    medicationName: String,
    dosage: String,
    time: String,
    instructions: String,
    medicationType: MedicationType,
    isTaken: Boolean,
    isEditable: Boolean,
    onMarkAsTaken: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    slotKey: String = time
) {
    if (!isEditable) {
        MedicationReminderCard(
            medicationName = medicationName,
            dosage = dosage,
            time = time,
            instructions = instructions,
            medicationType = medicationType,
            isTaken = isTaken,
            isEditable = false,
            onMarkAsTaken = onMarkAsTaken
        )
        return
    }

    val stateKey = "$medicationId|$slotKey"
    var showDeleteConfirm by remember(stateKey) { mutableStateOf(false) }

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onEdit()
                    // Don't actually dismiss — keep the card in place after edit.
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    showDeleteConfirm = true
                    // Wait for confirmation before dismissing.
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        },
        // Require a noticeable drag before triggering the action.
        positionalThreshold = { distance -> distance * 0.5f }
    )

    // Snap back to the resting position after each gesture so the
    // background icons disappear once the action has fired.
    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
            dismissState.reset()
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        modifier = Modifier.fillMaxWidth(),
        backgroundContent = {
            SwipeActionBackground(dismissState.dismissDirection)
        }
    ) {
        MedicationReminderCard(
            medicationName = medicationName,
            dosage = dosage,
            time = time,
            instructions = instructions,
            medicationType = medicationType,
            isTaken = isTaken,
            isEditable = true,
            onMarkAsTaken = onMarkAsTaken
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Eliminar recordatorio") },
            text = {
                Text("¿Deseas eliminar \"$medicationName\"? Esta acción no se puede deshacer.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    }
                ) {
                    Text("Eliminar", color = SandboxError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

/**
 * Colored background shown under the medication card while the user
 * swipes it sideways. Green + edit icon when swiping right, red + trash
 * icon when swiping left.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeActionBackground(direction: SwipeToDismissBoxValue) {
    val (bgColor, icon, label, alignment) = when (direction) {
        SwipeToDismissBoxValue.StartToEnd -> SwipeActionVisuals(
            color = SandboxPrimary,
            icon = Icons.Default.Edit,
            label = "Editar",
            alignment = Alignment.CenterStart
        )
        SwipeToDismissBoxValue.EndToStart -> SwipeActionVisuals(
            color = SandboxError,
            icon = Icons.Default.Delete,
            label = "Eliminar",
            alignment = Alignment.CenterEnd
        )
        SwipeToDismissBoxValue.Settled -> return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(bgColor)
            .padding(horizontal = 24.dp),
        contentAlignment = alignment
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White
            )
            Text(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private data class SwipeActionVisuals(
    val color: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
    val alignment: Alignment
)
