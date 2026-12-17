package com.example.data.repository

import android.content.Context
import com.example.data.model.BallEventEntity
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ChatType
import com.example.data.model.ContentReportEntity
import com.example.data.model.ExtraType
import com.example.data.model.JoinRequestStatus
import com.example.data.model.MatchEntity
import com.example.data.model.MatchFormat
import com.example.data.model.MatchStatus
import com.example.data.model.NotificationEntity
import com.example.data.model.NotificationType
import com.example.data.model.PlayerEntity
import com.example.data.model.PlayerMatchStatEntity
import com.example.data.model.PlayerRole
import com.example.data.model.ReportStatus
import com.example.data.model.TeamCategory
import com.example.data.model.TeamEntity
import com.example.data.model.TeamJoinRequestEntity
import com.example.data.model.TossDecision
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.model.WicketType
import com.example.data.remote.SupabaseClient
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.SupabaseRealtimeClient
import com.example.data.remote.SupabaseSession
import com.example.data.remote.SupabaseSnapshot
import com.example.data.remote.SupabaseUnauthorizedException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

class CricketRepository(
    private val appContext: Context,
    private val sessionManager: SessionManager = SessionManager(appContext),
    private val supabaseClient: SupabaseClient = SupabaseClient()
) {
    private val usernamePattern = Regex("^[a-zA-Z0-9_.]{3,30}$")
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tokenMutex = Mutex()
    private val syncMutex = Mutex()
    private val realtimeClient = SupabaseRealtimeClient(supabaseClient.okHttpClient)

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    // Reactive in-memory cloud state synced directly with Supabase (no local SQLite cache)
    private val _usersState = MutableStateFlow<List<UserEntity>>(emptyList())
    private val _teamsState = MutableStateFlow<List<TeamEntity>>(emptyList())
    private val _playersState = MutableStateFlow<List<PlayerEntity>>(emptyList())
    private val _matchesState = MutableStateFlow<List<MatchEntity>>(emptyList())
    private val _ballEventsState = MutableStateFlow<List<BallEventEntity>>(emptyList())
    private val _matchStatsState = MutableStateFlow<List<PlayerMatchStatEntity>>(emptyList())
    private val _messagesState = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
    private val _notificationsState = MutableStateFlow<List<NotificationEntity>>(emptyList())
    private val _reportsState = MutableStateFlow<List<ContentReportEntity>>(emptyList())
    private val _teamJoinRequestsState = MutableStateFlow<List<TeamJoinRequestEntity>>(emptyList())

    val currentUser: Flow<UserEntity?> = combine(
        sessionManager.currentUserId,
        _usersState
    ) { uid, users ->
        if (uid == null) null else users.firstOrNull { it.id == uid }?.copy(passwordHash = "")
    }

    val allUsers: Flow<List<UserEntity>> = combine(
        _usersState,
        sessionManager.currentUserId
    ) { users, activeUid ->
        users.map { user ->
            if (user.id == activeUid) {
                user.copy(passwordHash = "")
            } else {
                user.copy(email = "", passwordHash = "")
            }
        }.sortedBy { (it.name.ifBlank { it.username }).lowercase() }
    }

    val allTeams: Flow<List<TeamEntity>> = _teamsState.asStateFlow()
    val allPlayers: Flow<List<PlayerEntity>> = _playersState.asStateFlow()
    val allMatches: Flow<List<MatchEntity>> = _matchesState.asStateFlow()
    val allMatchStats: Flow<List<PlayerMatchStatEntity>> = _matchStatsState.asStateFlow()
    val allMessages: Flow<List<ChatMessageEntity>> = _messagesState.asStateFlow()
    val allReports: Flow<List<ContentReportEntity>> = _reportsState.asStateFlow()
    val allTeamJoinRequests: Flow<List<TeamJoinRequestEntity>> = _teamJoinRequestsState.asStateFlow()

    val currentNotifications: Flow<List<NotificationEntity>> = combine(
        currentUser,
        _notificationsState
    ) { user, notifications ->
        if (user == null) emptyList()
        else notifications
            .filter { it.recipientUserId == user.id || it.recipientUserId == "ALL" }
            .sortedByDescending { it.createdAt }
    }

    init {
        observeSessionAndRealtime()
    }

    @OptIn(FlowPreview::class)
    private fun observeSessionAndRealtime() {
        repoScope.launch {
            sessionManager.session.collectLatest { session ->
                if (session == null || !SupabaseConfig.isConfigured || session.accessToken.isBlank()) {
                    realtimeClient.disconnect()
                    return@collectLatest
                }
                val validSession = runCatching { ensureFreshSession(session) }.getOrDefault(session)
                realtimeClient.connect(validSession.accessToken)
                syncFromSupabaseInternal(showSpinner = true)

                // Lightweight periodic refresh fallback while signed in
                while (isActive && sessionManager.getCurrentSession()?.userId == session.userId) {
                    delay(15_000L)
                    syncFromSupabaseInternal(showSpinner = false)
                }
            }
        }

        repoScope.launch {
            realtimeClient.tableChangeEvents
                .debounce(350L)
                .collect {
                    if (sessionManager.getCurrentSession() != null) {
                        syncFromSupabaseInternal(showSpinner = false)
                    }
                }
        }
    }

    fun observeMatch(matchId: String): Flow<MatchEntity?> =
        _matchesState.map { list -> list.firstOrNull { it.id == matchId } }

    fun observeBallEvents(matchId: String): Flow<List<BallEventEntity>> =
        _ballEventsState.map { list ->
            list.filter { it.matchId == matchId }
                .sortedWith(
                    compareByDescending<BallEventEntity> { it.inningsNumber }
                        .thenByDescending { it.overNumber }
                        .thenByDescending { it.ballInOver }
                        .thenByDescending { it.createdAt }
                )
        }

    fun observeMatchStats(matchId: String): Flow<List<PlayerMatchStatEntity>> =
        _matchStatsState.map { list -> list.filter { it.matchId == matchId } }

    fun observeMessages(channelId: String): Flow<List<ChatMessageEntity>> =
        _messagesState.map { list ->
            list.filter { it.channelId == channelId }.sortedBy { it.timestamp }
        }

    fun dismissSyncError() {
        _syncError.value = null
    }

    suspend fun ensureInitialized() {
        if (sessionManager.getCurrentSession() != null && SupabaseConfig.isConfigured) {
            syncFromSupabaseInternal(showSpinner = true)
        }
    }

    suspend fun refreshFromSupabase() {
        syncFromSupabaseInternal(showSpinner = true)
    }

    private suspend fun syncFromSupabaseInternal(showSpinner: Boolean) {
        if (!SupabaseConfig.isConfigured) return
        val session = sessionManager.getCurrentSession() ?: return
        if (session.accessToken.isBlank()) return

        syncMutex.withLock {
            if (showSpinner) _isSyncing.value = true
            try {
                val snapshot = withSupabaseToken { activeSession ->
                    supabaseClient.fetchSnapshot(
                        accessToken = activeSession.accessToken,
                        currentUserId = activeSession.userId,
                        currentUserEmail = activeSession.email
                    )
                }
                val me = snapshot.users.firstOrNull { it.id == session.userId }
                if (me?.isSuspended == true) {
                    logoutInternal()
                    _syncError.value = "This account has been suspended by an administrator."
                    return@withLock
                }
                applySnapshot(snapshot)
                _syncError.value = null
            } catch (e: SupabaseUnauthorizedException) {
                logoutInternal()
                _syncError.value = e.localizedMessage ?: "Session expired. Please sign in again."
            } catch (e: Exception) {
                _syncError.value = e.localizedMessage ?: "Could not sync with Supabase."
            } finally {
                if (showSpinner) _isSyncing.value = false
            }
        }
    }

    private fun applySnapshot(snapshot: SupabaseSnapshot) {
        _usersState.value = snapshot.users.sortedBy { (it.name.ifBlank { it.username }).lowercase() }
        _teamsState.value = snapshot.teams.sortedBy { it.name.lowercase() }
        _playersState.value = snapshot.players.sortedBy { it.jerseyNumber }
        _matchesState.value = snapshot.matches.sortedByDescending { it.scheduledAtMillis }
        _ballEventsState.value = snapshot.ballEvents.sortedByDescending { it.createdAt }
        _matchStatsState.value = snapshot.matchStats
        _messagesState.value = snapshot.messages.sortedBy { it.timestamp }
        _notificationsState.value = snapshot.notifications.sortedByDescending { it.createdAt }
        _reportsState.value = snapshot.reports.sortedByDescending { it.createdAt }
        _teamJoinRequestsState.value = snapshot.teamJoinRequests.sortedByDescending { it.updatedAt }
    }

    private fun clearInMemoryState() {
        _usersState.value = emptyList()
        _teamsState.value = emptyList()
        _playersState.value = emptyList()
        _matchesState.value = emptyList()
        _ballEventsState.value = emptyList()
        _matchStatsState.value = emptyList()
        _messagesState.value = emptyList()
        _notificationsState.value = emptyList()
        _reportsState.value = emptyList()
        _teamJoinRequestsState.value = emptyList()
    }

    private fun upsertUserInMemory(user: UserEntity) {
        _usersState.update { list ->
            (list.filterNot { it.id == user.id } + user)
                .sortedBy { (it.name.ifBlank { it.username }).lowercase() }
        }
    }

    private fun upsertTeamInMemory(team: TeamEntity) {
        _teamsState.update { list ->
            (list.filterNot { it.id == team.id } + team).sortedBy { it.name.lowercase() }
        }
    }

    private fun upsertPlayerInMemory(player: PlayerEntity) {
        _playersState.update { list ->
            (list.filterNot { it.id == player.id } + player).sortedBy { it.jerseyNumber }
        }
    }

    private fun upsertMatchInMemory(match: MatchEntity) {
        _matchesState.update { list ->
            (list.filterNot { it.id == match.id } + match).sortedByDescending { it.scheduledAtMillis }
        }
    }

    private fun upsertBallEventInMemory(event: BallEventEntity) {
        _ballEventsState.update { list ->
            (list.filterNot { it.id == event.id } + event).sortedByDescending { it.createdAt }
        }
    }

    private fun upsertMatchStatInMemory(stat: PlayerMatchStatEntity) {
        _matchStatsState.update { list -> list.filterNot { it.id == stat.id } + stat }
    }

    private fun upsertMessageInMemory(msg: ChatMessageEntity) {
        _messagesState.update { list ->
            (list.filterNot { it.id == msg.id } + msg).sortedBy { it.timestamp }
        }
    }

    private fun upsertNotificationInMemory(notif: NotificationEntity) {
        _notificationsState.update { list ->
            (list.filterNot { it.id == notif.id } + notif).sortedByDescending { it.createdAt }
        }
    }

    private fun upsertReportInMemory(report: ContentReportEntity) {
        _reportsState.update { list ->
            (list.filterNot { it.id == report.id } + report).sortedByDescending { it.createdAt }
        }
    }

    private fun upsertJoinRequestInMemory(request: TeamJoinRequestEntity) {
        _teamJoinRequestsState.update { list ->
            (list.filterNot { it.id == request.id } + request).sortedByDescending { it.updatedAt }
        }
    }

    private suspend fun ensureFreshSession(initial: SupabaseSession): SupabaseSession {
        return tokenMutex.withLock {
            val latest = sessionManager.getCurrentSession() ?: initial
            val nowSec = System.currentTimeMillis() / 1000L
            if (latest.expiresAtEpochSeconds > nowSec + 60L && latest.accessToken.isNotBlank()) {
                return@withLock latest
            }
            if (latest.refreshToken.isBlank()) {
                throw SupabaseUnauthorizedException("Session expired. Please sign in again.")
            }
            val refreshed = runCatching {
                supabaseClient.refreshSession(latest.refreshToken)
            }.getOrElse {
                logoutInternal()
                throw SupabaseUnauthorizedException("Session expired. Please sign in again.")
            }
            sessionManager.saveSession(refreshed)
            realtimeClient.connect(refreshed.accessToken)
            refreshed
        }
    }

    private suspend fun <T> withSupabaseToken(block: suspend (SupabaseSession) -> T): T {
        val current = sessionManager.getCurrentSession()
            ?: throw IllegalStateException("Please sign in first.")
        val valid = ensureFreshSession(current)
        return try {
            block(valid)
        } catch (_: SupabaseUnauthorizedException) {
            val refreshed = tokenMutex.withLock {
                val latest = sessionManager.getCurrentSession()
                    ?: throw SupabaseUnauthorizedException("Session expired. Please sign in again.")
                val next = runCatching {
                    supabaseClient.refreshSession(latest.refreshToken)
                }.getOrElse {
                    logoutInternal()
                    throw SupabaseUnauthorizedException("Session expired. Please sign in again.")
                }
                sessionManager.saveSession(next)
                realtimeClient.connect(next.accessToken)
                next
            }
            block(refreshed)
        }
    }

    // --- Authentication ---

    suspend fun login(identifier: String, password: String): Result<UserEntity> {
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(
                IllegalStateException(
                    SupabaseConfig.configurationIssue
                        ?: "Supabase is not configured. Add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets."
                )
            )
        }
        val raw = identifier.trim()
        if (raw.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your username."))
        }
        if (password.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your password."))
        }

        return runCatching {
            val email = supabaseClient.resolveLoginEmail(raw)
                ?: throw IllegalArgumentException("No account found for '$raw'.")

            val session = supabaseClient.signInWithPassword(email, password)
            var profile = supabaseClient.getUserById(session.userId, session.email, session.accessToken)
            if (profile == null) {
                val fallbackHandle = session.email.substringBefore("@")
                    .replace(Regex("[^a-zA-Z0-9_.]"), "_")
                    .take(24)
                    .ifBlank { "player_${session.userId.take(6)}" }
                val role = if (session.email.equals("zaidanraja390@gmail.com", ignoreCase = true)) {
                    UserRole.ADMIN.name
                } else {
                    UserRole.PLAYER.name
                }
                profile = UserEntity(
                    id = session.userId,
                    name = fallbackHandle,
                    email = session.email,
                    username = fallbackHandle,
                    passwordHash = "",
                    role = role
                )
                supabaseClient.upsertUser(profile, session.accessToken)
            }

            if (profile.isSuspended) {
                supabaseClient.signOut(session.accessToken)
                throw IllegalStateException("This account has been suspended by an administrator.")
            }

            upsertUserInMemory(profile)
            sessionManager.saveSession(session)
            syncFromSupabaseInternal(showSpinner = false)
            profile.copy(passwordHash = "")
        }
    }

    suspend fun register(
        name: String,
        username: String,
        password: String,
        role: UserRole,
        location: String = "",
        playerRole: PlayerRole = PlayerRole.ALL_ROUNDER,
        battingStyle: String = "Right-hand bat",
        bowlingStyle: String = "Right-arm medium",
        avatarUri: String? = null
    ): Result<UserEntity> {
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(
                IllegalStateException(
                    SupabaseConfig.configurationIssue
                        ?: "Supabase is not configured. Add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets."
                )
            )
        }
        val cleanName = name.trim()
        val cleanUsername = username.trim().removePrefix("@")

        if (cleanName.length !in 2..80) {
            return Result.failure(IllegalArgumentException("Full name must be 2–80 characters."))
        }
        if (!usernamePattern.matches(cleanUsername)) {
            return Result.failure(
                IllegalArgumentException("Username must be 3–30 characters using letters, numbers, '_' or '.'.")
            )
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        }

        val resolvedRole = if (role == UserRole.CAPTAIN) UserRole.CAPTAIN else UserRole.PLAYER
        val internalAuthEmail = buildInternalAuthEmail(cleanUsername)
        val cleanLocation = location.trim().take(100)
        val cleanBat = battingStyle.trim().ifBlank { "Right-hand bat" }.take(60)
        val cleanBowl = bowlingStyle.trim().ifBlank { "Right-arm medium" }.take(60)

        return runCatching {
            val available = supabaseClient.isUsernameAvailable(cleanUsername)
            if (!available) {
                throw IllegalArgumentException("Username @$cleanUsername is already taken.")
            }

            val metadata = buildMap {
                put("name", cleanName)
                put("username", cleanUsername)
                put("role", resolvedRole.name)
                put("location", cleanLocation)
                put("player_role", playerRole.name)
                put("batting_style", cleanBat)
                put("bowling_style", cleanBowl)
            }

            val signUpResult = supabaseClient.signUp(internalAuthEmail, password, metadata)
            val session = signUpResult.session
                ?: throw IllegalStateException(
                    "Account created, but Supabase still requires email confirmation. Turn OFF 'Confirm email' in Supabase Dashboard -> Authentication -> Sign In / Providers -> Email, then sign in."
                )

            val baseUser = UserEntity(
                id = session.userId,
                name = cleanName,
                email = internalAuthEmail,
                username = cleanUsername,
                passwordHash = "",
                role = resolvedRole.name,
                avatarUri = null,
                location = cleanLocation,
                playerRole = playerRole.name,
                battingStyle = cleanBat,
                bowlingStyle = cleanBowl
            )

            try {
                supabaseClient.upsertUser(baseUser, session.accessToken)
            } catch (e: Exception) {
                supabaseClient.signOut(session.accessToken)
                throw e
            }

            val uploadedAvatar = runCatching {
                supabaseClient.uploadMediaIfLocal(
                    context = appContext,
                    uriString = avatarUri?.takeIf { it.isNotBlank() },
                    folder = "avatars/${session.userId}",
                    accessToken = session.accessToken
                )
            }.getOrNull()

            val newUser = if (!uploadedAvatar.isNullOrBlank()) {
                baseUser.copy(avatarUri = uploadedAvatar).also { updatedWithAvatar ->
                    runCatching { supabaseClient.upsertUser(updatedWithAvatar, session.accessToken) }
                }
            } else {
                baseUser
            }

            upsertUserInMemory(newUser)
            sessionManager.saveSession(session)
            syncFromSupabaseInternal(showSpinner = false)
            newUser
        }
    }

    suspend fun updateUserProfile(
        userId: String,
        name: String,
        location: String,
        playerRole: PlayerRole,
        battingStyle: String,
        bowlingStyle: String,
        avatarUri: String?
    ): Result<UserEntity> {
        val cleanName = name.trim()
        if (cleanName.length !in 2..80) {
            return Result.failure(IllegalArgumentException("Full name must be 2–80 characters."))
        }
        val cleanBat = battingStyle.trim().ifBlank { "Right-hand bat" }.take(60)
        val cleanBowl = bowlingStyle.trim().ifBlank { "Right-arm medium" }.take(60)

        return runCatching {
            withSupabaseToken { session ->
                val existing = _usersState.value.firstOrNull { it.id == userId }
                    ?: supabaseClient.getUserById(userId, session.email, session.accessToken)
                    ?: throw IllegalStateException("Account not found.")

                val resolvedAvatar = supabaseClient.uploadMediaIfLocal(
                    context = appContext,
                    uriString = avatarUri,
                    folder = "avatars/$userId",
                    accessToken = session.accessToken
                ) ?: existing.avatarUri

                val updated = existing.copy(
                    name = cleanName,
                    location = location.trim().take(100),
                    playerRole = playerRole.name,
                    battingStyle = cleanBat,
                    bowlingStyle = cleanBowl,
                    avatarUri = resolvedAvatar
                )
                supabaseClient.upsertUser(updated, session.accessToken)
                upsertUserInMemory(updated)

                val linkedPlayer = updated.playerId?.let { pid ->
                    _playersState.value.firstOrNull { it.id == pid }
                }
                if (linkedPlayer != null) {
                    val updatedPlayer = linkedPlayer.copy(
                        name = cleanName,
                        role = playerRole.name,
                        battingStyle = cleanBat,
                        bowlingStyle = cleanBowl,
                        photoUri = resolvedAvatar ?: linkedPlayer.photoUri
                    )
                    supabaseClient.upsertPlayer(updatedPlayer, session.accessToken)
                    upsertPlayerInMemory(updatedPlayer)
                }

                updated.copy(passwordHash = "")
            }
        }
    }

    fun logout() {
        val currentToken = sessionManager.getCurrentSession()?.accessToken.orEmpty()
        repoScope.launch {
            if (currentToken.isNotBlank()) {
                supabaseClient.signOut(currentToken)
            }
            logoutInternal()
        }
    }

    private fun logoutInternal() {
        realtimeClient.disconnect()
        sessionManager.clearSession()
        clearInMemoryState()
        _syncError.value = null
        _isSyncing.value = false
    }

    // --- Team & Player Management ---

    suspend fun registerOrUpdateTeam(
        existingTeamId: String?,
        name: String,
        location: String,
        category: TeamCategory,
        captain: UserEntity,
        captainPhone: String,
        description: String,
        logoColorHex: Long,
        logoUri: String?
    ): Result<TeamEntity> {
        val cleanName = name.trim()
        val cleanLocation = location.trim()
        if (cleanName.length !in 3..80) {
            return Result.failure(IllegalArgumentException("Team name must be 3–80 characters."))
        }
        if (cleanLocation.isBlank() || cleanLocation.length > 100) {
            return Result.failure(IllegalArgumentException("Location must be 1–100 characters."))
        }

        val duplicate = _teamsState.value.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
        if (duplicate != null && duplicate.id != existingTeamId) {
            return Result.failure(IllegalArgumentException("Team name '$cleanName' is already taken."))
        }

        val initials = cleanName.split(" ").filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "CC" }
            .take(4)

        return runCatching {
            withSupabaseToken { session ->
                if (existingTeamId != null) {
                    val current = _teamsState.value.firstOrNull { it.id == existingTeamId }
                        ?: throw IllegalStateException("Team not found.")
                    val uploadedLogo = supabaseClient.uploadMediaIfLocal(
                        context = appContext,
                        uriString = logoUri,
                        folder = "teams/$existingTeamId",
                        accessToken = session.accessToken
                    ) ?: current.logoUri

                    val updated = current.copy(
                        name = cleanName,
                        location = cleanLocation,
                        category = category.name,
                        captainPhone = captainPhone.trim().take(30),
                        description = description.trim().take(400),
                        logoColorHex = logoColorHex,
                        logoInitials = initials,
                        logoUri = uploadedLogo
                    )
                    supabaseClient.upsertTeam(updated, session.accessToken)
                    upsertTeamInMemory(updated)
                    updated
                } else {
                    val captainHandle = "@${captain.username.removePrefix("@").ifBlank { "captain" }}".take(40)
                    val newTeamId = "team_${UUID.randomUUID().toString().take(8)}"
                    val uploadedLogo = supabaseClient.uploadMediaIfLocal(
                        context = appContext,
                        uriString = logoUri,
                        folder = "teams/$newTeamId",
                        accessToken = session.accessToken
                    )

                    val team = TeamEntity(
                        id = newTeamId,
                        name = cleanName,
                        location = cleanLocation,
                        category = category.name,
                        captainId = captain.id,
                        captainName = captainHandle,
                        captainPhone = captainPhone.trim().take(30),
                        description = description.trim().take(400),
                        logoColorHex = logoColorHex,
                        logoInitials = initials,
                        logoUri = uploadedLogo,
                        isVerified = true
                    )
                    supabaseClient.upsertTeam(team, session.accessToken)

                    val storedUser = _usersState.value.firstOrNull { it.id == captain.id } ?: captain
                    val captainPlayerId = storedUser.playerId ?: "p_${UUID.randomUUID().toString().take(8)}"
                    val captainPlayer = PlayerEntity(
                        id = captainPlayerId,
                        teamId = newTeamId,
                        userId = captain.id,
                        name = storedUser.name.ifBlank { captainHandle },
                        jerseyNumber = 1,
                        role = storedUser.playerRole,
                        battingStyle = storedUser.battingStyle,
                        bowlingStyle = storedUser.bowlingStyle,
                        photoUri = storedUser.avatarUri,
                        isAuthorizedScorer = true
                    )
                    supabaseClient.upsertPlayer(captainPlayer, session.accessToken)

                    val updatedUser = storedUser.copy(
                        teamId = newTeamId,
                        playerId = captainPlayerId,
                        role = if (storedUser.role == UserRole.ADMIN.name) UserRole.ADMIN.name else UserRole.CAPTAIN.name
                    )
                    supabaseClient.upsertUser(updatedUser, session.accessToken)

                    val welcomeMsg = ChatMessageEntity(
                        id = "msg_${UUID.randomUUID().toString().take(8)}",
                        channelId = newTeamId,
                        chatType = ChatType.TEAM.name,
                        senderId = captain.id,
                        senderName = captainHandle,
                        senderRole = storedUser.role,
                        teamTag = cleanName,
                        text = "Welcome to $cleanName! Team squad channel created.",
                        isAnnouncement = true
                    )
                    supabaseClient.upsertChatMessage(welcomeMsg, session.accessToken)

                    upsertTeamInMemory(team)
                    upsertPlayerInMemory(captainPlayer)
                    upsertUserInMemory(updatedUser)
                    upsertMessageInMemory(welcomeMsg)
                    team
                }
            }
        }
    }

    suspend fun savePlayer(
        existingPlayerId: String?,
        teamId: String,
        name: String,
        jerseyNumber: Int,
        role: PlayerRole,
        battingStyle: String,
        bowlingStyle: String,
        photoUri: String?,
        isAuthorizedScorer: Boolean
    ): Result<PlayerEntity> {
        val cleanName = name.trim()
        if (cleanName.length !in 2..60) {
            return Result.failure(IllegalArgumentException("Player name must be 2–60 characters."))
        }
        if (jerseyNumber !in 0..999) {
            return Result.failure(IllegalArgumentException("Jersey number must be 0–999."))
        }
        val cleanBat = battingStyle.trim().ifBlank { "Right-hand bat" }.take(60)
        val cleanBowl = bowlingStyle.trim().ifBlank { "Right-arm medium" }.take(60)

        return runCatching {
            withSupabaseToken { session ->
                val playerId = existingPlayerId ?: "p_${UUID.randomUUID().toString().take(8)}"
                val uploadedPhoto = supabaseClient.uploadMediaIfLocal(
                    context = appContext,
                    uriString = photoUri,
                    folder = "players/$playerId",
                    accessToken = session.accessToken
                )

                val player = if (existingPlayerId != null) {
                    val existing = _playersState.value.firstOrNull { it.id == existingPlayerId }
                        ?: throw IllegalStateException("Player not found.")
                    existing.copy(
                        name = cleanName,
                        jerseyNumber = jerseyNumber,
                        role = role.name,
                        battingStyle = cleanBat,
                        bowlingStyle = cleanBowl,
                        photoUri = uploadedPhoto ?: existing.photoUri,
                        isAuthorizedScorer = isAuthorizedScorer
                    )
                } else {
                    PlayerEntity(
                        id = playerId,
                        teamId = teamId,
                        name = cleanName,
                        jerseyNumber = jerseyNumber,
                        role = role.name,
                        battingStyle = cleanBat,
                        bowlingStyle = cleanBowl,
                        photoUri = uploadedPhoto,
                        isAuthorizedScorer = isAuthorizedScorer
                    )
                }
                supabaseClient.upsertPlayer(player, session.accessToken)
                upsertPlayerInMemory(player)
                player
            }
        }
    }

    suspend fun removePlayer(playerId: String): Result<Unit> {
        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.patchWhere(
                    table = "users",
                    filterQuery = SupabaseClient.buildEqFilter("player_id", playerId),
                    fields = mapOf("team_id" to null, "player_id" to null),
                    accessToken = session.accessToken
                )
                supabaseClient.deleteWhere(
                    table = "players",
                    filterQuery = SupabaseClient.buildEqFilter("id", playerId),
                    accessToken = session.accessToken
                )
                _usersState.update { list ->
                    list.map { u -> if (u.playerId == playerId) u.copy(teamId = null, playerId = null) else u }
                }
                _playersState.update { list -> list.filterNot { it.id == playerId } }
            }
        }
    }

    suspend fun togglePlayerScorerPermission(playerId: String): Result<Unit> {
        val player = _playersState.value.firstOrNull { it.id == playerId }
            ?: return Result.failure(IllegalStateException("Player not found."))
        val updated = player.copy(isAuthorizedScorer = !player.isAuthorizedScorer)
        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.upsertPlayer(updated, session.accessToken)
                upsertPlayerInMemory(updated)
            }
        }
    }

    // --- Player Directory & Team Join Requests ---

    suspend fun sendTeamJoinRequest(
        team: TeamEntity,
        captain: UserEntity,
        targetPlayerUserId: String,
        message: String = ""
    ): Result<TeamJoinRequestEntity> {
        if (captain.id == targetPlayerUserId) {
            return Result.failure(IllegalArgumentException("You cannot send a join request to yourself."))
        }
        val targetUser = _usersState.value.firstOrNull { it.id == targetPlayerUserId }
            ?: return Result.failure(IllegalStateException("Player account not found."))
        if (targetUser.isSuspended) {
            return Result.failure(IllegalStateException("This player account is suspended."))
        }
        if (targetUser.role != UserRole.PLAYER.name) {
            return Result.failure(IllegalArgumentException("Only users registered as players can receive squad join requests."))
        }
        val targetHandle = targetUser.username.removePrefix("@")
        if (!targetUser.teamId.isNullOrBlank()) {
            return Result.failure(IllegalStateException("@$targetHandle is already part of a team."))
        }
        val existingPending = _teamJoinRequestsState.value.firstOrNull {
            it.teamId == team.id &&
                it.playerUserId == targetPlayerUserId &&
                it.status == JoinRequestStatus.PENDING.name
        }
        if (existingPending != null) {
            return Result.failure(IllegalStateException("A join request is already pending for @$targetHandle."))
        }

        val captainHandle = "@${captain.username.removePrefix("@").ifBlank { "captain" }}".take(40)
        val playerHandle = "@$targetHandle".take(40)
        val cleanMessage = message.trim().ifBlank { "Join ${team.name}!" }.take(240)

        val request = TeamJoinRequestEntity(
            id = "tjr_${UUID.randomUUID().toString().take(8)}",
            teamId = team.id,
            teamName = team.name.take(80),
            teamLocation = team.location.take(100),
            teamCategory = team.category,
            captainId = captain.id,
            captainUsername = captainHandle,
            playerUserId = targetPlayerUserId,
            playerUsername = playerHandle,
            status = JoinRequestStatus.PENDING.name,
            message = cleanMessage
        )
        val notification = NotificationEntity(
            id = "n_${UUID.randomUUID().toString().take(8)}",
            recipientUserId = targetPlayerUserId,
            type = NotificationType.TEAM_INVITE.name,
            title = "Team Request from ${team.name}".take(120),
            body = "$captainHandle invited you to join ${team.name} (${team.location}).".take(300),
            targetChannelId = request.id
        )

        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.upsertTeamJoinRequest(request, session.accessToken)
                supabaseClient.upsertNotification(notification, session.accessToken)
                upsertJoinRequestInMemory(request)
                upsertNotificationInMemory(notification)
                request
            }
        }
    }

    suspend fun respondToTeamJoinRequest(
        requestId: String,
        playerUser: UserEntity,
        accept: Boolean
    ): Result<TeamJoinRequestEntity> {
        val request = _teamJoinRequestsState.value.firstOrNull { it.id == requestId }
            ?: return Result.failure(IllegalStateException("Join request not found."))
        if (request.playerUserId != playerUser.id) {
            return Result.failure(IllegalStateException("This request belongs to another player."))
        }
        if (request.status != JoinRequestStatus.PENDING.name) {
            return Result.failure(IllegalStateException("This request has already been handled."))
        }

        val storedUser = _usersState.value.firstOrNull { it.id == playerUser.id } ?: playerUser
        val playerHandle = "@${storedUser.username.removePrefix("@").ifBlank { "player" }}".take(40)

        return runCatching {
            withSupabaseToken { session ->
                if (accept) {
                    if (!storedUser.teamId.isNullOrBlank()) {
                        throw IllegalStateException("You are already in a team.")
                    }
                    val team = _teamsState.value.firstOrNull { it.id == request.teamId }
                        ?: throw IllegalStateException("This team no longer exists.")

                    val teamPlayers = _playersState.value.filter { it.teamId == team.id }
                    val usedJerseys = teamPlayers.map { it.jerseyNumber }.toSet()
                    var nextJersey = (teamPlayers.maxOfOrNull { it.jerseyNumber } ?: 10) + 1
                    while (nextJersey in usedJerseys && nextJersey < 999) {
                        nextJersey++
                    }

                    val newPlayer = PlayerEntity(
                        id = "p_${UUID.randomUUID().toString().take(8)}",
                        teamId = team.id,
                        userId = storedUser.id,
                        name = storedUser.name.ifBlank { playerHandle },
                        jerseyNumber = nextJersey.coerceIn(1, 999),
                        role = storedUser.playerRole,
                        battingStyle = storedUser.battingStyle,
                        bowlingStyle = storedUser.bowlingStyle,
                        photoUri = storedUser.avatarUri
                    )
                    // Insert player first while join request is PENDING/ACCEPTED per RLS policy
                    supabaseClient.upsertPlayer(newPlayer, session.accessToken)

                    val updatedUser = storedUser.copy(teamId = team.id, playerId = newPlayer.id)
                    supabaseClient.upsertUser(updatedUser, session.accessToken)

                    val updatedReq = request.copy(
                        status = JoinRequestStatus.ACCEPTED.name,
                        updatedAt = System.currentTimeMillis()
                    )
                    supabaseClient.upsertTeamJoinRequest(updatedReq, session.accessToken)

                    val notif = NotificationEntity(
                        id = "n_${UUID.randomUUID().toString().take(8)}",
                        recipientUserId = request.captainId,
                        type = NotificationType.ACCEPTED.name,
                        title = "Player Joined ${team.name}".take(120),
                        body = "$playerHandle accepted your request and joined ${team.name}.".take(300)
                    )
                    supabaseClient.upsertNotification(notif, session.accessToken)

                    upsertPlayerInMemory(newPlayer)
                    upsertUserInMemory(updatedUser)
                    upsertJoinRequestInMemory(updatedReq)
                    upsertNotificationInMemory(notif)
                    updatedReq
                } else {
                    val updatedReq = request.copy(
                        status = JoinRequestStatus.DECLINED.name,
                        updatedAt = System.currentTimeMillis()
                    )
                    val notif = NotificationEntity(
                        id = "n_${UUID.randomUUID().toString().take(8)}",
                        recipientUserId = request.captainId,
                        type = NotificationType.REJECTED.name,
                        title = "Team Request Declined".take(120),
                        body = "$playerHandle declined the invitation to join ${request.teamName}.".take(300)
                    )
                    supabaseClient.upsertTeamJoinRequest(updatedReq, session.accessToken)
                    supabaseClient.upsertNotification(notif, session.accessToken)

                    upsertJoinRequestInMemory(updatedReq)
                    upsertNotificationInMemory(notif)
                    updatedReq
                }
            }
        }
    }

    suspend fun cancelTeamJoinRequest(requestId: String, captainUser: UserEntity): Result<Unit> {
        val req = _teamJoinRequestsState.value.firstOrNull { it.id == requestId }
            ?: return Result.failure(IllegalStateException("Request not found."))
        if (req.captainId != captainUser.id && captainUser.role != UserRole.ADMIN.name) {
            return Result.failure(IllegalStateException("Only the requesting captain can cancel this invite."))
        }
        if (req.status != JoinRequestStatus.PENDING.name) return Result.success(Unit)

        val updated = req.copy(status = JoinRequestStatus.CANCELLED.name, updatedAt = System.currentTimeMillis())
        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.upsertTeamJoinRequest(updated, session.accessToken)
                upsertJoinRequestInMemory(updated)
            }
        }
    }

    // --- Matchmaking, Invitations & Scheduling ---

    suspend fun sendMatchInvitation(
        challengerTeam: TeamEntity,
        opponentTeam: TeamEntity,
        proposerUser: UserEntity,
        format: MatchFormat,
        oversPerSide: Int,
        scheduledAtMillis: Long,
        venue: String,
        note: String
    ): Result<MatchEntity> {
        if (challengerTeam.id == opponentTeam.id) {
            return Result.failure(IllegalArgumentException("You cannot challenge your own team."))
        }
        val cleanVenue = venue.trim()
        if (cleanVenue.isBlank() || cleanVenue.length > 120) {
            return Result.failure(IllegalArgumentException("Venue must be 1–120 characters."))
        }
        val overs = oversPerSide.coerceIn(2, 50)
        val cleanNote = note.trim().take(300)
        val captainUids = listOf(challengerTeam.captainId, opponentTeam.captainId).distinct()

        val match = MatchEntity(
            id = "match_${UUID.randomUUID().toString().take(8)}",
            homeTeamId = challengerTeam.id,
            awayTeamId = opponentTeam.id,
            homeTeamName = challengerTeam.name.take(80),
            awayTeamName = opponentTeam.name.take(80),
            proposerCaptainId = proposerUser.id,
            status = MatchStatus.PENDING.name,
            format = format.name,
            oversPerSide = overs,
            scheduledAtMillis = scheduledAtMillis,
            venue = cleanVenue,
            proposalNote = cleanNote,
            lastCounterByTeamName = challengerTeam.name.take(80),
            authorizedScorerIdsCsv = captainUids.joinToString(",")
        )

        val handle = "@${proposerUser.username.removePrefix("@").ifBlank { "captain" }}".take(40)
        val chatMsg = ChatMessageEntity(
            id = "msg_${UUID.randomUUID().toString().take(8)}",
            channelId = match.id,
            chatType = ChatType.MATCH.name,
            senderId = proposerUser.id,
            senderName = handle,
            senderRole = proposerUser.role,
            teamTag = challengerTeam.name.take(80),
            text = "Match Challenge Sent (${format.label} at $cleanVenue): ${cleanNote.ifBlank { "Let's play!" }}".take(1000)
        )
        val notif = NotificationEntity(
            id = "n_${UUID.randomUUID().toString().take(8)}",
            recipientUserId = opponentTeam.captainId,
            type = NotificationType.INVITE.name,
            title = "Match Challenge from ${challengerTeam.name}".take(120),
            body = "${format.label} proposed at $cleanVenue.".take(300),
            targetMatchId = match.id
        )

        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.upsertMatch(match, session.accessToken)
                supabaseClient.upsertChatMessage(chatMsg, session.accessToken)
                supabaseClient.upsertNotification(notif, session.accessToken)
                upsertMatchInMemory(match)
                upsertMessageInMemory(chatMsg)
                upsertNotificationInMemory(notif)
                match
            }
        }
    }

    suspend fun respondToInvitation(
        matchId: String,
        actor: UserEntity,
        actorTeamName: String,
        newStatus: MatchStatus,
        counterVenue: String? = null,
        counterOvers: Int? = null,
        counterDateMillis: Long? = null,
        note: String = ""
    ): Result<MatchEntity> {
        val match = _matchesState.value.firstOrNull { it.id == matchId }
            ?: return Result.failure(IllegalStateException("Match not found."))
        val resolvedVenue = counterVenue?.trim()?.takeIf { it.isNotBlank() }?.take(120) ?: match.venue
        val resolvedOvers = counterOvers?.coerceIn(2, 50) ?: match.oversPerSide
        val resolvedDate = counterDateMillis ?: match.scheduledAtMillis
        val resolvedNote = note.trim().ifBlank { match.proposalNote }.take(300)
        val resolvedCounterTeam = actorTeamName.take(80)

        val updated = match.copy(
            status = newStatus.name,
            venue = resolvedVenue,
            oversPerSide = resolvedOvers,
            scheduledAtMillis = resolvedDate,
            proposalNote = resolvedNote,
            lastCounterByTeamName = resolvedCounterTeam,
            updatedAt = System.currentTimeMillis()
        )

        val chatNote = when (newStatus) {
            MatchStatus.ACCEPTED -> "Match confirmed! Looking forward to seeing ${match.homeTeamName} vs ${match.awayTeamName} at $resolvedVenue."
            MatchStatus.REJECTED -> "Declined match invitation. ${note.trim()}"
            MatchStatus.NEGOTIATING -> "Counter-proposal from $actorTeamName: $resolvedOvers overs at $resolvedVenue. ${note.trim()}"
            else -> note.trim()
        }
        val chatMsg = if (chatNote.isNotBlank()) {
            ChatMessageEntity(
                id = "msg_${UUID.randomUUID().toString().take(8)}",
                channelId = matchId,
                chatType = ChatType.MATCH.name,
                senderId = actor.id,
                senderName = "@${actor.username.removePrefix("@").ifBlank { "captain" }}".take(40),
                senderRole = actor.role,
                teamTag = resolvedCounterTeam,
                text = chatNote.take(1000)
            )
        } else null

        val notifType = when (newStatus) {
            MatchStatus.ACCEPTED -> NotificationType.ACCEPTED
            MatchStatus.REJECTED -> NotificationType.REJECTED
            else -> NotificationType.NEGOTIATED
        }
        val homeCap = _teamsState.value.firstOrNull { it.id == match.homeTeamId }?.captainId
        val awayCap = _teamsState.value.firstOrNull { it.id == match.awayTeamId }?.captainId
        val notifications = listOfNotNull(homeCap, awayCap)
            .distinct()
            .filter { it != actor.id }
            .map { recipientId ->
                NotificationEntity(
                    id = "n_${UUID.randomUUID().toString().take(8)}",
                    recipientUserId = recipientId,
                    type = notifType.name,
                    title = "${match.homeTeamName} vs ${match.awayTeamName}: ${newStatus.label}".take(120),
                    body = chatNote.ifBlank { newStatus.label }.take(300),
                    targetMatchId = matchId
                )
            }

        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.upsertMatch(updated, session.accessToken)
                if (chatMsg != null) {
                    supabaseClient.upsertChatMessage(chatMsg, session.accessToken)
                }
                notifications.forEach { supabaseClient.upsertNotification(it, session.accessToken) }

                upsertMatchInMemory(updated)
                if (chatMsg != null) upsertMessageInMemory(chatMsg)
                notifications.forEach { upsertNotificationInMemory(it) }
                updated
            }
        }
    }

    suspend fun rescheduleOrCancelMatch(
        matchId: String,
        actor: UserEntity,
        cancel: Boolean,
        newVenue: String,
        newTimeMillis: Long,
        reason: String
    ): Result<MatchEntity> {
        val match = _matchesState.value.firstOrNull { it.id == matchId }
            ?: return Result.failure(IllegalStateException("Match not found."))
        val resolvedStatus = if (cancel) MatchStatus.CANCELLED.name else MatchStatus.ACCEPTED.name
        val resolvedVenue = newVenue.trim().ifBlank { match.venue }.take(120)
        val resolvedNote = reason.trim().ifBlank { match.proposalNote }.take(300)

        val updated = match.copy(
            status = resolvedStatus,
            venue = resolvedVenue,
            scheduledAtMillis = newTimeMillis,
            proposalNote = resolvedNote,
            updatedAt = System.currentTimeMillis()
        )
        val actorHandle = "@${actor.username.removePrefix("@").ifBlank { "captain" }}".take(40)
        val msgText = if (cancel) {
            "Match cancelled by $actorHandle. ${reason.trim()}"
        } else {
            "Schedule updated by $actorHandle: Venue $resolvedVenue. ${reason.trim()}"
        }
        val chatMsg = ChatMessageEntity(
            id = "msg_${UUID.randomUUID().toString().take(8)}",
            channelId = matchId,
            chatType = ChatType.MATCH.name,
            senderId = actor.id,
            senderName = actorHandle,
            senderRole = actor.role,
            teamTag = "Match Official",
            text = msgText.take(1000)
        )
        val notif = NotificationEntity(
            id = "n_${UUID.randomUUID().toString().take(8)}",
            recipientUserId = "ALL",
            type = NotificationType.SCHEDULE_CHANGE.name,
            title = if (cancel) "Match Cancelled" else "Match Rescheduled",
            body = "${match.homeTeamName} vs ${match.awayTeamName}: $msgText".take(300),
            targetMatchId = matchId
        )

        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.upsertMatch(updated, session.accessToken)
                supabaseClient.upsertChatMessage(chatMsg, session.accessToken)
                supabaseClient.upsertNotification(notif, session.accessToken)

                upsertMatchInMemory(updated)
                upsertMessageInMemory(chatMsg)
                upsertNotificationInMemory(notif)
                updated
            }
        }
    }

    // --- Digital Toss & Live Scoring Engine ---

    suspend fun recordTossAndStartMatch(
        matchId: String,
        tossWinnerTeamId: String,
        tossDecision: TossDecision
    ): Result<MatchEntity> {
        val match = _matchesState.value.firstOrNull { it.id == matchId }
            ?: return Result.failure(IllegalStateException("Match not found."))

        val winnerName = if (tossWinnerTeamId == match.homeTeamId) match.homeTeamName else match.awayTeamName
        val otherTeamId = if (tossWinnerTeamId == match.homeTeamId) match.awayTeamId else match.homeTeamId
        val battingTeamId = if (tossDecision == TossDecision.BAT) tossWinnerTeamId else otherTeamId
        val bowlingTeamId = if (battingTeamId == match.homeTeamId) match.awayTeamId else match.homeTeamId

        val batters = _playersState.value.filter { it.teamId == battingTeamId }.sortedBy { it.jerseyNumber }
        val bowlers = _playersState.value.filter { it.teamId == bowlingTeamId }.sortedBy { it.jerseyNumber }
        val striker = batters.getOrNull(0)
        val nonStriker = batters.getOrNull(1)
        val bowler = bowlers.firstOrNull {
            it.role == PlayerRole.BOWLER.name || it.role == PlayerRole.ALL_ROUNDER.name
        } ?: bowlers.firstOrNull()

        val existingScorers = match.authorizedScorerIdsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val extraScorers = (batters + bowlers).filter { it.isAuthorizedScorer }.mapNotNull { it.userId }
        val combinedScorers = (existingScorers + extraScorers).distinct()

        val updated = match.copy(
            status = MatchStatus.LIVE.name,
            tossWinnerTeamId = tossWinnerTeamId,
            tossWinnerName = winnerName.take(80),
            tossDecision = tossDecision.name,
            currentInnings = 1,
            battingTeamId = battingTeamId,
            bowlingTeamId = bowlingTeamId,
            strikerPlayerId = striker?.id,
            nonStrikerPlayerId = nonStriker?.id,
            currentBowlerPlayerId = bowler?.id,
            authorizedScorerIdsCsv = combinedScorers.joinToString(","),
            updatedAt = System.currentTimeMillis()
        )
        val notif = NotificationEntity(
            id = "n_${UUID.randomUUID().toString().take(8)}",
            recipientUserId = "ALL",
            type = NotificationType.TOSS.name,
            title = "Toss: $winnerName chose ${tossDecision.label}".take(120),
            body = "${match.homeTeamName} vs ${match.awayTeamName} is now LIVE!".take(300),
            targetMatchId = matchId
        )

        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.upsertMatch(updated, session.accessToken)
                supabaseClient.upsertNotification(notif, session.accessToken)
                upsertMatchInMemory(updated)
                upsertNotificationInMemory(notif)
                updated
            }
        }
    }

    suspend fun updateActivePlayers(
        matchId: String,
        strikerId: String?,
        nonStrikerId: String?,
        bowlerId: String?
    ): Result<Unit> {
        val match = _matchesState.value.firstOrNull { it.id == matchId }
            ?: return Result.failure(IllegalStateException("Match not found."))
        val updated = match.copy(
            strikerPlayerId = strikerId ?: match.strikerPlayerId,
            nonStrikerPlayerId = nonStrikerId ?: match.nonStrikerPlayerId,
            currentBowlerPlayerId = bowlerId ?: match.currentBowlerPlayerId,
            updatedAt = System.currentTimeMillis()
        )
        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.upsertMatch(updated, session.accessToken)
                upsertMatchInMemory(updated)
            }
        }
    }

    suspend fun recordBall(
        matchId: String,
        runsScored: Int,
        extraType: ExtraType,
        wicketType: WicketType,
        dismissedStriker: Boolean = true
    ): Result<MatchEntity> {
        val match = _matchesState.value.firstOrNull { it.id == matchId }
            ?: return Result.failure(IllegalStateException("Match not found."))
        if (match.status != MatchStatus.LIVE.name) {
            return Result.failure(IllegalStateException("Match is not live."))
        }

        val battingTeamId = match.battingTeamId ?: match.homeTeamId
        val bowlingTeamId = match.bowlingTeamId ?: match.awayTeamId
        val batters = _playersState.value.filter { it.teamId == battingTeamId }.sortedBy { it.jerseyNumber }
        val bowlers = _playersState.value.filter { it.teamId == bowlingTeamId }.sortedBy { it.jerseyNumber }

        val striker = batters.firstOrNull { it.id == match.strikerPlayerId } ?: batters.firstOrNull()
        val nonStriker = batters.firstOrNull { it.id == match.nonStrikerPlayerId && it.id != striker?.id }
            ?: batters.firstOrNull { it.id != striker?.id }
        val bowler = bowlers.firstOrNull { it.id == match.currentBowlerPlayerId } ?: bowlers.firstOrNull()

        if (striker == null || bowler == null) {
            return Result.failure(IllegalStateException("Assign at least 1 batsman and 1 bowler before scoring."))
        }

        val isHomeBatting = battingTeamId == match.homeTeamId
        val currentRuns = if (isHomeBatting) match.homeRuns else match.awayRuns
        val currentWickets = if (isHomeBatting) match.homeWickets else match.awayWickets
        val currentBalls = if (isHomeBatting) match.homeLegalBalls else match.awayLegalBalls

        val isLegalBall = extraType != ExtraType.WIDE && extraType != ExtraType.NO_BALL
        val penaltyExtra = if (extraType == ExtraType.WIDE || extraType == ExtraType.NO_BALL) 1 else 0
        val totalDeliveryRuns = runsScored + penaltyExtra
        val isWicket = wicketType != WicketType.NONE
        val isFour = runsScored == 4 && (extraType == ExtraType.NONE || extraType == ExtraType.NO_BALL)
        val isSix = runsScored == 6 && (extraType == ExtraType.NONE || extraType == ExtraType.NO_BALL)

        val overNumber = currentBalls / 6
        val ballInOver = (currentBalls % 6) + 1
        val newLegalBalls = currentBalls + if (isLegalBall) 1 else 0
        val newRuns = currentRuns + totalDeliveryRuns
        val newWickets = (currentWickets + if (isWicket) 1 else 0).coerceAtMost(10)

        val dismissedPlayer = if (isWicket) {
            if (dismissedStriker || nonStriker == null) striker else nonStriker
        } else null

        val opponentName = if (isHomeBatting) match.awayTeamName else match.homeTeamName
        val statsBefore = _matchStatsState.value.filter { it.matchId == matchId }
        val statsMap = statsBefore.associateBy { it.playerId }

        val statsToPersist = mutableListOf<PlayerMatchStatEntity>()

        val existingBatStat = statsMap[striker.id] ?: PlayerMatchStatEntity(
            id = "ms_${matchId}_${striker.id}",
            matchId = matchId,
            playerId = striker.id,
            teamId = battingTeamId,
            playerName = striker.name,
            inningsNumber = match.currentInnings,
            matchDateMillis = match.scheduledAtMillis,
            opponentName = opponentName
        )
        val batsmanRunsToAdd = if (extraType == ExtraType.NONE || extraType == ExtraType.NO_BALL) runsScored else 0
        val batsmanBallsToAdd = if (extraType != ExtraType.WIDE) 1 else 0
        val updatedBatStat = existingBatStat.copy(
            runs = existingBatStat.runs + batsmanRunsToAdd,
            ballsFaced = existingBatStat.ballsFaced + batsmanBallsToAdd,
            fours = existingBatStat.fours + if (isFour) 1 else 0,
            sixes = existingBatStat.sixes + if (isSix) 1 else 0,
            isOut = existingBatStat.isOut || (isWicket && dismissedPlayer?.id == striker.id),
            dismissalText = if (isWicket && dismissedPlayer?.id == striker.id) {
                "${wicketType.label} b ${bowler.name}"
            } else existingBatStat.dismissalText
        )
        statsToPersist.add(updatedBatStat)

        var extraOutId: String? = null
        if (isWicket && dismissedPlayer != null && dismissedPlayer.id != striker.id) {
            val baseNsStat = statsMap[dismissedPlayer.id] ?: PlayerMatchStatEntity(
                id = "ms_${matchId}_${dismissedPlayer.id}",
                matchId = matchId,
                playerId = dismissedPlayer.id,
                teamId = battingTeamId,
                playerName = dismissedPlayer.name,
                inningsNumber = match.currentInnings,
                matchDateMillis = match.scheduledAtMillis,
                opponentName = opponentName
            )
            statsToPersist.add(baseNsStat.copy(isOut = true, dismissalText = "${wicketType.label} b ${bowler.name}"))
            extraOutId = dismissedPlayer.id
        }

        val baseBowlStat = statsMap[bowler.id] ?: PlayerMatchStatEntity(
            id = "ms_${matchId}_${bowler.id}",
            matchId = matchId,
            playerId = bowler.id,
            teamId = bowlingTeamId,
            playerName = bowler.name,
            inningsNumber = match.currentInnings,
            matchDateMillis = match.scheduledAtMillis,
            opponentName = if (isHomeBatting) match.homeTeamName else match.awayTeamName
        )
        val bowlerRunsToAdd = if (extraType == ExtraType.BYE || extraType == ExtraType.LEG_BYE) 0 else totalDeliveryRuns
        val bowlerWicketToAdd = if (isWicket && wicketType != WicketType.RUN_OUT) 1 else 0
        statsToPersist.add(
            baseBowlStat.copy(
                oversBalls = baseBowlStat.oversBalls + if (isLegalBall) 1 else 0,
                runsConceded = baseBowlStat.runsConceded + bowlerRunsToAdd,
                wickets = baseBowlStat.wickets + bowlerWicketToAdd
            )
        )

        val commentary = buildString {
            append("$overNumber.$ballInOver: ")
            append("${bowler.name} to ${striker.name}, ")
            when {
                isWicket -> append("OUT! ${wicketType.label} — ${dismissedPlayer?.name ?: striker.name} departs!")
                isSix -> append("SIX! Launched high and handsome over the boundary!")
                isFour -> append("FOUR! Cracked cleanly to the ropes!")
                extraType != ExtraType.NONE -> append("${extraType.label} (+$totalDeliveryRuns runs)")
                runsScored == 0 -> append("dot ball, tight line.")
                else -> append("$runsScored ${if (runsScored == 1) "run" else "runs"}.")
            }
        }.take(300)

        val ballEvent = BallEventEntity(
            id = "be_${UUID.randomUUID().toString().take(8)}",
            matchId = matchId,
            inningsNumber = match.currentInnings,
            overNumber = overNumber,
            ballInOver = ballInOver.coerceIn(1, 6),
            battingTeamId = battingTeamId,
            bowlingTeamId = bowlingTeamId,
            strikerId = striker.id,
            strikerName = striker.name.take(80),
            nonStrikerId = nonStriker?.id ?: "",
            bowlerId = bowler.id,
            bowlerName = bowler.name.take(80),
            runsScored = runsScored.coerceIn(0, 12),
            extraRuns = penaltyExtra.coerceIn(0, 12),
            extraType = extraType.name,
            isFour = isFour,
            isSix = isSix,
            isWicket = isWicket,
            wicketType = wicketType.name,
            dismissedPlayerId = dismissedPlayer?.id,
            dismissedPlayerName = dismissedPlayer?.name?.take(80),
            commentary = commentary
        )

        val outIds = buildSet {
            statsBefore.filter { it.isOut }.forEach { add(it.playerId) }
            if (updatedBatStat.isOut) add(updatedBatStat.playerId)
            if (extraOutId != null) add(extraOutId)
        }
        var nextStrikerId: String? = striker.id
        var nextNonStrikerId: String? = nonStriker?.id

        if (isWicket && dismissedPlayer != null) {
            val replacement = batters.firstOrNull {
                it.id !in outIds && it.id != striker.id && it.id != nonStriker?.id
            }
            if (dismissedPlayer.id == striker.id) {
                nextStrikerId = replacement?.id
            } else {
                nextNonStrikerId = replacement?.id
            }
        }
        if (runsScored % 2 == 1 && nextStrikerId != null && nextNonStrikerId != null) {
            val tmp = nextStrikerId
            nextStrikerId = nextNonStrikerId
            nextNonStrikerId = tmp
        }
        if (isLegalBall && newLegalBalls % 6 == 0 && nextStrikerId != null && nextNonStrikerId != null) {
            val tmp = nextStrikerId
            nextStrikerId = nextNonStrikerId
            nextNonStrikerId = tmp
        }

        var updatedMatch = if (isHomeBatting) {
            match.copy(
                homeRuns = newRuns,
                homeWickets = newWickets,
                homeLegalBalls = newLegalBalls,
                strikerPlayerId = nextStrikerId,
                nonStrikerPlayerId = nextNonStrikerId,
                updatedAt = System.currentTimeMillis()
            )
        } else {
            match.copy(
                awayRuns = newRuns,
                awayWickets = newWickets,
                awayLegalBalls = newLegalBalls,
                strikerPlayerId = nextStrikerId,
                nonStrikerPlayerId = nextNonStrikerId,
                updatedAt = System.currentTimeMillis()
            )
        }

        return runCatching {
            withSupabaseToken { session ->
                statsToPersist.forEach { st ->
                    supabaseClient.upsertPlayerMatchStat(st, session.accessToken)
                    upsertMatchStatInMemory(st)
                }
                supabaseClient.upsertBallEvent(ballEvent, session.accessToken)
                upsertBallEventInMemory(ballEvent)

                val maxWickets = (batters.size - 1).coerceIn(1, 10)
                val maxBalls = match.oversPerSide * 6
                val inningsEnded = newWickets >= maxWickets || newLegalBalls >= maxBalls

                if (match.currentInnings == 1 && inningsEnded) {
                    updatedMatch = performInningsSwitch(updatedMatch, session.accessToken)
                } else if (match.currentInnings == 2) {
                    val firstInningsRuns = if (isHomeBatting) updatedMatch.awayRuns else updatedMatch.homeRuns
                    val target = firstInningsRuns + 1
                    if (newRuns >= target || inningsEnded) {
                        updatedMatch = finalizeMatchInternal(updatedMatch, session.accessToken)
                    }
                }

                supabaseClient.upsertMatch(updatedMatch, session.accessToken)
                upsertMatchInMemory(updatedMatch)
                updatedMatch
            }
        }
    }

    suspend fun undoLastBall(matchId: String): Result<MatchEntity> {
        val match = _matchesState.value.firstOrNull { it.id == matchId }
            ?: return Result.failure(IllegalStateException("Match not found."))
        val latest = _ballEventsState.value
            .filter { it.matchId == matchId }
            .maxByOrNull { it.createdAt }
            ?: return Result.failure(IllegalStateException("No ball events to undo."))

        val isHomeBatting = latest.battingTeamId == match.homeTeamId
        val isLegalBall = latest.extraType != ExtraType.WIDE.name && latest.extraType != ExtraType.NO_BALL.name
        val totalDeliveryRuns = latest.runsScored + latest.extraRuns

        val updatedMatch = if (isHomeBatting) {
            match.copy(
                homeRuns = (match.homeRuns - totalDeliveryRuns).coerceAtLeast(0),
                homeWickets = (match.homeWickets - if (latest.isWicket) 1 else 0).coerceAtLeast(0),
                homeLegalBalls = (match.homeLegalBalls - if (isLegalBall) 1 else 0).coerceAtLeast(0),
                strikerPlayerId = latest.strikerId,
                nonStrikerPlayerId = latest.nonStrikerId.ifBlank { match.nonStrikerPlayerId },
                currentBowlerPlayerId = latest.bowlerId,
                updatedAt = System.currentTimeMillis()
            )
        } else {
            match.copy(
                awayRuns = (match.awayRuns - totalDeliveryRuns).coerceAtLeast(0),
                awayWickets = (match.awayWickets - if (latest.isWicket) 1 else 0).coerceAtLeast(0),
                awayLegalBalls = (match.awayLegalBalls - if (isLegalBall) 1 else 0).coerceAtLeast(0),
                strikerPlayerId = latest.strikerId,
                nonStrikerPlayerId = latest.nonStrikerId.ifBlank { match.nonStrikerPlayerId },
                currentBowlerPlayerId = latest.bowlerId,
                updatedAt = System.currentTimeMillis()
            )
        }

        val stats = _matchStatsState.value.filter { it.matchId == matchId }.associateBy { it.playerId }
        val updatedBat = stats[latest.strikerId]?.let { batStat ->
            val runsSub = if (latest.extraType == ExtraType.NONE.name || latest.extraType == ExtraType.NO_BALL.name) latest.runsScored else 0
            val ballsSub = if (latest.extraType != ExtraType.WIDE.name) 1 else 0
            batStat.copy(
                runs = (batStat.runs - runsSub).coerceAtLeast(0),
                ballsFaced = (batStat.ballsFaced - ballsSub).coerceAtLeast(0),
                fours = (batStat.fours - if (latest.isFour) 1 else 0).coerceAtLeast(0),
                sixes = (batStat.sixes - if (latest.isSix) 1 else 0).coerceAtLeast(0),
                isOut = if (latest.dismissedPlayerId == latest.strikerId) false else batStat.isOut,
                dismissalText = if (latest.dismissedPlayerId == latest.strikerId) "not out" else batStat.dismissalText
            )
        }

        val updatedBowl = stats[latest.bowlerId]?.let { bowlStat ->
            val bowlRunsSub = if (latest.extraType == ExtraType.BYE.name || latest.extraType == ExtraType.LEG_BYE.name) 0 else totalDeliveryRuns
            val bowlWktSub = if (latest.isWicket && latest.wicketType != WicketType.RUN_OUT.name) 1 else 0
            bowlStat.copy(
                oversBalls = (bowlStat.oversBalls - if (isLegalBall) 1 else 0).coerceAtLeast(0),
                runsConceded = (bowlStat.runsConceded - bowlRunsSub).coerceAtLeast(0),
                wickets = (bowlStat.wickets - bowlWktSub).coerceAtLeast(0)
            )
        }

        return runCatching {
            withSupabaseToken { session ->
                updatedBat?.let {
                    supabaseClient.upsertPlayerMatchStat(it, session.accessToken)
                    upsertMatchStatInMemory(it)
                }
                updatedBowl?.let {
                    supabaseClient.upsertPlayerMatchStat(it, session.accessToken)
                    upsertMatchStatInMemory(it)
                }
                supabaseClient.deleteWhere(
                    table = "ball_events",
                    filterQuery = SupabaseClient.buildEqFilter("id", latest.id),
                    accessToken = session.accessToken
                )
                supabaseClient.upsertMatch(updatedMatch, session.accessToken)

                _ballEventsState.update { list -> list.filterNot { it.id == latest.id } }
                upsertMatchInMemory(updatedMatch)
                updatedMatch
            }
        }
    }

    suspend fun switchInningsManually(matchId: String): Result<MatchEntity> {
        val match = _matchesState.value.firstOrNull { it.id == matchId }
            ?: return Result.failure(IllegalStateException("Match not found."))
        if (match.currentInnings != 1) {
            return Result.failure(IllegalStateException("Already in 2nd innings."))
        }
        return runCatching {
            withSupabaseToken { session ->
                val switched = performInningsSwitch(match, session.accessToken)
                supabaseClient.upsertMatch(switched, session.accessToken)
                upsertMatchInMemory(switched)
                switched
            }
        }
    }

    suspend fun finishMatchManually(matchId: String): Result<MatchEntity> {
        val match = _matchesState.value.firstOrNull { it.id == matchId }
            ?: return Result.failure(IllegalStateException("Match not found."))
        return runCatching {
            withSupabaseToken { session ->
                val finalized = finalizeMatchInternal(match, session.accessToken)
                supabaseClient.upsertMatch(finalized, session.accessToken)
                upsertMatchInMemory(finalized)
                finalized
            }
        }
    }

    private suspend fun performInningsSwitch(match: MatchEntity, accessToken: String): MatchEntity {
        val nextBatTeamId = match.bowlingTeamId ?: match.awayTeamId
        val nextBowlTeamId = match.battingTeamId ?: match.homeTeamId
        val batters = _playersState.value.filter { it.teamId == nextBatTeamId }.sortedBy { it.jerseyNumber }
        val bowlers = _playersState.value.filter { it.teamId == nextBowlTeamId }.sortedBy { it.jerseyNumber }
        val nextBowler = bowlers.firstOrNull {
            it.role == PlayerRole.BOWLER.name || it.role == PlayerRole.ALL_ROUNDER.name
        } ?: bowlers.firstOrNull()

        val notif = NotificationEntity(
            id = "n_${UUID.randomUUID().toString().take(8)}",
            recipientUserId = "ALL",
            type = NotificationType.LIVE_UPDATE.name,
            title = "Innings Break — ${match.homeTeamName} vs ${match.awayTeamName}".take(120),
            body = "2nd Innings underway! Target set.".take(300),
            targetMatchId = match.id
        )
        supabaseClient.upsertNotification(notif, accessToken)
        upsertNotificationInMemory(notif)

        return match.copy(
            currentInnings = 2,
            battingTeamId = nextBatTeamId,
            bowlingTeamId = nextBowlTeamId,
            strikerPlayerId = batters.getOrNull(0)?.id,
            nonStrikerPlayerId = batters.getOrNull(1)?.id,
            currentBowlerPlayerId = nextBowler?.id,
            updatedAt = System.currentTimeMillis()
        )
    }

    private suspend fun finalizeMatchInternal(match: MatchEntity, accessToken: String): MatchEntity {
        val homeTeam = _teamsState.value.firstOrNull { it.id == match.homeTeamId }
        val awayTeam = _teamsState.value.firstOrNull { it.id == match.awayTeamId }

        val secondBatIsHome = match.battingTeamId == match.homeTeamId
        val winnerTeamId: String?
        val summary: String

        when {
            match.homeRuns > match.awayRuns -> {
                winnerTeamId = match.homeTeamId
                summary = if (secondBatIsHome) {
                    val wktsLeft = (10 - match.homeWickets).coerceAtLeast(1)
                    "${match.homeTeamName} won by $wktsLeft wickets"
                } else {
                    "${match.homeTeamName} won by ${match.homeRuns - match.awayRuns} runs"
                }
            }
            match.awayRuns > match.homeRuns -> {
                winnerTeamId = match.awayTeamId
                summary = if (!secondBatIsHome) {
                    val wktsLeft = (10 - match.awayWickets).coerceAtLeast(1)
                    "${match.awayTeamName} won by $wktsLeft wickets"
                } else {
                    "${match.awayTeamName} won by ${match.awayRuns - match.homeRuns} runs"
                }
            }
            else -> {
                winnerTeamId = null
                summary = "Match Tied!"
            }
        }

        if (homeTeam != null && awayTeam != null) {
            val (updatedHome, updatedAway) = when (winnerTeamId) {
                homeTeam.id -> homeTeam.copy(wins = homeTeam.wins + 1) to awayTeam.copy(losses = awayTeam.losses + 1)
                awayTeam.id -> homeTeam.copy(losses = homeTeam.losses + 1) to awayTeam.copy(wins = awayTeam.wins + 1)
                else -> homeTeam.copy(draws = homeTeam.draws + 1) to awayTeam.copy(draws = awayTeam.draws + 1)
            }
            supabaseClient.upsertTeam(updatedHome, accessToken)
            supabaseClient.upsertTeam(updatedAway, accessToken)
            upsertTeamInMemory(updatedHome)
            upsertTeamInMemory(updatedAway)
        }

        val stats = _matchStatsState.value.filter { it.matchId == match.id }
        for (st in stats) {
            val player = _playersState.value.firstOrNull { it.id == st.playerId } ?: continue
            val batted = st.ballsFaced > 0 || st.runs > 0 || st.isOut
            val isBest = st.wickets > player.bestBowlingWickets ||
                (st.wickets == player.bestBowlingWickets && st.runsConceded < player.bestBowlingRuns)
            val bestWkt = if (isBest) st.wickets else player.bestBowlingWickets
            val bestRuns = if (isBest) st.runsConceded else player.bestBowlingRuns

            val updatedPlayer = player.copy(
                matchesPlayed = player.matchesPlayed + 1,
                totalRuns = player.totalRuns + st.runs,
                ballsFaced = player.ballsFaced + st.ballsFaced,
                fours = player.fours + st.fours,
                sixes = player.sixes + st.sixes,
                inningsBatted = player.inningsBatted + if (batted) 1 else 0,
                notOuts = player.notOuts + if (batted && !st.isOut) 1 else 0,
                highScore = maxOf(player.highScore, st.runs),
                wickets = player.wickets + st.wickets,
                oversBowledBalls = player.oversBowledBalls + st.oversBalls,
                runsConceded = player.runsConceded + st.runsConceded,
                bestBowlingWickets = bestWkt,
                bestBowlingRuns = bestRuns
            )
            supabaseClient.upsertPlayer(updatedPlayer, accessToken)
            upsertPlayerInMemory(updatedPlayer)
        }

        val notif = NotificationEntity(
            id = "n_${UUID.randomUUID().toString().take(8)}",
            recipientUserId = "ALL",
            type = NotificationType.LIVE_UPDATE.name,
            title = "Match Result: $summary".take(120),
            body = "${match.homeTeamName} (${match.homeRuns}/${match.homeWickets}) vs ${match.awayTeamName} (${match.awayRuns}/${match.awayWickets})".take(300),
            targetMatchId = match.id
        )
        supabaseClient.upsertNotification(notif, accessToken)
        upsertNotificationInMemory(notif)

        return match.copy(
            status = MatchStatus.COMPLETED.name,
            winnerTeamId = winnerTeamId,
            resultSummary = summary.take(200),
            updatedAt = System.currentTimeMillis()
        )
    }

    // --- Chats, Announcements & Moderation ---

    suspend fun sendMessage(
        channelId: String,
        chatType: ChatType,
        sender: UserEntity,
        teamTag: String,
        text: String,
        imageUri: String? = null,
        isAnnouncement: Boolean = false
    ): Result<Unit> {
        val cleanText = text.trim()
        if (cleanText.isBlank() && imageUri.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Message cannot be empty."))
        }
        val senderHandle = "@${sender.username.removePrefix("@").ifBlank { "player" }}".take(40)
        val resolvedText = cleanText.ifBlank { "Shared a photo" }.take(1000)

        return runCatching {
            withSupabaseToken { session ->
                val uploadedImg = supabaseClient.uploadMediaIfLocal(
                    context = appContext,
                    uriString = imageUri?.takeIf { it.isNotBlank() },
                    folder = "chat/$channelId",
                    accessToken = session.accessToken
                )?.take(500)

                val msg = ChatMessageEntity(
                    id = "msg_${UUID.randomUUID().toString().take(8)}",
                    channelId = channelId,
                    chatType = chatType.name,
                    senderId = sender.id,
                    senderName = senderHandle,
                    senderRole = sender.role,
                    teamTag = teamTag.take(80),
                    text = resolvedText,
                    imageUri = uploadedImg,
                    isAnnouncement = isAnnouncement
                )
                supabaseClient.upsertChatMessage(msg, session.accessToken)
                upsertMessageInMemory(msg)

                if (isAnnouncement) {
                    val notif = NotificationEntity(
                        id = "n_${UUID.randomUUID().toString().take(8)}",
                        recipientUserId = "ALL",
                        type = NotificationType.MESSAGE.name,
                        title = "Captain Announcement — $teamTag".take(120),
                        body = resolvedText.take(300),
                        targetChannelId = channelId
                    )
                    supabaseClient.upsertNotification(notif, session.accessToken)
                    upsertNotificationInMemory(notif)
                }
            }
        }
    }

    suspend fun deleteMessage(messageId: String): Result<Unit> {
        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.patchWhere(
                    table = "chat_messages",
                    filterQuery = SupabaseClient.buildEqFilter("id", messageId),
                    fields = mapOf("is_deleted" to true),
                    accessToken = session.accessToken
                )
                _messagesState.update { list ->
                    list.map { m -> if (m.id == messageId) m.copy(isDeleted = true) else m }
                }
            }
        }
    }

    suspend fun reportMessage(
        reporter: UserEntity,
        message: ChatMessageEntity,
        reason: String
    ): Result<Unit> {
        val report = ContentReportEntity(
            id = "rep_${UUID.randomUUID().toString().take(8)}",
            reporterUserId = reporter.id,
            reporterName = "@${reporter.username.removePrefix("@").ifBlank { "player" }}".take(40),
            targetMessageId = message.id,
            targetChannelId = message.channelId,
            targetText = message.text.take(1000),
            reportedUserId = message.senderId,
            reportedUserName = message.senderName.take(40),
            reason = reason.trim().ifBlank { "Inappropriate content" }.take(240),
            status = ReportStatus.OPEN.name
        )
        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.upsertContentReport(report, session.accessToken)
                upsertReportInMemory(report)
            }
        }
    }

    // --- Notifications ---

    suspend fun markNotificationRead(id: String): Result<Unit> {
        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.patchWhere(
                    table = "notifications",
                    filterQuery = SupabaseClient.buildEqFilter("id", id),
                    fields = mapOf("is_read" to true),
                    accessToken = session.accessToken
                )
                _notificationsState.update { list ->
                    list.map { n -> if (n.id == id) n.copy(isRead = true) else n }
                }
            }
        }
    }

    suspend fun markAllNotificationsRead(userId: String): Result<Unit> {
        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.patchWhere(
                    table = "notifications",
                    filterQuery = "or=(recipient_user_id.eq.${SupabaseClient.encodeQuery(userId)},recipient_user_id.eq.ALL)",
                    fields = mapOf("is_read" to true),
                    accessToken = session.accessToken
                )
                _notificationsState.update { list ->
                    list.map { n ->
                        if (n.recipientUserId == userId || n.recipientUserId == "ALL") n.copy(isRead = true) else n
                    }
                }
            }
        }
    }

    // --- Admin & Team Deletion Management ---

    suspend fun updateUserRole(userId: String, newRole: UserRole): Result<Unit> {
        val user = _usersState.value.firstOrNull { it.id == userId }
            ?: return Result.failure(IllegalStateException("User not found."))
        val updated = user.copy(role = newRole.name)
        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.upsertUser(updated, session.accessToken)
                upsertUserInMemory(updated)
            }
        }
    }

    suspend fun toggleUserSuspension(userId: String): Result<Unit> {
        val user = _usersState.value.firstOrNull { it.id == userId }
            ?: return Result.failure(IllegalStateException("User not found."))
        val updated = user.copy(isSuspended = !user.isSuspended)
        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.upsertUser(updated, session.accessToken)
                upsertUserInMemory(updated)
            }
        }
    }

    suspend fun toggleTeamVerification(teamId: String): Result<Unit> {
        val team = _teamsState.value.firstOrNull { it.id == teamId }
            ?: return Result.failure(IllegalStateException("Team not found."))
        val updated = team.copy(isVerified = !team.isVerified)
        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.upsertTeam(updated, session.accessToken)
                upsertTeamInMemory(updated)
            }
        }
    }

    suspend fun toggleTeamSuspension(teamId: String): Result<Unit> {
        val team = _teamsState.value.firstOrNull { it.id == teamId }
            ?: return Result.failure(IllegalStateException("Team not found."))
        val updated = team.copy(isSuspended = !team.isSuspended)
        return runCatching {
            withSupabaseToken { session ->
                supabaseClient.upsertTeam(updated, session.accessToken)
                upsertTeamInMemory(updated)
            }
        }
    }

    suspend fun deleteTeam(teamId: String): Result<Unit> {
        val nonCompletedMatchIds = _matchesState.value
            .filter { (it.homeTeamId == teamId || it.awayTeamId == teamId) && it.status != MatchStatus.COMPLETED.name }
            .map { it.id }

        return runCatching {
            withSupabaseToken { session ->
                if (nonCompletedMatchIds.isNotEmpty()) {
                    val matchFilter = SupabaseClient.buildInFilter("match_id", nonCompletedMatchIds)
                    val chFilter = SupabaseClient.buildInFilter("channel_id", nonCompletedMatchIds)
                    val idFilter = SupabaseClient.buildInFilter("id", nonCompletedMatchIds)
                    supabaseClient.deleteWhere("ball_events", matchFilter, session.accessToken)
                    supabaseClient.deleteWhere("player_match_stats", matchFilter, session.accessToken)
                    supabaseClient.deleteWhere("chat_messages", chFilter, session.accessToken)
                    supabaseClient.deleteWhere("matches", idFilter, session.accessToken)
                }
                supabaseClient.deleteWhere("chat_messages", SupabaseClient.buildEqFilter("channel_id", teamId), session.accessToken)
                supabaseClient.deleteWhere("team_join_requests", SupabaseClient.buildEqFilter("team_id", teamId), session.accessToken)
                supabaseClient.patchWhere(
                    table = "users",
                    filterQuery = SupabaseClient.buildEqFilter("team_id", teamId),
                    fields = mapOf("team_id" to null, "player_id" to null),
                    accessToken = session.accessToken
                )
                supabaseClient.deleteWhere("players", SupabaseClient.buildEqFilter("team_id", teamId), session.accessToken)
                supabaseClient.deleteWhere("teams", SupabaseClient.buildEqFilter("id", teamId), session.accessToken)

                if (nonCompletedMatchIds.isNotEmpty()) {
                    val idSet = nonCompletedMatchIds.toSet()
                    _ballEventsState.update { list -> list.filterNot { it.matchId in idSet } }
                    _matchStatsState.update { list -> list.filterNot { it.matchId in idSet } }
                    _messagesState.update { list -> list.filterNot { it.channelId in idSet } }
                    _matchesState.update { list -> list.filterNot { it.id in idSet } }
                }
                _messagesState.update { list -> list.filterNot { it.channelId == teamId } }
                _teamJoinRequestsState.update { list -> list.filterNot { it.teamId == teamId } }
                _usersState.update { list ->
                    list.map { u -> if (u.teamId == teamId) u.copy(teamId = null, playerId = null) else u }
                }
                _playersState.update { list -> list.filterNot { it.teamId == teamId } }
                _teamsState.update { list -> list.filterNot { it.id == teamId } }
            }
        }
    }

    suspend fun resolveReport(
        report: ContentReportEntity,
        deleteOffendingMessage: Boolean,
        suspendUser: Boolean,
        dismissOnly: Boolean
    ): Result<Unit> {
        val newStatus = if (dismissOnly) ReportStatus.DISMISSED.name else ReportStatus.RESOLVED.name
        return runCatching {
            withSupabaseToken { session ->
                if (deleteOffendingMessage) {
                    supabaseClient.patchWhere(
                        table = "chat_messages",
                        filterQuery = SupabaseClient.buildEqFilter("id", report.targetMessageId),
                        fields = mapOf("is_deleted" to true),
                        accessToken = session.accessToken
                    )
                    _messagesState.update { list ->
                        list.map { m -> if (m.id == report.targetMessageId) m.copy(isDeleted = true) else m }
                    }
                }
                if (suspendUser) {
                    _usersState.value.firstOrNull { it.id == report.reportedUserId }?.let { user ->
                        val updated = user.copy(isSuspended = true)
                        supabaseClient.upsertUser(updated, session.accessToken)
                        upsertUserInMemory(updated)
                    }
                }
                supabaseClient.patchWhere(
                    table = "content_reports",
                    filterQuery = SupabaseClient.buildEqFilter("id", report.id),
                    fields = mapOf("status" to newStatus),
                    accessToken = session.accessToken
                )
                _reportsState.update { list ->
                    list.map { r -> if (r.id == report.id) r.copy(status = newStatus) else r }
                }
            }
        }
    }

    companion object {
        internal const val INTERNAL_AUTH_DOMAIN = "cricketers.app"

        internal fun buildInternalAuthEmail(username: String): String {
            val cleanHandle = username.trim().removePrefix("@").lowercase()
            val alphaOnly = cleanHandle.replace(Regex("[^a-z0-9]"), "")
                .ifBlank { "player" }
                .take(24)
            val hashSuffix = Integer.toHexString(cleanHandle.hashCode())
            return "${alphaOnly}_${hashSuffix}@$INTERNAL_AUTH_DOMAIN"
        }
    }
}
