package com.samsung.android.health.sdk.sample.healthdiary.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxBackground
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxOnSurface
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxOnSurfaceVariant
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxPrimary
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxSuccessDark
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxSurfaceContainerLowest
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.MedicationTakeConfirmViewModel

/**
 * "Confirmar mis tomas" SIN voz.
 *
 * Botón de entrada + pantalla grande (Dialog a pantalla completa) que muestra
 * las pastillas pendientes de la franja actual, las lee en voz alta y registra
 * la toma con un único botón grande "Confirmar". Encapsula el ViewModel.
 */
@Composable
fun MedTakeConfirmSection(modifier: Modifier = Modifier) {
    val vm: MedicationTakeConfirmViewModel = viewModel()
    val state by vm.uiState.collectAsState()

    Button(
        onClick = { vm.load() },
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = SandboxPrimary),
    ) {
        Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null)
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Confirmar mis tomas",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
    }

    if (state.visible) {
        MedTakeConfirmDialog(
            state = state,
            onConfirm = vm::confirm,
            onDismiss = vm::dismiss,
        )
    }
}

@Composable
private fun MedTakeConfirmDialog(
    state: MedicationTakeConfirmViewModel.UiState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 24.dp),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = SandboxBackground),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                when {
                    state.isLoading -> {
                        Spacer(modifier = Modifier.height(24.dp))
                        CircularProgressIndicator()
                        Text("Un momento…", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(24.dp))
                    }

                    state.error != null -> {
                        Text(
                            text = state.error,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                        ) { Text("Cerrar", fontWeight = FontWeight.Bold) }
                    }

                    state.successMessage != null -> {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = SandboxSuccessDark,
                            modifier = Modifier.size(72.dp),
                        )
                        Text(
                            text = state.successMessage,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = SandboxOnSurface,
                        )
                        Text(
                            text = "¡Bien hecho!",
                            style = MaterialTheme.typography.titleMedium,
                            color = SandboxOnSurfaceVariant,
                        )
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                        ) { Text("Cerrar", fontWeight = FontWeight.Bold) }
                    }

                    state.isEmpty -> {
                        Text(text = "💊", fontSize = 56.sp)
                        Text(
                            text = "No tienes pastillas pendientes ahora.",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = SandboxOnSurface,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                        ) { Text("Entendido", fontWeight = FontWeight.Bold) }
                    }

                    else -> {
                        Text(
                            text = "¿Te tomaste estas pastillas?",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = SandboxOnSurface,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        if (state.franjaLabel.isNotBlank()) {
                            Text(
                                text = "Tus pastillas de ${state.franjaLabel}",
                                style = MaterialTheme.typography.titleMedium,
                                color = SandboxOnSurfaceVariant,
                            )
                        }

                        state.items.forEach { item ->
                            PendingPillRow(name = item.name, dosage = item.dosage, time = item.scheduledTime)
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Button(
                            onClick = onConfirm,
                            enabled = !state.isRegistering,
                            modifier = Modifier.fillMaxWidth().height(68.dp),
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SandboxSuccessDark),
                        ) {
                            if (state.isRegistering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = androidx.compose.ui.graphics.Color.White,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Text(
                                    text = "Confirmar",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = !state.isRegistering,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                        ) { Text("Ahora no", style = MaterialTheme.typography.titleMedium) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingPillRow(name: String, dosage: String, time: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = SandboxSurfaceContainerLowest),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(text = "💊", fontSize = 34.sp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = listOf(name, dosage).filter { it.isNotBlank() }.joinToString(" "),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = SandboxOnSurface,
                )
                Text(
                    text = "⏰ $time",
                    style = MaterialTheme.typography.titleMedium,
                    color = SandboxOnSurfaceVariant,
                )
            }
        }
    }
}
