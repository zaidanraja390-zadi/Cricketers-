package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import com.example.data.model.PlayerEntity
import com.example.data.model.PlayerMatchStatEntity
import com.example.data.model.PlayerRole
import com.example.data.model.TeamCategory
import com.example.data.model.TeamEntity
import com.example.data.model.TeamJoinRequestEntity
import com.example.data.model.TossDecision
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.model.WicketType
import com.example.data.remote.GoogleAuthHelper
import com.example.data.repository.CricketRepository
import com.example.data.repository.CurrentUserLoadState
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AppUiState(
    val isReady: Boolean = false,
    val isLoading: Boolean = true,
    val needsProfileSetup: Boolean = false,
    val currentUser: UserEntity? = null,
    val users: List<UserEntity> = emptyList(),
    val teams: List<TeamEntity> = emptyList(),
    val players: List<PlayerEntity> = emptyList(),
    val matches: List<MatchEntity> = emptyList(),
    val matchStats: List<PlayerMatchStatEntity> = emptyList(),
    val messages: List<ChatMessageEntity> = emptyList(),
    val notifications: List<NotificationEntity> = emptyList(),
    val reports: List<ContentReportEntity> = emptyList(),
    val teamJoinRequests: List<TeamJoinRequestEntity> = emptyList(),
    val errorMessage: String? = null
) {
    val myTeam: TeamEntity?
        get() = currentUser?.teamId?.let { tid -> teams.firstOrNull { it.id == tid } }

    val myTeamPlayers: List<PlayerEntity>
        get() = myTeam?.let { t -> players.filter { it.teamId == t.id } } ?: emptyList()

    val currentRole: UserRole
        get() = enumValues<UserRole>().firstOrNull { it.name == currentUser?.role } ?: UserRole.PLAYER

    val unreadNotificationCount: Int
        get() = notifications.count { !it.isRead }

    val liveMatches: List<MatchEntity>
        get() = matches.filter { it.status == MatchStatus.LIVE.name }

    val registeredPlayerUsers: List<UserEntity>
        get() = users
            .filter { !it.isSuspended && it.role == UserRole.PLAYER.name }
            .distinctBy { it.id }

    val myPendingJoinRequests: List<TeamJoinRequestEntity>
        get() = currentUser?.let { u ->
            teamJoinRequests.filter { it.playerUserId == u.id && it.status == JoinRequestStatus.PENDING.name }
        } ?: emptyList()

    val myTeamPendingSentRequests: List<TeamJoinRequestEntity>
        get() = myTeam?.let { t ->
            teamJoinRequests.filter { it.teamId == t.id && it.status == JoinRequestStatus.PENDING.name }
        } ?: emptyList()

    fun canScoreMatch(match: MatchEntity): Boolean {
        val user = currentUser ?: return false
        if (currentRole == UserRole.ADMIN) return true
        if (currentRole == UserRole.CAPTAIN && (user.teamId == match.homeTeamId || user.teamId == match.awayTeamId)) {
            return true
        }
        val playerScorer = players.firstOrNull { it.userId == user.id && it.isAuthorizedScorer }
        if (playerScorer != null && (playerScorer.teamId == match.homeTeamId || playerScorer.teamId == match.awayTeamId)) {
            return true
        }
        return match.authorizedScorerIdsCsv.split(",").any { it.trim() == user.id }
    }

    fun isCaptainOf(teamId: String): Boolean {
        val user = currentUser ?: return false
        return currentRole == UserRole.ADMIN || (currentRole == UserRole.CAPTAIN && user.teamId == teamId)
    }
}

class MainViewModel(
    private val repository: CricketRepository,
    private val currentUserId: String,
    private val currentUserEmail: String
) : ViewModel() {

    companion object {
        private const val TAG = "MainViewModel"
    }

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _isSubmittingAuth = MutableStateFlow(false)
    val isSubmittingAuth: StateFlow<Boolean> = _isSubmittingAuth.asStateFlow()

    private val _streamError = MutableStateFlow<String?>(null)

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents = _toastEvents.asSharedFlow()

    private fun <T> Flow<T>.captureStreamError(label: String, fallback: T): Flow<T> =
        this.catch { e ->
            if (e is CancellationException) throw e
            val message = when (e) {
                is FirebaseFirestoreException -> e.localizedMessage ?: "Cloud sync error ($label)."
                else -> e.localizedMessage ?: "Unable to sync $label."
            }
            Log.e(TAG, "Stream error on $label: $message", e)
            _streamError.value = message
            emit(fallback)
        }

    private val currentUserStateFlow: Flow<CurrentUserLoadState> =
        repository.observeCurrentUserState(currentUserId)
            .captureStreamError("profile", CurrentUserLoadState(isLoaded = true, user = null))

    private val currentUserOnlyFlow: Flow<UserEntity?> =
        currentUserStateFlow.map { it.user }.distinctUntilChanged()

    private val coreDataFlow = combine(
        currentUserStateFlow,
        repository.observeAllUsers(currentUserId, currentUserEmail)
            .captureStreamError("players directory", emptyList()),
        repository.allTeams.captureStreamError("teams", emptyList()),
        repository.allPlayers.captureStreamError("squads", emptyList())
    ) { userLoad, users, teams, players ->
        CoreSlice(userLoad, users, teams, players)
    }

    private val activityDataFlow = combine(
        repository.allMatches.captureStreamError("matches", emptyList()),
        repository.allMatchStats.captureStreamError("stats", emptyList()),
        repository.allMessages.captureStreamError("messages", emptyList()),
        repository.observeNotifications(currentUserId).captureStreamError("notifications", emptyList()),
        repository.observeReports(currentUserId, currentUserOnlyFlow).captureStreamError("reports", emptyList())
    ) { matches, stats, messages, notifications, reports ->
        ActivitySlice(matches, stats, messages, notifications, reports)
    }

    private val joinRequestsFlow =
        repository.observeTeamJoinRequests(currentUserId)
            .captureStreamError("team requests", emptyList())

    val uiState: StateFlow<AppUiState> = combine(
        coreDataFlow,
        activityDataFlow,
        joinRequestsFlow,
        _streamError
    ) { core, act, joinRequests, streamErr ->
        val loaded = core.userLoad.isLoaded
        val user = core.userLoad.user
        AppUiState(
            isReady = loaded,
            isLoading = !loaded,
            needsProfileSetup = loaded && user == null && streamErr == null,
            currentUser = user,
            users = core.users,
            teams = core.teams,
            players = core.players,
            matches = act.matches,
            matchStats = act.stats,
            messages = act.messages,
            notifications = act.notifications,
            reports = act.reports,
            teamJoinRequests = joinRequests,
            errorMessage = streamErr
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AppUiState()
    )

    fun observeMatch(matchId: String): Flow<MatchEntity?> =
        repository.observeMatch(matchId).captureStreamError("match", null)

    fun observeBallEvents(matchId: String): Flow<List<BallEventEntity>> =
        repository.observeBallEvents(matchId).captureStreamError("ball events", emptyList())

    fun observeMatchStats(matchId: String): Flow<List<PlayerMatchStatEntity>> =
        repository.observeMatchStats(matchId).captureStreamError("match stats", emptyList())

    fun observeMessages(channelId: String): Flow<List<ChatMessageEntity>> =
        repository.observeMessages(channelId).captureStreamError("chat messages", emptyList())

    fun clearAuthError() {
        _authError.value = null
    }

    fun dismissError() {
        _streamError.value = null
    }

    fun completeProfile(
        firebaseUser: FirebaseUser,
        name: String,
        username: String,
        role: UserRole,
        location: String,
        playerRole: PlayerRole,
        battingStyle: String,
        bowlingStyle: String,
        avatarUri: String?
    ) {
        if (_isSubmittingAuth.value) return
        viewModelScope.launch {
            _isSubmittingAuth.value = true
            _authError.value = null
            repository.completeUserProfile(
                firebaseUser = firebaseUser,
                name = name,
                username = username,
                role = role,
                location = location,
                playerRole = playerRole,
                battingStyle = battingStyle,
                bowlingStyle = bowlingStyle,
                avatarUri = avatarUri
            )
                .onSuccess { _toastEvents.tryEmit("Welcome to Cricketers, @${it.username}!") }
                .onFailure { _authError.value = it.localizedMessage ?: "Profile setup failed." }
            _isSubmittingAuth.value = false
        }
    }

    fun updateProfile(
        name: String,
        location: String,
        playerRole: PlayerRole,
        battingStyle: String,
        bowlingStyle: String,
        avatarUri: String?,
        onSuccess: () -> Unit = {}
    ) {
        val user = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.updateUserProfile(
                userId = user.id,
                name = name,
                location = location,
                playerRole = playerRole,
                battingStyle = battingStyle,
                bowlingStyle = bowlingStyle,
                avatarUri = avatarUri
            )
                .onSuccess {
                    _toastEvents.tryEmit("Profile updated.")
                    onSuccess()
                }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Could not update profile.") }
        }
    }

    fun logout(context: Context) {
        viewModelScope.launch {
            GoogleAuthHelper.signOut(context)
        }
    }

    fun saveTeam(
        existingTeamId: String?,
        name: String,
        location: String,
        category: TeamCategory,
        captainPhone: String,
        description: String,
        logoColorHex: Long,
        logoUri: String?,
        onSuccess: () -> Unit = {}
    ) {
        val user = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.registerOrUpdateTeam(
                existingTeamId, name, location, category, user, captainPhone, description, logoColorHex, logoUri
            ).onSuccess {
                _toastEvents.tryEmit(if (existingTeamId == null) "Team '${it.name}' created!" else "Team profile updated.")
                onSuccess()
            }.onFailure {
                _toastEvents.tryEmit(it.localizedMessage ?: "Could not save team.")
            }
        }
    }

    fun savePlayer(
        existingPlayerId: String?,
        teamId: String,
        name: String,
        jerseyNumber: Int,
        role: PlayerRole,
        battingStyle: String,
        bowlingStyle: String,
        photoUri: String?,
        isAuthorizedScorer: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.savePlayer(
                existingPlayerId, teamId, name, jerseyNumber, role, battingStyle, bowlingStyle, photoUri, isAuthorizedScorer
            ).onSuccess {
                _toastEvents.tryEmit(if (existingPlayerId == null) "Added ${it.name} to squad." else "Updated ${it.name}.")
                onSuccess()
            }.onFailure {
                _toastEvents.tryEmit(it.localizedMessage ?: "Could not save player.")
            }
        }
    }

    fun removePlayer(playerId: String, playerName: String) {
        viewModelScope.launch {
            repository.removePlayer(playerId)
                .onSuccess { _toastEvents.tryEmit("Removed $playerName from squad.") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to remove player.") }
        }
    }

    fun toggleScorerPermission(playerId: String) {
        viewModelScope.launch {
            repository.togglePlayerScorerPermission(playerId)
                .onSuccess { _toastEvents.tryEmit("Updated scorer permission.") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to update scorer.") }
        }
    }

    fun sendTeamJoinRequest(targetPlayerUserId: String, message: String = "", onSuccess: () -> Unit = {}) {
        val state = uiState.value
        val user = state.currentUser ?: return
        val myTeam = state.myTeam
        if (myTeam == null || !state.isCaptainOf(myTeam.id)) {
            _toastEvents.tryEmit("Register a team as Captain first to invite players.")
            return
        }
        viewModelScope.launch {
            repository.sendTeamJoinRequest(myTeam, user, targetPlayerUserId, message)
                .onSuccess { req ->
                    _toastEvents.tryEmit("Team request sent to ${req.playerUsername}.")
                    onSuccess()
                }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to send join request.") }
        }
    }

    fun respondToTeamJoinRequest(requestId: String, accept: Boolean) {
        val user = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.respondToTeamJoinRequest(requestId, user, accept)
                .onSuccess { req ->
                    _toastEvents.tryEmit(
                        if (accept) "Welcome to ${req.teamName}!" else "Declined invitation from ${req.teamName}."
                    )
                }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Could not respond to request.") }
        }
    }

    fun cancelTeamJoinRequest(requestId: String) {
        val user = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.cancelTeamJoinRequest(requestId, user)
                .onSuccess { _toastEvents.tryEmit("Join request cancelled.") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to cancel request.") }
        }
    }

    fun sendMatchInvite(
        opponentTeam: TeamEntity,
        format: MatchFormat,
        oversPerSide: Int,
        scheduledAtMillis: Long,
        venue: String,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        val state = uiState.value
        val myTeam = state.myTeam
        val user = state.currentUser
        if (myTeam == null || user == null) {
            _toastEvents.tryEmit("Register or join a team before sending match challenges.")
            return
        }
        viewModelScope.launch {
            repository.sendMatchInvitation(myTeam, opponentTeam, user, format, oversPerSide, scheduledAtMillis, venue, note)
                .onSuccess {
                    _toastEvents.tryEmit("Match challenge sent to ${opponentTeam.name}!")
                    onSuccess()
                }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to send invite.") }
        }
    }

    fun respondToInvite(
        matchId: String,
        newStatus: MatchStatus,
        counterVenue: String? = null,
        counterOvers: Int? = null,
        counterDateMillis: Long? = null,
        note: String = ""
    ) {
        val state = uiState.value
        val user = state.currentUser ?: return
        val teamName = state.myTeam?.name ?: "@${user.username.removePrefix("@")}"
        viewModelScope.launch {
            repository.respondToInvitation(matchId, user, teamName, newStatus, counterVenue, counterOvers, counterDateMillis, note)
                .onSuccess { _toastEvents.tryEmit("Match status updated to ${newStatus.label}.") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Could not update invitation.") }
        }
    }

    fun rescheduleOrCancelMatch(matchId: String, cancel: Boolean, venue: String, timeMillis: Long, reason: String) {
        val user = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.rescheduleOrCancelMatch(matchId, user, cancel, venue, timeMillis, reason)
                .onSuccess { _toastEvents.tryEmit(if (cancel) "Match cancelled." else "Match rescheduled.") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Update failed.") }
        }
    }

    fun recordTossAndStart(matchId: String, winnerTeamId: String, decision: TossDecision, onStarted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.recordTossAndStartMatch(matchId, winnerTeamId, decision)
                .onSuccess {
                    _toastEvents.tryEmit("Toss saved! Match is now LIVE.")
                    onStarted()
                }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to start match.") }
        }
    }

    fun updateActivePlayers(matchId: String, strikerId: String?, nonStrikerId: String?, bowlerId: String?) {
        viewModelScope.launch {
            repository.updateActivePlayers(matchId, strikerId, nonStrikerId, bowlerId)
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to update active players.") }
        }
    }

    fun recordBall(matchId: String, runsScored: Int, extraType: ExtraType, wicketType: WicketType, dismissedStriker: Boolean = true) {
        viewModelScope.launch {
            repository.recordBall(matchId, runsScored, extraType, wicketType, dismissedStriker)
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Scoring failed.") }
        }
    }

    fun undoLastBall(matchId: String) {
        viewModelScope.launch {
            repository.undoLastBall(matchId)
                .onSuccess { _toastEvents.tryEmit("Last delivery undone.") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Nothing to undo.") }
        }
    }

    fun switchInnings(matchId: String) {
        viewModelScope.launch {
            repository.switchInningsManually(matchId)
                .onSuccess { _toastEvents.tryEmit("Switched to 2nd Innings.") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Cannot switch innings.") }
        }
    }

    fun finishMatch(matchId: String) {
        viewModelScope.launch {
            repository.finishMatchManually(matchId)
                .onSuccess { _toastEvents.tryEmit("Match completed: ${it.resultSummary}") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Could not finish match.") }
        }
    }

    fun sendChatMessage(channelId: String, chatType: ChatType, text: String, imageUri: String? = null, isAnnouncement: Boolean = false) {
        val state = uiState.value
        val user = state.currentUser ?: return
        val teamTag = state.myTeam?.name ?: user.role
        viewModelScope.launch {
            repository.sendMessage(channelId, chatType, user, teamTag, text, imageUri, isAnnouncement)
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to send message.") }
        }
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch {
            repository.deleteMessage(messageId)
                .onSuccess { _toastEvents.tryEmit("Message removed.") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to delete message.") }
        }
    }

    fun reportMessage(message: ChatMessageEntity, reason: String) {
        val user = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.reportMessage(user, message, reason)
                .onSuccess { _toastEvents.tryEmit("Report submitted to Admins.") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to submit report.") }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { repository.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        val uid = uiState.value.currentUser?.id ?: return
        viewModelScope.launch { repository.markAllNotificationsRead(uid) }
    }

    fun updateUserRole(userId: String, role: UserRole) {
        viewModelScope.launch {
            repository.updateUserRole(userId, role)
                .onSuccess { _toastEvents.tryEmit("Role updated to ${role.label}.") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to update role.") }
        }
    }

    fun toggleUserSuspension(userId: String) {
        viewModelScope.launch {
            repository.toggleUserSuspension(userId)
                .onSuccess { _toastEvents.tryEmit("Updated user account status.") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to update account status.") }
        }
    }

    fun toggleTeamVerification(teamId: String) {
        viewModelScope.launch {
            repository.toggleTeamVerification(teamId)
                .onSuccess { _toastEvents.tryEmit("Updated team verification.") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to update team verification.") }
        }
    }

    fun toggleTeamSuspension(teamId: String) {
        viewModelScope.launch {
            repository.toggleTeamSuspension(teamId)
                .onSuccess { _toastEvents.tryEmit("Updated team suspension status.") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to update suspension status.") }
        }
    }

    fun deleteTeam(teamId: String) {
        viewModelScope.launch {
            repository.deleteTeam(teamId)
                .onSuccess { _toastEvents.tryEmit("Team deleted.") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to delete team.") }
        }
    }

    fun resolveReport(report: ContentReportEntity, deleteMessage: Boolean, suspendUser: Boolean, dismissOnly: Boolean) {
        viewModelScope.launch {
            repository.resolveReport(report, deleteMessage, suspendUser, dismissOnly)
                .onSuccess { _toastEvents.tryEmit(if (dismissOnly) "Report dismissed." else "Report resolved.") }
                .onFailure { _toastEvents.tryEmit(it.localizedMessage ?: "Failed to resolve report.") }
        }
    }

    private data class CoreSlice(
        val userLoad: CurrentUserLoadState,
        val users: List<UserEntity>,
        val teams: List<TeamEntity>,
        val players: List<PlayerEntity>
    )

    private data class ActivitySlice(
        val matches: List<MatchEntity>,
        val stats: List<PlayerMatchStatEntity>,
        val messages: List<ChatMessageEntity>,
        val notifications: List<NotificationEntity>,
        val reports: List<ContentReportEntity>
    )
}
