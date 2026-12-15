package com.example.data.repository

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class SessionManager(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _currentUserId = MutableStateFlow(prefs.getString(KEY_USER_ID, null))
    val currentUserId: Flow<String?> = _currentUserId.asStateFlow()

    fun setLoggedInUser(userId: String?) {
        prefs.edit().apply {
            if (userId == null) remove(KEY_USER_ID) else putString(KEY_USER_ID, userId)
        }.apply()
        _currentUserId.value = userId
    }

    companion object {
        private const val PREFS_NAME = "cricketers_session"
        private const val KEY_USER_ID = "logged_in_user_id"
    }
}
