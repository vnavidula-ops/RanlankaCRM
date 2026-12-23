package com.example.callcrm.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.SyncStatusState
import com.example.callcrm.model.SyncStatusType
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusAmber
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed

@Composable
fun OfflineQueueCard(
    syncStatus: SyncStatusState,
    pendingRecordIds: Set<String>,
    allRecords: List<CrmRecord>,
    onRetrySyncNow: () -> Unit,
    onOpenSignIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val queuedRecords = remember(pendingRecordIds, allRecords) {
        if (pendingRecordIds.isEmpty()) emptyList()
        else {
            val byId = allRecords.associateBy { it.id }
            pendingRecordIds.map { id -> id to byId[id] }
        }
    }
    val errMsg = syncStatus.errorMessage.orEmpty()
    val isAuthError = errMsg.contains("401") ||
        errMsg.contains("403") ||
        errMsg.contains("sign in", ignoreCase = true) ||
        errMsg.contains("permission", ignoreCase = true)
    val isSyncing = syncStatus.type == SyncStatusType.SYNCING

    val (badgeLabel, badgeColor, badgeIcon) = when {
        isSyncing -> Triple("Syncing…", MaroonPrimary, Icons.Rounded.CloudSync)
        syncStatus.type == SyncStatusType.ERROR -> Triple("Sync Error", StatusRed, Icons.Rounded.ErrorOutline)
        pendingRecordIds.isNotEmpty() || syncStatus.type == SyncStatusType.OFFLINE_QUEUED ->
            Triple("${pendingRecordIds.size} Queued", StatusAmber, Icons.Rounded.CloudOff)
        syncStatus.type == SyncStatusType.LIVE_SYNCED -> Triple("All Synced", StatusGreen, Icons.Rounded.CloudDone)
        else -> Triple("Ready", MaterialTheme.colorScheme.primary, Icons.Rounded.CloudDone)
    }

    GoldBorderCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("offline_queue_card"),
        contentPadding = PaddingValues(18.dp),
        cornerRadius = 20.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "☁️ Offline Queue & Sync",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = badgeLabel,
                            tint = badgeColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor
                        )
                    }
                }
            }

            if (syncStatus.lastSyncedAt.isNotBlank()) {
                Text(
                    text = "Last successful sync: ${syncStatus.lastSyncedAt}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (errMsg.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StatusRed.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = errMsg,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusRed,
                            fontWeight = FontWeight.Medium
                        )
                        if (isAuthError) {
                            Text(
                                text = "Use your @ranlankacrm.com Firebase account to sync with the web CRM. Local-only PIN access cannot write to Firestore.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = onOpenSignIn,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("offline_queue_sign_in_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LockOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Sign In with @ranlankacrm.com")
                            }
                        }
                    }
                }
            }

            if (queuedRecords.isEmpty()) {
                Text(
                    text = "No pending local changes. All saved calls and edits are synced with the web CRM.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusGreen,
                    fontWeight = FontWeight.Medium
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${queuedRecords.size} record(s) waiting to upload:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = StatusAmber
                    )
                    queuedRecords.take(5).forEach { (id, record) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = record?.customerName?.ifBlank { record.phone }?.ifBlank { id } ?: id,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val meta = if (record != null) {
                                        listOf(record.status, record.callDate.take(10))
                                            .filter { it.isNotBlank() }
                                            .joinToString(" • ")
                                    } else {
                                        "Queued offline mutation"
                                    }
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "Pending",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusAmber
                                )
                            }
                        }
                    }
                    if (queuedRecords.size > 5) {
                        Text(
                            text = "+${queuedRecords.size - 5} more queued record(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Button(
                onClick = onRetrySyncNow,
                enabled = !isSyncing,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("offline_queue_retry_button")
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Syncing…")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (pendingRecordIds.isNotEmpty()) "Retry Sync Now (${pendingRecordIds.size})"
                        else "Check & Sync Now"
                    )
                }
            }
        }
    }
}
