package com.example.callcrm.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.VerifiedUser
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmUserAccount
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.GoldBright
import com.example.callcrm.ui.theme.MaroonDark
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusAmber
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed

@Composable
fun AccountSignInScreen(
    accessControl: CrmAccessControlConfig,
    onSignInAccount: (email: String, password: String, onResult: (Result<CrmUserRole>) -> Unit) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (isSubmitting || email.isBlank() || password.isEmpty()) return
        isSubmitting = true
        errorMsg = null
        onSignInAccount(email, password) { res ->
            isSubmitting = false
            res.onFailure { err ->
                errorMsg = err.message ?: "Sign in failed. Please check your email and password."
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(MaroonDark, MaroonPrimary, Color(0xFF3E0A1E))
                )
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .imePadding()
    ) {
        Image(
            painter = painterResource(id = R.drawable.ranlanka_watermark),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .align(Alignment.Center)
                .size(280.dp)
                .alpha(0.08f)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ranlanka_logo),
                contentDescription = "Ran Lanka CRM",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .widthIn(max = 220.dp)
                    .height(84.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Ran Lanka Call CRM",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = GoldBright
            )
            Text(
                text = "Sign in once with your assigned account",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(22.dp))

            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.2.dp, GoldAccent.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = GoldAccent)
                        Text(
                            text = "Account Sign In",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (!accessControl.adminPasswordChanged) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StatusAmber.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "Admin initial setup: ${accessControl.adminEmail} with code 123. Team members use the email & password created by Admin.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusAmber,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            errorMsg = null
                        },
                        label = { Text("Email Address") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("signin_email_input")
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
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
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("signin_password_input")
                    )

                    if (!errorMsg.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StatusRed.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = errorMsg.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusRed,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Button(
                        enabled = !isSubmitting && email.isNotBlank() && password.isNotEmpty(),
                        onClick = { submit() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("signin_submit_button")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Sign In", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = StatusGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "This phone will remember your account until you sign out.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminTeamAccountsCard(
    accessControl: CrmAccessControlConfig,
    isSuperAdmin: Boolean = false,
    onCreateAccount: (
        displayName: String,
        email: String,
        password: String,
        role: CrmUserRole,
        assignedCompanies: List<String>,
        onResult: (Result<CrmUserAccount>) -> Unit
    ) -> Unit,
    onUpdateAccount: (CrmUserAccount, (Result<Unit>) -> Unit) -> Unit,
    onDeleteAccount: (uidOrEmail: String, (Result<Unit>) -> Unit) -> Unit,
    onSendPasswordReset: (email: String, (Result<Unit>) -> Unit) -> Unit
) {
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var selectedRole by remember { mutableStateOf(CrmUserRole.STAFF) }
    var useCustomCompanies by remember { mutableStateOf(false) }
    var customCompanies by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isCreating by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var roleFilter by remember { mutableStateOf<CrmUserRole?>(null) }

    var editingAccount by remember { mutableStateOf<CrmUserAccount?>(null) }
    var deletingAccount by remember { mutableStateOf<CrmUserAccount?>(null) }

    val teamRoles = remember(isSuperAdmin) {
        if (isSuperAdmin) {
            listOf(CrmUserRole.ADMIN, CrmUserRole.BOSS, CrmUserRole.MANAGER, CrmUserRole.STAFF)
        } else {
            listOf(CrmUserRole.BOSS, CrmUserRole.MANAGER, CrmUserRole.STAFF)
        }
    }
    val roleCounts = remember(accessControl.accounts) {
        mapOf(
            CrmUserRole.ADMIN to accessControl.accounts.count { it.role == CrmUserRole.ADMIN },
            CrmUserRole.BOSS to accessControl.accounts.count { it.role == CrmUserRole.BOSS },
            CrmUserRole.MANAGER to accessControl.accounts.count { it.role == CrmUserRole.MANAGER },
            CrmUserRole.STAFF to accessControl.accounts.count { it.role == CrmUserRole.STAFF }
        )
    }
    val filteredAccounts = remember(accessControl.accounts, roleFilter) {
        val list = if (roleFilter == null) accessControl.accounts
        else accessControl.accounts.filter { it.role == roleFilter }
        list.sortedWith(compareBy({ it.role.ordinal }, { it.displayName.lowercase() }))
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
                Icon(Icons.Rounded.ManageAccounts, contentDescription = null, tint = GoldAccent)
                Text(
                    text = "👥 Team Accounts (${accessControl.accounts.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = if (isSuperAdmin) {
                    "Super Admin can create Admin, Boss, Manager, and Staff logins. Only Super Admin can change Data Destination paths."
                } else {
                    "Create logins for Boss, Manager, and Staff. Admin accounts and Data Destination paths are protected by Super Admin."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(CrmUserRole.ADMIN, CrmUserRole.BOSS, CrmUserRole.MANAGER, CrmUserRole.STAFF).forEach { r ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaroonPrimary.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "${r.badgeEmoji} ${r.displayName}: ${roleCounts[r] ?: 0}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaroonPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = {
                    displayName = it
                    statusMessage = null
                },
                label = { Text("Full Name (e.g. Kasun Perera)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("team_account_name_input")
            )
            OutlinedTextField(
                value = email,
                onValueChange = {
                    email = it
                    statusMessage = null
                },
                label = { Text("Login Email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("team_account_email_input")
            )
            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    statusMessage = null
                },
                label = { Text("Temporary Password (min 6 chars)") },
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
                    .testTag("team_account_password_input")
            )

            Text(
                text = "Role",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                teamRoles.forEach { role ->
                    FilterChip(
                        selected = selectedRole == role,
                        onClick = { selectedRole = role },
                        label = { Text("${role.badgeEmoji} ${role.displayName}") },
                        modifier = Modifier.testTag("team_role_chip_${role.name.lowercase()}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Custom company access",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (useCustomCompanies) "Pick exact companies for this user" else "Uses ${selectedRole.displayName} default companies",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = useCustomCompanies,
                    onCheckedChange = { enabled ->
                        useCustomCompanies = enabled
                        if (enabled && customCompanies.isEmpty()) {
                            customCompanies = accessControl.companiesForRole(selectedRole).toSet()
                        }
                    }
                )
            }

            if (useCustomCompanies) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    accessControl.companies.forEach { comp ->
                        FilterChip(
                            selected = comp in customCompanies,
                            onClick = {
                                customCompanies = if (comp in customCompanies) customCompanies - comp else customCompanies + comp
                            },
                            label = { Text(comp) }
                        )
                    }
                }
            }

            statusMessage?.let { (ok, msg) ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = (if (ok) StatusGreen else StatusRed).copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, (if (ok) StatusGreen else StatusRed).copy(alpha = 0.4f))
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (ok) StatusGreen else StatusRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Button(
                enabled = !isCreating && displayName.isNotBlank() && email.isNotBlank() && password.length >= 6,
                onClick = {
                    isCreating = true
                    statusMessage = null
                    val assigned = if (useCustomCompanies) {
                        accessControl.companies.filter { it in customCompanies }
                    } else {
                        emptyList()
                    }
                    onCreateAccount(displayName, email, password, selectedRole, assigned) { res ->
                        isCreating = false
                        res.onSuccess { created ->
                            displayName = ""
                            email = ""
                            password = ""
                            useCustomCompanies = false
                            customCompanies = emptySet()
                            statusMessage = true to "✓ Created ${created.role.displayName} account for ${created.displayName} (${created.email})."
                        }.onFailure { err ->
                            statusMessage = false to (err.message ?: "Failed to create account.")
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaroonPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("create_team_account_button")
            ) {
                if (isCreating) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(Modifier.width(8.dp))
                } else {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text("Create Account", fontWeight = FontWeight.Bold)
            }

            if (accessControl.accounts.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = "Registered Team Accounts (${filteredAccounts.size}/${accessControl.accounts.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                if (accessControl.accounts.size > 4) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = roleFilter == null,
                            onClick = { roleFilter = null },
                            label = { Text("All (${accessControl.accounts.size})") }
                        )
                        listOf(CrmUserRole.ADMIN, CrmUserRole.BOSS, CrmUserRole.MANAGER, CrmUserRole.STAFF).forEach { r ->
                            val cnt = roleCounts[r] ?: 0
                            if (cnt > 0 || roleFilter == r) {
                                FilterChip(
                                    selected = roleFilter == r,
                                    onClick = { roleFilter = r },
                                    label = { Text("${r.badgeEmoji} ${r.displayName} ($cnt)") }
                                )
                            }
                        }
                    }
                }
                filteredAccounts.forEach { acc ->
                    val canManage = isSuperAdmin || !acc.role.isAdminOrAbove
                    TeamAccountRow(
                        account = acc,
                        canManage = canManage,
                        onToggleActive = { isActive ->
                            onUpdateAccount(acc.copy(active = isActive)) { res ->
                                statusMessage = res.fold(
                                    onSuccess = { true to "${acc.displayName} is now ${if (isActive) "Active" else "Disabled (will sign out on sync)"}." },
                                    onFailure = { false to (it.message ?: "Failed to update account.") }
                                )
                            }
                        },
                        onEdit = { editingAccount = acc },
                        onSendReset = {
                            onSendPasswordReset(acc.email) { res ->
                                statusMessage = res.fold(
                                    onSuccess = { true to "✓ Password reset email sent to ${acc.email}." },
                                    onFailure = { false to (it.message ?: "Could not send reset email.") }
                                )
                            }
                        },
                        onDelete = { deletingAccount = acc }
                    )
                }
            }
        }
    }

    editingAccount?.let { account ->
        EditTeamAccountDialog(
            account = account,
            allCompanies = accessControl.companies,
            canAssignAdmin = isSuperAdmin,
            onDismiss = { editingAccount = null },
            onSave = { updated ->
                onUpdateAccount(updated) { res ->
                    if (res.isSuccess) {
                        editingAccount = null
                        statusMessage = true to "✓ Updated ${updated.displayName} (${updated.role.displayName})."
                    } else {
                        statusMessage = false to (res.exceptionOrNull()?.message ?: "Update failed.")
                    }
                }
            }
        )
    }

    deletingAccount?.let { account ->
        AlertDialog(
            onDismissRequest = { deletingAccount = null },
            title = { Text("Remove Account?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Remove ${account.displayName} (${account.email}) from Ran Lanka CRM? Their phone will be signed out on next sync.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                    onClick = {
                        val target = account.uid.ifBlank { account.email }
                        onDeleteAccount(target) { res ->
                            deletingAccount = null
                            statusMessage = res.fold(
                                onSuccess = { true to "Removed ${account.displayName}." },
                                onFailure = { false to (it.message ?: "Remove failed.") }
                            )
                        }
                    }
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingAccount = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun TeamAccountRow(
    account: CrmUserAccount,
    canManage: Boolean = true,
    onToggleActive: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onSendReset: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (account.active) {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        } else {
            StatusRed.copy(alpha = 0.08f)
        },
        border = BorderStroke(
            1.dp,
            if (account.active) MaterialTheme.colorScheme.outline.copy(alpha = 0.4f) else StatusRed.copy(alpha = 0.35f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${account.role.badgeEmoji} ${account.displayName.ifBlank { account.email.substringBefore('@') }}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = account.email,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${account.role.displayName} • " + when {
                            account.role.isAdminOrAbove -> "All companies (paths Super Admin only)"
                            account.assignedCompanies.isEmpty() -> "Role default companies"
                            else -> "${account.assignedCompanies.size} custom company(ies)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (account.active) MaroonPrimary else StatusRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (canManage) {
                    Switch(
                        checked = account.active,
                        onCheckedChange = onToggleActive
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = StatusAmber.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "Protected",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusAmber,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            if (canManage) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onSendReset,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Email, contentDescription = "Send password reset email", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset", style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.width(6.dp))
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit account")
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove account", tint = StatusRed)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditTeamAccountDialog(
    account: CrmUserAccount,
    allCompanies: List<String>,
    canAssignAdmin: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (CrmUserAccount) -> Unit
) {
    var name by remember { mutableStateOf(account.displayName) }
    var role by remember { mutableStateOf(account.role) }
    var useCustom by remember { mutableStateOf(account.assignedCompanies.isNotEmpty()) }
    var selectedCompanies by remember { mutableStateOf(account.assignedCompanies.toSet()) }
    val teamRoles = remember(canAssignAdmin) {
        if (canAssignAdmin) {
            listOf(CrmUserRole.ADMIN, CrmUserRole.BOSS, CrmUserRole.MANAGER, CrmUserRole.STAFF)
        } else {
            listOf(CrmUserRole.BOSS, CrmUserRole.MANAGER, CrmUserRole.STAFF)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.GroupAdd, contentDescription = null, tint = GoldAccent)
                Text("Edit Account", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(account.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Role", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    teamRoles.forEach { r ->
                        FilterChip(
                            selected = role == r,
                            onClick = { role = r },
                            label = { Text("${r.badgeEmoji} ${r.displayName}") }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Custom companies", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Switch(checked = useCustom, onCheckedChange = { useCustom = it })
                }
                if (useCustom) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        allCompanies.forEach { comp ->
                            FilterChip(
                                selected = comp in selectedCompanies,
                                onClick = {
                                    selectedCompanies = if (comp in selectedCompanies) selectedCompanies - comp else selectedCompanies + comp
                                },
                                label = { Text(comp) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val assigned = if (useCustom) allCompanies.filter { it in selectedCompanies } else emptyList()
                    onSave(account.copy(displayName = name.trim(), role = role, assignedCompanies = assigned))
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
