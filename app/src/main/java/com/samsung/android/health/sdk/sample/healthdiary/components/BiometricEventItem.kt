package com.samsung.android.health.sdk.sample.healthdiary.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samsung.android.health.sdk.sample.healthdiary.api.models.BiometricEvent
import com.samsung.android.health.sdk.sample.healthdiary.api.models.BiometricEventType
import com.samsung.android.health.sdk.sample.healthdiary.api.models.EventSeverity
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.*

/**
 * Biometric Event Item Component
 * 
 * Displays a single biometric event with icon based on severity,
 * message, timestamp, and unread indicator.
 * 
 * Used in the "Últimas Notificaciones" section of Vitals tab.
 */
@Composable
fun BiometricEventItem(
    event: BiometricEvent,
    isCaregiverMode: Boolean = false,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val (iconBgColor, iconColor) = getEventColors(event.severity)
    val icon = getEventIcon(event.type, event.severity)
    val timeAgo = formatEventTime(event.recordedAt)
    
    // Build display message with patient name for caregivers
    val displayMessage = if (isCaregiverMode && event.patientName != null) {
        "${event.patientName}: ${event.message}"
    } else {
        event.message
    }
    
    // Background and border colors based on severity for better visual distinction
    val (cardBackgroundColor, borderColor) = when (event.severity) {
        EventSeverity.CRITICAL -> Color(0xFFFEE2E2) to Color(0xFFEF4444) // red-100, red-500
        EventSeverity.WARNING -> Color(0xFFFEF3C7) to Color(0xFFF59E0B) // amber-100, amber-500
        EventSeverity.INFO -> {
            if (!event.isRead) {
                Color(0xFFEFF6FF) to Color(0xFF3B82F6) // blue-50, blue-500
            } else {
                Color.White to Color.Transparent
            }
        }
    }
    
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBackgroundColor)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.drawBehind {
                        drawRoundRect(
                            color = borderColor,
                            topLeft = Offset.Zero,
                            size = Size(4.dp.toPx(), size.height),
                            cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx())
                        )
                    }
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Icon container with severity-based color
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(20.dp)
            )
        }
        
        // Content
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Message with bold title for caregivers
                Text(
                    text = displayMessage,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (!event.isRead) FontWeight.Bold else FontWeight.Medium,
                    color = SandboxOnSurface,
                    modifier = Modifier.weight(1f)
                )
                
                // Unread indicator dot
                if (!event.isRead) {
                    Box(
                        modifier = Modifier
                            .padding(start = 8.dp, top = 4.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(SandboxPrimary)
                    )
                }
            }
            
            // Time ago
            Text(
                text = timeAgo.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = SandboxSecondary,
                fontSize = 10.sp,
                letterSpacing = 0.5.sp
            )
        }
    }
}

/**
 * Get icon based on event type and severity
 */
private fun getEventIcon(type: BiometricEventType, severity: EventSeverity): ImageVector {
    // For critical/warning, always show warning icon
    if (severity == EventSeverity.CRITICAL) {
        return Icons.Default.Error
    }
    if (severity == EventSeverity.WARNING) {
        return Icons.Default.Warning
    }
    
    // Otherwise, icon based on type
    return when (type) {
        BiometricEventType.VOICE_MEASUREMENT -> Icons.Default.Mic
        BiometricEventType.HEART_RATE_ALERT -> Icons.Default.Favorite
        BiometricEventType.STEPS_SUMMARY -> Icons.Default.DirectionsWalk
        BiometricEventType.SLEEP_SUMMARY -> Icons.Default.Bedtime
        BiometricEventType.WATCH_MEASUREMENT -> Icons.Default.Watch
        BiometricEventType.MANUAL_ALERT -> Icons.Default.NotificationsActive
        BiometricEventType.MEDICATION_TAKEN -> Icons.Default.CheckCircle
        BiometricEventType.MEDICATION_MISSED -> Icons.Default.Medication
    }
}

/**
 * Get colors based on severity
 */
@Composable
private fun getEventColors(severity: EventSeverity): Pair<Color, Color> {
    return when (severity) {
        EventSeverity.CRITICAL -> Color(0xFFFEE2E2) to Color(0xFFDC2626) // red-100, red-600
        EventSeverity.WARNING -> Color(0xFFFEF3C7) to Color(0xFFD97706) // amber-100, amber-600
        EventSeverity.INFO -> Color(0xFFDBEAFE) to Color(0xFF2563EB) // blue-100, blue-600
    }
}

/**
 * Format timestamp to relative time
 */
private fun formatEventTime(timestamp: Long): String {
    val elapsed = System.currentTimeMillis() - timestamp
    val minutes = elapsed / 60_000
    val hours = minutes / 60
    val days = hours / 24
    
    return when {
        minutes < 1 -> "Ahora"
        minutes < 60 -> "Hace ${minutes.toInt()} min"
        hours < 24 -> "Hace ${hours.toInt()} horas"
        days == 1L -> "Ayer"
        days < 7 -> "Hace ${days.toInt()} días"
        else -> "Hace ${(days / 7).toInt()} semanas"
    }
}

/**
 * Skeleton loading placeholder for BiometricEventItem
 */
@Composable
fun BiometricEventSkeleton(
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Icon placeholder
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFE2E8F0)) // slate-200
        )
        
        // Content placeholders
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Title placeholder
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.8f)
                    .height(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFE2E8F0))
            )
            // Time placeholder
            Box(
                modifier = Modifier
                    .width(60.dp)
                    .height(12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFF1F5F9)) // slate-100
            )
        }
    }
}
