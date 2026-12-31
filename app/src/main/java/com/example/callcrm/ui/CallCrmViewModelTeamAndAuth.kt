package com.example.callcrm.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import com.example.BuildConfig
import com.example.callcrm.CallCrmApplication
import com.example.callcrm.ai.ExtractedClosedDeal
import com.example.callcrm.ai.ExtractionUiState
import com.example.callcrm.ai.PhotoDealExtractor
import com.example.callcrm.ai.PreparedSlipPhoto
import com.example.callcrm.call.CallCaptureBus
import com.example.callcrm.call.CallerIdSuggestionBus
import com.example.callcrm.data.CrmRepository
import com.example.callcrm.data.DeviceCallLogReader
import com.example.callcrm.data.SaveOutcome
import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.CapturedCall
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmSharedState
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.MemberNumber
import com.example.callcrm.model.SyncStatusState
import com.example.callcrm.model.VoipCallLogEntry
import com.example.callcrm.reminders.ReminderScheduler
import com.example.callcrm.service.CallMonitorService
import com.example.callcrm.ui.theme.ThemeMode
import com.example.callcrm.update.ApkCompatibility
import com.example.callcrm.update.AppUpdateManager
import com.example.callcrm.update.AppUpdateState
import com.example.callcrm.update.GitHubReleaseInfo
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext


internal fun CallCrmViewModel.selectNonAdminRoleImpl(role: CrmUserRole) {
    viewModelScope.launch {
        val res = repository.selectNonAdminRole(role)
        if (res.isSuccess) {
            _snackbarEvents.tryEmit("Switched view to ${role.displayName} role")
        } else {
            _snackbarEvents.tryEmit(res.exceptionOrNull()?.message ?: "Role switch unavailable")
        }
    }
}

internal fun CallCrmViewModel.signInWithAccountImpl(
    email: String,
    password: String,
    onResult: (Result<CrmUserRole>) -> Unit
) {
    viewModelScope.launch {
        val res = repository.signInWithAccount(email, password)
        res.onSuccess { role ->
            _snackbarEvents.tryEmit("Signed in as ${role.displayName}")
            viewModelScope.launch { repository.syncNow() }
        }
        onResult(res)
    }
}

internal fun CallCrmViewModel.signOutAccountImpl() {
    viewModelScope.launch {
        repository.signOutAccount()
        _showSettings.value = false
        _snackbarEvents.tryEmit("Signed out")
    }
}

internal fun CallCrmViewModel.createTeamAccountImpl(
    displayName: String,
    email: String,
    password: String,
    role: CrmUserRole,
    assignedCompanies: List<String>,
    onResult: (Result<com.example.callcrm.model.CrmUserAccount>) -> Unit
) {
    viewModelScope.launch {
        val res = repository.createTeamAccount(displayName, email, password, role, assignedCompanies)
        res.onSuccess { acc ->
            _snackbarEvents.tryEmit("Account created for ${acc.displayName} (${acc.role.displayName})")
        }
        onResult(res)
    }
}

internal fun CallCrmViewModel.updateTeamAccountImpl(
    account: com.example.callcrm.model.CrmUserAccount,
    onResult: (Result<Unit>) -> Unit
) {
    viewModelScope.launch {
        val res = repository.updateTeamAccount(account)
        if (res.isSuccess) {
            _snackbarEvents.tryEmit("Updated account for ${account.displayName}")
        }
        onResult(res)
    }
}

internal fun CallCrmViewModel.removeTeamAccountImpl(
    uidOrEmail: String,
    onResult: (Result<Unit>) -> Unit
) {
    viewModelScope.launch {
        val res = repository.removeTeamAccount(uidOrEmail)
        if (res.isSuccess) {
            _snackbarEvents.tryEmit("Account removed")
        }
        onResult(res)
    }
}

internal fun CallCrmViewModel.clearAllTeamAccountsImpl(
    onResult: (Result<Int>) -> Unit
) {
    viewModelScope.launch {
        val res = repository.clearAllTeamAccounts()
        res.onSuccess { count ->
            _snackbarEvents.tryEmit("Cleared $count team account(s). Ready to add fresh accounts.")
        }
        onResult(res)
    }
}

internal fun CallCrmViewModel.sendAccountPasswordResetImpl(
    email: String,
    onResult: (Result<Unit>) -> Unit
) {
    viewModelScope.launch {
        val res = repository.sendAccountPasswordReset(email)
        if (res.isSuccess) {
            _snackbarEvents.tryEmit("Password reset email sent to $email")
        }
        onResult(res)
    }
}

internal fun CallCrmViewModel.signInAdminImpl(
    email: String,
    password: String,
    onResult: (Result<Unit>) -> Unit
) {
    viewModelScope.launch {
        val res = repository.signInAdmin(email, password)
        if (res.isSuccess) {
            _snackbarEvents.tryEmit("Signed in as Admin")
        }
        onResult(res)
    }
}

internal fun CallCrmViewModel.changeAdminPasswordImpl(
    email: String,
    currentPassword: String,
    newPassword: String,
    onResult: (Result<Unit>) -> Unit
) {
    viewModelScope.launch {
        val res = repository.changeAdminPassword(email, currentPassword, newPassword)
        if (res.isSuccess) {
            _snackbarEvents.tryEmit("Admin password updated in Firebase Authentication")
        }
        onResult(res)
    }
}

internal fun CallCrmViewModel.saveAccessControlConfigImpl(
    config: CrmAccessControlConfig,
    onResult: (Result<Unit>) -> Unit = {}
) {
    viewModelScope.launch {
        val res = repository.saveAccessControlConfig(config)
        if (res.isSuccess) {
            _snackbarEvents.tryEmit("Company & Role visibility saved to Firebase")
        } else {
            _snackbarEvents.tryEmit(res.exceptionOrNull()?.message ?: "Failed to save configuration")
        }
        onResult(res)
    }
}


internal fun CallCrmViewModel.changeOwnPasswordImpl(
    currentPassword: String,
    newPassword: String,
    onResult: (Result<Unit>) -> Unit = {}
) {
    viewModelScope.launch {
        val res = repository.changeOwnPassword(currentPassword, newPassword)
        res.onSuccess {
            _snackbarEvents.tryEmit("Your password was updated.")
        }.onFailure { err ->
            _snackbarEvents.tryEmit(err.message ?: "Could not update password.")
        }
        onResult(res)
    }
}

internal fun CallCrmViewModel.refreshTeamPresenceImpl(onDone: (Result<Int>) -> Unit = {}) {
    viewModelScope.launch {
        val res = repository.refreshTeamPresence()
        onDone(res.map { it.size })
    }
}

internal fun CallCrmViewModel.refreshTodayPettyCashImpl(onDone: (Result<Int>) -> Unit = {}) {
    viewModelScope.launch {
        val res = repository.refreshTodayPettyCash()
        onDone(res.map { it.size })
    }
}

internal fun CallCrmViewModel.addPettyCashEntryImpl(
    type: String,
    amountLkr: Double,
    company: String,
    branch: String,
    description: String,
    onResult: (Result<com.example.callcrm.model.PettyCashEntry>) -> Unit = {}
) {
    viewModelScope.launch {
        val res = repository.addPettyCashEntry(
            type = type,
            amountLkr = amountLkr,
            company = company,
            branch = branch,
            description = description
        )
        res.onSuccess { entry ->
            val label = if (entry.isDeposit) "Deposit" else "Expense"
            _snackbarEvents.tryEmit("$label saved (${FormatUtils.formatLkr(entry.amountLkr)})")
        }.onFailure { err ->
            _snackbarEvents.tryEmit(err.message ?: "Could not save petty cash entry.")
        }
        onResult(res)
    }
}

internal fun CallCrmViewModel.updatePettyCashEntryImpl(
    entryId: String,
    type: String,
    amountLkr: Double,
    company: String,
    branch: String,
    description: String,
    onResult: (Result<com.example.callcrm.model.PettyCashEntry>) -> Unit = {}
) {
    viewModelScope.launch {
        val res = repository.updatePettyCashEntry(
            entryId = entryId,
            type = type,
            amountLkr = amountLkr,
            company = company,
            branch = branch,
            description = description
        )
        res.onSuccess { entry ->
            val label = if (entry.isDeposit) "Deposit" else "Expense"
            _snackbarEvents.tryEmit("$label updated (${FormatUtils.formatLkr(entry.amountLkr)})")
        }.onFailure { err ->
            _snackbarEvents.tryEmit(err.message ?: "Could not update petty cash entry.")
        }
        onResult(res)
    }
}

internal fun CallCrmViewModel.deletePettyCashEntryImpl(
    entryId: String,
    onResult: (Result<Unit>) -> Unit = {}
) {
    viewModelScope.launch {
        val res = repository.deletePettyCashEntry(entryId)
        res.onSuccess {
            _snackbarEvents.tryEmit("Petty cash entry deleted.")
        }.onFailure { err ->
            _snackbarEvents.tryEmit(err.message ?: "Could not delete petty cash entry.")
        }
        onResult(res)
    }
}

