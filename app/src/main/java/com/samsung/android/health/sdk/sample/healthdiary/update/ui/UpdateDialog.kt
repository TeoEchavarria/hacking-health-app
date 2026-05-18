package com.samsung.android.health.sdk.sample.healthdiary.update.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.samsung.android.health.sdk.sample.healthdiary.update.data.model.VersionInfo

@Composable
fun UpdateDialog(
    viewModel: UpdateViewModel,
    onDismiss: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    // Launch check on start if idle? Or assume caller did it?
    // Let's assume caller calls checkForUpdates() or we do it here.
    LaunchedEffect(Unit) {
        if (uiState is UpdateUiState.Idle) {
            viewModel.checkForUpdates()
        }
    }

    when (val state = uiState) {
        is UpdateUiState.Idle -> {
            // Do nothing or show loading if triggered manually?
            // If idle and we just launched check, it will switch to Checking soon.
        }
        is UpdateUiState.Checking -> {
            // Optional: Show loading indicator
        }
        is UpdateUiState.UpdateAvailable -> {
            UpdateAvailableDialog(
                versionInfo = state.versionInfo,
                isMobile = state.isMobile,
                onUpdate = {
                    viewModel.startDownload(state.versionInfo, state.isMobile)
                },
                onDismiss = if (state.versionInfo.force) null else {
                    {
                        viewModel.dismissError()
                        onDismiss()
                    }
                }
            )
        }
        is UpdateUiState.Downloading -> {
            DownloadingDialog(progress = state.progress)
        }
        is UpdateUiState.ReadyToInstall -> {
            ReadyToInstallDialog(
                onInstall = {
                    viewModel.installUpdate(state.file)
                },
                onDismiss = {
                    viewModel.dismissError()  // Reset state to Idle
                    onDismiss()
                }
            )
        }
        is UpdateUiState.Error -> {
            AlertDialog(
                onDismissRequest = {
                    viewModel.dismissError()
                    onDismiss()
                },
                title = { Text("Error de actualización") },
                text = { Text(state.message) },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.dismissError()
                        onDismiss()
                    }) {
                        Text("Aceptar")
                    }
                }
            )
        }
        is UpdateUiState.Completed -> {
             AlertDialog(
                onDismissRequest = {
                    viewModel.dismissError()
                    onDismiss()
                },
                title = { Text("Actualización enviada") },
                text = { Text("La actualización se envió a tu reloj. Verifica en el reloj la instalación.") },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.dismissError()
                        onDismiss()
                    }) {
                        Text("Aceptar")
                    }
                }
            )
        }
    }
}

@Composable
fun UpdateAvailableDialog(
    versionInfo: VersionInfo,
    isMobile: Boolean,
    onUpdate: () -> Unit,
    onDismiss: (() -> Unit)?
) {
    AlertDialog(
        onDismissRequest = { onDismiss?.invoke() },
        title = { Text("Actualización disponible") },
        text = {
            Column {
                Text("Hay una nueva versión ${versionInfo.version} disponible para ${if (isMobile) "el móvil" else "el reloj"}.")
                if (versionInfo.force) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Esta actualización es obligatoria.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = onUpdate) {
                Text("Actualizar ahora")
            }
        },
        dismissButton = {
            if (onDismiss != null) {
                TextButton(onClick = onDismiss) {
                    Text("Más tarde")
                }
            }
        },
        properties = DialogProperties(dismissOnBackPress = onDismiss != null, dismissOnClickOutside = onDismiss != null)
    )
}

@Composable
fun DownloadingDialog(progress: Int) {
    Dialog(
        onDismissRequest = { /* Prevent dismiss */ },
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Card {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Descargando actualización…", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(16.dp))
                LinearProgressIndicator(progress = progress / 100f, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                Text("$progress%")
            }
        }
    }
}

@Composable
fun ReadyToInstallDialog(
    onInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Descarga completa") },
        text = { Text("La actualización está lista para instalarse.") },
        confirmButton = {
            Button(onClick = onInstall) {
                Text("Instalar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
