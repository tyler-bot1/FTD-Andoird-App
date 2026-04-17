package com.fullthrottlediag.app.feature.authorize

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fullthrottlediag.app.core.model.AuthorizationSummary

@Composable
fun AuthorizationStatusCard(
    authorization: AuthorizationSummary,
    modifier: Modifier = Modifier,
    onTap: (() -> Unit)? = null,
) {
    val (icon, statusText, statusColor) = when (authorization.status) {
        "draft" -> Triple(Icons.Outlined.Schedule, "Draft", Color(0xFF6B7280))
        "sent" -> Triple(Icons.Default.Email, "Sent to customer", Color(0xFF2563EB))
        "viewed" -> Triple(Icons.Default.RemoveRedEye, "Customer viewed", Color(0xFFD97706))
        "approved" -> Triple(Icons.Default.CheckCircle, "Approved", Color(0xFF059669))
        "declined" -> Triple(Icons.Outlined.Cancel, "Declined", Color(0xFFDC2626))
        "expired" -> Triple(Icons.Outlined.Schedule, "Expired", Color(0xFF6B7280))
        else -> Triple(Icons.Outlined.Schedule, authorization.status, Color(0xFF6B7280))
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        onClick = { onTap?.invoke() },
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Repair Authorization",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor,
                )
                if (authorization.customerName != null) {
                    Text(
                        text = authorization.customerName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (authorization.approvedTotalCents != null) {
                Text(
                    text = "$${authorization.approvedTotalCents / 100}.${"%02d".format(authorization.approvedTotalCents % 100)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = statusColor,
                )
            }
        }
    }
}
