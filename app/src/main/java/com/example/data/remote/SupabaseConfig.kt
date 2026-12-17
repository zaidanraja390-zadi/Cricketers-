package com.example.data.remote

import com.example.BuildConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object SupabaseConfig {
    val url: String
        get() = normalizeUrl(BuildConfig.SUPABASE_URL)

    val anonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim().trim('"', '\'')

    val isJwtAnonKey: Boolean
        get() = anonKey.count { it == '.' } == 2

    val configurationIssue: String?
        get() = diagnoseConfiguration(url, anonKey)

    val isConfigured: Boolean
        get() = configurationIssue == null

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

    internal fun normalizeUrl(rawUrl: String): String {
        val raw = rawUrl.trim().trim('"', '\'').trimEnd('/')
        if (raw.isBlank() || raw.contains("YOUR_PROJECT_REF", ignoreCase = true)) {
            return raw
        }
        val candidate = when {
            raw.startsWith("https://", ignoreCase = true) || raw.startsWith("http://", ignoreCase = true) -> raw
            !raw.contains(".") && !raw.contains("/") -> "https://$raw.supabase.co"
            else -> "https://$raw"
        }
        val parsed = candidate.toHttpUrlOrNull() ?: return candidate
        val portSuffix = if ((parsed.scheme == "https" && parsed.port != 443) ||
            (parsed.scheme == "http" && parsed.port != 80)
        ) ":${parsed.port}" else ""
        return "${parsed.scheme}://${parsed.host}$portSuffix"
    }

    internal fun diagnoseConfiguration(normalizedUrl: String, key: String): String? {
        val trimmedKey = key.trim()
        if (!normalizedUrl.startsWith("https://", ignoreCase = true) ||
            normalizedUrl.contains("YOUR_PROJECT_REF", ignoreCase = true)
        ) {
            return "Add SUPABASE_URL in AI Studio Secrets (e.g. https://your-project-ref.supabase.co)."
        }
        if (trimmedKey.isBlank() || trimmedKey == "SUPABASE_ANON_KEY_DEFAULT_VALUE") {
            return "Add SUPABASE_ANON_KEY (your sb_publishable_... or anon key) in AI Studio Secrets."
        }
        val hostProjectRef = normalizedUrl.toHttpUrlOrNull()?.host?.substringBefore('.')?.lowercase().orEmpty()
        val looksLikeProjectIdOnly = (hostProjectRef.isNotBlank() && trimmedKey.equals(hostProjectRef, ignoreCase = true)) ||
            (!trimmedKey.startsWith("sb_", ignoreCase = true) && trimmedKey.count { it == '.' } != 2 && trimmedKey.length <= 28)
        if (looksLikeProjectIdOnly) {
            return "SUPABASE_ANON_KEY in AI Studio Secrets looks like your Project ID ('$trimmedKey') instead of your publishable key (sb_publishable_... or eyJ...). Replace it in AI Studio Secrets."
        }
        return null
    }
}
