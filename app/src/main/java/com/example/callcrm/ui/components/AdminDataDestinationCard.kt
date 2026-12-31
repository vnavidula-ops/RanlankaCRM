package com.example.callcrm.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.callcrm.data.DataDestinationValidator
import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusAmber
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed

@Composable
fun AdminDataDestinationCard(
    settings: AppSettingsState,
    isSuperAdmin: Boolean,
    onSaveDestination: (
        projectId: String,
        apiKey: String,
        firestoreCollection: String,
        firestoreStateDoc: String,
        firestoreListCollection: String,
        customServerEnabled: Boolean,
        customServerUrl: String,
        customServerToken: String,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit,
    onTestCustomServer: (
        endpointUrl: String,
        bearerToken: String,
        onResult: (Result<String>) -> Unit
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isSuperAdmin) {
        val modeSummary = if (settings.customServerEnabled && settings.customServerUrl.isNotBlank()) {
            "Web CRM + External Server"
        } else {
            "Web CRM (Default)"
        }
        GoldBorderCard(
            modifier = modifier
                .fillMaxWidth()
                .testTag("data_destination_locked_card"),
            contentPadding = PaddingValues(18.dp),
            cornerRadius = 20.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StatusAmber.copy(alpha = 0.14f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Super Admin only lock",
                            tint = StatusAmber,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(20.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Data Destination & Server",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Active: $modeSummary",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Only Super Admin can view or change save paths.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = StatusAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "Super Admin",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = StatusAmber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
        return
    }

    var projectId by remember(settings.projectId) { mutableStateOf(settings.projectId) }
    var apiKey by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var showApiKey by remember { mutableStateOf(false) }

    var collectionPath by remember(settings.firestoreCollection) { mutableStateOf(settings.firestoreCollection) }
    var stateDoc by remember(settings.firestoreStateDoc) { mutableStateOf(settings.firestoreStateDoc) }
    var listCollection by remember(settings.firestoreListCollection) { mutableStateOf(settings.firestoreListCollection) }
    var showAdvancedPaths by remember { mutableStateOf(false) }

    var customEnabled by remember(settings.customServerEnabled) { mutableStateOf(settings.customServerEnabled) }
    var customUrl by remember(settings.customServerUrl) { mutableStateOf(settings.customServerUrl) }
    var customToken by remember(settings.customServerToken) { mutableStateOf(settings.customServerToken) }
    var showCustomToken by remember { mutableStateOf(false) }

    var isSaving by remember { mutableStateOf(false) }
    var saveFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    var isTestingPing by remember { mutableStateOf(false) }
    var pingFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    GoldBorderCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("data_destination_admin_card"),
        contentPadding = PaddingValues(18.dp),
        cornerRadius = 20.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = brandAccentText(),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Data Destination & Server",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = GoldAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "Super Admin Only",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = brandAccentText(),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "Point the app to a different Web CRM (Firestore) path or mirror all changes to an external HTTPS server.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Section 1: Web CRM (Firestore)
            Text(
                text = "Web CRM (Firestore) Target",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = projectId,
                onValueChange = {
                    projectId = it
                    saveFeedback = null
                },
                label = { Text("Firebase Project ID") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("destination_project_id_input")
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = {
                    apiKey = it
                    saveFeedback = null
                },
                label = { Text("Firebase Web API Key") },
                singleLine = true,
                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(
                        onClick = { showApiKey = !showApiKey },
                        modifier = Modifier.testTag("toggle_api_key_visibility")
                    ) {
                        Icon(
                            imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showApiKey) "Hide API key" else "Show API key"
                        )
                    }
                },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("destination_api_key_input")
            )

            // Expandable Firestore path inputs
            TextButton(
                onClick = { showAdvancedPaths = !showAdvancedPaths },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("toggle_advanced_paths_button"),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Firestore Paths ($collectionPath / $stateDoc)",
                        style = MaterialTheme.typography.labelLarge,
                        color = brandAccentText(),
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showAdvancedPaths) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (showAdvancedPaths) "Hide Firestore paths" else "Show Firestore paths",
                        tint = brandAccentText()
                    )
                }
            }

            AnimatedVisibility(visible = showAdvancedPaths) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = collectionPath,
                        onValueChange = {
                            collectionPath = it
                            saveFeedback = null
                        },
                        label = { Text("Collection Path") },
                        placeholder = { Text(AppSettingsState.DEFAULT_FIRESTORE_COLLECTION) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("destination_collection_input")
                    )
                    OutlinedTextField(
                        value = stateDoc,
                        onValueChange = {
                            stateDoc = it
                            saveFeedback = null
                        },
                        label = { Text("State Document ID") },
                        placeholder = { Text(AppSettingsState.DEFAULT_FIRESTORE_STATE_DOC) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("destination_state_doc_input")
                    )
                    OutlinedTextField(
                        value = listCollection,
                        onValueChange = {
                            listCollection = it
                            saveFeedback = null
                        },
                        label = { Text("Records List Collection") },
                        placeholder = { Text(AppSettingsState.DEFAULT_FIRESTORE_LIST_COLLECTION) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("destination_list_collection_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                collectionPath = AppSettingsState.DEFAULT_FIRESTORE_COLLECTION
                                stateDoc = AppSettingsState.DEFAULT_FIRESTORE_STATE_DOC
                                listCollection = AppSettingsState.DEFAULT_FIRESTORE_LIST_COLLECTION
                                saveFeedback = null
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("reset_firestore_paths_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reset Defaults")
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            // Section 2: Optional External HTTPS Server Mirror
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "External Web / Server Mirror",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Send copies to a custom HTTPS server on every add, edit, or delete.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = customEnabled,
                    onCheckedChange = {
                        customEnabled = it
                        saveFeedback = null
                    },
                    modifier = Modifier.testTag("custom_server_enabled_switch")
                )
            }

            AnimatedVisibility(visible = customEnabled || customUrl.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customUrl,
                        onValueChange = {
                            customUrl = it
                            pingFeedback = null
                            saveFeedback = null
                        },
                        label = { Text("Server Endpoint URL (https://...)") },
                        placeholder = { Text("https://crm.yourdomain.com/api/sync") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_server_url_input")
                    )

                    OutlinedTextField(
                        value = customToken,
                        onValueChange = {
                            customToken = it
                            pingFeedback = null
                            saveFeedback = null
                        },
                        label = { Text("Auth Bearer Token (optional)") },
                        singleLine = true,
                        visualTransformation = if (showCustomToken) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { showCustomToken = !showCustomToken },
                                modifier = Modifier.testTag("toggle_custom_token_visibility")
                            ) {
                                Icon(
                                    imageVector = if (showCustomToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showCustomToken) "Hide token" else "Show token"
                                )
                            }
                        },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_server_token_input")
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "POST JSON events: add_record, update_record, delete_records, test_ping. HTTPS only; token stays on this device and is never copied to Firestore or sent on redirects.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val validation = DataDestinationValidator.validateHttpsEndpointUrl(customUrl)
                            if (validation.isFailure) {
                                pingFeedback = false to (validation.exceptionOrNull()?.message ?: "Invalid server URL.")
                                return@OutlinedButton
                            }
                            isTestingPing = true
                            pingFeedback = null
                            onTestCustomServer(customUrl.trim(), customToken.trim()) { result ->
                                isTestingPing = false
                                pingFeedback = result.fold(
                                    onSuccess = { msg -> true to "Connected: $msg" },
                                    onFailure = { err -> false to (err.message ?: "Connection failed.") }
                                )
                            }
                        },
                        enabled = !isTestingPing && customUrl.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("test_custom_server_button")
                    ) {
                        if (isTestingPing) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sending Test Ping…")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.CloudUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Send Test Ping")
                        }
                    }

                    pingFeedback?.let { (ok, message) ->
                        StatusBanner(ok = ok, message = message)
                    }
                }
            }

            saveFeedback?.let { (ok, message) ->
                StatusBanner(ok = ok, message = message)
            }

            Button(
                onClick = {
                    val projCheck = DataDestinationValidator.validateProjectId(projectId)
                    if (projCheck.isFailure) {
                        saveFeedback = false to (projCheck.exceptionOrNull()?.message ?: "Invalid Project ID.")
                        return@Button
                    }
                    val colCheck = DataDestinationValidator.validateFirestoreSegment(collectionPath, "Collection Path")
                    if (colCheck.isFailure) {
                        saveFeedback = false to (colCheck.exceptionOrNull()?.message ?: "Invalid Collection Path.")
                        return@Button
                    }
                    val docCheck = DataDestinationValidator.validateFirestoreSegment(stateDoc, "State Document ID")
                    if (docCheck.isFailure) {
                        saveFeedback = false to (docCheck.exceptionOrNull()?.message ?: "Invalid State Document ID.")
                        return@Button
                    }
                    val listCheck = DataDestinationValidator.validateFirestoreSegment(listCollection, "Records List Collection")
                    if (listCheck.isFailure) {
                        saveFeedback = false to (listCheck.exceptionOrNull()?.message ?: "Invalid Records List Collection.")
                        return@Button
                    }
                    if (customEnabled) {
                        val urlCheck = DataDestinationValidator.validateHttpsEndpointUrl(customUrl)
                        if (urlCheck.isFailure) {
                            saveFeedback = false to (urlCheck.exceptionOrNull()?.message ?: "Invalid Server URL.")
                            return@Button
                        }
                    }

                    isSaving = true
                    saveFeedback = null
                    onSaveDestination(
                        projectId.trim(),
                        apiKey.trim(),
                        collectionPath.trim(),
                        stateDoc.trim(),
                        listCollection.trim(),
                        customEnabled,
                        customUrl.trim(),
                        customToken.trim()
                    ) { result ->
                        isSaving = false
                        saveFeedback = result.fold(
                            onSuccess = { true to "Saved. Testing Web CRM sync…" },
                            onFailure = { err -> false to (err.message ?: "Failed to save settings.") }
                        )
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("save_connection_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Saving…")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Save & Test Sync")
                }
            }
        }
    }
}

@Composable
private fun StatusBanner(ok: Boolean, message: String) {
    val tint = if (ok) StatusGreen else StatusRed
    val icon = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = if (ok) "Success" else "Error",
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = tint
            )
        }
    }
}
