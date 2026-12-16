package com.example.data.repository

import android.content.Context
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class SessionManager(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _session = MutableStateFlow(loadStoredSession())
    val session: Flow<SupabaseSession?> = _session.asStateFlow()

    private val _currentUserId = MutableStateFlow(_session.value?.userId)
    val currentUserId: Flow<String?> = _currentUserId.asStateFlow()

    private fun loadStoredSession(): SupabaseSession? {
        val uid = prefs.getString(KEY_USER_ID, null)?.takeIf { it.isNotBlank() } ?: return null
        val access = prefs.getString(KEY_ACCESS_TOKEN, null)?.takeIf { it.isNotBlank() }
        val refresh = prefs.getString(KEY_REFRESH_TOKEN, null)?.takeIf { it.isNotBlank() }
        val email = prefs.getString(KEY_EMAIL, null).orEmpty()
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)

        // When Supabase is configured, ignore legacy local-only sessions without tokens
        if (SupabaseConfig.isConfigured && (access == null || refresh == null)) {
            prefs.edit().clear().apply()
            return null
        }

        return SupabaseSession(
            accessToken = access.orEmpty(),
            refreshToken = refresh.orEmpty(),
            userId = uid,
            email = email,
            expiresAtEpochSeconds = expiresAt
        )
    }

    fun getCurrentSession(): SupabaseSession? = _session.value

    fun saveSession(newSession: SupabaseSession) {
        prefs.edit().apply {
            putString(KEY_USER_ID, newSession.userId)
            putString(KEY_ACCESS_TOKEN, newSession.accessToken)
            putString(KEY_REFRESH_TOKEN, newSession.refreshToken)
            putString(KEY_EMAIL, newSession.email)
            putLong(KEY_EXPIRES_AT, newSession.expiresAtEpochSeconds)
        }.apply()
        _session.value = newSession
        _currentUserId.value = newSession.userId
    }

    fun clearSession() {
        prefs.edit().clear().apply()
        _session.value = null
        _currentUserId.value = null
    }

    fun setLoggedInUser(userId: String?) {
        if (userId == null) {
            clearSession()
        } else {
            saveSession(
                SupabaseSession(
                    accessToken = "",
                    refreshToken = "",
                    userId = userId,
                    email = "",
                    expiresAtEpochSeconds = Long.MAX_VALUE
                )
            )
        }
    }

    companion object {
        private const val PREFS_NAME = "cricketers_session"
        private const val KEY_USER_ID = "logged_in_user_id"
        private const val KEY_ACCESS_TOKEN = "supabase_access_token"
        private const val KEY_REFRESH_TOKEN = "supabase_refresh_token"
        private const val KEY_EMAIL = "supabase_email"
        private const val KEY_EXPIRES_AT = "supabase_expires_at"
    }
}
