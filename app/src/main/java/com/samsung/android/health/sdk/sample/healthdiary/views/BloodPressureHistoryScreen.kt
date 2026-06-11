package com.samsung.android.health.sdk.sample.healthdiary.views

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import android.widget.Toast
import com.samsung.android.health.sdk.sample.healthdiary.components.SandboxLoader
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.*
import com.samsung.android.health.sdk.sample.healthdiary.utils.BpHistoryPdfExporter
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.BloodPressureHistoryViewModel
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.BPHistoryReading
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.BPTrendData

/**
 * Blood Pressure History Screen
 * 
 * Shows all BP readings with:
 * - Trend summary card (average, range, trend direction)
 * - List of individual readings with classification
 * - Color-coded severity indicators
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BloodPressureHistoryScreen(
    onNavigateBack: () -> Unit,
    patientId: String? = null,
    viewModel: BloodPressureHistoryViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(patientId) {
        viewModel.setPatientId(patientId)
    }

    val context = LocalContext.current

    // Pagination: start by showing the 5 most-recent readings and let the
    // user expand the list in batches.
    val initialVisible = 5
    val pageStep = 10
    var visibleCount by rememberSaveable(patientId) { mutableStateOf(initialVisible) }

    val titleText = when {
        uiState.isCaregiverView && !uiState.patientName.isNullOrBlank() ->
            "Historial de ${uiState.patientName}"
        uiState.isCaregiverView -> "Historial del paciente"
        else -> "Historial de Presión Arterial"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = titleText,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, "Volver")
                    }
                },
                actions = {
                    // Download as PDF (report generation) — hidden in v1 behind FEATURE_DOCUMENTS.
                    if (com.samsung.android.health.sdk.sample.healthdiary.config.FeatureFlags.FEATURE_DOCUMENTS) {
                    val canExport = uiState.readings.isNotEmpty() && !uiState.isLoading
                    IconButton(
                        onClick = {
                            try {
                                val result = BpHistoryPdfExporter.exportAndShare(
                                    context = context,
                                    readings = uiState.readings,
                                    patientName = uiState.patientName,
                                )
                                Toast.makeText(
                                    context,
                                    "PDF guardado: ${result.displayName}",
                                    Toast.LENGTH_LONG,
                                ).show()
                            } catch (e: Exception) {
                                Toast.makeText(
                                    context,
                                    "No se pudo generar el PDF: ${e.message}",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        },
                        enabled = canExport,
                    ) {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = "Descargar PDF",
                            tint = if (canExport) SandboxPrimary else SandboxSecondary,
                        )
                    }
                    } // end FEATURE_DOCUMENTS gate
                    IconButton(
                        onClick = { viewModel.refresh() },
                        enabled = !uiState.isRefreshing
                    ) {
                        if (uiState.isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                                color = SandboxPrimary
                            )
                        } else {
                            Icon(
                                Icons.Default.Refresh, 
                                "Actualizar",
                                tint = SandboxPrimary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
            )
        },
        containerColor = SandboxBackground
    ) { paddingValues ->
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center
                ) {
                    SandboxLoader()
                }
            }
            uiState.error != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("❌", fontSize = 48.sp)
                        Text(
                            text = uiState.error!!,
                            color = SandboxError,
                            textAlign = TextAlign.Center
                        )
                        TextButton(onClick = { viewModel.refresh() }) {
                            Text("Reintentar", color = SandboxPrimary)
                        }
                    }
                }
            }
            uiState.readings.isEmpty() -> {
                EmptyBPHistoryState(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Latest reading hero card (most recent measurement displayed large)
                    uiState.readings.firstOrNull()?.let { latest ->
                        item {
                            LatestReadingHeroCard(reading = latest)
                        }
                    }

                    // Trend Summary Card
                    uiState.trendData?.let { trend ->
                        item {
                            TrendSummaryCard(trend = trend)
                        }
                    }

                    // Section Header
                    item {
                        Text(
                            text = "HISTORIAL DE MEDICIONES (${uiState.readings.size})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = SandboxSecondary,
                            letterSpacing = 1.2.sp,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                    }

                    // Readings list — paginated: show only the most recent
                    // `visibleCount` readings, with a "Ver más / Ver menos"
                    // toggle below.
                    val visibleReadings = uiState.readings.take(visibleCount)
                    items(visibleReadings, key = { it.id }) { reading ->
                        BPReadingCard(reading = reading)
                    }

                    val hasMore = uiState.readings.size > visibleCount
                    val canCollapse = visibleCount > initialVisible
                    if (hasMore || canCollapse) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                if (hasMore) {
                                    val remaining = uiState.readings.size - visibleCount
                                    val nextBatch = minOf(pageStep, remaining)
                                    TextButton(
                                        onClick = {
                                            visibleCount = minOf(
                                                visibleCount + pageStep,
                                                uiState.readings.size
                                            )
                                        }
                                    ) {
                                        Text(
                                            text = "Ver $nextBatch más",
                                            color = SandboxPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                if (canCollapse) {
                                    TextButton(onClick = { visibleCount = initialVisible }) {
                                        Text(
                                            text = "Ver menos",
                                            color = SandboxSecondary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                    
                    // Bottom spacing
                    item {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

/**
 * Empty state when no BP readings are available.
 */
@Composable
private fun EmptyBPHistoryState(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Text("🩺", fontSize = 64.sp)
            Text(
                text = "Sin mediciones registradas",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = SandboxOnSurface
            )
            Text(
                text = "Usa el botón de voz en el Dashboard para registrar tu presión arterial",
                style = MaterialTheme.typography.bodyMedium,
                color = SandboxSecondary,
                textAlign = TextAlign.Center
            )
            
            // Hint card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SandboxPrimaryFixed.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("💡", fontSize = 24.sp)
                    Column {
                        Text(
                            text = "Tip",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SandboxPrimary
                        )
                        Text(
                            text = "Di \"Mi presión es 120 sobre 80\" para registrar una medición",
                            style = MaterialTheme.typography.bodySmall,
                            color = SandboxOnSurface
                        )
                    }
                }
            }
        }
    }
}

/**
 * Trend summary card showing statistics and trend direction.
 */
@Composable
private fun TrendSummaryCard(trend: BPTrendData) {
    val trendColor = when (trend.trend) {
        "improving" -> SandboxSuccess
        "worsening" -> SandboxError
        else -> SandboxPrimary
    }
    
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "📊 Resumen",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = SandboxOnSurface
                )
                Surface(
                    color = SandboxPrimaryFixed,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "${trend.readingsCount} mediciones",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = SandboxPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            
            // Average values
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                // Systolic average
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "SISTÓLICA",
                        style = MaterialTheme.typography.labelSmall,
                        color = SandboxSecondary,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "${trend.averageSystolic}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = SandboxOnSurface
                    )
                    Text(
                        text = "${trend.minSystolic}-${trend.maxSystolic}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SandboxSecondary
                    )
                }
                
                // Divider
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(60.dp)
                        .background(SandboxSurfaceContainer)
                )
                
                // Diastolic average
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "DIASTÓLICA",
                        style = MaterialTheme.typography.labelSmall,
                        color = SandboxSecondary,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "${trend.averageDiastolic}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = SandboxOnSurface
                    )
                    Text(
                        text = "${trend.minDiastolic}-${trend.maxDiastolic}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SandboxSecondary
                    )
                }
            }
            
            // Trend indicator
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = trendColor.copy(alpha = 0.1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = trend.trendDescription,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = trendColor
                    )
                }
            }
        }
    }
}

/**
 * Hero card highlighting the most recent BP measurement at the top of the
 * history screen. Used when the user opens the screen from a notification
 * for a brand-new measurement.
 */
@Composable
private fun LatestReadingHeroCard(reading: BPHistoryReading) {
    val severityColor = when (reading.severity) {
        "urgent" -> SandboxError
        "high" -> Color(0xFFE65100)
        "moderate" -> Color(0xFFF9A825)
        else -> SandboxSuccess
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "ÚLTIMA MEDICIÓN",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = SandboxSecondary,
                letterSpacing = 1.5.sp
            )

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "${reading.systolic}",
                    fontSize = 72.sp,
                    fontWeight = FontWeight.Bold,
                    color = severityColor
                )
                Text(
                    text = "/",
                    fontSize = 56.sp,
                    color = SandboxSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Text(
                    text = "${reading.diastolic}",
                    fontSize = 72.sp,
                    fontWeight = FontWeight.Bold,
                    color = severityColor
                )
            }

            Text(
                text = "mmHg",
                style = MaterialTheme.typography.titleMedium,
                color = SandboxSecondary
            )

            reading.pulse?.let { pulse ->
                Text(
                    text = "❤️ $pulse BPM",
                    style = MaterialTheme.typography.titleMedium,
                    color = SandboxOnSurface
                )
            }

            Surface(
                color = severityColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = reading.classificationLabel,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = severityColor
                )
            }

            Text(
                text = "${reading.formattedDate} · ${reading.formattedTime}",
                style = MaterialTheme.typography.bodySmall,
                color = SandboxSecondary
            )
        }
    }
}

/**
 * Individual BP reading card with classification.
 */
@Composable
private fun BPReadingCard(reading: BPHistoryReading) {
    val severityColor = when (reading.severity) {
        "urgent" -> SandboxError
        "high" -> Color(0xFFE65100)  // Deep Orange
        "moderate" -> Color(0xFFF9A825)  // Amber
        else -> SandboxSuccess
    }
    
    val severityBgColor = severityColor.copy(alpha = 0.1f)
    
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Date and Time
            Column(
                modifier = Modifier.width(80.dp)
            ) {
                Text(
                    text = reading.formattedDate,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = SandboxOnSurface
                )
                Text(
                    text = reading.formattedTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = SandboxSecondary
                )
            }
            
            // Center: BP Values
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "${reading.systolic}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = severityColor
                    )
                    Text(
                        text = "/",
                        style = MaterialTheme.typography.titleLarge,
                        color = SandboxSecondary
                    )
                    Text(
                        text = "${reading.diastolic}",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = severityColor
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "mmHg",
                        style = MaterialTheme.typography.labelSmall,
                        color = SandboxSecondary,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                reading.pulse?.let { pulse ->
                    Text(
                        text = "❤️ $pulse BPM",
                        style = MaterialTheme.typography.labelSmall,
                        color = SandboxSecondary
                    )
                }
            }
            
            // Right: Classification Badge
            Surface(
                color = severityBgColor,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = getShortClassificationLabel(reading.classification),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = severityColor
                )
            }
        }
        
        // Crisis indicator
        if (reading.isCrisis) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = SandboxError.copy(alpha = 0.1f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "⚠️ Esta lectura fue marcada como crítica",
                        style = MaterialTheme.typography.labelSmall,
                        color = SandboxError,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

/**
 * Get short label for classification to fit in badge.
 */
private fun getShortClassificationLabel(classification: String): String {
    return when (classification) {
        "normal" -> "Normal"
        "elevated" -> "Elevada"
        "hypertension_stage_1" -> "HTA 1"
        "hypertension_stage_2" -> "HTA 2"
        "hypertensive_crisis" -> "Crisis"
        else -> "Normal"
    }
}
