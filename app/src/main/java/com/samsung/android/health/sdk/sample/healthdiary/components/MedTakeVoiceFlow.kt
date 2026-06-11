package com.samsung.android.health.sdk.sample.healthdiary.components

import android.Manifest
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.MedicationTakeVoiceViewModel

/**
 * Sub-flow (B): "Confirmar mis tomas" por voz.
 *
 * Botón de entrada + diálogo de lectura de vuelta con casillas para que el
 * paciente confirme o des-marque antes de registrar. Encapsula el ViewModel,
 * el permiso de micrófono y el diálogo; la pantalla del paciente solo lo coloca.
 */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun MedTakeVoiceSection(modifier: Modifier = Modifier) {
    val vm: MedicationTakeVoiceViewModel = viewModel()
    val state by vm.uiState.collectAsState()
    val audioPermission = rememberPermissionState(Manifest.permission.RECORD_AUDIO)
    var pendingStart by remember { mutableStateOf(false) }

    // Auto-start once the mic permission is granted after a request.
    LaunchedEffect(audioPermission.status.isGranted, pendingStart) {
        if (audioPermission.status.isGranted && pendingStart) {
            pendingStart = false
            vm.startListening()
        }
    }

    OutlinedButton(
        onClick = {
            if (audioPermission.status.isGranted) {
                vm.startListening()
            } else {
                pendingStart = true
                audioPermission.launchPermissionRequest()
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
    ) {
        Icon(imageVector = Icons.Default.Mic, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = "Confirmar mis tomas", fontWeight = FontWeight.SemiBold)
    }

    val visible = state.isRecording || state.isProcessing || state.showConfirm ||
        state.noPending || state.error != null || state.successMessage != null
    if (visible) {
        MedTakeVoiceDialog(
            state = state,
            onStop = vm::stopAndProcess,
            onToggle = vm::toggleItem,
            onConfirm = vm::confirm,
            onDismiss = vm::dismiss,
        )
    }
}

@Composable
private fun MedTakeVoiceDialog(
    state: MedicationTakeVoiceViewModel.UiState,
    onStop: () -> Unit,
    onToggle: (String, String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(shape = RoundedCornerShape(24.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when {
                    state.isRecording -> {
                        Text("Te escucho…", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Di, por ejemplo: \"ya me tomé las de la mañana\".",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Button(onClick = onStop, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                            Text("Listo")
                        }
                    }
                    state.isProcessing -> {
                        CircularProgressIndicator()
                        Text("Un momento…", style = MaterialTheme.typography.bodyLarge)
                    }
                    state.successMessage != null -> {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(state.successMessage, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Cerrar") }
                    }
                    state.noPending -> {
                        Text(
                            "No tienes pastillas pendientes en esa franja.",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Entendido") }
                    }
                    state.error != null -> {
                        Text(state.error, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Cerrar") }
                    }
                    state.showConfirm -> {
                        Text("¿Confirmas estas tomas?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        if (state.transcription.isNotBlank()) {
                            Text("\"${state.transcription}\"", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
                        }
                        state.items.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggle(item.medicationId, item.scheduledTime) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = item.checked,
                                    onCheckedChange = { onToggle(item.medicationId, item.scheduledTime) },
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    val detail = listOf(item.dosage, item.scheduledTime).filter { it.isNotBlank() }.joinToString(" · ")
                                    if (detail.isNotBlank()) {
                                        Text(detail, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Cancelar") }
                            Button(
                                onClick = onConfirm,
                                modifier = Modifier.weight(1f),
                                enabled = state.items.any { it.checked },
                            ) { Text("Sí, registrar") }
                        }
                    }
                }
            }
        }
    }
}
