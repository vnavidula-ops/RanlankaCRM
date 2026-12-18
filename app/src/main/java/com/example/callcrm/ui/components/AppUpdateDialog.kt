package com.example.callcrm.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.SecurityUpdateGood
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.StatusAmber
import com.example.callcrm.ui.theme.StatusBlue
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.update.AppUpdateManager
import com.example.callcrm.update.AppUpdateState
import com.example.callcrm.update.GitHubReleaseInfo

@Composable
fun AppUpdateDialog(
    updateState: AppUpdateState,
    onDismiss: () -> Unit,
    onDownloadAndInstall: (GitHubReleaseInfo) -> Unit,
    onInstallReadyApk: (GitHubReleaseInfo, String) -> Unit,
    onOpenInstallPermission: () -> Unit,
    onUninstallForCleanUpdate: () -> Unit = {},
    onShareOrSaveApk: (String) -> Unit = {}
) {
    val release = when (updateState) {
        is AppUpdateState.UpdateAvailable -> updateState.release
        is AppUpdateState.Downloading -> updateState.release
        is AppUpdateState.ReadyToInstall -> updateState.release
        is AppUpdateState.NeedsInstallPermission -> updateState.release
        is AppUpdateState.SignatureMismatch -> updateState.release
        else -> null
    } ?: return

    AlertDialog(
        onDismissRequest = {
            if (updateState !is AppUpdateState.Downloading) onDismiss()
        },
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "App Update Available",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "New: ${release.tagName}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            val sizeLabel = AppUpdateManager.formatBytes(release.apkSizeBytes)
                            if (sizeLabel.isNotBlank()) {
                                InfoChip(text = sizeLabel, tint = StatusBlue)
                            }
                        }
                        Text(
                            text = "Installed: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (release.releaseNotes.isNotBlank()) {
                    Text(
                        text = "What's New:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = release.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                when (updateState) {
                    is AppUpdateState.Downloading -> {
                        Spacer(Modifier.height(2.dp))
                        val pctInt = (updateState.progress * 100).toInt().coerceIn(0, 100)
                        LinearProgressIndicator(
                            progress = { updateState.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Downloading APK... $pctInt%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    is AppUpdateState.NeedsInstallPermission -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StatusBlue.copy(alpha = 0.1f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "APK downloaded! Allow \"Install unknown apps\" for CallCRM so Android can install this update.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusBlue,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    is AppUpdateState.ReadyToInstall -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StatusGreen.copy(alpha = 0.1f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Update ready! Tap Install Now if the Android installer didn't open automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusGreen,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    is AppUpdateState.SignatureMismatch -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StatusAmber.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "One-Time Clean Reinstall Required",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusAmber
                                )
                                Text(
                                    text = buildString {
                                        append("Android blocked overwriting v${BuildConfig.VERSION_NAME} because it was signed with a different key from this GitHub build (this causes \"App not installed\").\n\n")
                                        if (!updateState.savedDownloadsName.isNullOrBlank()) {
                                            append("✓ Saved to Downloads: ${updateState.savedDownloadsName}\n")
                                            append("1. Tap \"Uninstall Old App\" below.\n")
                                            append("2. Open your phone's Files / Downloads app and tap ${updateState.savedDownloadsName}.\n")
                                        } else {
                                            append("1. Tap \"Save / Share APK\" so you don't lose the downloaded file.\n")
                                            append("2. Uninstall CallCRM once, then install the saved APK.\n")
                                        }
                                        append("Your CRM records are safely synced in Web CRM, and all future GitHub updates will update directly!")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    else -> Unit
                }
            }
        },
        confirmButton = {
            when (updateState) {
                is AppUpdateState.UpdateAvailable -> {
                    Button(
                        onClick = { onDownloadAndInstall(release) },
                        modifier = Modifier.testTag("update_download_install_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Text("  Download & Install")
                    }
                }
                is AppUpdateState.Downloading -> {
                    Button(onClick = {}, enabled = false) {
                        Text("Downloading...")
                    }
                }
                is AppUpdateState.NeedsInstallPermission -> {
                    Button(
                        onClick = onOpenInstallPermission,
                        modifier = Modifier.testTag("update_allow_install_button")
                    ) {
                        Icon(Icons.Rounded.SecurityUpdateGood, contentDescription = null)
                        Text("  Allow & Install")
                    }
                }
                is AppUpdateState.ReadyToInstall -> {
                    Button(
                        onClick = { onInstallReadyApk(release, updateState.apkFilePath) },
                        modifier = Modifier.testTag("update_install_now_button")
                    ) {
                        Icon(Icons.Rounded.InstallMobile, contentDescription = null)
                        Text("  Install Now")
                    }
                }
                is AppUpdateState.SignatureMismatch -> {
                    Button(
                        onClick = onUninstallForCleanUpdate,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("update_uninstall_old_button")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                        Text("  Uninstall Old App")
                    }
                }
                else -> Unit
            }
        },
        dismissButton = {
            if (updateState !is AppUpdateState.Downloading) {
                when (updateState) {
                    is AppUpdateState.NeedsInstallPermission -> {
                        OutlinedButton(
                            onClick = { onInstallReadyApk(release, updateState.apkFilePath) }
                        ) {
                            Text("Retry Install")
                        }
                    }
                    is AppUpdateState.SignatureMismatch -> {
                        OutlinedButton(
                            onClick = { onShareOrSaveApk(updateState.apkFilePath) }
                        ) {
                            Text("Save / Share APK")
                        }
                    }
                    else -> {
                        TextButton(onClick = onDismiss) {
                            Text("Later")
                        }
                    }
                }
            }
        }
    )
}
