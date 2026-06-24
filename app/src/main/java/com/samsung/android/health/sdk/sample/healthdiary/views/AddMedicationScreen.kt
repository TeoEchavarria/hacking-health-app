package com.samsung.android.health.sdk.sample.healthdiary.views

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.samsung.android.health.sdk.sample.healthdiary.components.SandboxButton
import com.samsung.android.health.sdk.sample.healthdiary.components.ButtonVariant
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.*
import com.samsung.android.health.sdk.sample.healthdiary.utils.CommonMedications
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.AddMedicationViewModel

/**
 * Screen for adding a new medication reminder.
 * 
 * Features:
 * - Name input (required)
 * - Dosage input
 * - Time picker
 * - Instructions input
 * - Medication type selection (pill/injection)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMedicationScreen(
    onNavigateBack: () -> Unit,
    patientId: String? = null,
    medicationId: String? = null,
    viewModel: AddMedicationViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // Time picker state — index = which slot is being edited (-1 = none)
    var editingTimeIndex by remember { mutableStateOf(-1) }

    // Autocompletado del nombre del medicamento.
    var nameFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val nameSuggestions = remember(uiState.name) { CommonMedications.suggestions(uiState.name) }

    // Inicializa el formulario. En "nuevo" (sin id) reinicia para no arrastrar
    // datos de una edición previa: en el flujo del paciente el ViewModel está
    // scopeado a la Activity (no hay back stack de navegación). En "editar"
    // (con id) carga el medicamento.
    LaunchedEffect(medicationId, patientId) {
        if (medicationId.isNullOrBlank()) {
            viewModel.resetForm()
        }
        viewModel.setPatientId(patientId)
        if (!medicationId.isNullOrBlank()) {
            viewModel.loadMedicationForEdit(medicationId)
        }
    }

    // Handle success (create or update)
    LaunchedEffect(uiState.isSuccess) {
        if (uiState.isSuccess) {
            val msg = if (uiState.isEditMode) {
                "Medicamento actualizado"
            } else {
                "Medicamento creado exitosamente"
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            onNavigateBack()
        }
    }

    // Handle delete success
    LaunchedEffect(uiState.isDeleted) {
        if (uiState.isDeleted) {
            Toast.makeText(context, "Medicamento eliminado", Toast.LENGTH_SHORT).show()
            onNavigateBack()
        }
    }
    
    // Handle errors
    LaunchedEffect(uiState.error) {
        uiState.error?.let { error ->
            Toast.makeText(context, error, Toast.LENGTH_LONG).show()
            viewModel.clearError()
        }
    }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (uiState.isEditMode) "Editar Medicamento" else "Añadir Medicamento",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                },
                actions = {
                    if (uiState.isEditMode) {
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            enabled = !uiState.isDeleting && !uiState.isLoading
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Eliminar medicamento",
                                tint = SandboxError
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Header illustration
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "💊",
                    fontSize = 64.sp
                )
            }
            
            // Name field (required)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Nombre del medicamento *",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = SandboxOnSurface
                )
                OutlinedTextField(
                    value = uiState.name,
                    onValueChange = { viewModel.updateName(it) },
                    placeholder = { Text("Ej: Metformina") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { nameFocused = it.isFocused },
                    shape = RoundedCornerShape(16.dp),
                    isError = uiState.nameError != null,
                    supportingText = uiState.nameError?.let { { Text(it, color = SandboxError) } },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SandboxPrimary,
                        unfocusedBorderColor = SandboxOutlineVariant
                    )
                )

                // Autocompletado: sugerencias de medicamentos comunes mientras escribe.
                if (nameFocused && nameSuggestions.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = SandboxSurfaceContainerLowest)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            nameSuggestions.forEach { suggestion ->
                                Text(
                                    text = suggestion,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = SandboxOnSurface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            viewModel.updateName(suggestion)
                                            focusManager.clearFocus()
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                }
            }
            
            // Dosage field
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Dosis",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = SandboxOnSurface
                )
                OutlinedTextField(
                    value = uiState.dosage,
                    onValueChange = { viewModel.updateDosage(it) },
                    placeholder = { Text("Ej: 500mg") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SandboxPrimary,
                        unfocusedBorderColor = SandboxOutlineVariant
                    )
                )
            }
            
            // Time pickers — supports multiple reminders per day
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Horarios de toma *",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = SandboxOnSurface
                    )
                    TextButton(
                        onClick = { viewModel.addTime() }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Añadir horario",
                            tint = SandboxPrimary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Añadir",
                            color = SandboxPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                uiState.times.forEachIndexed { index, slot ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingTimeIndex = index },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = SandboxSurfaceContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "⏰",
                                    fontSize = 24.sp
                                )
                                Text(
                                    text = slot,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = SandboxPrimary
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Cambiar",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SandboxSecondary
                                )
                                if (uiState.times.size > 1) {
                                    IconButton(
                                        onClick = { viewModel.removeTimeAt(index) }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Quitar horario",
                                            tint = SandboxError
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                uiState.timeError?.let { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = SandboxError
                    )
                }
            }
            
            // Medication Type Selection
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tipo de medicamento",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = SandboxOnSurface
                )
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MedicationTypeOption(
                        icon = "💊",
                        label = "Pastilla",
                        isSelected = uiState.medicationType == "pill",
                        onClick = { viewModel.updateMedicationType("pill") },
                        modifier = Modifier.weight(1f)
                    )
                    
                    MedicationTypeOption(
                        icon = "💉",
                        label = "Inyección",
                        isSelected = uiState.medicationType == "injection",
                        onClick = { viewModel.updateMedicationType("injection") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            
            // Instructions field
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Instrucciones",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = SandboxOnSurface
                )
                OutlinedTextField(
                    value = uiState.instructions,
                    onValueChange = { viewModel.updateInstructions(it) },
                    placeholder = { Text("Ej: Tomar después de las comidas") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    shape = RoundedCornerShape(16.dp),
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SandboxPrimary,
                        unfocusedBorderColor = SandboxOutlineVariant
                    )
                )
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // Save button
            SandboxButton(
                text = when {
                    uiState.isLoading -> "Guardando..."
                    uiState.isEditMode -> "Guardar Cambios"
                    else -> "Guardar Medicamento"
                },
                onClick = { viewModel.createMedication() },
                enabled = !uiState.isLoading,
                variant = ButtonVariant.Primary,
                fullWidth = true,
                icon = Icons.Default.Check
            )
        }
    }

    // Delete confirmation dialog
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Eliminar medicamento", fontWeight = FontWeight.Bold) },
            text = { Text("¿Seguro que deseas eliminar este recordatorio? Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteMedication()
                    }
                ) {
                    Text("Eliminar", color = SandboxError, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
    
    // Time Picker Dialog — one slot at a time
    if (editingTimeIndex >= 0 && editingTimeIndex < uiState.times.size) {
        val current = uiState.times[editingTimeIndex]
        val pickerState = key(editingTimeIndex, current) {
            rememberTimePickerState(
                initialHour = current.split(":").getOrNull(0)?.toIntOrNull() ?: 8,
                initialMinute = current.split(":").getOrNull(1)?.toIntOrNull() ?: 0,
                is24Hour = true
            )
        }
        AlertDialog(
            onDismissRequest = { editingTimeIndex = -1 },
            confirmButton = {
                TextButton(
                    onClick = {
                        val hour = pickerState.hour.toString().padStart(2, '0')
                        val minute = pickerState.minute.toString().padStart(2, '0')
                        viewModel.updateTimeAt(editingTimeIndex, "$hour:$minute")
                        editingTimeIndex = -1
                    }
                ) {
                    Text("Confirmar", color = SandboxPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingTimeIndex = -1 }) {
                    Text("Cancelar")
                }
            },
            title = {
                Text(
                    "Selecciona la hora",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                TimePicker(state = pickerState)
            }
        )
    }
}

/**
 * Option button for medication type selection.
 */
@Composable
private fun MedicationTypeOption(
    icon: String,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .then(
                if (isSelected) {
                    Modifier.border(
                        width = 2.dp,
                        color = SandboxPrimary,
                        shape = RoundedCornerShape(16.dp)
                    )
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) SandboxPrimaryFixed else SandboxSurfaceContainer
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = icon,
                fontSize = 32.sp
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                color = if (isSelected) SandboxPrimary else SandboxOnSurface
            )
        }
    }
}
