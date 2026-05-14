package com.samsung.android.health.sdk.sample.healthdiary.ui.openwearables

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.samsung.android.health.sdk.sample.healthdiary.data.domain.StepsData
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.OpenWearablesStepsUiState
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.OpenWearablesStepsViewModel
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * End-to-end example screen wiring the OpenWearables steps stack from the
 * repository to the UI, including:
 *  - loading / empty / error / offline / stale handling
 *  - source-attribution badge per row (works for any provider — no hard-coded
 *    branding in business logic)
 *  - manual refresh action
 *  - "Connect a wearable" CTA when no provider is paired
 *
 * Drop this into a NavHost or call directly from an Activity:
 *
 * ```
 * setContent {
 *     MaterialTheme {
 *         OpenWearablesStepsScreen(onConnectWearable = { /* nav to onboarding */ })
 *     }
 * }
 * ```
 */
@Composable
fun OpenWearablesStepsScreen(
    onConnectWearable: () -> Unit = {},
    viewModel: OpenWearablesStepsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text(
                text = "Pasos (últimos 30 días)",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.height(8.dp))

            when (val s = state) {
                OpenWearablesStepsUiState.Loading -> LoadingView()
                OpenWearablesStepsUiState.NoWearable -> NoWearableView(onConnectWearable)
                OpenWearablesStepsUiState.Reconnect -> ReconnectView(onConnectWearable)
                is OpenWearablesStepsUiState.Offline -> {
                    StaleBanner(text = "Sin conexión — mostrando datos guardados")
                    StepsList(s.cached)
                }
                is OpenWearablesStepsUiState.Stale -> {
                    StaleBanner(text = "Datos desactualizados · ${relativeTime(s.lastUpdateMillis)}")
                    StepsList(s.data)
                }
                is OpenWearablesStepsUiState.Ready -> {
                    Text(
                        "Actualizado hace ${relativeTime(s.lastUpdateMillis)}",
                        style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(Modifier.height(8.dp))
                    StepsList(s.data)
                }
                is OpenWearablesStepsUiState.Error -> {
                    StaleBanner(text = s.message)
                    StepsList(s.cached)
                }
            }

            Spacer(Modifier.height(12.dp))
            Button(onClick = { viewModel.refresh() }, modifier = Modifier.fillMaxWidth()) {
                Text("Refrescar")
            }
        }
    }
}

@Composable
private fun StepsList(rows: List<StepsData>) {
    if (rows.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("No hay datos disponibles aún.", style = MaterialTheme.typography.bodyMedium)
        }
        return
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(rows.sortedByDescending { it.date }) { row ->
            StepsRow(row)
        }
    }
}

@Composable
private fun StepsRow(row: StepsData) {
    Card(
        Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    row.date.format(DateTimeFormatter.ISO_LOCAL_DATE),
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.weight(1f))
                SourceBadge(row.source)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "${"%,d".format(row.steps)} pasos",
                style = MaterialTheme.typography.headlineSmall
            )
            row.goal?.let { goal ->
                Text(
                    "Meta: ${"%,d".format(goal)}",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

@Composable
private fun SourceBadge(source: String) {
    AssistChip(
        onClick = {},
        label = { Text(source) },
        colors = AssistChipDefaults.assistChipColors()
    )
}

@Composable
private fun LoadingView() {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun NoWearableView(onConnect: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "Conecta tu wearable para empezar",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Compatible con Garmin, Apple Watch, Oura, Whoop, Samsung y más.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onConnect) { Text("Conectar wearable") }
    }
}

@Composable
private fun ReconnectView(onConnect: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Tu sesión expiró", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            "Vuelve a conectar tu wearable para seguir recibiendo datos.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onConnect) { Text("Reconectar") }
    }
}

@Composable
private fun StaleBanner(text: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp)),
        color = MaterialTheme.colorScheme.tertiaryContainer
    ) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .width(8.dp)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.tertiary)
            )
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, color = Color.Unspecified)
        }
    }
}

private fun relativeTime(epochMillis: Long): String {
    val secs = Duration.between(Instant.ofEpochMilli(epochMillis), Instant.now()).seconds
    return when {
        secs < 60 -> "hace ${secs}s"
        secs < 3600 -> "hace ${secs / 60}m"
        secs < 86_400 -> "hace ${secs / 3600}h"
        else -> "hace ${secs / 86_400}d"
    }
}
