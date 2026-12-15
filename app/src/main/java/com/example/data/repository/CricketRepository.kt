package com.example.data.repository

import android.content.Context
import com.example.data.local.DatabaseSeeder
import com.example.data.local.PasswordHasher
import com.example.data.local.PitchPulseDao
import com.example.data.local.PitchPulseDatabase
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.UUID

class CricketRepository(
    private val dao: PitchPulseDao,
    private val sessionManager: SessionManager
) {
    constructor(context: Context) : this(
        dao = PitchPulseDatabase.getInstance(context).dao(),
        sessionManager = SessionManager(context)
    )

    private val usernamePattern = Regex("^[a-zA-Z0-9_.]{3,30}$")

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentUser: Flow<UserEntity?> = sessionManager.currentUserId.flatMapLatest { uid ->
        if (uid == null) flowOf(null) else dao.observeUserById(uid)
    }

    // Privacy isolation: email and passwordHash are never exposed to other users,
    // while public cricket player profile fields (name, @username, avatar, role, styles, location) are visible.
    val allUsers: Flow<List<UserEntity>> = combine(
        dao.observeAllUsers(),
        sessionManager.currentUserId
    ) { users, activeUid ->
        users.map { user ->
            if (user.id == activeUid) {
                user.copy(passwordHash = "")
            } else {
                user.copy(
                    email = "",
                    passwordHash = ""
                )
            }
        }.sortedBy { (it.name.ifBlank { it.username }).lowercase() }
    }

    val allTeams: Flow<List<TeamEntity>> = dao.observeAllTeams()
    val allPlayers: Flow<List<PlayerEntity>> = dao.observeAllPlayers()
    val allMatches: Flow<List<MatchEntity>> = dao.observeAllMatches()
    val allMatchStats: Flow<List<PlayerMatchStatEntity>> = dao.observeAllPlayerMatchStats()
    val allMessages: Flow<List<ChatMessageEntity>> = dao.observeAllMessages()
    val allReports: Flow<List<ContentReportEntity>> = dao.observeAllReports()
    val allTeamJoinRequests: Flow<List<TeamJoinRequestEntity>> = dao.observeAllTeamJoinRequests()

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentNotifications: Flow<List<NotificationEntity>> = currentUser.flatMapLatest { user ->
        if (user == null) flowOf(emptyList()) else dao.observeNotificationsForUser(user.id)
    }

    fun observeMatch(matchId: String): Flow<MatchEntity?> = dao.observeMatchById(matchId)
    fun observeBallEvents(matchId: String): Flow<List<BallEventEntity>> = dao.observeBallEventsForMatch(matchId)
    fun observeMatchStats(matchId: String): Flow<List<PlayerMatchStatEntity>> = dao.observeMatchStatsForMatch(matchId)
    fun observeMessages(channelId: String): Flow<List<ChatMessageEntity>> = dao.observeMessagesByChannel(channelId)

    suspend fun ensureSeeded() {
        DatabaseSeeder.seedIfEmpty(dao)
    }

    // --- Authentication ---

    suspend fun login(identifier: String, password: String): Result<UserEntity> {
        val raw = identifier.trim()
        if (raw.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your username or email."))
        }
        val cleanHandle = raw.removePrefix("@")
        val user = if (raw.contains("@") && !raw.startsWith("@")) {
            dao.getUserByEmail(raw) ?: dao.getUserByUsername(cleanHandle)
        } else {
            dao.getUserByUsername(cleanHandle) ?: dao.getUserByEmail(raw)
        } ?: return Result.failure(IllegalArgumentException("No account found for '$raw'."))

        if (user.passwordHash != PasswordHasher.hash(password)) {
            return Result.failure(IllegalArgumentException("Incorrect password."))
        }
        if (user.isSuspended) {
            return Result.failure(IllegalStateException("This account has been suspended by an administrator."))
        }
        sessionManager.setLoggedInUser(user.id)
        return Result.success(user.copy(passwordHash = ""))
    }

    suspend fun register(
        name: String,
        email: String,
        username: String,
        password: String,
        role: UserRole,
        location: String = "",
        playerRole: PlayerRole = PlayerRole.ALL_ROUNDER,
        battingStyle: String = "Right-hand bat",
        bowlingStyle: String = "Right-arm medium",
        avatarUri: String? = null
    ): Result<UserEntity> {
        val cleanName = name.trim()
        val cleanEmail = email.trim()
        val cleanUsername = username.trim().removePrefix("@")

        if (cleanName.length !in 2..80) {
            return Result.failure(IllegalArgumentException("Full name must be 2–80 characters."))
        }
        if (cleanEmail.length !in 3..120 || !cleanEmail.contains("@") || !cleanEmail.substringAfter("@").contains(".")) {
            return Result.failure(IllegalArgumentException("Enter a valid email address."))
        }
        if (!usernamePattern.matches(cleanUsername)) {
            return Result.failure(
                IllegalArgumentException("Username must be 3–30 characters using letters, numbers, '_' or '.'.")
            )
        }
        if (password.length < 4) {
            return Result.failure(IllegalArgumentException("Password must be at least 4 characters."))
        }
        if (dao.getUserByUsername(cleanUsername) != null) {
            return Result.failure(IllegalArgumentException("Username @$cleanUsername is already taken."))
        }
        if (dao.getUserByEmail(cleanEmail) != null) {
            return Result.failure(IllegalArgumentException("An account with this email already exists."))
        }

        val resolvedRole = when {
            cleanEmail.equals("zaidanraja390@gmail.com", ignoreCase = true) -> UserRole.ADMIN
            role == UserRole.CAPTAIN -> UserRole.CAPTAIN
            else -> UserRole.PLAYER
        }

        val cleanLocation = location.trim().take(100)
        val cleanBat = battingStyle.trim().ifBlank { "Right-hand bat" }.take(60)
        val cleanBowl = bowlingStyle.trim().ifBlank { "Right-arm medium" }.take(60)

        val newUser = UserEntity(
            id = "usr_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            email = cleanEmail,
            username = cleanUsername,
            passwordHash = PasswordHasher.hash(password),
            role = resolvedRole.name,
            avatarUri = avatarUri?.takeIf { it.isNotBlank() },
            location = cleanLocation,
            playerRole = playerRole.name,
            battingStyle = cleanBat,
            bowlingStyle = cleanBowl
        )
        dao.insertUser(newUser)
        sessionManager.setLoggedInUser(newUser.id)
        return Result.success(newUser.copy(passwordHash = ""))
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
        val existing = dao.getUserById(userId)
            ?: return Result.failure(IllegalStateException("Account not found."))
        val cleanBat = battingStyle.trim().ifBlank { "Right-hand bat" }.take(60)
        val cleanBowl = bowlingStyle.trim().ifBlank { "Right-arm medium" }.take(60)
        val updated = existing.copy(
            name = cleanName,
            location = location.trim().take(100),
            playerRole = playerRole.name,
            battingStyle = cleanBat,
            bowlingStyle = cleanBowl,
            avatarUri = avatarUri ?: existing.avatarUri
        )
        dao.updateUser(updated)

        updated.playerId?.let { pid ->
            dao.getPlayerById(pid)?.let { linkedPlayer ->
                dao.updatePlayer(
                    linkedPlayer.copy(
                        name = cleanName,
                        role = playerRole.name,
                        battingStyle = cleanBat,
                        bowlingStyle = cleanBowl,
                        photoUri = updated.avatarUri ?: linkedPlayer.photoUri
                    )
                )
            }
        }
        return Result.success(updated.copy(passwordHash = ""))
    }

    fun logout() {
        sessionManager.setLoggedInUser(null)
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

        val duplicate = dao.getTeamByName(cleanName)
        if (duplicate != null && duplicate.id != existingTeamId) {
            return Result.failure(IllegalArgumentException("Team name '$cleanName' is already taken."))
        }

        val initials = cleanName.split(" ").filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "CC" }
            .take(4)

        return if (existingTeamId != null) {
            val current = dao.getTeamById(existingTeamId)
                ?: return Result.failure(IllegalStateException("Team not found."))
            val updated = current.copy(
                name = cleanName,
                location = cleanLocation,
                category = category.name,
                captainPhone = captainPhone.trim().take(30),
                description = description.trim().take(400),
                logoColorHex = logoColorHex,
                logoInitials = initials,
                logoUri = logoUri ?: current.logoUri
            )
            dao.updateTeam(updated)
            Result.success(updated)
        } else {
            val captainHandle = "@${captain.username.removePrefix("@").ifBlank { "captain" }}".take(40)
            val newTeamId = "team_${UUID.randomUUID().toString().take(8)}"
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
                logoUri = logoUri,
                isVerified = true
            )
            dao.insertTeam(team)

            val storedUser = dao.getUserById(captain.id) ?: captain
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
            dao.insertPlayer(captainPlayer)
            dao.updateUser(
                storedUser.copy(
                    teamId = newTeamId,
                    playerId = captainPlayerId,
                    role = if (storedUser.role == UserRole.ADMIN.name) UserRole.ADMIN.name else UserRole.CAPTAIN.name
                )
            )
            dao.insertMessage(
                ChatMessageEntity(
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
            )
            Result.success(team)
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

        return if (existingPlayerId != null) {
            val existing = dao.getPlayerById(existingPlayerId)
                ?: return Result.failure(IllegalStateException("Player not found."))
            val updated = existing.copy(
                name = cleanName,
                jerseyNumber = jerseyNumber,
                role = role.name,
                battingStyle = cleanBat,
                bowlingStyle = cleanBowl,
                photoUri = photoUri ?: existing.photoUri,
                isAuthorizedScorer = isAuthorizedScorer
            )
            dao.updatePlayer(updated)
            Result.success(updated)
        } else {
            val player = PlayerEntity(
                id = "p_${UUID.randomUUID().toString().take(8)}",
                teamId = teamId,
                name = cleanName,
                jerseyNumber = jerseyNumber,
                role = role.name,
                battingStyle = cleanBat,
                bowlingStyle = cleanBowl,
                photoUri = photoUri,
                isAuthorizedScorer = isAuthorizedScorer
            )
            dao.insertPlayer(player)
            Result.success(player)
        }
    }

    suspend fun removePlayer(playerId: String): Result<Unit> {
        dao.clearTeamFromUserByPlayerId(playerId)
        dao.deletePlayerById(playerId)
        return Result.success(Unit)
    }

    suspend fun togglePlayerScorerPermission(playerId: String): Result<Unit> {
        val player = dao.getPlayerById(playerId)
            ?: return Result.failure(IllegalStateException("Player not found."))
        dao.updatePlayer(player.copy(isAuthorizedScorer = !player.isAuthorizedScorer))
        return Result.success(Unit)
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
        val targetUser = dao.getUserById(targetPlayerUserId)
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
        if (dao.getPendingJoinRequest(team.id, targetPlayerUserId) != null) {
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
        dao.insertTeamJoinRequest(request)
        dao.insertNotification(
            NotificationEntity(
                id = "n_${UUID.randomUUID().toString().take(8)}",
                recipientUserId = targetPlayerUserId,
                type = NotificationType.TEAM_INVITE.name,
                title = "Team Request from ${team.name}".take(120),
                body = "$captainHandle invited you to join ${team.name} (${team.location}).".take(300),
                targetChannelId = request.id
            )
        )
        return Result.success(request)
    }

    suspend fun respondToTeamJoinRequest(
        requestId: String,
        playerUser: UserEntity,
        accept: Boolean
    ): Result<TeamJoinRequestEntity> {
        val request = dao.getTeamJoinRequestById(requestId)
            ?: return Result.failure(IllegalStateException("Join request not found."))
        if (request.playerUserId != playerUser.id) {
            return Result.failure(IllegalStateException("This request belongs to another player."))
        }
        if (request.status != JoinRequestStatus.PENDING.name) {
            return Result.failure(IllegalStateException("This request has already been handled."))
        }

        val storedUser = dao.getUserById(playerUser.id) ?: playerUser
        val playerHandle = "@${storedUser.username.removePrefix("@").ifBlank { "player" }}".take(40)

        return if (accept) {
            if (!storedUser.teamId.isNullOrBlank()) {
                return Result.failure(IllegalStateException("You are already in a team."))
            }
            val team = dao.getTeamById(request.teamId)
                ?: return Result.failure(IllegalStateException("This team no longer exists."))

            val teamPlayers = dao.getPlayersByTeamOnce(team.id)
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
            dao.insertPlayer(newPlayer)
            dao.updateUser(storedUser.copy(teamId = team.id, playerId = newPlayer.id))

            val updatedReq = request.copy(
                status = JoinRequestStatus.ACCEPTED.name,
                updatedAt = System.currentTimeMillis()
            )
            dao.updateTeamJoinRequest(updatedReq)
            dao.insertNotification(
                NotificationEntity(
                    id = "n_${UUID.randomUUID().toString().take(8)}",
                    recipientUserId = request.captainId,
                    type = NotificationType.ACCEPTED.name,
                    title = "Player Joined ${team.name}".take(120),
                    body = "$playerHandle accepted your request and joined ${team.name}.".take(300)
                )
            )
            Result.success(updatedReq)
        } else {
            val updatedReq = request.copy(
                status = JoinRequestStatus.DECLINED.name,
                updatedAt = System.currentTimeMillis()
            )
            dao.updateTeamJoinRequest(updatedReq)
            dao.insertNotification(
                NotificationEntity(
                    id = "n_${UUID.randomUUID().toString().take(8)}",
                    recipientUserId = request.captainId,
                    type = NotificationType.REJECTED.name,
                    title = "Team Request Declined".take(120),
                    body = "$playerHandle declined the invitation to join ${request.teamName}.".take(300)
                )
            )
            Result.success(updatedReq)
        }
    }

    suspend fun cancelTeamJoinRequest(requestId: String, captainUser: UserEntity): Result<Unit> {
        val req = dao.getTeamJoinRequestById(requestId)
            ?: return Result.failure(IllegalStateException("Request not found."))
        if (req.captainId != captainUser.id && captainUser.role != UserRole.ADMIN.name) {
            return Result.failure(IllegalStateException("Only the requesting captain can cancel this invite."))
        }
        if (req.status == JoinRequestStatus.PENDING.name) {
            dao.updateTeamJoinRequest(
                req.copy(status = JoinRequestStatus.CANCELLED.name, updatedAt = System.currentTimeMillis())
            )
        }
        return Result.success(Unit)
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
        dao.insertMatch(match)

        val handle = "@${proposerUser.username.removePrefix("@").ifBlank { "captain" }}".take(40)
        dao.insertMessage(
            ChatMessageEntity(
                id = "msg_${UUID.randomUUID().toString().take(8)}",
                channelId = match.id,
                chatType = ChatType.MATCH.name,
                senderId = proposerUser.id,
                senderName = handle,
                senderRole = proposerUser.role,
                teamTag = challengerTeam.name.take(80),
                text = "Match Challenge Sent (${format.label} at $cleanVenue): ${cleanNote.ifBlank { "Let's play!" }}".take(1000)
            )
        )
        dao.insertNotification(
            NotificationEntity(
                id = "n_${UUID.randomUUID().toString().take(8)}",
                recipientUserId = opponentTeam.captainId,
                type = NotificationType.INVITE.name,
                title = "Match Challenge from ${challengerTeam.name}".take(120),
                body = "${format.label} proposed at $cleanVenue.".take(300),
                targetMatchId = match.id
            )
        )
        return Result.success(match)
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
        val match = dao.getMatchById(matchId)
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
        dao.updateMatch(updated)

        val chatNote = when (newStatus) {
            MatchStatus.ACCEPTED -> "Match confirmed! Looking forward to seeing ${match.homeTeamName} vs ${match.awayTeamName} at $resolvedVenue."
            MatchStatus.REJECTED -> "Declined match invitation. ${note.trim()}"
            MatchStatus.NEGOTIATING -> "Counter-proposal from $actorTeamName: $resolvedOvers overs at $resolvedVenue. ${note.trim()}"
            else -> note.trim()
        }
        if (chatNote.isNotBlank()) {
            dao.insertMessage(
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
            )
        }

        val notifType = when (newStatus) {
            MatchStatus.ACCEPTED -> NotificationType.ACCEPTED
            MatchStatus.REJECTED -> NotificationType.REJECTED
            else -> NotificationType.NEGOTIATED
        }
        val homeCap = dao.getTeamById(match.homeTeamId)?.captainId
        val awayCap = dao.getTeamById(match.awayTeamId)?.captainId
        listOfNotNull(homeCap, awayCap)
            .distinct()
            .filter { it != actor.id }
            .forEach { recipientId ->
                dao.insertNotification(
                    NotificationEntity(
                        id = "n_${UUID.randomUUID().toString().take(8)}",
                        recipientUserId = recipientId,
                        type = notifType.name,
                        title = "${match.homeTeamName} vs ${match.awayTeamName}: ${newStatus.label}".take(120),
                        body = chatNote.ifBlank { newStatus.label }.take(300),
                        targetMatchId = matchId
                    )
                )
            }
        return Result.success(updated)
    }

    suspend fun rescheduleOrCancelMatch(
        matchId: String,
        actor: UserEntity,
        cancel: Boolean,
        newVenue: String,
        newTimeMillis: Long,
        reason: String
    ): Result<MatchEntity> {
        val match = dao.getMatchById(matchId)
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
        dao.updateMatch(updated)

        val actorHandle = "@${actor.username.removePrefix("@").ifBlank { "captain" }}".take(40)
        val msgText = if (cancel) {
            "Match cancelled by $actorHandle. ${reason.trim()}"
        } else {
            "Schedule updated by $actorHandle: Venue $resolvedVenue. ${reason.trim()}"
        }
        dao.insertMessage(
            ChatMessageEntity(
                id = "msg_${UUID.randomUUID().toString().take(8)}",
                channelId = matchId,
                chatType = ChatType.MATCH.name,
                senderId = actor.id,
                senderName = actorHandle,
                senderRole = actor.role,
                teamTag = "Match Official",
                text = msgText.take(1000)
            )
        )
        dao.insertNotification(
            NotificationEntity(
                id = "n_${UUID.randomUUID().toString().take(8)}",
                recipientUserId = "ALL",
                type = NotificationType.SCHEDULE_CHANGE.name,
                title = if (cancel) "Match Cancelled" else "Match Rescheduled",
                body = "${match.homeTeamName} vs ${match.awayTeamName}: $msgText".take(300),
                targetMatchId = matchId
            )
        )
        return Result.success(updated)
    }

    // --- Digital Toss & Live Scoring Engine ---

    suspend fun recordTossAndStartMatch(
        matchId: String,
        tossWinnerTeamId: String,
        tossDecision: TossDecision
    ): Result<MatchEntity> {
        val match = dao.getMatchById(matchId)
            ?: return Result.failure(IllegalStateException("Match not found."))

        val winnerName = if (tossWinnerTeamId == match.homeTeamId) match.homeTeamName else match.awayTeamName
        val otherTeamId = if (tossWinnerTeamId == match.homeTeamId) match.awayTeamId else match.homeTeamId
        val battingTeamId = if (tossDecision == TossDecision.BAT) tossWinnerTeamId else otherTeamId
        val bowlingTeamId = if (battingTeamId == match.homeTeamId) match.awayTeamId else match.homeTeamId

        val batters = dao.getPlayersByTeamOnce(battingTeamId).sortedBy { it.jerseyNumber }
        val bowlers = dao.getPlayersByTeamOnce(bowlingTeamId).sortedBy { it.jerseyNumber }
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
        dao.updateMatch(updated)

        dao.insertNotification(
            NotificationEntity(
                id = "n_${UUID.randomUUID().toString().take(8)}",
                recipientUserId = "ALL",
                type = NotificationType.TOSS.name,
                title = "Toss: $winnerName chose ${tossDecision.label}".take(120),
                body = "${match.homeTeamName} vs ${match.awayTeamName} is now LIVE!".take(300),
                targetMatchId = matchId
            )
        )
        return Result.success(updated)
    }

    suspend fun updateActivePlayers(
        matchId: String,
        strikerId: String?,
        nonStrikerId: String?,
        bowlerId: String?
    ): Result<Unit> {
        val match = dao.getMatchById(matchId)
            ?: return Result.failure(IllegalStateException("Match not found."))
        dao.updateMatch(
            match.copy(
                strikerPlayerId = strikerId ?: match.strikerPlayerId,
                nonStrikerPlayerId = nonStrikerId ?: match.nonStrikerPlayerId,
                currentBowlerPlayerId = bowlerId ?: match.currentBowlerPlayerId,
                updatedAt = System.currentTimeMillis()
            )
        )
        return Result.success(Unit)
    }

    suspend fun recordBall(
        matchId: String,
        runsScored: Int,
        extraType: ExtraType,
        wicketType: WicketType,
        dismissedStriker: Boolean = true
    ): Result<MatchEntity> {
        val match = dao.getMatchById(matchId)
            ?: return Result.failure(IllegalStateException("Match not found."))
        if (match.status != MatchStatus.LIVE.name) {
            return Result.failure(IllegalStateException("Match is not live."))
        }

        val battingTeamId = match.battingTeamId ?: match.homeTeamId
        val bowlingTeamId = match.bowlingTeamId ?: match.awayTeamId
        val batters = dao.getPlayersByTeamOnce(battingTeamId).sortedBy { it.jerseyNumber }
        val bowlers = dao.getPlayersByTeamOnce(bowlingTeamId).sortedBy { it.jerseyNumber }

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
        val statsBefore = dao.getMatchStatsOnce(matchId)
        val statsMap = statsBefore.associateBy { it.playerId }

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
        dao.insertPlayerMatchStat(updatedBatStat)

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
            dao.insertPlayerMatchStat(
                baseNsStat.copy(isOut = true, dismissalText = "${wicketType.label} b ${bowler.name}")
            )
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
        dao.insertPlayerMatchStat(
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

        dao.insertBallEvent(
            BallEventEntity(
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

        val maxWickets = (batters.size - 1).coerceIn(1, 10)
        val maxBalls = match.oversPerSide * 6
        val inningsEnded = newWickets >= maxWickets || newLegalBalls >= maxBalls

        if (match.currentInnings == 1 && inningsEnded) {
            updatedMatch = performInningsSwitch(updatedMatch)
        } else if (match.currentInnings == 2) {
            val firstInningsRuns = if (isHomeBatting) updatedMatch.awayRuns else updatedMatch.homeRuns
            val target = firstInningsRuns + 1
            if (newRuns >= target || inningsEnded) {
                updatedMatch = finalizeMatchInternal(updatedMatch)
            }
        }

        dao.updateMatch(updatedMatch)
        return Result.success(updatedMatch)
    }

    suspend fun undoLastBall(matchId: String): Result<MatchEntity> {
        val match = dao.getMatchById(matchId)
            ?: return Result.failure(IllegalStateException("Match not found."))
        val latest = dao.getLatestBallEvent(matchId)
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

        val stats = dao.getMatchStatsOnce(matchId).associateBy { it.playerId }
        stats[latest.strikerId]?.let { batStat ->
            val runsSub = if (latest.extraType == ExtraType.NONE.name || latest.extraType == ExtraType.NO_BALL.name) latest.runsScored else 0
            val ballsSub = if (latest.extraType != ExtraType.WIDE.name) 1 else 0
            dao.updatePlayerMatchStat(
                batStat.copy(
                    runs = (batStat.runs - runsSub).coerceAtLeast(0),
                    ballsFaced = (batStat.ballsFaced - ballsSub).coerceAtLeast(0),
                    fours = (batStat.fours - if (latest.isFour) 1 else 0).coerceAtLeast(0),
                    sixes = (batStat.sixes - if (latest.isSix) 1 else 0).coerceAtLeast(0),
                    isOut = if (latest.dismissedPlayerId == latest.strikerId) false else batStat.isOut,
                    dismissalText = if (latest.dismissedPlayerId == latest.strikerId) "not out" else batStat.dismissalText
                )
            )
        }

        stats[latest.bowlerId]?.let { bowlStat ->
            val bowlRunsSub = if (latest.extraType == ExtraType.BYE.name || latest.extraType == ExtraType.LEG_BYE.name) 0 else totalDeliveryRuns
            val bowlWktSub = if (latest.isWicket && latest.wicketType != WicketType.RUN_OUT.name) 1 else 0
            dao.updatePlayerMatchStat(
                bowlStat.copy(
                    oversBalls = (bowlStat.oversBalls - if (isLegalBall) 1 else 0).coerceAtLeast(0),
                    runsConceded = (bowlStat.runsConceded - bowlRunsSub).coerceAtLeast(0),
                    wickets = (bowlStat.wickets - bowlWktSub).coerceAtLeast(0)
                )
            )
        }

        dao.deleteBallEventById(latest.id)
        dao.updateMatch(updatedMatch)
        return Result.success(updatedMatch)
    }

    suspend fun switchInningsManually(matchId: String): Result<MatchEntity> {
        val match = dao.getMatchById(matchId)
            ?: return Result.failure(IllegalStateException("Match not found."))
        if (match.currentInnings != 1) {
            return Result.failure(IllegalStateException("Already in 2nd innings."))
        }
        val switched = performInningsSwitch(match)
        dao.updateMatch(switched)
        return Result.success(switched)
    }

    suspend fun finishMatchManually(matchId: String): Result<MatchEntity> {
        val match = dao.getMatchById(matchId)
            ?: return Result.failure(IllegalStateException("Match not found."))
        val finalized = finalizeMatchInternal(match)
        dao.updateMatch(finalized)
        return Result.success(finalized)
    }

    private suspend fun performInningsSwitch(match: MatchEntity): MatchEntity {
        val nextBatTeamId = match.bowlingTeamId ?: match.awayTeamId
        val nextBowlTeamId = match.battingTeamId ?: match.homeTeamId
        val batters = dao.getPlayersByTeamOnce(nextBatTeamId).sortedBy { it.jerseyNumber }
        val bowlers = dao.getPlayersByTeamOnce(nextBowlTeamId).sortedBy { it.jerseyNumber }
        val nextBowler = bowlers.firstOrNull {
            it.role == PlayerRole.BOWLER.name || it.role == PlayerRole.ALL_ROUNDER.name
        } ?: bowlers.firstOrNull()

        dao.insertNotification(
            NotificationEntity(
                id = "n_${UUID.randomUUID().toString().take(8)}",
                recipientUserId = "ALL",
                type = NotificationType.LIVE_UPDATE.name,
                title = "Innings Break — ${match.homeTeamName} vs ${match.awayTeamName}".take(120),
                body = "2nd Innings underway! Target set.".take(300),
                targetMatchId = match.id
            )
        )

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

    private suspend fun finalizeMatchInternal(match: MatchEntity): MatchEntity {
        val homeTeam = dao.getTeamById(match.homeTeamId)
        val awayTeam = dao.getTeamById(match.awayTeamId)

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
            when (winnerTeamId) {
                homeTeam.id -> {
                    dao.updateTeam(homeTeam.copy(wins = homeTeam.wins + 1))
                    dao.updateTeam(awayTeam.copy(losses = awayTeam.losses + 1))
                }
                awayTeam.id -> {
                    dao.updateTeam(awayTeam.copy(wins = awayTeam.wins + 1))
                    dao.updateTeam(homeTeam.copy(losses = homeTeam.losses + 1))
                }
                else -> {
                    dao.updateTeam(homeTeam.copy(draws = homeTeam.draws + 1))
                    dao.updateTeam(awayTeam.copy(draws = awayTeam.draws + 1))
                }
            }
        }

        val stats = dao.getMatchStatsOnce(match.id)
        for (st in stats) {
            val player = dao.getPlayerById(st.playerId) ?: continue
            val batted = st.ballsFaced > 0 || st.runs > 0 || st.isOut
            val isBest = st.wickets > player.bestBowlingWickets ||
                (st.wickets == player.bestBowlingWickets && st.runsConceded < player.bestBowlingRuns)
            val bestWkt = if (isBest) st.wickets else player.bestBowlingWickets
            val bestRuns = if (isBest) st.runsConceded else player.bestBowlingRuns

            dao.updatePlayer(
                player.copy(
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
            )
        }

        dao.insertNotification(
            NotificationEntity(
                id = "n_${UUID.randomUUID().toString().take(8)}",
                recipientUserId = "ALL",
                type = NotificationType.LIVE_UPDATE.name,
                title = "Match Result: $summary".take(120),
                body = "${match.homeTeamName} (${match.homeRuns}/${match.homeWickets}) vs ${match.awayTeamName} (${match.awayRuns}/${match.awayWickets})".take(300),
                targetMatchId = match.id
            )
        )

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

        dao.insertMessage(
            ChatMessageEntity(
                id = "msg_${UUID.randomUUID().toString().take(8)}",
                channelId = channelId,
                chatType = chatType.name,
                senderId = sender.id,
                senderName = senderHandle,
                senderRole = sender.role,
                teamTag = teamTag.take(80),
                text = resolvedText,
                imageUri = imageUri?.takeIf { it.isNotBlank() }?.take(500),
                isAnnouncement = isAnnouncement
            )
        )

        if (isAnnouncement) {
            dao.insertNotification(
                NotificationEntity(
                    id = "n_${UUID.randomUUID().toString().take(8)}",
                    recipientUserId = "ALL",
                    type = NotificationType.MESSAGE.name,
                    title = "Captain Announcement — $teamTag".take(120),
                    body = resolvedText.take(300),
                    targetChannelId = channelId
                )
            )
        }
        return Result.success(Unit)
    }

    suspend fun deleteMessage(messageId: String): Result<Unit> {
        dao.softDeleteMessage(messageId)
        return Result.success(Unit)
    }

    suspend fun reportMessage(
        reporter: UserEntity,
        message: ChatMessageEntity,
        reason: String
    ): Result<Unit> {
        dao.insertReport(
            ContentReportEntity(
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
        )
        return Result.success(Unit)
    }

    // --- Notifications ---

    suspend fun markNotificationRead(id: String): Result<Unit> {
        dao.markNotificationRead(id)
        return Result.success(Unit)
    }

    suspend fun markAllNotificationsRead(userId: String): Result<Unit> {
        dao.markAllNotificationsRead(userId)
        return Result.success(Unit)
    }

    // --- Admin & Team Deletion Management ---

    suspend fun updateUserRole(userId: String, newRole: UserRole): Result<Unit> {
        val user = dao.getUserById(userId)
            ?: return Result.failure(IllegalStateException("User not found."))
        dao.updateUser(user.copy(role = newRole.name))
        return Result.success(Unit)
    }

    suspend fun toggleUserSuspension(userId: String): Result<Unit> {
        val user = dao.getUserById(userId)
            ?: return Result.failure(IllegalStateException("User not found."))
        dao.updateUser(user.copy(isSuspended = !user.isSuspended))
        return Result.success(Unit)
    }

    suspend fun toggleTeamVerification(teamId: String): Result<Unit> {
        val team = dao.getTeamById(teamId)
            ?: return Result.failure(IllegalStateException("Team not found."))
        dao.updateTeam(team.copy(isVerified = !team.isVerified))
        return Result.success(Unit)
    }

    suspend fun toggleTeamSuspension(teamId: String): Result<Unit> {
        val team = dao.getTeamById(teamId)
            ?: return Result.failure(IllegalStateException("Team not found."))
        dao.updateTeam(team.copy(isSuspended = !team.isSuspended))
        return Result.success(Unit)
    }

    suspend fun deleteTeam(teamId: String): Result<Unit> {
        val nonCompletedMatchIds = dao.getNonCompletedMatchIdsForTeam(teamId)
        if (nonCompletedMatchIds.isNotEmpty()) {
            dao.deleteBallEventsByMatchIds(nonCompletedMatchIds)
            dao.deleteMatchStatsByMatchIds(nonCompletedMatchIds)
            dao.deleteMessagesByChannels(nonCompletedMatchIds)
            dao.deleteMatchesByIds(nonCompletedMatchIds)
        }
        dao.deleteMessagesByChannel(teamId)
        dao.deleteTeamJoinRequestsByTeamId(teamId)
        dao.clearTeamFromUsers(teamId)
        dao.deletePlayersByTeamId(teamId)
        dao.deleteTeamById(teamId)
        return Result.success(Unit)
    }

    suspend fun resolveReport(
        report: ContentReportEntity,
        deleteOffendingMessage: Boolean,
        suspendUser: Boolean,
        dismissOnly: Boolean
    ): Result<Unit> {
        if (deleteOffendingMessage) {
            dao.softDeleteMessage(report.targetMessageId)
        }
        if (suspendUser) {
            dao.getUserById(report.reportedUserId)?.let { user ->
                dao.updateUser(user.copy(isSuspended = true))
            }
        }
        val newStatus = if (dismissOnly) ReportStatus.DISMISSED.name else ReportStatus.RESOLVED.name
        dao.updateReportStatus(report.id, newStatus)
        return Result.success(Unit)
    }
}
