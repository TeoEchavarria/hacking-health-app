package com.samsung.android.health.sdk.sample.healthdiary.components

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.samsung.android.health.sdk.sample.healthdiary.api.models.DrugCandidate
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.MedicationRegisterVoiceViewModel

/**
 * Sub-flow (A): "Agregar medicamento por voz".
 *
 * Entry button + read-back/confirm dialog. The dialog shows whether the spoken
 * name was verified against the drug catalog, lets the user edit the name/dose
 * or pick a verified candidate, and only saves on explicit confirmation.
 */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun MedRegisterVoiceSection(modifier: Modifier = Modifier) {
    val vm: MedicationRegisterVoiceViewModel = viewModel()
    val state by vm.uiState.collectAsState()
    val audioPermission = rememberPermissionState(Manifest.permission.RECORD_AUDIO)
    var pendingStart by remember { mutableStateOf(false) }

    LaunchedEffect(audioPermission.status.isGranted, pendingStart) {
        if (audioPermission.status.isGranted && pendingStart) {
            pendingStart = false
            vm.startListening()
        }
    }

    OutlinedButton(
        onClick = {
            if (audioPermission.status.isGranted) vm.startListening()
            else { pendingStart = true; audioPermission.launchPermissionRequest() }
        },
        modifier = modifier.fillMaxWidth().height(56.dp),
    ) {
        Icon(imageVector = Icons.Default.Add, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = "Agregar medicamento por voz", fontWeight = FontWeight.SemiBold)
    }

    val visible = state.isRecording || state.isProcessing || state.showConfirm ||
        state.error != null || state.successMessage != null
    if (visible) {
        MedRegisterVoiceDialog(
            state = state,
            onStop = vm::stopAndProcess,
            onName = vm::setName,
            onDosage = vm::setDosage,
            onPickCandidate = vm::pickCandidate,
            onRemoveTime = vm::removeTime,
            onConfirm = vm::confirm,
            onDismiss = vm::dismiss,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun MedRegisterVoiceDialog(
    state: MedicationRegisterVoiceViewModel.UiState,
    onStop: () -> Unit,
    onName: (String) -> Unit,
    onDosage: (String) -> Unit,
    onPickCandidate: (DrugCandidate) -> Unit,
    onRemoveTime: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(shape = RoundedCornerShape(24.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when {
                    state.isRecording -> {
                        Text("Te escucho…", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("Di, por ejemplo: \"agregar losartán 50 miligramos cada 12 horas\".", style = MaterialTheme.typography.bodyLarge)
                        Button(onClick = onStop, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Listo") }
                    }
                    state.isProcessing -> {
                        CircularProgressIndicator()
                        Text("Un momento…", style = MaterialTheme.typography.bodyLarge)
                    }
                    state.successMessage != null -> {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(state.successMessage, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Cerrar") }
                    }
                    state.error != null -> {
                        Text(state.error, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Cerrar") }
                    }
                    state.showConfirm -> {
                        Text("Confirma el medicamento", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

                        // Drug-catalog verification badge.
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (state.matched) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text("Verificado en el catálogo", color = MaterialTheme.colorScheme.primary)
                            } else {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Text("No encontrado en el catálogo — revisa el nombre", color = MaterialTheme.colorScheme.error)
                            }
                        }
                        if (!state.activeIngredient.isNullOrBlank()) {
                            Text("Principio activo: ${state.activeIngredient}", style = MaterialTheme.typography.bodyMedium)
                        }

                        OutlinedTextField(
                            value = state.name, onValueChange = onName,
                            label = { Text("Medicamento") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (state.candidates.isNotEmpty()) {
                            Text("¿Quisiste decir?", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                state.candidates.forEach { c ->
                                    AssistChip(onClick = { onPickCandidate(c) }, label = { Text(c.name) })
                                }
                            }
                        }

                        OutlinedTextField(
                            value = state.dosage, onValueChange = onDosage,
                            label = { Text("Dosis (ej. 50 mg)") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Text("Horarios", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.times.forEach { t ->
                                AssistChip(onClick = { onRemoveTime(t) }, label = { Text("$t  ✕") })
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                            Button(onClick = onConfirm, modifier = Modifier.weight(1f), enabled = state.name.isNotBlank()) { Text("Guardar") }
                        }
                    }
                }
            }
        }
    }
}
