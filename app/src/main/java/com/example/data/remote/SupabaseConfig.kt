package com.example.data.remote

import com.example.BuildConfig

object SupabaseConfig {
    val url: String
        get() {
            val raw = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
            if (raw.isBlank() || raw.contains("YOUR_PROJECT_REF", ignoreCase = true)) {
                return raw
            }
            return if (raw.startsWith("https://", ignoreCase = true) || raw.startsWith("http://", ignoreCase = true)) {
                raw
            } else if (!raw.contains(".") && !raw.contains("/")) {
                "https://$raw.supabase.co"
            } else {
                "https://$raw"
            }
        }

    val anonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    val isJwtAnonKey: Boolean
        get() = anonKey.count { it == '.' } == 2

    val isConfigured: Boolean
        get() = url.startsWith("https://", ignoreCase = true) &&
            !url.contains("YOUR_PROJECT_REF", ignoreCase = true) &&
            anonKey.isNotBlank() &&
            anonKey != "SUPABASE_ANON_KEY_DEFAULT_VALUE"

    val restBaseUrl: String
        get() = "$url/rest/v1"

    val authBaseUrl: String
        get() = "$url/auth/v1"

    val storageBaseUrl: String
        get() = "$url/storage/v1"

    val realtimeWebSocketUrl: String
        get() {
            val wsHost = url.removePrefix("https://").removePrefix("http://")
            val scheme = if (url.startsWith("http://")) "ws" else "wss"
            return "$scheme://$wsHost/realtime/v1/websocket?apikey=$anonKey&vsn=1.0.0"
        }

    const val STORAGE_BUCKET = "cricketers-media"
}
