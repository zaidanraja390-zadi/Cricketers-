package com.example.data.repository

import com.example.data.local.DatabaseSeeder
import com.example.data.local.PasswordHasher
import com.example.data.local.PitchPulseDao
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import java.util.UUID

class CricketRepository(
    private val dao: PitchPulseDao,
    private val sessionManager: SessionManager
) {
    val currentUserId: Flow<String?> = sessionManager.currentUserId

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentUser: Flow<UserEntity?> = sessionManager.currentUserId.flatMapLatest { uid ->
        if (uid == null) flowOf(null) else dao.observeUserById(uid)
    }

    val allUsers: Flow<List<UserEntity>> = dao.observeAllUsers()
    val allTeams: Flow<List<TeamEntity>> = dao.observeAllTeams()
    val allPlayers: Flow<List<PlayerEntity>> = dao.observeAllPlayers()
    val allMatches: Flow<List<MatchEntity>> = dao.observeAllMatches()
    val allMatchStats: Flow<List<PlayerMatchStatEntity>> = dao.observeAllPlayerMatchStats()
    val allMessages: Flow<List<ChatMessageEntity>> = dao.observeAllMessages()
    val allReports: Flow<List<ContentReportEntity>> = dao.observeAllReports()
    val allTeamJoinRequests: Flow<List<TeamJoinRequestEntity>> = dao.observeAllTeamJoinRequests()

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentNotifications: Flow<List<NotificationEntity>> = sessionManager.currentUserId.flatMapLatest { uid ->
        if (uid == null) flowOf(emptyList()) else dao.observeNotificationsForUser(uid)
    }

    fun observeMatch(matchId: String): Flow<MatchEntity?> = dao.observeMatchById(matchId)
    fun observeBallEvents(matchId: String): Flow<List<BallEventEntity>> = dao.observeBallEventsForMatch(matchId)
    fun observeMatchStats(matchId: String): Flow<List<PlayerMatchStatEntity>> = dao.observeMatchStatsForMatch(matchId)
    fun observeMessages(channelId: String): Flow<List<ChatMessageEntity>> = dao.observeMessagesByChannel(channelId)

    suspend fun ensureSeeded() {
        DatabaseSeeder.seedIfEmpty(dao)
        val loggedInId = sessionManager.currentUserId.first()
        if (loggedInId != null && loggedInId in DatabaseSeeder.legacyBotUserIds) {
            sessionManager.setLoggedInUser(null)
        }
    }

    // --- Authentication & Registration ---

    suspend fun login(username: String, password: String): Result<UserEntity> {
        val cleanUsername = username.trim().removePrefix("@")
        if (cleanUsername.isBlank() || password.isBlank()) {
            return Result.failure(IllegalArgumentException("Username and password are required."))
        }
        val user = dao.getUserByUsername(cleanUsername)
            ?: return Result.failure(IllegalArgumentException("No account found for $cleanUsername."))
        if (user.isSuspended) {
            return Result.failure(IllegalStateException("This account is suspended by an administrator."))
        }
        if (user.passwordHash != PasswordHasher.hash(password)) {
            return Result.failure(IllegalArgumentException("Incorrect password."))
        }
        sessionManager.setLoggedInUser(user.id)
        return Result.success(user)
    }

    suspend fun register(
        name: String,
        email: String,
        username: String,
        password: String,
        role: UserRole,
        joinTeamId: String? = null
    ): Result<UserEntity> {
        val cleanName = name.trim()
        val cleanEmail = email.trim()
        val cleanUsername = username.trim().removePrefix("@")
        if (cleanName.length < 2) return Result.failure(IllegalArgumentException("Enter your full name."))
        if (!cleanEmail.contains("@") || !cleanEmail.substringAfter("@").contains(".")) {
            return Result.failure(IllegalArgumentException("Enter a valid email address."))
        }
        if (cleanUsername.length < 3) return Result.failure(IllegalArgumentException("Enter a username (at least 3 characters)."))
        if (cleanUsername.any { it.isWhitespace() }) return Result.failure(IllegalArgumentException("Username cannot contain spaces."))
        if (password.length < 6) return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        if (dao.getUserByEmail(cleanEmail) != null) {
            return Result.failure(IllegalArgumentException("An account with this email already exists."))
        }
        if (dao.getUserByUsername(cleanUsername) != null) {
            return Result.failure(IllegalArgumentException("An account with this username already exists."))
        }

        val uid = "usr_${UUID.randomUUID().toString().take(8)}"
        var assignedTeamId = joinTeamId
        var createdPlayerId: String? = null

        if (role == UserRole.PLAYER && !assignedTeamId.isNullOrBlank()) {
            val pid = "p_${UUID.randomUUID().toString().take(8)}"
            val existingPlayers = dao.getPlayersByTeamOnce(assignedTeamId)
            val nextJersey = ((existingPlayers.maxOfOrNull { it.jerseyNumber } ?: 10) + 1).coerceAtMost(99)
            val handle = "@$cleanUsername"
            dao.insertPlayer(
                PlayerEntity(
                    id = pid,
                    teamId = assignedTeamId,
                    userId = uid,
                    name = handle,
                    jerseyNumber = nextJersey,
                    role = PlayerRole.ALL_ROUNDER.name
                )
            )
            createdPlayerId = pid
        }

        val user = UserEntity(
            id = uid,
            name = cleanName,
            email = cleanEmail,
            username = cleanUsername,
            passwordHash = PasswordHasher.hash(password),
            role = role.name,
            teamId = assignedTeamId,
            playerId = createdPlayerId
        )
        dao.insertUser(user)
        sessionManager.setLoggedInUser(user.id)
        return Result.success(user)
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
        if (cleanName.length < 3) return Result.failure(IllegalArgumentException("Team name must be at least 3 characters."))
        if (cleanLocation.isBlank()) return Result.failure(IllegalArgumentException("Location is required."))

        val duplicate = dao.getTeamByName(cleanName)
        if (duplicate != null && duplicate.id != existingTeamId) {
            return Result.failure(IllegalArgumentException("Team name '$cleanName' is already taken."))
        }

        val initials = cleanName.split(" ").filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }.ifBlank { "CC" }

        val team = if (existingTeamId != null) {
            val current = dao.getTeamById(existingTeamId)
                ?: return Result.failure(IllegalStateException("Team not found."))
            current.copy(
                name = cleanName,
                location = cleanLocation,
                category = category.name,
                captainPhone = captainPhone.trim(),
                description = description.trim(),
                logoColorHex = logoColorHex,
                logoInitials = initials,
                logoUri = logoUri ?: current.logoUri
            )
        } else {
            val tid = "team_${UUID.randomUUID().toString().take(8)}"
            val captainHandle = "@${captain.username.removePrefix("@")}"
            TeamEntity(
                id = tid,
                name = cleanName,
                location = cleanLocation,
                category = category.name,
                captainId = captain.id,
                captainName = captainHandle,
                captainPhone = captainPhone.trim(),
                description = description.trim(),
                logoColorHex = logoColorHex,
                logoInitials = initials,
                logoUri = logoUri,
                isVerified = true
            )
        }

        dao.insertTeam(team)
        if (existingTeamId == null) {
            // Link captain to the new team and auto-register captain on squad
            val captainHandle = "@${captain.username.removePrefix("@")}"
            val captainPlayerId = captain.playerId ?: "p_${UUID.randomUUID().toString().take(8)}"
            dao.updateUser(captain.copy(teamId = team.id, playerId = captainPlayerId, role = UserRole.CAPTAIN.name))
            dao.insertPlayer(
                PlayerEntity(
                    id = captainPlayerId,
                    teamId = team.id,
                    userId = captain.id,
                    name = captainHandle,
                    jerseyNumber = 1,
                    role = PlayerRole.ALL_ROUNDER.name,
                    isAuthorizedScorer = true
                )
            )
            dao.insertMessage(
                ChatMessageEntity(
                    id = "msg_${UUID.randomUUID().toString().take(8)}",
                    channelId = team.id,
                    chatType = ChatType.TEAM.name,
                    senderId = captain.id,
                    senderName = captainHandle,
                    senderRole = UserRole.CAPTAIN.name,
                    teamTag = team.name,
                    text = "Welcome to ${team.name}! Team squad channel created.",
                    isAnnouncement = true
                )
            )
        }
        return Result.success(team)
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
        if (cleanName.length < 2) return Result.failure(IllegalArgumentException("Player name is required."))
        if (jerseyNumber !in 0..999) return Result.failure(IllegalArgumentException("Jersey number must be 0–999."))

        val existing = existingPlayerId?.let { dao.getPlayerById(it) }
        val player = existing?.copy(
            name = cleanName,
            jerseyNumber = jerseyNumber,
            role = role.name,
            battingStyle = battingStyle.trim().ifBlank { "Right-hand bat" },
            bowlingStyle = bowlingStyle.trim().ifBlank { "Right-arm medium" },
            photoUri = photoUri ?: existing.photoUri,
            isAuthorizedScorer = isAuthorizedScorer
        ) ?: PlayerEntity(
            id = "p_${UUID.randomUUID().toString().take(8)}",
            teamId = teamId,
            name = cleanName,
            jerseyNumber = jerseyNumber,
            role = role.name,
            battingStyle = battingStyle.trim().ifBlank { "Right-hand bat" },
            bowlingStyle = bowlingStyle.trim().ifBlank { "Right-arm medium" },
            photoUri = photoUri,
            isAuthorizedScorer = isAuthorizedScorer
        )
        dao.insertPlayer(player)
        return Result.success(player)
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
        if (targetUser.teamId != null) {
            return Result.failure(IllegalStateException("@$targetHandle is already part of a team."))
        }
        if (dao.getPendingJoinRequest(team.id, targetUser.id) != null) {
            return Result.failure(IllegalStateException("A join request is already pending for @$targetHandle."))
        }

        val captainHandle = captain.username.removePrefix("@")
        val now = System.currentTimeMillis()
        val request = TeamJoinRequestEntity(
            id = "tjr_${UUID.randomUUID().toString().take(8)}",
            teamId = team.id,
            teamName = team.name,
            teamLocation = team.location,
            teamCategory = team.category,
            captainId = captain.id,
            captainUsername = "@$captainHandle",
            playerUserId = targetUser.id,
            playerUsername = "@$targetHandle",
            status = JoinRequestStatus.PENDING.name,
            message = message.trim().ifBlank { "Join ${team.name}!" },
            createdAt = now,
            updatedAt = now
        )
        dao.insertTeamJoinRequest(request)

        dao.insertNotification(
            NotificationEntity(
                id = "not_${UUID.randomUUID().toString().take(8)}",
                recipientUserId = targetUser.id,
                type = NotificationType.TEAM_INVITE.name,
                title = "Team Request from ${team.name}",
                body = "@$captainHandle invited you to join ${team.name} (${team.location}).",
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

        val latestUser = dao.getUserById(playerUser.id)
            ?: return Result.failure(IllegalStateException("Player account not found."))
        val playerHandle = "@${latestUser.username.removePrefix("@")}"

        if (accept) {
            if (latestUser.teamId != null) {
                return Result.failure(IllegalStateException("You are already in a team."))
            }
            val team = dao.getTeamById(request.teamId)
                ?: return Result.failure(IllegalStateException("This team no longer exists."))

            val existingPlayers = dao.getPlayersByTeamOnce(team.id)
            val usedJerseys = existingPlayers.map { it.jerseyNumber }.toSet()
            var nextJersey = (existingPlayers.maxOfOrNull { it.jerseyNumber } ?: 10) + 1
            while (nextJersey in usedJerseys && nextJersey < 999) {
                nextJersey++
            }
            val pid = latestUser.playerId ?: "p_${UUID.randomUUID().toString().take(8)}"

            dao.insertPlayer(
                PlayerEntity(
                    id = pid,
                    teamId = team.id,
                    userId = latestUser.id,
                    name = playerHandle,
                    jerseyNumber = nextJersey.coerceIn(1, 999),
                    role = PlayerRole.ALL_ROUNDER.name
                )
            )
            dao.updateUser(latestUser.copy(teamId = team.id, playerId = pid))

            val updated = request.copy(
                status = JoinRequestStatus.ACCEPTED.name,
                updatedAt = System.currentTimeMillis()
            )
            dao.updateTeamJoinRequest(updated)

            dao.insertNotification(
                NotificationEntity(
                    id = "not_${UUID.randomUUID().toString().take(8)}",
                    recipientUserId = request.captainId,
                    type = NotificationType.ACCEPTED.name,
                    title = "Player Joined ${team.name}",
                    body = "$playerHandle accepted your request and joined ${team.name}."
                )
            )
            return Result.success(updated)
        } else {
            val updated = request.copy(
                status = JoinRequestStatus.DECLINED.name,
                updatedAt = System.currentTimeMillis()
            )
            dao.updateTeamJoinRequest(updated)

            dao.insertNotification(
                NotificationEntity(
                    id = "not_${UUID.randomUUID().toString().take(8)}",
                    recipientUserId = request.captainId,
                    type = NotificationType.REJECTED.name,
                    title = "Team Request Declined",
                    body = "$playerHandle declined the invitation to join ${request.teamName}."
                )
            )
            return Result.success(updated)
        }
    }

    suspend fun cancelTeamJoinRequest(requestId: String, captainUser: UserEntity): Result<Unit> {
        val request = dao.getTeamJoinRequestById(requestId)
            ?: return Result.failure(IllegalStateException("Request not found."))
        if (request.captainId != captainUser.id && captainUser.role != UserRole.ADMIN.name) {
            return Result.failure(IllegalStateException("Only the requesting captain can cancel this invite."))
        }
        if (request.status == JoinRequestStatus.PENDING.name) {
            dao.updateTeamJoinRequest(
                request.copy(
                    status = JoinRequestStatus.CANCELLED.name,
                    updatedAt = System.currentTimeMillis()
                )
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
        if (cleanVenue.isBlank()) return Result.failure(IllegalArgumentException("Venue is required."))

        val matchId = "match_${UUID.randomUUID().toString().take(8)}"
        val match = MatchEntity(
            id = matchId,
            homeTeamId = challengerTeam.id,
            awayTeamId = opponentTeam.id,
            homeTeamName = challengerTeam.name,
            awayTeamName = opponentTeam.name,
            proposerCaptainId = proposerUser.id,
            status = MatchStatus.PENDING.name,
            format = format.name,
            oversPerSide = oversPerSide.coerceIn(2, 50),
            scheduledAtMillis = scheduledAtMillis,
            venue = cleanVenue,
            proposalNote = note.trim(),
            lastCounterByTeamName = challengerTeam.name,
            authorizedScorerIdsCsv = "${challengerTeam.captainId},${opponentTeam.captainId}"
        )
        dao.insertMatch(match)

        // Seed opening match chat message
        dao.insertMessage(
            ChatMessageEntity(
                id = "msg_${UUID.randomUUID().toString().take(8)}",
                channelId = matchId,
                chatType = ChatType.MATCH.name,
                senderId = proposerUser.id,
                senderName = "@${proposerUser.username.removePrefix("@")}",
                senderRole = proposerUser.role,
                teamTag = challengerTeam.name,
                text = "Match Challenge Sent (${format.label} at $cleanVenue): ${note.trim().ifBlank { "Let's play!" }}"
            )
        )

        // Notify opponent captain
        dao.insertNotification(
            NotificationEntity(
                id = "not_${UUID.randomUUID().toString().take(8)}",
                recipientUserId = opponentTeam.captainId,
                type = NotificationType.INVITE.name,
                title = "Match Challenge from ${challengerTeam.name}",
                body = "${format.label} proposed at $cleanVenue.",
                targetMatchId = matchId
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

        val updated = match.copy(
            status = newStatus.name,
            venue = counterVenue?.trim()?.takeIf { it.isNotBlank() } ?: match.venue,
            oversPerSide = counterOvers?.coerceIn(2, 50) ?: match.oversPerSide,
            scheduledAtMillis = counterDateMillis ?: match.scheduledAtMillis,
            proposalNote = note.trim().ifBlank { match.proposalNote },
            lastCounterByTeamName = actorTeamName,
            updatedAt = System.currentTimeMillis()
        )
        dao.updateMatch(updated)

        val chatNote = when (newStatus) {
            MatchStatus.ACCEPTED -> "Match confirmed! Looking forward to seeing ${match.homeTeamName} vs ${match.awayTeamName} at ${updated.venue}."
            MatchStatus.REJECTED -> "Declined match invitation. ${note.trim()}"
            MatchStatus.NEGOTIATING -> "Counter-proposal from $actorTeamName: ${updated.oversPerSide} overs at ${updated.venue}. ${note.trim()}"
            else -> note.trim()
        }
        if (chatNote.isNotBlank()) {
            dao.insertMessage(
                ChatMessageEntity(
                    id = "msg_${UUID.randomUUID().toString().take(8)}",
                    channelId = matchId,
                    chatType = ChatType.MATCH.name,
                    senderId = actor.id,
                    senderName = "@${actor.username.removePrefix("@")}",
                    senderRole = actor.role,
                    teamTag = actorTeamName,
                    text = chatNote
                )
            )
        }

        val notifType = when (newStatus) {
            MatchStatus.ACCEPTED -> NotificationType.ACCEPTED
            MatchStatus.REJECTED -> NotificationType.REJECTED
            else -> NotificationType.NEGOTIATED
        }
        val homeTeam = dao.getTeamById(match.homeTeamId)
        val awayTeam = dao.getTeamById(match.awayTeamId)
        listOfNotNull(homeTeam?.captainId, awayTeam?.captainId)
            .filter { it != actor.id }
            .forEach { recipientId ->
                dao.insertNotification(
                    NotificationEntity(
                        id = "not_${UUID.randomUUID().toString().take(8)}",
                        recipientUserId = recipientId,
                        type = notifType.name,
                        title = "${match.homeTeamName} vs ${match.awayTeamName}: ${newStatus.label}",
                        body = chatNote.take(120),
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

        val updated = match.copy(
            status = if (cancel) MatchStatus.CANCELLED.name else MatchStatus.ACCEPTED.name,
            venue = newVenue.trim().ifBlank { match.venue },
            scheduledAtMillis = newTimeMillis,
            proposalNote = reason.trim().ifBlank { match.proposalNote },
            updatedAt = System.currentTimeMillis()
        )
        dao.updateMatch(updated)

        val actorHandle = "@${actor.username.removePrefix("@")}"
        val msgText = if (cancel) {
            "Match cancelled by $actorHandle. ${reason.trim()}"
        } else {
            "Schedule updated by $actorHandle: Venue ${updated.venue}. ${reason.trim()}"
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
                text = msgText
            )
        )
        dao.insertNotification(
            NotificationEntity(
                id = "not_${UUID.randomUUID().toString().take(8)}",
                recipientUserId = "ALL",
                type = NotificationType.SCHEDULE_CHANGE.name,
                title = if (cancel) "Match Cancelled" else "Match Rescheduled",
                body = "${match.homeTeamName} vs ${match.awayTeamName}: $msgText",
                targetMatchId = matchId
            )
        )
        return Result.success(updated)
    }

    // --- Digital Toss & Match Initialization ---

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

        val batters = dao.getPlayersByTeamOnce(battingTeamId)
        val bowlers = dao.getPlayersByTeamOnce(bowlingTeamId)
        val striker = batters.getOrNull(0)
        val nonStriker = batters.getOrNull(1)
        val bowler = bowlers.firstOrNull {
            it.role == PlayerRole.BOWLER.name || it.role == PlayerRole.ALL_ROUNDER.name
        } ?: bowlers.firstOrNull()

        val updated = match.copy(
            status = MatchStatus.LIVE.name,
            tossWinnerTeamId = tossWinnerTeamId,
            tossWinnerName = winnerName,
            tossDecision = tossDecision.name,
            currentInnings = 1,
            battingTeamId = battingTeamId,
            bowlingTeamId = bowlingTeamId,
            strikerPlayerId = striker?.id,
            nonStrikerPlayerId = nonStriker?.id,
            currentBowlerPlayerId = bowler?.id,
            updatedAt = System.currentTimeMillis()
        )
        dao.updateMatch(updated)

        dao.insertNotification(
            NotificationEntity(
                id = "not_${UUID.randomUUID().toString().take(8)}",
                recipientUserId = "ALL",
                type = NotificationType.TOSS.name,
                title = "Toss Result: $winnerName won & chose ${tossDecision.label}",
                body = "${match.homeTeamName} vs ${match.awayTeamName} is now LIVE!",
                targetMatchId = matchId
            )
        )
        return Result.success(updated)
    }

    // --- Live Cricket Scoring Engine ---

    suspend fun updateActivePlayers(
        matchId: String,
        strikerId: String?,
        nonStrikerId: String?,
        bowlerId: String?
    ): Result<Unit> {
        val match = dao.getMatchById(matchId) ?: return Result.failure(IllegalStateException("Match not found."))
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
        val batters = dao.getPlayersByTeamOnce(battingTeamId)
        val bowlers = dao.getPlayersByTeamOnce(bowlingTeamId)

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
        val newWickets = currentWickets + if (isWicket) 1 else 0

        val dismissedPlayer = if (isWicket) {
            if (dismissedStriker || nonStriker == null) striker else nonStriker
        } else null

        val opponentName = if (isHomeBatting) match.awayTeamName else match.homeTeamName

        // Update Striker Match Stat
        val existingBatStat = dao.getMatchStatForPlayer(matchId, striker.id) ?: PlayerMatchStatEntity(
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

        if (isWicket && dismissedPlayer != null && dismissedPlayer.id != striker.id) {
            val nonStrikerStat = dao.getMatchStatForPlayer(matchId, dismissedPlayer.id) ?: PlayerMatchStatEntity(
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
                nonStrikerStat.copy(isOut = true, dismissalText = "${wicketType.label} b ${bowler.name}")
            )
        }

        // Update Bowler Match Stat
        val existingBowlStat = dao.getMatchStatForPlayer(matchId, bowler.id) ?: PlayerMatchStatEntity(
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
            existingBowlStat.copy(
                oversBalls = existingBowlStat.oversBalls + if (isLegalBall) 1 else 0,
                runsConceded = existingBowlStat.runsConceded + bowlerRunsToAdd,
                wickets = existingBowlStat.wickets + bowlerWicketToAdd
            )
        )

        // Build commentary
        val commentary = buildString {
            append("${overNumber}.${ballInOver}: ")
            append("${bowler.name} to ${striker.name}, ")
            when {
                isWicket -> append("OUT! ${wicketType.label} — ${dismissedPlayer?.name ?: striker.name} departs!")
                isSix -> append("SIX! Launched high and handsome over the boundary!")
                isFour -> append("FOUR! Cracked cleanly to the ropes!")
                extraType != ExtraType.NONE -> append("${extraType.label} (+$totalDeliveryRuns runs)")
                runsScored == 0 -> append("dot ball, tight line.")
                else -> append("$runsScored ${if (runsScored == 1) "run" else "runs"}.")
            }
        }

        dao.insertBallEvent(
            BallEventEntity(
                id = "be_${UUID.randomUUID().toString().take(8)}",
                matchId = matchId,
                inningsNumber = match.currentInnings,
                overNumber = overNumber,
                ballInOver = ballInOver,
                battingTeamId = battingTeamId,
                bowlingTeamId = bowlingTeamId,
                strikerId = striker.id,
                strikerName = striker.name,
                nonStrikerId = nonStriker?.id ?: "",
                bowlerId = bowler.id,
                bowlerName = bowler.name,
                runsScored = runsScored,
                extraRuns = penaltyExtra,
                extraType = extraType.name,
                isFour = isFour,
                isSix = isSix,
                isWicket = isWicket,
                wicketType = wicketType.name,
                dismissedPlayerId = dismissedPlayer?.id,
                dismissedPlayerName = dismissedPlayer?.name,
                commentary = commentary
            )
        )

        // Determine next striker / non-striker after wicket & strike rotation
        val statsNow = dao.getMatchStatsOnce(matchId)
        val outIds = statsNow.filter { it.isOut }.map { it.playerId }.toSet()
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
        val match = dao.getMatchById(matchId) ?: return Result.failure(IllegalStateException("Match not found."))
        val latest = dao.getLatestBallEvent(matchId) ?: return Result.failure(IllegalStateException("No ball events to undo."))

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

        dao.getMatchStatForPlayer(matchId, latest.strikerId)?.let { batStat ->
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

        dao.getMatchStatForPlayer(matchId, latest.bowlerId)?.let { bowlStat ->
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
        val match = dao.getMatchById(matchId) ?: return Result.failure(IllegalStateException("Match not found."))
        if (match.currentInnings != 1) return Result.failure(IllegalStateException("Already in 2nd innings."))
        val switched = performInningsSwitch(match)
        dao.updateMatch(switched)
        return Result.success(switched)
    }

    suspend fun finishMatchManually(matchId: String): Result<MatchEntity> {
        val match = dao.getMatchById(matchId) ?: return Result.failure(IllegalStateException("Match not found."))
        val finalized = finalizeMatchInternal(match)
        dao.updateMatch(finalized)
        return Result.success(finalized)
    }

    private suspend fun performInningsSwitch(match: MatchEntity): MatchEntity {
        val nextBatTeamId = match.bowlingTeamId ?: match.awayTeamId
        val nextBowlTeamId = match.battingTeamId ?: match.homeTeamId
        val batters = dao.getPlayersByTeamOnce(nextBatTeamId)
        val bowlers = dao.getPlayersByTeamOnce(nextBowlTeamId)
        val nextBowler = bowlers.firstOrNull {
            it.role == PlayerRole.BOWLER.name || it.role == PlayerRole.ALL_ROUNDER.name
        } ?: bowlers.firstOrNull()

        dao.insertNotification(
            NotificationEntity(
                id = "not_${UUID.randomUUID().toString().take(8)}",
                recipientUserId = "ALL",
                type = NotificationType.LIVE_UPDATE.name,
                title = "Innings Break — ${match.homeTeamName} vs ${match.awayTeamName}",
                body = "2nd Innings underway! Target set.",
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

        // Update Team W/L/D records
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

        // Roll up match stats into career player stats
        val stats = dao.getMatchStatsOnce(match.id)
        stats.forEach { st ->
            val player = dao.getPlayerById(st.playerId) ?: return@forEach
            val batted = st.ballsFaced > 0 || st.runs > 0 || st.isOut
            val bestWkt = if (st.wickets > player.bestBowlingWickets ||
                (st.wickets == player.bestBowlingWickets && st.runsConceded < player.bestBowlingRuns)
            ) st.wickets else player.bestBowlingWickets
            val bestRuns = if (st.wickets > player.bestBowlingWickets ||
                (st.wickets == player.bestBowlingWickets && st.runsConceded < player.bestBowlingRuns)
            ) st.runsConceded else player.bestBowlingRuns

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
                id = "not_${UUID.randomUUID().toString().take(8)}",
                recipientUserId = "ALL",
                type = NotificationType.LIVE_UPDATE.name,
                title = "Match Result: $summary",
                body = "${match.homeTeamName} (${match.homeRuns}/${match.homeWickets}) vs ${match.awayTeamName} (${match.awayRuns}/${match.awayWickets})",
                targetMatchId = match.id
            )
        )

        return match.copy(
            status = MatchStatus.COMPLETED.name,
            winnerTeamId = winnerTeamId,
            resultSummary = summary,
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
        val msg = ChatMessageEntity(
            id = "msg_${UUID.randomUUID().toString().take(8)}",
            channelId = channelId,
            chatType = chatType.name,
            senderId = sender.id,
            senderName = "@${sender.username.removePrefix("@")}",
            senderRole = sender.role,
            teamTag = teamTag,
            text = cleanText.ifBlank { "Shared a photo" },
            imageUri = imageUri,
            isAnnouncement = isAnnouncement
        )
        dao.insertMessage(msg)

        if (isAnnouncement) {
            dao.insertNotification(
                NotificationEntity(
                    id = "not_${UUID.randomUUID().toString().take(8)}",
                    recipientUserId = "ALL",
                    type = NotificationType.MESSAGE.name,
                    title = "Captain Announcement — $teamTag",
                    body = cleanText.take(120),
                    targetChannelId = channelId
                )
            )
        }
        return Result.success(Unit)
    }

    suspend fun deleteMessage(messageId: String) {
        dao.softDeleteMessage(messageId)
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
                reporterName = "@${reporter.username.removePrefix("@")}",
                targetMessageId = message.id,
                targetChannelId = message.channelId,
                targetText = message.text,
                reportedUserId = message.senderId,
                reportedUserName = message.senderName,
                reason = reason.trim().ifBlank { "Inappropriate content" },
                status = ReportStatus.OPEN.name
            )
        )
        return Result.success(Unit)
    }

    // --- Notifications ---

    suspend fun markNotificationRead(id: String) = dao.markNotificationRead(id)
    suspend fun markAllNotificationsRead(userId: String) = dao.markAllNotificationsRead(userId)

    // --- Admin Management ---

    suspend fun updateUserRole(userId: String, newRole: UserRole) {
        dao.getUserById(userId)?.let { dao.updateUser(it.copy(role = newRole.name)) }
    }

    suspend fun toggleUserSuspension(userId: String) {
        dao.getUserById(userId)?.let { dao.updateUser(it.copy(isSuspended = !it.isSuspended)) }
    }

    suspend fun toggleTeamVerification(teamId: String) {
        dao.getTeamById(teamId)?.let { dao.updateTeam(it.copy(isVerified = !it.isVerified)) }
    }

    suspend fun toggleTeamSuspension(teamId: String) {
        dao.getTeamById(teamId)?.let { dao.updateTeam(it.copy(isSuspended = !it.isSuspended)) }
    }

    suspend fun deleteTeam(teamId: String) {
        val pendingOrLiveMatchIds = dao.getNonCompletedMatchIdsForTeam(teamId)
        if (pendingOrLiveMatchIds.isNotEmpty()) {
            dao.deleteBallEventsByMatchIds(pendingOrLiveMatchIds)
            dao.deleteMatchStatsByMatchIds(pendingOrLiveMatchIds)
            dao.deleteMessagesByChannels(pendingOrLiveMatchIds)
            dao.deleteMatchesByIds(pendingOrLiveMatchIds)
        }
        dao.deleteTeamJoinRequestsByTeamId(teamId)
        dao.deleteMessagesByChannel(teamId)
        dao.deletePlayersByTeamId(teamId)
        dao.clearTeamFromUsers(teamId)
        dao.deleteTeamById(teamId)
    }

    suspend fun resolveReport(report: ContentReportEntity, deleteOffendingMessage: Boolean, suspendUser: Boolean, dismissOnly: Boolean) {
        if (deleteOffendingMessage) {
            dao.softDeleteMessage(report.targetMessageId)
        }
        if (suspendUser) {
            dao.getUserById(report.reportedUserId)?.let {
                dao.updateUser(it.copy(isSuspended = true))
            }
        }
        dao.updateReportStatus(
            report.id,
            if (dismissOnly) ReportStatus.DISMISSED.name else ReportStatus.RESOLVED.name
        )
    }
}
