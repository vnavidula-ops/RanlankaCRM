package com.example.callcrm.data

import com.example.callcrm.model.AppSettingsState
import com.example.callcrm.model.AuthSessionState
import com.example.callcrm.model.BossCallLogPayload
import com.example.callcrm.model.CrmAccessControlConfig
import com.example.callcrm.model.CrmRecord
import com.example.callcrm.model.CrmSharedState
import com.example.callcrm.model.CrmUserAccount
import com.example.callcrm.model.CrmUserRole
import com.example.callcrm.model.DeviceCallLogEntry
import com.example.callcrm.model.PendingMutation
import com.example.callcrm.model.PettyCashEntry
import com.example.callcrm.model.SyncStatusState
import com.example.callcrm.model.SyncStatusType
import com.example.callcrm.model.TeamMemberDailyLog
import com.example.callcrm.model.TeamMemberPresence
import com.example.callcrm.model.TodayTempRecording
import com.example.callcrm.util.FormatUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

internal suspend fun CrmRepository.selectNonAdminRoleImpl(role: CrmUserRole): Result<Unit> = withContext(scope.coroutineContext) {
    if (role.isAdminOrAbove) {
        return@withContext Result.failure(IllegalArgumentException("${role.displayName} requires password login."))
    }
    val currentSession = authSessionFlow.first()
    val hasTeamAccounts = sharedState.value.accessControl.accounts.isNotEmpty()
    if (hasTeamAccounts && !currentSession.isAdmin) {
        return@withContext Result.failure(
            SecurityException("Role switching is locked. Sign in with your email and password account.")
        )
    }
    // Admin may preview non-Admin views only before switching; clearing adminVerified keeps privilege separation.
    if (hasTeamAccounts && currentSession.isAdmin) {
        return@withContext Result.failure(
            SecurityException("Use Sign Out to switch from Admin to a team account.")
        )
    }
    preferences.updateAuthSession {
        it.copy(
            activeRole = role,
            adminVerified = false
        )
    }
    Result.success(Unit)
}

internal suspend fun CrmRepository.signInWithAccountImpl(email: String, password: String): Result<CrmUserRole> =
    withContext(scope.coroutineContext) {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Please enter your email address."))
        }
        if (password.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Please enter your password."))
        }

        val settings = preferences.getSettings()
        val access = sharedState.value.accessControl
        val configuredAdminEmail = access.adminEmail.trim().lowercase()
            .ifBlank { CrmAccessControlConfig.DEFAULT_ADMIN_EMAIL.lowercase() }
        val isAdminEmail = cleanEmail == configuredAdminEmail

        if (isAdminEmail && !access.adminPasswordChanged) {
            if (FirebaseAuthRestClient.matchesInitialSetupPassword(password)) {
                preferences.updateAuthSession {
                    it.copy(
                        activeRole = CrmUserRole.SUPER_ADMIN,
                        adminVerified = true,
                        adminEmail = cleanEmail,
                        isAccountSignedIn = true,
                        accountEmail = cleanEmail,
                        accountDisplayName = "Super Admin"
                    )
                }
                return@withContext Result.success(CrmUserRole.SUPER_ADMIN)
            }
            val authAttempt = authClient.signInWithPassword(settings.apiKey, cleanEmail, password)
            if (authAttempt.isSuccess) {
                val tokens = authAttempt.getOrThrow()
                preferences.updateAuthSession {
                    it.copy(
                        activeRole = CrmUserRole.SUPER_ADMIN,
                        adminVerified = true,
                        adminEmail = tokens.email,
                        adminIdToken = tokens.idToken,
                        adminRefreshToken = tokens.refreshToken,
                        adminLocalId = tokens.localId,
                        isAccountSignedIn = true,
                        accountUid = tokens.localId,
                        accountEmail = tokens.email,
                        accountDisplayName = "Super Admin",
                        accountIdToken = tokens.idToken,
                        accountRefreshToken = tokens.refreshToken
                    )
                }
                return@withContext Result.success(CrmUserRole.SUPER_ADMIN)
            }
            return@withContext Result.failure(
                IllegalArgumentException("Incorrect initial Super Admin password. Enter 123 to unlock initial setup.")
            )
        }

        val authRes = authClient.signInWithPassword(settings.apiKey, cleanEmail, password)
        val tokens = authRes.getOrElse { return@withContext Result.failure(it) }
        val resolvedEmail = tokens.email.trim().lowercase().ifBlank { cleanEmail }

        var latestAccess = access
        var latestAdminEmail = configuredAdminEmail
        var matchedAccount = if (resolvedEmail == latestAdminEmail) {
            null
        } else {
            latestAccess.findAccountByEmail(resolvedEmail)
                ?: latestAccess.accounts.firstOrNull { tokens.localId.isNotBlank() && it.uid == tokens.localId }
        }

        // If local cache missed this Firebase-verified email (fresh install / stale cache), fetch latest accessControl once.
        var refreshErrorMsg: String? = null
        if (resolvedEmail != latestAdminEmail && matchedAccount == null) {
            if (!checkCurrentlyOnline()) {
                refreshErrorMsg = "Internet connection required on first sign-in to verify your account."
            } else {
                val fetchRes = runCatching {
                    val freshRaw = restClient.fetchSharedStateRaw(
                        projectId = settings.projectId,
                        apiKey = settings.apiKey,
                        idToken = tokens.idToken,
                        collectionPath = settings.firestoreCollection,
                        stateDocId = settings.firestoreStateDoc
                    )
                    if (freshRaw.isNotBlank()) {
                        preferences.saveCachedDocumentJson(freshRaw)
                        val freshDoc = FirestoreRestCodec.parseDocumentResponse(freshRaw)
                        latestAccess = freshDoc.accessControl
                        latestAdminEmail = latestAccess.adminEmail.trim().lowercase()
                            .ifBlank { CrmAccessControlConfig.DEFAULT_ADMIN_EMAIL.lowercase() }
                        matchedAccount = latestAccess.findAccountByEmail(resolvedEmail)
                            ?: latestAccess.accounts.firstOrNull { tokens.localId.isNotBlank() && it.uid == tokens.localId }
                    }
                }
                if (fetchRes.isFailure) {
                    refreshErrorMsg = fetchRes.exceptionOrNull()?.message
                        ?: "Could not load CRM account list from Firebase."
                }
            }
        }

        if (resolvedEmail == latestAdminEmail) {
            preferences.updateAuthSession {
                it.copy(
                    activeRole = CrmUserRole.SUPER_ADMIN,
                    adminVerified = true,
                    adminEmail = resolvedEmail,
                    adminIdToken = tokens.idToken,
                    adminRefreshToken = tokens.refreshToken,
                    adminLocalId = tokens.localId,
                    isAccountSignedIn = true,
                    accountUid = tokens.localId,
                    accountEmail = resolvedEmail,
                    accountDisplayName = "Super Admin",
                    accountIdToken = tokens.idToken,
                    accountRefreshToken = tokens.refreshToken
                )
            }
            return@withContext Result.success(CrmUserRole.SUPER_ADMIN)
        }

        if (matchedAccount == null) {
            if (!refreshErrorMsg.isNullOrBlank()) {
                return@withContext Result.failure(
                    IOException("Signed in to Firebase, but could not verify account list: $refreshErrorMsg")
                )
            }
            return@withContext Result.failure(
                SecurityException("This account is not registered in Ran Lanka CRM. Ask Super Admin or Admin to add your email ($resolvedEmail).")
            )
        }
        if (!matchedAccount.active) {
            return@withContext Result.failure(
                SecurityException("This account has been disabled by Admin. Please contact Admin.")
            )
        }

        // Reserve SUPER_ADMIN strictly for the primary configured owner email.
        val assignedRole = if (matchedAccount.role == CrmUserRole.SUPER_ADMIN) {
            CrmUserRole.ADMIN
        } else {
            matchedAccount.role
        }
        val isRoleAdmin = assignedRole.isAdminOrAbove
        preferences.updateAuthSession {
            it.copy(
                activeRole = assignedRole,
                adminVerified = isRoleAdmin,
                adminEmail = if (isRoleAdmin) resolvedEmail else it.adminEmail,
                adminIdToken = if (isRoleAdmin) tokens.idToken else "",
                adminRefreshToken = if (isRoleAdmin) tokens.refreshToken else "",
                adminLocalId = if (isRoleAdmin) tokens.localId else "",
                isAccountSignedIn = true,
                accountUid = tokens.localId.ifBlank { matchedAccount.uid },
                accountEmail = resolvedEmail,
                accountDisplayName = matchedAccount.displayName.ifBlank { resolvedEmail.substringBefore('@') },
                accountIdToken = tokens.idToken,
                accountRefreshToken = tokens.refreshToken
            )
        }
        Result.success(assignedRole)
    }

internal suspend fun CrmRepository.signOutAccountImpl() = withContext(scope.coroutineContext) {
    runCatching { reportPresence(isOnline = false, force = true) }
    _teamPresence.value = emptyList()
    _teamDailyLogs.value = emptyList()
    _todayTeamRecordings.value = emptyList()
    _todayPettyCash.value = emptyList()
    cachedOwnPresence = null
    lastPresenceReportedOnline = null
    lastPresenceReportedAtMillis = 0L
    preferences.updateAuthSession {
        it.copy(
            activeRole = CrmUserRole.STAFF,
            adminVerified = false,
            adminIdToken = "",
            adminRefreshToken = "",
            adminLocalId = "",
            isAccountSignedIn = false,
            accountUid = "",
            accountEmail = "",
            accountDisplayName = "",
            accountIdToken = "",
            accountRefreshToken = ""
        )
    }
}

/** Changes the currently signed-in user's own Firebase Auth password (works for ALL roles). */
internal suspend fun CrmRepository.changeOwnPasswordImpl(
    currentPassword: String,
    newPassword: String
): Result<Unit> = withContext(scope.coroutineContext) {
    val session = authSessionFlow.first()
    if (!session.isSignedIn) {
        return@withContext Result.failure(SecurityException("Please sign in first."))
    }
    val cleanEmail = session.displayEmail.trim()
    if (cleanEmail.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("No email address associated with this account."))
    }
    if (currentPassword.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("Please enter your current password."))
    }
    if (newPassword.length < 6) {
        return@withContext Result.failure(IllegalArgumentException("New password must be at least 6 characters."))
    }
    if (!checkCurrentlyOnline()) {
        return@withContext Result.failure(IOException("Internet connection required to change password."))
    }
    val apiKey = preferences.getSettings().apiKey
    val signInRes = authClient.signInWithPassword(apiKey, cleanEmail, currentPassword)
    if (signInRes.isFailure) {
        return@withContext Result.failure(IllegalArgumentException("Current password is incorrect."))
    }
    val freshTokens = signInRes.getOrThrow()
    val updateRes = authClient.updatePassword(apiKey, freshTokens.idToken, newPassword)
    val updatedTokens = updateRes.getOrElse { return@withContext Result.failure(it) }
    preferences.updateAuthSession { cur ->
        cur.copy(
            accountIdToken = updatedTokens.idToken,
            accountRefreshToken = updatedTokens.refreshToken.ifBlank { cur.accountRefreshToken },
            adminIdToken = if (cur.isAdmin) updatedTokens.idToken else cur.adminIdToken,
            adminRefreshToken = if (cur.isAdmin) updatedTokens.refreshToken.ifBlank { cur.adminRefreshToken } else cur.adminRefreshToken
        )
    }
    Result.success(Unit)
}

internal suspend fun CrmRepository.createTeamAccountImpl(
    displayName: String,
    email: String,
    password: String,
    role: CrmUserRole,
    assignedCompanies: List<String>
): Result<CrmUserAccount> = withContext(scope.coroutineContext) {
    val currentSession = authSessionFlow.first()
    if (!currentSession.isAdmin) {
        return@withContext Result.failure(SecurityException("Only Admin can create team accounts."))
    }
    val cleanName = FormatUtils.capitalizeWordsStart(displayName.trim())
    val cleanEmail = email.trim().lowercase()
    val access = sharedState.value.accessControl
    val adminEmail = access.adminEmail.trim().lowercase()

    if (cleanName.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("Please enter the person's name."))
    }
    if (cleanEmail.isBlank() || !cleanEmail.contains("@") || !cleanEmail.contains(".")) {
        return@withContext Result.failure(IllegalArgumentException("Please enter a valid email address."))
    }
    if (password.length < 6) {
        return@withContext Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
    }
    if (role == CrmUserRole.SUPER_ADMIN) {
        return@withContext Result.failure(IllegalArgumentException("Super Admin is reserved for the primary owner account."))
    }
    if (!currentSession.isSuperAdmin && role != CrmUserRole.STAFF) {
        return@withContext Result.failure(SecurityException("Admins can only add Staff accounts. Contact Super Admin for Boss, Manager, or Admin accounts."))
    }
    if (cleanEmail == adminEmail) {
        return@withContext Result.failure(IllegalArgumentException("That email is already assigned to Super Admin."))
    }
    if (access.findAccountByEmail(cleanEmail) != null) {
        return@withContext Result.failure(IllegalArgumentException("An account for $cleanEmail already exists."))
    }
    if (!checkCurrentlyOnline()) {
        return@withContext Result.failure(IOException("Internet connection required to create a Firebase account."))
    }

    val settings = preferences.getSettings()
    // Never overwrite Admin's stored DataStore session tokens when creating another user!
    val signUpRes = authClient.signUpWithPassword(settings.apiKey, cleanEmail, password)
    val createdUid = if (signUpRes.isSuccess) {
        signUpRes.getOrThrow().localId
    } else {
        val errMsg = signUpRes.exceptionOrNull()?.message.orEmpty()
        if (errMsg.contains("already exists", ignoreCase = true)) {
            // Allow re-linking an existing Firebase Auth user only if password verifies.
            val verifyExisting = authClient.signInWithPassword(settings.apiKey, cleanEmail, password)
            if (verifyExisting.isSuccess) {
                verifyExisting.getOrThrow().localId
            } else {
                return@withContext Result.failure(
                    IllegalArgumentException("Email already exists in Firebase Auth. Use a new email or enter that user's existing password to link it.")
                )
            }
        } else {
            return@withContext Result.failure(signUpRes.exceptionOrNull() ?: IllegalStateException("Failed to create account."))
        }
    }

    val allowedLower = access.companies.map { it.lowercase() }.toSet()
    val cleanAssigned = FormatUtils.normalizeRanLankaCompanyList(assignedCompanies, fallbackToDefaults = false)
        .filter { it.lowercase() in allowedLower }

    val newAccount = CrmUserAccount(
        uid = createdUid,
        email = cleanEmail,
        displayName = cleanName,
        role = role,
        assignedCompanies = cleanAssigned,
        active = true,
        createdAt = FormatUtils.todayDate()
    )
    val saveRes = saveAccessControlConfig(
        access.copy(
            accounts = access.accounts + newAccount,
            configured = true
        )
    )
    if (saveRes.isFailure) {
        return@withContext Result.failure(saveRes.exceptionOrNull() ?: IOException("Failed to save account to Firestore."))
    }
    Result.success(newAccount)
}

internal suspend fun CrmRepository.updateTeamAccountImpl(updated: CrmUserAccount): Result<Unit> = withContext(scope.coroutineContext) {
    val currentSession = authSessionFlow.first()
    if (!currentSession.isAdmin) {
        return@withContext Result.failure(SecurityException("Only Admin can edit team accounts."))
    }
    val access = sharedState.value.accessControl
    val idx = access.accounts.indexOfFirst {
        (updated.uid.isNotBlank() && it.uid == updated.uid) ||
            it.email.equals(updated.email, ignoreCase = true)
    }
    if (idx == -1) {
        return@withContext Result.failure(IllegalArgumentException("Account not found."))
    }
    val existing = access.accounts[idx]
    if (updated.role == CrmUserRole.SUPER_ADMIN || existing.role == CrmUserRole.SUPER_ADMIN) {
        return@withContext Result.failure(SecurityException("Super Admin role cannot be assigned or modified here."))
    }
    if (!currentSession.isSuperAdmin && (existing.role != CrmUserRole.STAFF || updated.role != CrmUserRole.STAFF)) {
        return@withContext Result.failure(SecurityException("Only Super Admin can edit Boss, Manager, or Admin accounts."))
    }
    val allowedLower = access.companies.map { it.lowercase() }.toSet()
    val cleanViewableTargets = if (currentSession.isSuperAdmin) {
        updated.viewableCallLogEmails
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() && !it.equals(existing.email, ignoreCase = true) }
            .distinct()
    } else {
        // Only Super Admin may grant or alter raw call log & recording sharing permissions
        existing.viewableCallLogEmails
    }
    val cleanCanViewAllSummary = if (currentSession.isSuperAdmin) {
        updated.canViewAllSummary
    } else {
        // Only Super Admin may grant or revoke full All Summary / performance permissions
        existing.canViewAllSummary
    }
    val sanitized = updated.copy(
        email = updated.email.trim().lowercase(),
        displayName = FormatUtils.capitalizeWordsStart(updated.displayName.trim()),
        assignedCompanies = FormatUtils.normalizeRanLankaCompanyList(updated.assignedCompanies, fallbackToDefaults = false)
            .filter { it.lowercase() in allowedLower },
        viewableCallLogEmails = cleanViewableTargets,
        canViewAllSummary = cleanCanViewAllSummary
    )
    val nextAccounts = access.accounts.toMutableList().apply { set(idx, sanitized) }
    saveAccessControlConfig(access.copy(accounts = nextAccounts, configured = true))
}

internal suspend fun CrmRepository.removeTeamAccountImpl(uidOrEmail: String): Result<Unit> = withContext(scope.coroutineContext) {
    val currentSession = authSessionFlow.first()
    if (!currentSession.isAdmin) {
        return@withContext Result.failure(SecurityException("Only Admin can remove team accounts."))
    }
    val access = sharedState.value.accessControl
    val target = uidOrEmail.trim()
    val existing = access.accounts.firstOrNull { acc ->
        (acc.uid.isNotBlank() && acc.uid == target) || acc.email.equals(target, ignoreCase = true)
    } ?: return@withContext Result.failure(IllegalArgumentException("Account not found."))
    if (existing.role == CrmUserRole.SUPER_ADMIN) {
        return@withContext Result.failure(SecurityException("Super Admin account cannot be removed."))
    }
    if (!currentSession.isSuperAdmin && existing.role != CrmUserRole.STAFF) {
        return@withContext Result.failure(SecurityException("Only Super Admin can remove Boss, Manager, or Admin accounts."))
    }
    val removedEmail = existing.email.trim().lowercase()
    val nextAccounts = access.accounts
        .filterNot { acc ->
            (acc.uid.isNotBlank() && acc.uid == target) || acc.email.equals(target, ignoreCase = true)
        }
        .map { acc ->
            if (acc.viewableCallLogEmails.any { it.equals(removedEmail, ignoreCase = true) }) {
                acc.copy(viewableCallLogEmails = acc.viewableCallLogEmails.filterNot { it.equals(removedEmail, ignoreCase = true) })
            } else {
                acc
            }
        }
    saveAccessControlConfig(access.copy(accounts = nextAccounts, configured = true))
}

internal suspend fun CrmRepository.clearAllTeamAccountsImpl(): Result<Int> = withContext(scope.coroutineContext) {
    val currentSession = authSessionFlow.first()
    if (!currentSession.isSuperAdmin) {
        return@withContext Result.failure(
            SecurityException("Only Super Admin can clear all team accounts.")
        )
    }
    val access = sharedState.value.accessControl
    val removedCount = access.accounts.size
    val saveRes = saveAccessControlConfig(
        access.copy(accounts = emptyList(), configured = true)
    )
    if (saveRes.isFailure) {
        return@withContext Result.failure(
            saveRes.exceptionOrNull() ?: IOException("Could not clear accounts from Firestore.")
        )
    }
    SuperAdminCredentialVault.clearAll(context)
    Result.success(removedCount)
}

internal suspend fun CrmRepository.sendAccountPasswordResetImpl(email: String): Result<Unit> = withContext(scope.coroutineContext) {
    val cleanEmail = email.trim().lowercase()
    if (cleanEmail.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("Email is required."))
    }
    if (!checkCurrentlyOnline()) {
        return@withContext Result.failure(IOException("Internet connection required to send reset email."))
    }
    val apiKey = preferences.getSettings().apiKey
    authClient.sendPasswordResetEmail(apiKey, cleanEmail)
}

internal suspend fun CrmRepository.reconcileSignedInAccount(accessControl: CrmAccessControlConfig) {
    val session = authSessionFlow.first()
    if (!session.isAccountSignedIn) return
    if (CrmRepository.shouldAutoUpgradePrimaryAdmin(session, accessControl)) {
        if (!session.isSuperAdmin) {
            preferences.updateAuthSession { cur ->
                cur.copy(
                    activeRole = CrmUserRole.SUPER_ADMIN,
                    adminVerified = true,
                    accountDisplayName = if (cur.accountDisplayName.isBlank() || cur.accountDisplayName == "Admin") {
                        "Super Admin"
                    } else {
                        cur.accountDisplayName
                    }
                )
            }
        }
        return
    }
    if (session.isSuperAdmin) return

    val matched = accessControl.findAccountByEmail(session.accountEmail)
        ?: accessControl.accounts.firstOrNull { session.accountUid.isNotBlank() && it.uid == session.accountUid }

    if (matched == null || !matched.active) {
        // Super Admin / Admin disabled or deleted this account — sign out cleanly on this phone.
        signOutAccount()
        return
    }
    val safeRole = if (matched.role == CrmUserRole.SUPER_ADMIN) CrmUserRole.ADMIN else matched.role
    if (safeRole != session.activeRole ||
        (matched.displayName.isNotBlank() && matched.displayName != session.accountDisplayName)
    ) {
        preferences.updateAuthSession { cur ->
            cur.copy(
                activeRole = safeRole,
                adminVerified = safeRole.isAdminOrAbove,
                accountDisplayName = matched.displayName.ifBlank { cur.accountDisplayName }
            )
        }
    }
}

internal suspend fun CrmRepository.signInAdminImpl(email: String, password: String): Result<Unit> = withContext(scope.coroutineContext) {
    val cleanEmail = email.trim().ifBlank { sharedState.value.accessControl.adminEmail }
    val res = signInWithAccount(cleanEmail, password)
    val role = res.getOrElse { return@withContext Result.failure(it) }
    if (!role.isAdminOrAbove) {
        return@withContext Result.failure(
            SecurityException("This account has the ${role.displayName} role. Admin access requires an Admin or Super Admin account.")
        )
    }
    Result.success(Unit)
}

internal suspend fun CrmRepository.changeAdminPasswordImpl(
    adminEmailInput: String,
    currentPassword: String,
    newPassword: String
): Result<Unit> = withContext(scope.coroutineContext) {
    val session = authSessionFlow.first()
    if (!session.isSuperAdmin) {
        return@withContext Result.failure(
            SecurityException("Only Super Admin can change the primary owner password.")
        )
    }
    val cleanEmail = adminEmailInput.trim().ifBlank { sharedState.value.accessControl.adminEmail }
    val settings = preferences.getSettings()
    val currentAccess = sharedState.value.accessControl

    if (newPassword.length < 6) {
        return@withContext Result.failure(
            IllegalArgumentException("New password must be at least 6 characters for Firebase Authentication.")
        )
    }

    val updatedTokensResult: Result<FirebaseAuthTokens> = if (!currentAccess.adminPasswordChanged) {
        if (FirebaseAuthRestClient.matchesInitialSetupPassword(currentPassword)) {
            val signUpRes = authClient.signUpWithPassword(settings.apiKey, cleanEmail, newPassword)
            if (signUpRes.isSuccess) {
                signUpRes
            } else {
                val errText = signUpRes.exceptionOrNull()?.message.orEmpty()
                if (errText.contains("already exists", ignoreCase = true)) {
                    // Try signing in with existing session token if any, otherwise prompt user
                    val signInTry = authClient.signInWithPassword(settings.apiKey, cleanEmail, currentPassword)
                    if (signInTry.isSuccess) {
                        authClient.updatePassword(settings.apiKey, signInTry.getOrThrow().idToken, newPassword)
                    } else {
                        signUpRes
                    }
                } else {
                    signUpRes
                }
            }
        } else {
            // Verify against Firebase Auth in case Admin already exists remotely
            val signInRes = authClient.signInWithPassword(settings.apiKey, cleanEmail, currentPassword)
            if (signInRes.isSuccess) {
                authClient.updatePassword(settings.apiKey, signInRes.getOrThrow().idToken, newPassword)
            } else {
                Result.failure(IllegalArgumentException("Current password is incorrect."))
            }
        }
    } else {
        val signInRes = authClient.signInWithPassword(settings.apiKey, cleanEmail, currentPassword)
        if (signInRes.isFailure) {
            return@withContext Result.failure(
                signInRes.exceptionOrNull() ?: IllegalArgumentException("Current password is incorrect.")
            )
        }
        authClient.updatePassword(settings.apiKey, signInRes.getOrThrow().idToken, newPassword)
    }

    val tokens = updatedTokensResult.getOrElse { return@withContext Result.failure(it) }

    val updatedConfig = currentAccess.copy(
        adminEmail = tokens.email.ifBlank { cleanEmail },
        adminPasswordChanged = true,
        configured = true
    )
    saveAccessControlConfig(updatedConfig)

    preferences.updateAuthSession {
        it.copy(
            activeRole = CrmUserRole.SUPER_ADMIN,
            adminVerified = true,
            adminEmail = updatedConfig.adminEmail,
            adminIdToken = tokens.idToken,
            adminRefreshToken = tokens.refreshToken,
            adminLocalId = tokens.localId
        )
    }
    Result.success(Unit)
}

internal suspend fun <T> CrmRepository.withFirestoreAuthRetry(
    block: suspend (idToken: String) -> T
): T {
    val initialToken = getValidIdTokenForCurrentSessionImpl(forceRefresh = false)
    return try {
        block(initialToken)
    } catch (e: FirestoreRestException) {
        if ((e.code == 401 || e.code == 403) && initialToken.isNotBlank()) {
            val refreshed = getValidIdTokenForCurrentSessionImpl(forceRefresh = true)
            if (refreshed.isNotBlank() && refreshed != initialToken) {
                return block(refreshed)
            }
        }
        throw e
    }
}

internal suspend fun CrmRepository.getValidIdTokenForCurrentSessionImpl(forceRefresh: Boolean = false): String =
    withContext(scope.coroutineContext) {
        val session = authSessionFlow.first()
        val cached = session.adminIdToken.ifBlank { session.accountIdToken }
        if (!forceRefresh && cached.isNotBlank()) {
            return@withContext cached
        }
        val apiKey = preferences.getSettings().apiKey
        if (session.adminRefreshToken.isNotBlank()) {
            val refreshed = authClient.refreshIdToken(apiKey, session.adminRefreshToken)
            if (refreshed.isSuccess) {
                val t = refreshed.getOrThrow()
                if (t.idToken.isNotBlank()) {
                    preferences.updateAuthSession { cur ->
                        cur.copy(
                            adminIdToken = t.idToken,
                            adminRefreshToken = t.refreshToken.ifBlank { cur.adminRefreshToken },
                            adminLocalId = t.localId.ifBlank { cur.adminLocalId },
                            accountIdToken = if (cur.isAdmin) t.idToken else cur.accountIdToken,
                            accountRefreshToken = if (cur.isAdmin) t.refreshToken.ifBlank { cur.accountRefreshToken } else cur.accountRefreshToken
                        )
                    }
                    return@withContext t.idToken
                }
            }
        }
        if (session.accountRefreshToken.isNotBlank()) {
            val refreshed = authClient.refreshIdToken(apiKey, session.accountRefreshToken)
            if (refreshed.isSuccess) {
                val t = refreshed.getOrThrow()
                if (t.idToken.isNotBlank()) {
                    preferences.updateAuthSession { cur ->
                        cur.copy(
                            accountIdToken = t.idToken,
                            accountRefreshToken = t.refreshToken.ifBlank { cur.accountRefreshToken },
                            accountUid = t.localId.ifBlank { cur.accountUid }
                        )
                    }
                    return@withContext t.idToken
                }
            }
        }
        cached
    }

