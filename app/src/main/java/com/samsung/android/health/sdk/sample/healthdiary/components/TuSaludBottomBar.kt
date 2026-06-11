package com.samsung.android.health.sdk.sample.healthdiary.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.samsung.android.health.sdk.sample.healthdiary.ui.theme.*

/**
 * Bottom Navigation Tab
 */
enum class BottomNavTab(
    val label: String,
    val iconFilled: ImageVector,
    val iconOutlined: ImageVector
) {
    DASHBOARD("Inicio", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    VITALS("Vital", Icons.Filled.MonitorHeart, Icons.Outlined.MonitorHeart),
    CALENDAR("Calendario", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth)
}

/**
 * Tu Salud Bottom Navigation Bar
 * 
 * Fixed bottom navigation with 3 tabs:
 * - Dashboard (home)
 * - Vitals (health metrics & notifications)
 * - Calendar (schedule)
 */
@Composable
fun TuSaludBottomBar(
    selectedTab: BottomNavTab,
    onTabSelected: (BottomNavTab) -> Unit,
    vitalsUnreadCount: Int = 0,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                ambientColor = Color.Black.copy(alpha = 0.06f),
                spotColor = Color.Black.copy(alpha = 0.06f)
            )
            .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)),
        color = Color.White.copy(alpha = 0.9f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Caregiver navigation only: Vitals + Calendar. The "Inicio"
            // (voice/"Escuchar") tab belongs to the patient UI (PatientApp),
            // not the caregiver, so it is intentionally excluded here.
            listOf(BottomNavTab.VITALS, BottomNavTab.CALENDAR).forEach { tab ->
                BottomNavItem(
                    tab = tab,
                    isSelected = tab == selectedTab,
                    badgeCount = if (tab == BottomNavTab.VITALS) vitalsUnreadCount else 0,
                    onClick = { onTabSelected(tab) }
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    tab: BottomNavTab,
    isSelected: Boolean,
    badgeCount: Int = 0,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    
    val backgroundColor = if (isSelected) {
        SandboxPrimary.copy(alpha = 0.1f)
    } else {
        Color.Transparent
    }
    
    val contentColor = if (isSelected) {
        SandboxPrimary
    } else {
        SandboxOnSurfaceVariant.copy(alpha = 0.6f)
    }
    
    val icon = if (isSelected) tab.iconFilled else tab.iconOutlined
    
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(backgroundColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Icon with badge
        Box {
            Icon(
                imageVector = icon,
                contentDescription = tab.label,
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
            
            // Badge for unread notifications
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset { IntOffset(x = 12, y = -8) }
                        .size(if (badgeCount > 9) 18.dp else 16.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFFEF4444)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp
                    )
                }
            }
        }
        
        Text(
            text = tab.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
            color = contentColor,
            letterSpacing = 0.5.sp,
            fontSize = 10.sp
        )
    }
}
