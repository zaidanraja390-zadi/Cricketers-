package com.example.data.remote

import android.content.Context
import android.net.Uri
import com.example.data.model.BallEventEntity
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ContentReportEntity
import com.example.data.model.MatchEntity
import com.example.data.model.NotificationEntity
import com.example.data.model.PlayerEntity
import com.example.data.model.PlayerMatchStatEntity
import com.example.data.model.TeamEntity
import com.example.data.model.TeamJoinRequestEntity
import com.example.data.model.UserEntity
import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

data class SupabaseSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String,
    val expiresAtEpochSeconds: Long
)

data class SupabaseSignUpResult(
    val session: SupabaseSession?,
    val userId: String,
    val email: String,
    val requiresEmailConfirmation: Boolean
)

data class SupabaseSnapshot(
    val users: List<UserEntity>,
    val teams: List<TeamEntity>,
    val players: List<PlayerEntity>,
    val matches: List<MatchEntity>,
    val ballEvents: List<BallEventEntity>,
    val matchStats: List<PlayerMatchStatEntity>,
    val messages: List<ChatMessageEntity>,
    val notifications: List<NotificationEntity>,
    val reports: List<ContentReportEntity>,
    val teamJoinRequests: List<TeamJoinRequestEntity>
)

class SupabaseUnauthorizedException(message: String) : IOException(message)

class SupabaseClient {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val moshi: Moshi = sharedMoshi

    private val mapAdapter: JsonAdapter<Map<String, Any?>> = moshi.adapter(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )
    private val usersListAdapter = listAdapter<SupabaseUserDto>()
    private val teamsListAdapter = listAdapter<SupabaseTeamDto>()
    private val playersListAdapter = listAdapter<SupabasePlayerDto>()
    private val matchesListAdapter = listAdapter<SupabaseMatchDto>()
    private val ballEventsListAdapter = listAdapter<SupabaseBallEventDto>()
    private val statsListAdapter = listAdapter<SupabasePlayerMatchStatDto>()
    private val messagesListAdapter = listAdapter<SupabaseChatMessageDto>()
    private val notificationsListAdapter = listAdapter<SupabaseNotificationDto>()
    private val reportsListAdapter = listAdapter<SupabaseContentReportDto>()
    private val joinRequestsListAdapter = listAdapter<SupabaseTeamJoinRequestDto>()

    private inline fun <reified T> listAdapter(): JsonAdapter<List<T>> {
        val type = Types.newParameterizedType(List::class.java, T::class.java)
        return moshi.adapter(type)
    }

    private inline fun <reified T> singleAdapter(): JsonAdapter<T> = moshi.adapter(T::class.java)

    private fun requireConfigured() {
        val issue = SupabaseConfig.configurationIssue
        if (issue != null) {
            throw IllegalStateException(issue)
        }
    }

    // --- Authentication ---

    suspend fun signUp(
        email: String,
        password: String,
        metadata: Map<String, String>
    ): SupabaseSignUpResult = withContext(Dispatchers.IO) {
        requireConfigured()
        val payload = mapAdapter.toJson(
            mapOf(
                "email" to email,
                "password" to password,
                "data" to metadata
            )
        )
        val req = Request.Builder()
            .url("${SupabaseConfig.authBaseUrl}/signup")
            .header("apikey", SupabaseConfig.anonKey)
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        val bodyText = executeRaw(req, isAuthEndpoint = true)
        val json = mapAdapter.fromJson(bodyText).orEmpty()
        val accessToken = (json["access_token"] as? String).orEmpty()
        val refreshToken = (json["refresh_token"] as? String).orEmpty()
        @Suppress("UNCHECKED_CAST")
        val userObj = (json["user"] as? Map<String, Any?>) ?: json
        val uid = (userObj["id"] as? String).orEmpty().ifBlank {
            throw IOException("Supabase Auth did not return a user ID.")
        }
        val userEmail = (userObj["email"] as? String).orEmpty().ifBlank { email }

        val session = if (accessToken.isNotBlank() && refreshToken.isNotBlank()) {
            val expiresIn = (json["expires_in"] as? Number)?.toLong() ?: 3600L
            SupabaseSession(
                accessToken = accessToken,
                refreshToken = refreshToken,
                userId = uid,
                email = userEmail,
                expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + expiresIn
            )
        } else null

        SupabaseSignUpResult(
            session = session,
            userId = uid,
            email = userEmail,
            requiresEmailConfirmation = session == null
        )
    }

    suspend fun signInWithPassword(email: String, password: String): SupabaseSession =
        withContext(Dispatchers.IO) {
            requireConfigured()
            val payload = mapAdapter.toJson(
                mapOf(
                    "email" to email,
                    "password" to password
                )
            )
            val req = Request.Builder()
                .url("${SupabaseConfig.authBaseUrl}/token?grant_type=password")
                .header("apikey", SupabaseConfig.anonKey)
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            val bodyText = executeRaw(req, isAuthEndpoint = true)
            parseSession(mapAdapter.fromJson(bodyText).orEmpty(), fallbackEmail = email)
        }

    suspend fun refreshSession(refreshToken: String): SupabaseSession =
        withContext(Dispatchers.IO) {
            requireConfigured()
            val payload = mapAdapter.toJson(mapOf("refresh_token" to refreshToken))
            val req = Request.Builder()
                .url("${SupabaseConfig.authBaseUrl}/token?grant_type=refresh_token")
                .header("apikey", SupabaseConfig.anonKey)
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            val bodyText = executeRaw(req, isAuthEndpoint = true)
            parseSession(mapAdapter.fromJson(bodyText).orEmpty())
        }

    suspend fun signOut(accessToken: String) = withContext(Dispatchers.IO) {
        if (!SupabaseConfig.isConfigured || accessToken.isBlank()) return@withContext
        runCatching {
            val req = Request.Builder()
                .url("${SupabaseConfig.authBaseUrl}/logout")
                .header("apikey", SupabaseConfig.anonKey)
                .header("Authorization", "Bearer $accessToken")
                .post("".toRequestBody(jsonMediaType))
                .build()
            okHttpClient.newCall(req).execute().close()
        }
    }

    suspend fun resolveLoginEmail(identifier: String): String? = withContext(Dispatchers.IO) {
        requireConfigured()
        val trimmed = identifier.trim()
        if (trimmed.contains("@") && !trimmed.startsWith("@")) {
            return@withContext trimmed
        }
        val cleanHandle = trimmed.removePrefix("@")
        val payload = mapAdapter.toJson(mapOf("p_identifier" to cleanHandle))
        val req = Request.Builder()
            .url("${SupabaseConfig.restBaseUrl}/rpc/resolve_login_email")
            .applyAnonHeaders()
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        val bodyText = executeRaw(req).trim()
        if (bodyText.isBlank() || bodyText == "null") return@withContext null
        val decoded = if (bodyText.startsWith("\"") && bodyText.endsWith("\"")) {
            moshi.adapter(String::class.java).fromJson(bodyText)
        } else {
            bodyText
        }
        decoded?.takeIf { it.isNotBlank() && it != "null" }
    }

    suspend fun isUsernameAvailable(username: String): Boolean = withContext(Dispatchers.IO) {
        requireConfigured()
        val cleanHandle = username.trim().removePrefix("@")
        val payload = mapAdapter.toJson(mapOf("p_username" to cleanHandle))
        val req = Request.Builder()
            .url("${SupabaseConfig.restBaseUrl}/rpc/is_username_available")
            .applyAnonHeaders()
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        val bodyText = executeRaw(req).trim()
        bodyText.equals("true", ignoreCase = true)
    }

    private fun Request.Builder.applyAnonHeaders(): Request.Builder = apply {
        header("apikey", SupabaseConfig.anonKey)
        // Only legacy JWT anon keys (3 dot-separated segments) can be sent as Bearer tokens;
        // sb_publishable_... keys must only be sent in the apikey header.
        if (isJwtToken(SupabaseConfig.anonKey)) {
            header("Authorization", "Bearer ${SupabaseConfig.anonKey}")
        }
    }

    private fun parseSession(json: Map<String, Any?>, fallbackEmail: String = ""): SupabaseSession {
        val accessToken = (json["access_token"] as? String).orEmpty()
        val refreshToken = (json["refresh_token"] as? String).orEmpty()
        @Suppress("UNCHECKED_CAST")
        val userObj = json["user"] as? Map<String, Any?>
        val uid = (userObj?.get("id") as? String).orEmpty()
        val email = (userObj?.get("email") as? String).orEmpty().ifBlank { fallbackEmail }
        val expiresIn = (json["expires_in"] as? Number)?.toLong() ?: 3600L
        if (accessToken.isBlank() || refreshToken.isBlank() || uid.isBlank()) {
            throw IOException("Invalid Supabase session response.")
        }
        return SupabaseSession(
            accessToken = accessToken,
            refreshToken = refreshToken,
            userId = uid,
            email = email,
            expiresAtEpochSeconds = (System.currentTimeMillis() / 1000L) + expiresIn
        )
    }

    // --- Snapshot Sync ---

    suspend fun fetchSnapshot(
        accessToken: String,
        currentUserId: String,
        currentUserEmail: String
    ): SupabaseSnapshot = coroutineScope {
        requireConfigured()
        val usersDeferred = async {
            val raw = getTable("users", "select=*&order=name.asc", accessToken)
            (usersListAdapter.fromJson(raw) ?: emptyList()).map { dto ->
                dto.toEntity(if (dto.id == currentUserId) currentUserEmail else "")
            }
        }
        val teamsDeferred = async {
            val raw = getTable("teams", "select=*&order=name.asc", accessToken)
            (teamsListAdapter.fromJson(raw) ?: emptyList()).map { it.toEntity() }
        }
        val playersDeferred = async {
            val raw = getTable("players", "select=*&order=jersey_number.asc", accessToken)
            (playersListAdapter.fromJson(raw) ?: emptyList()).map { it.toEntity() }
        }
        val matchesDeferred = async {
            val raw = getTable("matches", "select=*&order=scheduled_at_millis.desc", accessToken)
            (matchesListAdapter.fromJson(raw) ?: emptyList()).map { it.toEntity() }
        }
        val ballEventsDeferred = async {
            val raw = getTable("ball_events", "select=*&order=created_at.desc", accessToken)
            (ballEventsListAdapter.fromJson(raw) ?: emptyList()).map { it.toEntity() }
        }
        val statsDeferred = async {
            val raw = getTable("player_match_stats", "select=*", accessToken)
            (statsListAdapter.fromJson(raw) ?: emptyList()).map { it.toEntity() }
        }
        val messagesDeferred = async {
            val raw = getTable("chat_messages", "select=*&order=timestamp.asc", accessToken)
            (messagesListAdapter.fromJson(raw) ?: emptyList()).map { it.toEntity() }
        }
        val notificationsDeferred = async {
            val raw = getTable("notifications", "select=*&order=created_at.desc", accessToken)
            (notificationsListAdapter.fromJson(raw) ?: emptyList()).map { it.toEntity() }
        }
        val reportsDeferred = async {
            val raw = getTable("content_reports", "select=*&order=created_at.desc", accessToken)
            (reportsListAdapter.fromJson(raw) ?: emptyList()).map { it.toEntity() }
        }
        val joinRequestsDeferred = async {
            val raw = getTable("team_join_requests", "select=*&order=updated_at.desc", accessToken)
            (joinRequestsListAdapter.fromJson(raw) ?: emptyList()).map { it.toEntity() }
        }

        SupabaseSnapshot(
            users = usersDeferred.await(),
            teams = teamsDeferred.await(),
            players = playersDeferred.await(),
            matches = matchesDeferred.await(),
            ballEvents = ballEventsDeferred.await(),
            matchStats = statsDeferred.await(),
            messages = messagesDeferred.await(),
            notifications = notificationsDeferred.await(),
            reports = reportsDeferred.await(),
            teamJoinRequests = joinRequestsDeferred.await()
        )
    }

    // --- Single-record Mutations ---

    suspend fun upsertUser(user: UserEntity, accessToken: String) =
        upsertDto("users", user.toSupabaseDto(), singleAdapter(), accessToken)

    suspend fun upsertTeam(team: TeamEntity, accessToken: String) =
        upsertDto("teams", team.toSupabaseDto(), singleAdapter(), accessToken)

    suspend fun upsertPlayer(player: PlayerEntity, accessToken: String) =
        upsertDto("players", player.toSupabaseDto(), singleAdapter(), accessToken)

    suspend fun upsertMatch(match: MatchEntity, accessToken: String) =
        upsertDto("matches", match.toSupabaseDto(), singleAdapter(), accessToken)

    suspend fun upsertBallEvent(event: BallEventEntity, accessToken: String) =
        upsertDto("ball_events", event.toSupabaseDto(), singleAdapter(), accessToken)

    suspend fun upsertPlayerMatchStat(stat: PlayerMatchStatEntity, accessToken: String) =
        upsertDto("player_match_stats", stat.toSupabaseDto(), singleAdapter(), accessToken)

    suspend fun upsertChatMessage(message: ChatMessageEntity, accessToken: String) =
        upsertDto("chat_messages", message.toSupabaseDto(), singleAdapter(), accessToken)

    suspend fun upsertNotification(notification: NotificationEntity, accessToken: String) =
        upsertDto("notifications", notification.toSupabaseDto(), singleAdapter(), accessToken)

    suspend fun upsertContentReport(report: ContentReportEntity, accessToken: String) =
        upsertDto("content_reports", report.toSupabaseDto(), singleAdapter(), accessToken)

    suspend fun upsertTeamJoinRequest(request: TeamJoinRequestEntity, accessToken: String) =
        upsertDto("team_join_requests", request.toSupabaseDto(), singleAdapter(), accessToken)

    suspend fun getUserById(userId: String, email: String, accessToken: String): UserEntity? {
        val raw = getTable("users", "select=*&id=eq.${encodeQuery(userId)}&limit=1", accessToken)
        return usersListAdapter.fromJson(raw)?.firstOrNull()?.toEntity(email)
    }

    suspend fun patchWhere(
        table: String,
        filterQuery: String,
        fields: Map<String, Any?>,
        accessToken: String
    ) = withContext(Dispatchers.IO) {
        requireConfigured()
        val jsonBody = mapAdapter.serializeNulls().toJson(fields)
        val req = Request.Builder()
            .url("${SupabaseConfig.restBaseUrl}/$table?$filterQuery")
            .header("apikey", SupabaseConfig.anonKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Content-Type", "application/json")
            .header("Prefer", "return=minimal")
            .patch(jsonBody.toRequestBody(jsonMediaType))
            .build()
        executeRaw(req)
        Unit
    }

    suspend fun deleteWhere(
        table: String,
        filterQuery: String,
        accessToken: String
    ) = withContext(Dispatchers.IO) {
        requireConfigured()
        val req = Request.Builder()
            .url("${SupabaseConfig.restBaseUrl}/$table?$filterQuery")
            .header("apikey", SupabaseConfig.anonKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Prefer", "return=minimal")
            .delete()
            .build()
        executeRaw(req)
        Unit
    }

    // --- Media Upload (Supabase Storage) ---

    suspend fun uploadMediaIfLocal(
        context: Context,
        uriString: String?,
        folder: String,
        accessToken: String
    ): String? = withContext(Dispatchers.IO) {
        if (uriString.isNullOrBlank()) return@withContext null
        if (uriString.startsWith("http://", ignoreCase = true) ||
            uriString.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext uriString
        }
        requireConfigured()
        if (accessToken.isBlank()) {
            throw SupabaseUnauthorizedException("Sign in before uploading media.")
        }

        val bytes = readLocalUriBytes(context, uriString)
        if (bytes.size > 5 * 1024 * 1024) {
            throw IllegalArgumentException("Image is too large (max 5 MB).")
        }

        val cleanFolder = folder.trim('/').ifBlank { "uploads" }
        val objectPath = "$cleanFolder/${UUID.randomUUID()}.jpg"
        val uploadUrl = "${SupabaseConfig.storageBaseUrl}/object/${SupabaseConfig.STORAGE_BUCKET}/$objectPath"
        val req = Request.Builder()
            .url(uploadUrl)
            .header("apikey", SupabaseConfig.anonKey)
            .header("Authorization", "Bearer $accessToken")
            .header("x-upsert", "true")
            .post(bytes.toRequestBody("image/jpeg".toMediaType()))
            .build()

        okHttpClient.newCall(req).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (response.isSuccessful) {
                "${SupabaseConfig.storageBaseUrl}/object/public/${SupabaseConfig.STORAGE_BUCKET}/$objectPath"
            } else {
                val parsedMsg = parseSupabaseError(response.code, rawBody)
                throw IOException(
                    "Could not upload image to Supabase Storage bucket '${SupabaseConfig.STORAGE_BUCKET}': $parsedMsg"
                )
            }
        }
    }

    private fun readLocalUriBytes(context: Context, uriString: String): ByteArray {
        val trimmed = uriString.trim()
        if (trimmed.startsWith("/")) {
            return readExistingFileBytes(File(trimmed))
        }
        if (trimmed.startsWith("file:", ignoreCase = true)) {
            val fileFromJavaUri = runCatching { File(URI(trimmed)) }.getOrNull()
            val fileFromAndroidUri = runCatching { Uri.parse(trimmed).path?.let { File(it) } }.getOrNull()
            val target = listOfNotNull(fileFromAndroidUri, fileFromJavaUri).firstOrNull { it.exists() }
                ?: fileFromAndroidUri
                ?: fileFromJavaUri
                ?: throw IOException("Failed to read file: invalid file URI '$trimmed'.")
            return readExistingFileBytes(target)
        }
        val parsed = Uri.parse(trimmed)
        val bytes = context.contentResolver.openInputStream(parsed)?.use { it.readBytes() }
            ?: throw IOException("Failed to read selected image file. Please select the image again.")
        if (bytes.isEmpty()) {
            throw IOException("Selected image file is empty. Please pick another image.")
        }
        return bytes
    }

    // --- Internal HTTP helpers ---

    private suspend fun getTable(
        table: String,
        query: String,
        accessToken: String
    ): String = withContext(Dispatchers.IO) {
        val url = "${SupabaseConfig.restBaseUrl}/$table?$query"
        val req = Request.Builder()
            .url(url)
            .header("apikey", SupabaseConfig.anonKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Accept", "application/json")
            .get()
            .build()
        executeRaw(req)
    }

    private suspend fun <T> upsertDto(
        table: String,
        dto: T,
        adapter: JsonAdapter<T>,
        accessToken: String
    ) = withContext(Dispatchers.IO) {
        requireConfigured()
        val jsonBody = adapter.toJson(dto)
        val req = Request.Builder()
            .url("${SupabaseConfig.restBaseUrl}/$table")
            .header("apikey", SupabaseConfig.anonKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Content-Type", "application/json")
            .header("Prefer", "resolution=merge-duplicates,return=minimal")
            .post(jsonBody.toRequestBody(jsonMediaType))
            .build()
        executeRaw(req)
        Unit
    }

    private fun executeRaw(request: Request, isAuthEndpoint: Boolean = false): String {
        okHttpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (response.isSuccessful) {
                return rawBody
            }
            if (response.code == 401 && !isAuthEndpoint) {
                throw SupabaseUnauthorizedException("Session expired. Please sign in again.")
            }
            throw IOException(parseSupabaseError(response.code, rawBody))
        }
    }

    companion object {
        private val sharedMoshi: Moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()

        private val errorMapAdapter: JsonAdapter<Map<String, Any?>> = sharedMoshi.adapter(
            Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        )

        fun encodeQuery(value: String): String = URLEncoder.encode(value, "UTF-8")

        fun buildEqFilter(column: String, value: String): String =
            "$column=eq.${encodeQuery(value)}"

        fun buildInFilter(column: String, values: List<String>): String {
            val encodedItems = values.joinToString(",") { encodeQuery(it) }
            return "$column=in.($encodedItems)"
        }

        fun validateUrl(rawUrl: String): Boolean {
            val httpUrl = rawUrl.toHttpUrlOrNull() ?: return false
            return httpUrl.scheme == "https" && !httpUrl.host.contains("YOUR_PROJECT_REF", ignoreCase = true)
        }

        internal fun parseSupabaseError(statusCode: Int, rawBody: String): String {
            val map = runCatching { errorMapAdapter.fromJson(rawBody) }.getOrNull().orEmpty()
            val code = (map["code"] as? String).orEmpty()
            val rawMessage = sequenceOf(
                (map["msg"] as? String).orEmpty(),
                (map["error_description"] as? String).orEmpty(),
                (map["message"] as? String).orEmpty(),
                (map["error"] as? String).orEmpty(),
                rawBody
            ).firstOrNull { it.isNotBlank() }.orEmpty()

            return when {
                code == "PGRST205" || code == "PGRST202" || code == "42P01" ||
                    rawMessage.contains("Could not find the table", ignoreCase = true) ||
                    rawMessage.contains("Could not find the function", ignoreCase = true) ->
                    "Supabase database tables or functions were not found. Run supabase/schema.sql in your Supabase SQL Editor first."
                code == "23505" || rawMessage.contains("duplicate key", ignoreCase = true) ->
                    "This username or team name is already taken."
                rawMessage.contains("Invalid login credentials", ignoreCase = true) ->
                    "Incorrect username or password."
                rawMessage.contains("Email not confirmed", ignoreCase = true) ->
                    "Supabase still has email confirmation enabled. Turn OFF 'Confirm email' in Supabase Dashboard -> Authentication -> Sign In / Providers -> Email."
                rawMessage.contains("User already registered", ignoreCase = true) ->
                    "An account with this username already exists."
                rawMessage.contains("Password should be at least", ignoreCase = true) ->
                    "Password must be at least 6 characters."
                rawMessage.contains("Signups not allowed", ignoreCase = true) ||
                    code == "signup_disabled" ->
                    "New user signups are turned off in Supabase. In Supabase Dashboard -> Authentication -> Sign In / Providers, turn ON 'Allow new users to sign up' (and keep 'Confirm email' OFF under Email) and click Save."
                code == "over_email_send_rate_limit" ||
                    statusCode == 429 ||
                    rawMessage.contains("rate limit", ignoreCase = true) ->
                    "Supabase Auth email rate limit exceeded. In Supabase Dashboard -> Authentication -> Providers -> Email, turn OFF 'Confirm email' (or set up Custom SMTP / wait ~1 hour) and try again."
                statusCode == 401 || statusCode == 403 ->
                    if (rawMessage.isNotBlank()) rawMessage else "Authorization error ($statusCode). Check your Supabase URL/key and RLS policies."
                rawMessage.isNotBlank() -> rawMessage
                else -> "Supabase request failed (HTTP $statusCode)."
            }
        }

        internal fun isJwtToken(key: String): Boolean = key.trim().count { it == '.' } == 2

        internal fun readExistingFileBytes(file: File): ByteArray {
            if (!file.exists()) {
                throw IOException("Failed to read file: '${file.path}' does not exist.")
            }
            if (!file.isFile || !file.canRead()) {
                throw IOException("Failed to read file: '${file.path}' is not readable.")
            }
            val bytes = file.readBytes()
            if (bytes.isEmpty()) {
                throw IOException("Failed to read file: '${file.path}' is empty.")
            }
            return bytes
        }
    }
}
