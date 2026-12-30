package com.example.callcrm.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddBusiness
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusAmber
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.util.FormatUtils
import com.example.callcrm.ui.theme.StatusRed

@Composable
fun RoleSwitcherAndAdminLoginDialog(
    authSession: AuthSessionState,
    accessControl: CrmAccessControlConfig,
    onDismiss: () -> Unit,
    onSelectNonAdminRole: (CrmUserRole) -> Unit,
    onSignInAdmin: (email: String, password: String, onResult: (Result<Unit>) -> Unit) -> Unit,
    onSignInAccount: (email: String, password: String, onResult: (Result<CrmUserRole>) -> Unit) -> Unit = { email, pw, cb ->
        onSignInAdmin(email, pw) { res -> cb(res.map { CrmUserRole.ADMIN }) }
    },
    onSignOut: () -> Unit = {}
) {
    val hasTeamAccounts = accessControl.accounts.isNotEmpty()
    var showPasswordPrompt by remember(hasTeamAccounts) { mutableStateOf(hasTeamAccounts) }
    var emailInput by remember(accessControl.adminEmail, hasTeamAccounts) {
        mutableStateOf(
            if (hasTeamAccounts) authSession.displayEmail
            else accessControl.adminEmail.ifBlank { CrmAccessControlConfig.DEFAULT_ADMIN_EMAIL }
        )
    }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = GoldAccent)
                Text(
                    text = if (showPasswordPrompt) {
                        if (hasTeamAccounts) "Account Sign In" else "Admin Sign In"
                    } else {
                        "Select CRM Role"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (authSession.isSignedIn) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaroonPrimary.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${authSession.effectiveRole.badgeEmoji} ${authSession.effectiveDisplayName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaroonPrimary
                                )
                                if (authSession.displayEmail.isNotBlank()) {
                                    Text(
                                        text = authSession.displayEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "Remembered on this phone",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusGreen,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    onSignOut()
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("dialog_sign_out_button")
                            ) {
                                Text("Sign Out", color = StatusRed)
                            }
                        }
                    }
                }

                if (!showPasswordPrompt) {
                    Text(
                        text = "Active Role: ${authSession.effectiveRole.badgeEmoji} ${authSession.effectiveRole.displayName}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaroonPrimary
                    )
                    CrmUserRole.entries.forEach { role ->
                        val isCurrent = authSession.effectiveRole == role
                        val assignedCount = accessControl.companiesForRole(role).size
                        Surface(
                            onClick = {
                                if (role.isAdminOrAbove) {
                                    if (authSession.isAdmin && authSession.effectiveRole == role) {
                                        onDismiss()
                                    } else {
                                        errorMsg = null
                                        showPasswordPrompt = true
                                    }
                                } else {
                                    onSelectNonAdminRole(role)
                                    onDismiss()
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isCurrent) MaroonPrimary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(
                                width = if (isCurrent) 1.5.dp else 1.dp,
                                color = if (isCurrent) GoldAccent else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("role_option_${role.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${role.badgeEmoji} ${role.displayName}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when (role) {
                                            CrmUserRole.SUPER_ADMIN -> "Owner • Full access including Save Paths & Server"
                                            CrmUserRole.ADMIN -> "Full access • Companies, Accounts (Paths locked)"
                                            else -> "$assignedCount assigned companies • Summary & records"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isCurrent) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = StatusGreen
                                    )
                                } else if (role.isAdminOrAbove) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "Password protected",
                                        tint = GoldAccent
                                    )
                                }
                            }
                        }
                    }
                } else {
                    if (hasTeamAccounts) {
                        Text(
                            text = "Sign in with a different Admin, Boss, Manager, or Staff email and password. This phone remembers the signed-in account.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (!accessControl.adminPasswordChanged) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StatusAmber.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "Initial Admin setup: enter initial password 123 to unlock Admin, then change it in Settings -> Admin Password Management.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusAmber,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = {
                            emailInput = it
                            errorMsg = null
                        },
                        label = { Text(if (hasTeamAccounts) "Account Email" else "Admin Email") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_login_email_input")
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = {
                            passwordInput = it
                            errorMsg = null
                        },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle password visibility"
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_login_password_input")
                    )
                    if (!errorMsg.isNullOrBlank()) {
                        Text(
                            text = errorMsg.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusRed
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (showPasswordPrompt) {
                Button(
                    enabled = !isSubmitting && emailInput.isNotBlank() && passwordInput.isNotEmpty(),
                    onClick = {
                        isSubmitting = true
                        errorMsg = null
                        if (hasTeamAccounts) {
                            onSignInAccount(emailInput, passwordInput) { res ->
                                isSubmitting = false
                                if (res.isSuccess) {
                                    onDismiss()
                                } else {
                                    errorMsg = res.exceptionOrNull()?.message ?: "Sign in failed"
                                }
                            }
                        } else {
                            onSignInAdmin(emailInput, passwordInput) { res ->
                                isSubmitting = false
                                if (res.isSuccess) {
                                    onDismiss()
                                } else {
                                    errorMsg = res.exceptionOrNull()?.message ?: "Sign in failed"
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("admin_login_submit_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (hasTeamAccounts) "Sign In" else "Unlock Admin")
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        },
        dismissButton = {
            if (showPasswordPrompt && !hasTeamAccounts) {
                TextButton(onClick = { showPasswordPrompt = false }) {
                    Text("Back")
                }
            } else if (showPasswordPrompt && hasTeamAccounts) {
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    )
}

@Composable
fun AdminPasswordManagementCard(
    accessControl: CrmAccessControlConfig,
    onChangePassword: (email: String, currentPw: String, newPw: String, onResult: (Result<Unit>) -> Unit) -> Unit
) {
    var email by remember(accessControl.adminEmail) {
        mutableStateOf(accessControl.adminEmail.ifBlank { CrmAccessControlConfig.DEFAULT_ADMIN_EMAIL })
    }
    var currentPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirmPw by remember { mutableStateOf("") }
    var revealPasswords by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, GoldAccent.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, tint = GoldAccent)
                Text(
                    text = "🔐 Admin Password Management",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = if (!accessControl.adminPasswordChanged) {
                    "Initial setup active: enter current password 123 and set a new password (min 6 characters) saved securely via Firebase Authentication."
                } else {
                    "Change your Firebase Authentication Admin password. Use the updated password on next Admin login."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (!accessControl.adminPasswordChanged) StatusAmber else MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Admin Auth Email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = currentPw,
                onValueChange = {
                    currentPw = it
                    statusMessage = null
                },
                label = { Text("Current Password") },
                singleLine = true,
                visualTransformation = if (revealPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { revealPasswords = !revealPasswords }) {
                        Icon(
                            imageVector = if (revealPasswords) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle password visibility"
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_current_password_input")
            )
            OutlinedTextField(
                value = newPw,
                onValueChange = {
                    newPw = it
                    statusMessage = null
                },
                label = { Text("New Password (min 6 characters)") },
                singleLine = true,
                visualTransformation = if (revealPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_new_password_input")
            )
            OutlinedTextField(
                value = confirmPw,
                onValueChange = {
                    confirmPw = it
                    statusMessage = null
                },
                label = { Text("Confirm New Password") },
                singleLine = true,
                visualTransformation = if (revealPasswords) VisualTransformation.None else PasswordVisualTransformation(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_confirm_password_input")
            )

            statusMessage?.let { (ok, msg) ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ok) StatusGreen else StatusRed,
                    fontWeight = FontWeight.Medium
                )
            }

            Button(
                enabled = !isSaving && currentPw.isNotEmpty() && newPw.isNotEmpty() && confirmPw.isNotEmpty(),
                onClick = {
                    if (newPw != confirmPw) {
                        statusMessage = false to "New password and Confirm password do not match."
                        return@Button
                    }
                    if (newPw.length < 6) {
                        statusMessage = false to "New password must be at least 6 characters for Firebase Authentication."
                        return@Button
                    }
                    isSaving = true
                    statusMessage = null
                    onChangePassword(email, currentPw, newPw) { res ->
                        isSaving = false
                        res.onSuccess {
                            currentPw = ""
                            newPw = ""
                            confirmPw = ""
                            statusMessage = true to "✓ Password saved in Firebase Authentication. Initial code disabled."
                        }.onFailure { err ->
                            statusMessage = false to (err.message ?: "Unable to update password.")
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_admin_password_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Save New Password", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminCompanyAndRoleConfigCard(
    accessControl: CrmAccessControlConfig,
    onSaveConfig: (CrmAccessControlConfig, (Result<Unit>) -> Unit) -> Unit
) {
    var companies by remember(accessControl.companies, accessControl.companiesSchemaVersion) {
        mutableStateOf(FormatUtils.normalizeRanLankaCompanyList(accessControl.companies, fallbackToDefaults = false))
    }
    var bossCompanies by remember(accessControl.bossCompanies, accessControl.companiesSchemaVersion) {
        mutableStateOf(accessControl.bossCompanies.toSet())
    }
    var managerCompanies by remember(accessControl.managerCompanies, accessControl.companiesSchemaVersion) {
        mutableStateOf(accessControl.managerCompanies.toSet())
    }
    var staffCompanies by remember(accessControl.staffCompanies, accessControl.companiesSchemaVersion) {
        mutableStateOf(accessControl.staffCompanies.toSet())
    }
    var newCompanyName by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    fun addPendingCompany(raw: String): Boolean {
        val normalized = FormatUtils.normalizeCompanyName(raw)
        if (normalized.isEmpty()) return false
        val alreadyExists = companies.any { it.equals(normalized, ignoreCase = true) }
        if (alreadyExists) {
            statusMessage = false to "\"$normalized\" is already in the list."
            newCompanyName = ""
            return false
        }
        companies = companies + normalized
        bossCompanies = bossCompanies + normalized
        newCompanyName = ""
        statusMessage = true to "Added \"$normalized\". Tap Save below to apply to Firebase."
        return true
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, GoldAccent.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Business, contentDescription = null, tint = GoldAccent)
                Text(
                    text = "🏢 Companies & Role Visibility",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Add or remove companies and assign which companies Boss, Manager, and Staff can see on Summary & CRM.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newCompanyName,
                    onValueChange = { newCompanyName = it },
                    label = { Text("Add Company (e.g. Ran Lanka - Kandy (RNLKDY))") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { addPendingCompany(newCompanyName) }
                    ),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_add_company_input")
                )
                OutlinedButton(
                    enabled = newCompanyName.trim().isNotEmpty(),
                    onClick = { addPendingCompany(newCompanyName) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("admin_add_company_button")
                ) {
                    Icon(Icons.Rounded.AddBusiness, contentDescription = "Add company")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Active Companies (${companies.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = {
                            val missing = CrmAccessControlConfig.DEFAULT_COMPANIES_CONFIG.filter { def ->
                                companies.none { it.equals(def, ignoreCase = true) }
                            }
                            if (missing.isEmpty()) {
                                statusMessage = true to "All 7 default companies are already present."
                            } else {
                                companies = companies + missing
                                bossCompanies = bossCompanies + missing
                                managerCompanies = managerCompanies + missing
                                staffCompanies = staffCompanies + missing
                                statusMessage = true to "Restored ${missing.size} default company(ies). Tap Save below."
                            }
                        }
                    ) {
                        Text("Restore 7 Defaults", style = MaterialTheme.typography.labelMedium)
                    }
                }
                companies.forEach { comp ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = comp,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            if (companies.size > 1) {
                                IconButton(
                                    onClick = {
                                        companies = companies.filterNot { it.equals(comp, ignoreCase = true) }
                                        bossCompanies = bossCompanies.filterNot { it.equals(comp, ignoreCase = true) }.toSet()
                                        managerCompanies = managerCompanies.filterNot { it.equals(comp, ignoreCase = true) }.toSet()
                                        staffCompanies = staffCompanies.filterNot { it.equals(comp, ignoreCase = true) }.toSet()
                                        statusMessage = true to "Removed \"$comp\". Tap Save below to update Firebase."
                                    },
                                    modifier = Modifier.testTag("delete_company_$comp")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove $comp",
                                        tint = StatusRed
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            RoleCompanyAssignmentGroup(
                title = "💎 Boss Assigned Companies",
                allCompanies = companies,
                selected = bossCompanies,
                onToggle = { comp ->
                    bossCompanies = if (comp in bossCompanies) bossCompanies - comp else bossCompanies + comp
                }
            )
            RoleCompanyAssignmentGroup(
                title = "📋 Manager Assigned Companies",
                allCompanies = companies,
                selected = managerCompanies,
                onToggle = { comp ->
                    managerCompanies = if (comp in managerCompanies) managerCompanies - comp else managerCompanies + comp
                }
            )
            RoleCompanyAssignmentGroup(
                title = "🎧 Staff Assigned Companies",
                allCompanies = companies,
                selected = staffCompanies,
                onToggle = { comp ->
                    staffCompanies = if (comp in staffCompanies) staffCompanies - comp else staffCompanies + comp
                }
            )

            statusMessage?.let { (ok, msg) ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (ok) StatusGreen else StatusRed
                )
            }

            Button(
                enabled = !isSaving,
                onClick = {
                    if (newCompanyName.trim().isNotEmpty()) {
                        addPendingCompany(newCompanyName)
                    }
                    isSaving = true
                    statusMessage = null
                    val finalCompanies = FormatUtils.normalizeRanLankaCompanyList(companies, fallbackToDefaults = false)
                    onSaveConfig(
                        accessControl.copy(
                            companies = finalCompanies,
                            bossCompanies = finalCompanies.filter { c -> bossCompanies.any { it.equals(c, ignoreCase = true) } },
                            managerCompanies = finalCompanies.filter { c -> managerCompanies.any { it.equals(c, ignoreCase = true) } },
                            staffCompanies = finalCompanies.filter { c -> staffCompanies.any { it.equals(c, ignoreCase = true) } },
                            configured = true,
                            companiesSchemaVersion = CrmAccessControlConfig.CURRENT_COMPANIES_SCHEMA_VERSION
                        )
                    ) { result ->
                        isSaving = false
                        statusMessage = if (result.isSuccess) {
                            true to "✓ Saved ${finalCompanies.size} company(ies) to Firebase."
                        } else {
                            false to (result.exceptionOrNull()?.message ?: "Failed to save company list to Firebase.")
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_company_role_config_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Save Company & Role Access", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoleCompanyAssignmentGroup(
    title: String,
    allCompanies: List<String>,
    selected: Set<String>,
    onToggle: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            allCompanies.forEach { company ->
                FilterChip(
                    selected = company in selected,
                    onClick = { onToggle(company) },
                    label = { Text(company) }
                )
            }
        }
    }
}
