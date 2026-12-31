package com.example.callcrm.ui.root

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * Sync error details dialog.
 * Confirm is always "Retry Now" and Dismiss is always "Close".
 * When the error indicates an authorization failure (401/403), a separate
 * "Open Settings" action is rendered inside the dialog content.
 */
@Composable
fun SyncErrorDialog(
    errorMessage: String,
    onRetryNow: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val isAuthError = errorMessage.contains("401") || errorMessage.contains("403")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sync Error Details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (isAuthError) {
                    Text(
                        text = "Authentication failed (401/403). Check your connection or account settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("sync_error_open_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Open Settings"
                        )
                        Text(
                            text = "  Open Settings",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onRetryNow,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("sync_error_retry_button")
            ) {
                Text("Retry Now")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("sync_error_close_button")
            ) {
                Text("Close")
            }
        }
    )
}
