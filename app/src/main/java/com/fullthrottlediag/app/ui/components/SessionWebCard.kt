package com.fullthrottlediag.app.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fullthrottlediag.app.core.model.DiagnosticSession
import com.fullthrottlediag.app.ui.theme.FtdAmber
import com.fullthrottlediag.app.ui.theme.FtdMutedText
import com.fullthrottlediag.app.ui.theme.FtdNavyBorder
import com.fullthrottlediag.app.ui.theme.FtdNavyCard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class SessionWebCardStyle {
    ActivePulse,
    RecentGrid,
    HistoryList,
}

fun formatSessionDateShort(iso: String?): String {
    if (iso.isNullOrBlank()) return "—"
    return try {
        val instant = Instant.parse(iso)
        DateTimeFormatter.ofPattern("MMM d, yyyy")
            .withZone(ZoneId.systemDefault())
            .format(instant)
    } catch (_: Exception) {
        iso.take(12)
    }
}

fun formatSessionTime(iso: String?): String {
    if (iso.isNullOrBlank()) return "—"
    return try {
        val instant = Instant.parse(iso)
        DateTimeFormatter.ofPattern("HH:mm:ss")
            .withZone(ZoneId.systemDefault())
            .format(instant)
    } catch (_: Exception) {
        iso.take(8)
    }
}

@Composable
fun WebSessionCard(
    session: DiagnosticSession,
    style: SessionWebCardStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = when (style) {
        SessionWebCardStyle.ActivePulse -> FtdAmber.copy(alpha = 0.5f)
        else -> FtdNavyBorder
    }
    val borderWidth = if (style == SessionWebCardStyle.ActivePulse) 2.dp else 1.dp
    val bg = if (style == SessionWebCardStyle.ActivePulse) FtdAmber.copy(alpha = 0.06f) else FtdNavyCard

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .border(borderWidth, borderColor, RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = bg),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        session.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${session.vehicleYear} ${session.vehicleMake} ${session.vehicleModel}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = FtdMutedText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                        ),
                        maxLines = 1,
                    )
                }
                SessionStatusBadge(session.status)
            }

            if (!session.aiSummary.isNullOrBlank() && style != SessionWebCardStyle.ActivePulse) {
                HorizontalDivider(color = FtdNavyBorder)
                Text(
                    session.aiSummary!!,
                    style = MaterialTheme.typography.bodySmall.copy(color = FtdMutedText),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.CalendarMonth, null, Modifier.size(14.dp), tint = FtdMutedText)
                    Text(
                        formatSessionDateShort(session.createdAt),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            color = FtdMutedText,
                        ),
                    )
                }
                if (style == SessionWebCardStyle.ActivePulse) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Open",
                            style = MaterialTheme.typography.labelLarge.copy(color = FtdAmber, fontWeight = FontWeight.Medium),
                        )
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = FtdAmber, modifier = Modifier.height(16.dp))
                    }
                } else if (style == SessionWebCardStyle.HistoryList) {
                    Text(
                        "ID: ${session.id.toString().padStart(4, '0')}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            color = FtdMutedText.copy(alpha = 0.6f),
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionStatusBadge(status: String) {
    val isActive = status.equals("active", ignoreCase = true)
    val isCompleted = status.equals("completed", ignoreCase = true)
    val (bg, fg, label) = when {
        isActive -> Triple(FtdAmber, MaterialTheme.colorScheme.onPrimary, "LIVE")
        isCompleted -> Triple(androidx.compose.ui.graphics.Color(0xFF2563EB), androidx.compose.ui.graphics.Color.White, "COMPLETED")
        else -> Triple(FtdNavyCard, FtdMutedText, "DONE")
    }
    Surface(
        color = bg.copy(alpha = if (isActive) 1f else 0.9f),
        shape = RoundedCornerShape(4.dp),
    ) {
        Text(
            label,
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = fg,
                fontWeight = FontWeight.Bold,
            ),
        )
    }
}

@Composable
fun WebSessionCardCompactRow(
    session: DiagnosticSession,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = FtdNavyCard),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, FtdNavyBorder),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.DirectionsCar, null, tint = FtdAmber)
            Column(Modifier.weight(1f)) {
                Text(session.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "${session.vehicleYear} ${session.vehicleMake} ${session.vehicleModel}",
                        style = MaterialTheme.typography.bodySmall.copy(color = FtdMutedText, fontFamily = FontFamily.Monospace),
                    )
                }
            }
            SessionStatusBadge(session.status)
        }
    }
}
