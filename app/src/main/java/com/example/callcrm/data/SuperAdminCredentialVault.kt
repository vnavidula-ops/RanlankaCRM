package com.example.callcrm.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Device-local encrypted credential directory strictly for Super Admin convenience.
 *
 * Passwords are encrypted with an Android Keystore AES-256-GCM key and stored ONLY
 * in this device's private storage — they are NEVER sent to Firestore, Firebase Storage,
 * logs, or any other team member's device.
 */
object SuperAdminCredentialVault {

    private const val PREFS_NAME = "callcrm_super_admin_vault"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "ranlanka_super_admin_vault_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val KEY_PREFIX = "pw_"

    private fun normalizeEmail(email: String): String = email.trim().lowercase()

    private fun prefKeyFor(email: String): String = "$KEY_PREFIX${normalizeEmail(email)}"

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null)
        if (existing is SecretKey) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    internal fun encryptWithKey(key: SecretKey, plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        return "$ivB64:$ctB64"
    }

    internal fun decryptWithKey(key: SecretKey, encoded: String): String? {
        val parts = encoded.split(':', limit = 2)
        if (parts.size != 2) return null
        val iv = runCatching { Base64.decode(parts[0], Base64.NO_WRAP) }.getOrNull() ?: return null
        val ct = runCatching { Base64.decode(parts[1], Base64.NO_WRAP) }.getOrNull() ?: return null
        if (iv.isEmpty() || ct.isEmpty()) return null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(ct)
        return String(plainBytes, StandardCharsets.UTF_8)
    }

    fun saveIssuedPassword(context: Context, email: String, password: String): Boolean {
        val cleanEmail = normalizeEmail(email)
        if (cleanEmail.isBlank() || password.isEmpty()) return false
        return runCatching {
            val key = getOrCreateKey()
            val encrypted = encryptWithKey(key, password)
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(prefKeyFor(cleanEmail), encrypted)
                .apply()
            true
        }.getOrDefault(false)
    }

    fun getIssuedPassword(context: Context, email: String): String? {
        val cleanEmail = normalizeEmail(email)
        if (cleanEmail.isBlank()) return null
        return runCatching {
            val encoded = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(prefKeyFor(cleanEmail), null)
                ?: return null
            val key = getOrCreateKey()
            decryptWithKey(key, encoded)
        }.getOrNull()
    }

    fun removeIssuedPassword(context: Context, email: String) {
        val cleanEmail = normalizeEmail(email)
        if (cleanEmail.isBlank()) return
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(prefKeyFor(cleanEmail))
                .apply()
        }
    }

    fun loadAllForEmails(context: Context, emails: Collection<String>): Map<String, String> {
        if (emails.isEmpty()) return emptyMap()
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = runCatching { getOrCreateKey() }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, String>(emails.size)
        for (rawEmail in emails) {
            val clean = normalizeEmail(rawEmail)
            if (clean.isBlank()) continue
            val encoded = prefs.getString(prefKeyFor(clean), null) ?: continue
            val decoded = runCatching { decryptWithKey(key, encoded) }.getOrNull()
            if (!decoded.isNullOrEmpty()) {
                out[clean] = decoded
            }
        }
        return out
    }

    fun clearAll(context: Context) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
    }
}
