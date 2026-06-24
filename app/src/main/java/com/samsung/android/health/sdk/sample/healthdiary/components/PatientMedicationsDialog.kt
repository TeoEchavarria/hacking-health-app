package com.samsung.android.health.sdk.sample.healthdiary.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.samsung.android.health.sdk.sample.healthdiary.api.models.Medication
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxOnSurface
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxOnSurfaceVariant
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxPrimary
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxSuccessDark
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.SandboxSurfaceContainer
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.PatientMedicationsViewModel

/**
 * Popup "Medicamentos" del paciente.
 *
 * Muestra los medicamentos ya registrados (tocar uno → editar) y un botón
 * grande verde para añadir uno nuevo. Tanto añadir como editar abren el mismo
 * formulario que usa el cuidador ([com.samsung.android.health.sdk.sample.healthdiary.views.AddMedicationScreen]).
 *
 * @param onAdd  abrir el formulario en blanco para crear un medicamento.
 * @param onEdit abrir el formulario de edición para el id dado.
 */
@Composable
fun PatientMedicationsDialog(
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val vm: PatientMedicationsViewModel = viewModel()
    val state by vm.uiState.collectAsState()

    // Recargar cada vez que se abre para reflejar altas/ediciones recientes.
    LaunchedEffect(Unit) { vm.load() }

    Dialog(onDismissRequest = onDismiss) {
        Card(shape = RoundedCornerShape(28.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "Mis medicamentos",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = SandboxOnSurface,
                )

                when {
                    state.isLoading -> {
                        Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    state.error != null -> {
                        Text(
                            text = state.error ?: "",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    state.medications.isEmpty() -> {
                        Text(
                            text = "Aún no tienes medicamentos registrados. Toca \"Añadir\" para crear el primero.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = SandboxOnSurfaceVariant,
                        )
                    }

                    else -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            state.medications.forEach { med ->
                                MedicationRow(med = med, onClick = { onEdit(med.id) })
                            }
                        }
                    }
                }

                Button(
                    onClick = onAdd,
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SandboxSuccessDark),
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Añadir medicamento",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Cerrar", style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}

@Composable
private fun MedicationRow(med: Medication, onClick: () -> Unit) {
    val times = med.scheduledTimes().joinToString(" · ").ifBlank { med.time }
    val icon = if (med.medicationType.equals("injection", ignoreCase = true)) "💉" else "💊"
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SandboxSurfaceContainer),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(text = icon, fontSize = 28.sp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = listOf(med.name, med.dosage).filter { it.isNotBlank() }.joinToString(" "),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = SandboxOnSurface,
                )
                if (times.isNotBlank()) {
                    Text(
                        text = "⏰ $times",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SandboxOnSurfaceVariant,
                    )
                }
            }
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Editar",
                tint = SandboxPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
