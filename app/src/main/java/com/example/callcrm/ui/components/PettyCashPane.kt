package com.example.callcrm.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.callcrm.data.PettyCashCodec
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmWebSettings
import com.example.callcrm.model.PettyCashEntry
import com.example.callcrm.ui.theme.GoldAccent
import com.example.callcrm.ui.theme.JetBrainsMono
import com.example.callcrm.ui.theme.MaroonPrimary
import com.example.callcrm.ui.theme.StatusGreen
import com.example.callcrm.ui.theme.StatusRed
import com.example.callcrm.util.FormatUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PettyCashPane(
    entries: List<PettyCashEntry>,
    webSettings: CrmWebSettings,
    accessControl: CrmAccessControlConfig,
    authSession: AuthSessionState,
    onRefresh: () -> Unit = {},
    onAddEntry: (
        type: String,
        amountLkr: Double,
        company: String,
        branch: String,
        description: String,
        onResult: (Result<PettyCashEntry>) -> Unit
    ) -> Unit,
    onUpdateEntry: (
        entryId: String,
        type: String,
        amountLkr: Double,
        company: String,
        branch: String,
        description: String,
        onResult: (Result<PettyCashEntry>) -> Unit
    ) -> Unit = { _, _, _, _, _, _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) },
    onDeleteEntry: (
        entryId: String,
        onResult: (Result<Unit>) -> Unit
    ) -> Unit = { _, cb -> cb(Result.failure(IllegalStateException("Unavailable"))) }
) {
    val allowedCompanies = remember(accessControl, authSession, webSettings.companies) {
        val scoped = accessControl.companiesForSession(authSession)
        scoped.ifEmpty { webSettings.companies }
    }
    val showroomOptions = remember(webSettings.branches) {
        (CrmWebSettings.SHOWROOM_BRANCHES + webSettings.branches.map { FormatUtils.normalizeShowroom(it) })
            .filter { it.isNotBlank() }
            .distinct()
    }

    var entryType by remember { mutableStateOf(PettyCashEntry.TYPE_EXPENSE) }
    var amountText by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var company by remember(allowedCompanies) { mutableStateOf(allowedCompanies.firstOrNull().orEmpty()) }
    var branch by remember(showroomOptions) { mutableStateOf(showroomOptions.firstOrNull().orEmpty().ifBlank { "Nawala" }) }
    var editingEntry by remember { mutableStateOf<PettyCashEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<PettyCashEntry?>(null) }
    var isDeleting by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val scrollState = rememberScrollState()
    LaunchedEffect(editingEntry?.id) {
        if (editingEntry != null) {
            scrollState.animateScrollTo(0)
        }
    }

    LaunchedEffect(allowedCompanies) {
        if (editingEntry == null && company !in allowedCompanies) {
            company = allowedCompanies.firstOrNull().orEmpty()
        }
    }

    val totals = remember(entries) { PettyCashCodec.computeTotals(entries) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Today's Totals Summary Card
        GoldBorderCard(contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            tint = GoldAccent
                        )
                        Column {
                            Text(
                                text = "Today's Petty Cash",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = FormatUtils.todayDate(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("petty_cash_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh petty cash",
                            tint = brandAccentText()
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PettyCashMiniStat(
                        label = "Deposits",
                        value = FormatUtils.formatLkr(totals.totalDepositsLkr),
                        accent = StatusGreen,
                        modifier = Modifier.weight(1f)
                    )
                    PettyCashMiniStat(
                        label = "Expenses",
                        value = FormatUtils.formatLkr(totals.totalExpensesLkr),
                        accent = StatusRed,
                        modifier = Modifier.weight(1f)
                    )
                }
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
                        Text(
                            text = "Today Net Balance",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = brandAccentText()
                        )
                        Text(
                            text = FormatUtils.formatLkr(totals.netBalanceLkr),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            color = if (totals.netBalanceLkr >= 0) StatusGreen else StatusRed
                        )
                    }
                }
            }
        }

        // Entry Form Card
        GoldBorderCard(contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (editingEntry != null) "Edit Petty Cash Entry" else "Add Petty Cash Entry",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (editingEntry != null) {
                        TextButton(
                            onClick = {
                                editingEntry = null
                                amountText = ""
                                description = ""
                                entryType = PettyCashEntry.TYPE_EXPENSE
                                errorMsg = null
                            },
                            modifier = Modifier.testTag("petty_cash_cancel_edit_button")
                        ) {
                            Text("Cancel")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = entryType == PettyCashEntry.TYPE_EXPENSE,
                        onClick = {
                            entryType = PettyCashEntry.TYPE_EXPENSE
                            errorMsg = null
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Expense") },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("petty_cash_type_expense")
                    )
                    FilterChip(
                        selected = entryType == PettyCashEntry.TYPE_DEPOSIT,
                        onClick = {
                            entryType = PettyCashEntry.TYPE_DEPOSIT
                            errorMsg = null
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Deposit") },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("petty_cash_type_deposit")
                    )
                }

                GoldTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it.filter { ch -> ch.isDigit() || ch == '.' }
                        errorMsg = null
                    },
                    label = "Amount (LKR) *",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.testTag("petty_cash_amount_input")
                )

                GoldTextField(
                    value = description,
                    onValueChange = {
                        description = it
                        errorMsg = null
                    },
                    label = if (entryType == PettyCashEntry.TYPE_DEPOSIT) {
                        "Deposit Source / Reason *"
                    } else {
                        "Expense Description *"
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.testTag("petty_cash_description_input")
                )

                if (allowedCompanies.isNotEmpty()) {
                    DropdownSelector(
                        label = "Company",
                        selected = company,
                        options = allowedCompanies,
                        onSelect = { company = it }
                    )
                }

                Text(
                    text = "Showroom / Branch",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    showroomOptions.forEach { sr ->
                        FilterChip(
                            selected = branch.equals(sr, ignoreCase = true),
                            onClick = { branch = sr },
                            label = { Text(sr) }
                        )
                    }
                }

                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusRed,
                        fontWeight = FontWeight.Medium
                    )
                }

                Button(
                    enabled = !isSaving,
                    onClick = {
                        val parsed = amountText.trim().toDoubleOrNull()
                        if (parsed == null || parsed <= 0.0) {
                            errorMsg = "Please enter a valid amount in LKR."
                            return@Button
                        }
                        if (description.trim().isBlank()) {
                            errorMsg = "Please enter a short description."
                            return@Button
                        }
                        isSaving = true
                        val currentEdit = editingEntry
                        if (currentEdit != null) {
                            onUpdateEntry(currentEdit.id, entryType, parsed, company, branch, description.trim()) { res ->
                                isSaving = false
                                res.onSuccess {
                                    editingEntry = null
                                    amountText = ""
                                    description = ""
                                    entryType = PettyCashEntry.TYPE_EXPENSE
                                    errorMsg = null
                                }.onFailure { err ->
                                    errorMsg = err.message ?: "Failed to update entry."
                                }
                            }
                        } else {
                            onAddEntry(entryType, parsed, company, branch, description.trim()) { res ->
                                isSaving = false
                                res.onSuccess {
                                    amountText = ""
                                    description = ""
                                    errorMsg = null
                                }.onFailure { err ->
                                    errorMsg = err.message ?: "Failed to save entry."
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (entryType == PettyCashEntry.TYPE_DEPOSIT) StatusGreen else MaroonPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("petty_cash_save_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    val verb = if (editingEntry != null) "Update" else "Save"
                    Text(
                        text = if (entryType == PettyCashEntry.TYPE_DEPOSIT) "$verb Deposit" else "$verb Expense",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Today's Entries List
        GoldBorderCard(contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Today's Entries (${entries.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (entries.isEmpty()) {
                    Text(
                        text = "No expenses or deposits recorded yet today.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    entries.forEachIndexed { idx, entry ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        val isOwner = (entry.ownerUid.isNotBlank() && entry.ownerUid == authSession.effectiveUid()) ||
                            (authSession.displayEmail.isNotBlank() && entry.ownerEmail.equals(authSession.displayEmail, ignoreCase = true))
                        val canModify = authSession.isSuperAdmin ||
                            accessControl.canSessionViewAllSummary(authSession) ||
                            isOwner ||
                            accessControl.isManagerialSession(authSession)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = entry.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(if (entry.isDeposit) "Deposit" else "Expense")
                                            if (entry.company.isNotBlank()) append(" • ${FormatUtils.extractCompanyCode(entry.company)}")
                                            if (entry.branch.isNotBlank()) append(" • ${entry.branch}")
                                            if (entry.ownerName.isNotBlank()) append(" • ${entry.ownerName}")
                                            if (entry.time.isNotBlank()) append(" • ${entry.time}")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${if (entry.isDeposit) "+" else "-"}${FormatUtils.formatLkr(entry.amountLkr)}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.Bold,
                                    color = if (entry.isDeposit) StatusGreen else StatusRed
                                )
                            }
                            if (canModify) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = {
                                            editingEntry = entry
                                            entryType = if (entry.isDeposit) PettyCashEntry.TYPE_DEPOSIT else PettyCashEntry.TYPE_EXPENSE
                                            amountText = if (entry.amountLkr % 1.0 == 0.0) {
                                                entry.amountLkr.toLong().toString()
                                            } else {
                                                entry.amountLkr.toString()
                                            }
                                            description = entry.description
                                            if (entry.company.isNotBlank()) company = entry.company
                                            if (entry.branch.isNotBlank()) branch = entry.branch
                                            errorMsg = null
                                        },
                                        modifier = Modifier.testTag("petty_cash_edit_${entry.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Edit ${entry.description}",
                                            tint = brandAccentText(),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { deleteTarget = entry },
                                        modifier = Modifier.testTag("petty_cash_delete_${entry.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete ${entry.description}",
                                            tint = StatusRed,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(84.dp))
    }

    val pendingDelete = deleteTarget
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { if (!isDeleting) deleteTarget = null },
            title = { Text("Delete Petty Cash Entry?") },
            text = {
                Text(
                    "Remove \"${pendingDelete.description}\" (${FormatUtils.formatLkr(pendingDelete.amountLkr)}) from today's petty cash?"
                )
            },
            confirmButton = {
                Button(
                    enabled = !isDeleting,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                    onClick = {
                        isDeleting = true
                        onDeleteEntry(pendingDelete.id) { res ->
                            isDeleting = false
                            res.onSuccess {
                                if (editingEntry?.id == pendingDelete.id) {
                                    editingEntry = null
                                    amountText = ""
                                    description = ""
                                }
                                deleteTarget = null
                            }.onFailure { err ->
                                errorMsg = err.message ?: "Failed to delete entry."
                                deleteTarget = null
                            }
                        }
                    },
                    modifier = Modifier.testTag("petty_cash_confirm_delete_button")
                ) {
                    Text(if (isDeleting) "Deleting..." else "Delete")
                }
            },
            dismissButton = {
                OutlinedButton(
                    enabled = !isDeleting,
                    onClick = { deleteTarget = null }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun PettyCashMiniStat(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
