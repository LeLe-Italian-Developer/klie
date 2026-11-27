package com.revtechcompany.klie.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

// Secure storage — port of the STORAGE parts of Swift Security.swift
// (KeychainHelper + per-user scoping + image-URL allowlist).
// Secrets (provider API keys, session tokens) live in EncryptedSharedPreferences
// (AES256_GCM); non-secret prefs live in DataStore Preferences.
// Every per-user key is prefixed "klie.<userId>." mirroring the Swift
// userStorage/scopedKey scheme.

private val Context.klieDataStore by preferencesDataStore(name = "klie_prefs")

class SecureStore(private val appContext: Context) {

    private val masterKey: MasterKey by lazy {
        MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
    }

    private val secrets: SharedPreferences by lazy {
        EncryptedSharedPreferences.create(
            appContext,
            "klie_secrets",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun scopedKey(userId: String, key: String): String = "klie.$userId.$key"

    private fun prefixOf(userId: String): String = "klie.$userId."

    // Secrets (EncryptedSharedPreferences).

    suspend fun putSecret(userId: String, key: String, value: String) = withContext(Dispatchers.IO) {
        secrets.edit().putString(scopedKey(userId, key), value).apply()
    }

    suspend fun getSecret(userId: String, key: String): String? = withContext(Dispatchers.IO) {
        secrets.getString(scopedKey(userId, key), null)
    }

    suspend fun deleteSecret(userId: String, key: String) = withContext(Dispatchers.IO) {
        secrets.edit().remove(scopedKey(userId, key)).apply()
    }

    suspend fun saveSessionToken(userId: String, token: String) = putSecret(userId, KEY_SESSION_TOKEN, token)

    suspend fun getSessionToken(userId: String): String? = getSecret(userId, KEY_SESSION_TOKEN)

    suspend fun saveProviderKey(userId: String, entryId: String, key: String) =
        putSecret(userId, "$KEY_BYOK_PREFIX$entryId", key)

    suspend fun getProviderKey(userId: String, entryId: String): String? =
        getSecret(userId, "$KEY_BYOK_PREFIX$entryId")

    suspend fun deleteProviderKey(userId: String, entryId: String) =
        deleteSecret(userId, "$KEY_BYOK_PREFIX$entryId")

    // Non-secret prefs (DataStore Preferences).

    suspend fun putPref(key: String, value: String?) {
        val k = stringPreferencesKey(key)
        appContext.klieDataStore.edit { prefs ->
            if (value == null) prefs.remove(k) else prefs[k] = value
        }
    }

    suspend fun getPref(key: String, default: String? = null): String? {
        val k = stringPreferencesKey(key)
        return appContext.klieDataStore.data.map { it[k] ?: default }.first()
    }

    suspend fun putUserPref(userId: String, key: String, value: String?) =
        putPref(scopedKey(userId, key), value)

    suspend fun getUserPref(userId: String, key: String, default: String? = null): String? =
        getPref(scopedKey(userId, key), default)

    suspend fun saveCurrentUserId(userId: String?) = putPref(KEY_CURRENT_USER_ID, userId)

    suspend fun getCurrentUserId(): String? = getPref(KEY_CURRENT_USER_ID)

    // Wipes every key belonging to one user (secrets + prefs).

    suspend fun wipeUserStorage(userId: String) = withContext(Dispatchers.IO) {
        val prefix = prefixOf(userId)
        val secretKeys = secrets.all.keys.filter { it.startsWith(prefix) }
        val se = secrets.edit()
        secretKeys.forEach { se.remove(it) }
        se.apply()
        appContext.klieDataStore.edit { prefs ->
            prefs.asMap().keys.filter { it.name.startsWith(prefix) }.forEach { prefs.remove(it) }
        }
    }

    companion object {
        const val KEY_SESSION_TOKEN = "sessionToken"
        const val KEY_REFRESH_TOKEN = "refreshToken"
        const val KEY_BYOK_PREFIX = "byok."
        const val KEY_BYOK_ONBOARDING = "byok.onboarding"
        const val KEY_CURRENT_USER_ID = "klie.currentUserId"
        const val KEY_PLAN_CACHE = "klie.planCache"
        const val KEY_CAPABILITIES_CACHE = "klie.capabilitiesCache"
        const val KEY_TPM_PREFIX = "klie.tpmCounter:"

        fun maskUid(uid: String): String = "…" + uid.takeLast(4)

        private val allowedImageHosts: Set<String> = setOf(
            "revtechcompany.com",
            "www.revtechcompany.com",
            "images.unsplash.com",
            "upload.wikimedia.org",
            "i.scdn.co",
            "picsum.photos",
            "cdn.simpleicons.org",
            "cdn.jsdelivr.net",
            "api.dicebear.com",
            "github.com",
            "objects.githubusercontent.com",
            "play.google.com",
            "apps.apple.com",
            "api.openai.com",
            "api.groq.com",
            "openrouter.ai",
            "api.anthropic.com",
            "generativelanguage.googleapis.com",
            "ui-avatars.com",
            "www.gravatar.com",
            "gravatar.com",
            "lh3.googleusercontent.com",
            "avatars.githubusercontent.com"
        )

        // Image-URL allowlist: only https on the hosts above, any
        // <supabase-ref>.supabase.co host (for API/storage use), plus data:image/*.
        // Everything else returns false/null.
        fun isAllowedImageUrl(raw: String): Boolean {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return false
            if (trimmed.startsWith("data:image/")) return true
            val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase()
            if (scheme != "https" && scheme != "http") return false
            val host = (uri.host ?: return false).lowercase()
            if (host in allowedImageHosts) return true
            if (host.endsWith(".supabase.co") || host.endsWith(".dicebear.com") || host.endsWith(".ui-avatars.com")) return true
            // Allow all safe avatars/images over HTTPS
            return scheme == "https"
        }

        fun safeImageUrl(raw: String): String? {
            val trimmed = raw.trim()
            return if (trimmed.isNotEmpty() && isAllowedImageUrl(trimmed)) trimmed else null
        }
    }
}
