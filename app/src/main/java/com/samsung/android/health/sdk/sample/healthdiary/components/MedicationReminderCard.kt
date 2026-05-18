package com.samsung.android.health.sdk.sample.healthdiary.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.*

/**
 * Medication Reminder Card
 * 
 * Shows a medication reminder with:
 * - Medication icon and type
 * - Name and dosage
 * - Time and instructions
 * - Mark as taken button (only if editable)
 * 
 * @param isEditable If false, the check button is disabled (for caregivers viewing patient's medications)
 */
@Composable
fun MedicationReminderCard(
    medicationName: String,
    dosage: String,
    time: String,
    instructions: String,
    medicationType: MedicationType = MedicationType.PILL,
    isTaken: Boolean = false,
    isEditable: Boolean = true,
    onMarkAsTaken: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val period = remember(time) { MedicationTimePeriod.fromTimeString(time) }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = period.containerColor
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = 1.dp
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Icon + Info
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Icon container
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(period.iconBackground),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when (medicationType) {
                            MedicationType.PILL -> "💊"
                            MedicationType.INJECTION -> "💉"
                        },
                        fontSize = 24.sp
                    )
                }
                
                // Info
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "$medicationName $dosage",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = SandboxOnSurface
                    )
                    
                    Text(
                        text = "${period.emoji} $time • $instructions",
                        style = MaterialTheme.typography.bodySmall,
                        color = SandboxOnSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
            
            // Right: Check button
            IconButton(
                onClick = onMarkAsTaken,
                enabled = isEditable,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        when {
                            isTaken -> SandboxPrimary
                            !isEditable -> SandboxSurfaceContainer.copy(alpha = 0.5f)
                            else -> SandboxSurfaceContainer
                        }
                    )
                    .border(
                        width = 1.dp,
                        color = when {
                            isTaken -> SandboxPrimary
                            !isEditable -> SandboxOutlineVariant.copy(alpha = 0.5f)
                            else -> SandboxOutlineVariant
                        },
                        shape = RoundedCornerShape(12.dp)
                    )
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = if (isEditable) "Marcar como tomado" else "Estado de toma",
                    tint = when {
                        isTaken -> Color.White
                        !isEditable -> SandboxOnSurface.copy(alpha = 0.4f)
                        else -> SandboxOnSurface
                    },
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Medication type for different icon styles
 */
enum class MedicationType {
    PILL,
    INJECTION
}

/**
 * Time-of-day color coding so the user can tell at a glance whether a
 * reminder is for the morning, midday or night.
 *
 * Bands:
 * - Morning  05:00 – 11:59  → soft yellow
 * - Midday   12:00 – 17:59  → calm green
 * - Night    18:00 – 04:59  → cool blue
 */
enum class MedicationTimePeriod(
    val emoji: String,
    val containerColor: Color,
    val iconBackground: Color
) {
    MORNING(
        emoji = "🌅",
        containerColor = Color(0xFFFFF8DC), // light yellow
        iconBackground = Color(0xFFFFE082)  // amber 200
    ),
    MIDDAY(
        emoji = "🌞",
        containerColor = Color(0xFFE8F5E9), // light green
        iconBackground = Color(0xFFA5D6A7)  // green 200
    ),
    NIGHT(
        emoji = "🌙",
        containerColor = Color(0xFFE3F2FD), // light blue
        iconBackground = Color(0xFF90CAF9)  // blue 200
    );

    companion object {
        /**
         * Parse an "HH:mm" string (e.g. "08:30", "21:00") and return the
         * corresponding period. Falls back to MIDDAY on unparseable input.
         */
        fun fromTimeString(time: String): MedicationTimePeriod {
            val hour = time.substringBefore(":").trim().toIntOrNull() ?: return MIDDAY
            return when (hour) {
                in 5..11 -> MORNING
                in 12..17 -> MIDDAY
                else -> NIGHT // 18..23 and 0..4
            }
        }
    }
}
