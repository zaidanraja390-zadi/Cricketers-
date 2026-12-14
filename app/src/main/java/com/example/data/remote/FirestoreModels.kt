package com.example.data.remote

import androidx.annotation.Keep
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
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

inline fun <reified T : Enum<T>> safeEnumName(raw: String?, default: T): String {
    if (raw.isNullOrBlank()) return default.name
    return enumValues<T>().firstOrNull { it.name == raw }?.name ?: default.name
}

@Keep
@IgnoreExtraProperties
data class FirestoreUserDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val email: String = "",
    val username: String = "",
    val role: String = UserRole.PLAYER.name,
    val teamId: String? = null,
    val playerId: String? = null,
    val avatarUri: String? = null,
    val suspended: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(publicOverride: UserEntity? = null): UserEntity = UserEntity(
        id = userId.ifBlank { id },
        name = name,
        email = email,
        username = username,
        passwordHash = "",
        role = safeEnumName(publicOverride?.role ?: role, UserRole.PLAYER),
        teamId = if (publicOverride != null) publicOverride.teamId else teamId,
        playerId = if (publicOverride != null) publicOverride.playerId else playerId,
        avatarUri = avatarUri,
        isSuspended = publicOverride?.isSuspended ?: suspended,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestorePublicProfileDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val role: String = UserRole.PLAYER.name,
    val visibility: String = "PUBLIC",
    val suspended: Boolean = false,
    val teamId: String? = null,
    val teamName: String? = null,
    val playerId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): UserEntity = UserEntity(
        id = userId.ifBlank { id },
        name = "",
        email = "",
        username = username,
        passwordHash = "",
        role = safeEnumName(role, UserRole.PLAYER),
        teamId = teamId,
        playerId = playerId,
        avatarUri = null,
        isSuspended = suspended,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreTeamDto(
    @DocumentId val id: String = "",
    val name: String = "",
    val location: String = "",
    val category: String = TeamCategory.T20.name,
    val captainId: String = "",
    val captainName: String = "",
    val captainPhone: String = "",
    val description: String = "",
    val logoColorHex: Long = 0xFF0D4A2E,
    val logoInitials: String = "CC",
    val logoUri: String? = null,
    val verified: Boolean = true,
    val suspended: Boolean = false,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val visibility: String = "PUBLIC",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): TeamEntity = TeamEntity(
        id = id,
        name = name,
        location = location,
        category = safeEnumName(category, TeamCategory.T20),
        captainId = captainId,
        captainName = captainName,
        captainPhone = captainPhone,
        description = description,
        logoColorHex = logoColorHex,
        logoInitials = logoInitials,
        logoUri = logoUri,
        isVerified = verified,
        isSuspended = suspended,
        wins = wins,
        losses = losses,
        draws = draws,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestorePlayerDto(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val captainId: String = "",
    val userId: String? = null,
    val name: String = "",
    val jerseyNumber: Int = 0,
    val role: String = PlayerRole.BATSMAN.name,
    val battingStyle: String = "Right-hand bat",
    val bowlingStyle: String = "Right-arm medium",
    val photoUri: String? = null,
    val authorizedScorer: Boolean = false,
    val matchesPlayed: Int = 0,
    val totalRuns: Int = 0,
    val ballsFaced: Int = 0,
    val fours: Int = 0,
    val sixes: Int = 0,
    val inningsBatted: Int = 0,
    val notOuts: Int = 0,
    val highScore: Int = 0,
    val wickets: Int = 0,
    val oversBowledBalls: Int = 0,
    val runsConceded: Int = 0,
    val bestBowlingWickets: Int = 0,
    val bestBowlingRuns: Int = 0,
    val visibility: String = "PUBLIC",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): PlayerEntity = PlayerEntity(
        id = id,
        teamId = teamId,
        userId = userId,
        name = name,
        jerseyNumber = jerseyNumber,
        role = safeEnumName(role, PlayerRole.BATSMAN),
        battingStyle = battingStyle,
        bowlingStyle = bowlingStyle,
        photoUri = photoUri,
        isAuthorizedScorer = authorizedScorer,
        matchesPlayed = matchesPlayed,
        totalRuns = totalRuns,
        ballsFaced = ballsFaced,
        fours = fours,
        sixes = sixes,
        inningsBatted = inningsBatted,
        notOuts = notOuts,
        highScore = highScore,
        wickets = wickets,
        oversBowledBalls = oversBowledBalls,
        runsConceded = runsConceded,
        bestBowlingWickets = bestBowlingWickets,
        bestBowlingRuns = bestBowlingRuns
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreTeamJoinRequestDto(
    @DocumentId val id: String = "",
    val teamId: String = "",
    val teamName: String = "",
    val teamLocation: String = "",
    val teamCategory: String = TeamCategory.T20.name,
    val captainId: String = "",
    val captainUsername: String = "",
    val playerUserId: String = "",
    val playerUsername: String = "",
    val participantUids: List<String> = emptyList(),
    val status: String = JoinRequestStatus.PENDING.name,
    val message: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): TeamJoinRequestEntity = TeamJoinRequestEntity(
        id = id,
        teamId = teamId,
        teamName = teamName,
        teamLocation = teamLocation,
        teamCategory = safeEnumName(teamCategory, TeamCategory.T20),
        captainId = captainId,
        captainUsername = captainUsername,
        playerUserId = playerUserId,
        playerUsername = playerUsername,
        status = safeEnumName(status, JoinRequestStatus.PENDING),
        message = message,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
        updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreMatchDto(
    @DocumentId val id: String = "",
    val homeTeamId: String = "",
    val awayTeamId: String = "",
    val homeTeamName: String = "",
    val awayTeamName: String = "",
    val proposerCaptainId: String = "",
    val captainUids: List<String> = emptyList(),
    val scorerUids: List<String> = emptyList(),
    val status: String = MatchStatus.PENDING.name,
    val format: String = MatchFormat.T20.name,
    val oversPerSide: Int = 20,
    val scheduledAtMillis: Long = 0L,
    val venue: String = "",
    val proposalNote: String = "",
    val lastCounterByTeamName: String = "",
    val tossWinnerTeamId: String? = null,
    val tossWinnerName: String? = null,
    val tossDecision: String? = null,
    val currentInnings: Int = 1,
    val battingTeamId: String? = null,
    val bowlingTeamId: String? = null,
    val homeRuns: Int = 0,
    val homeWickets: Int = 0,
    val homeLegalBalls: Int = 0,
    val awayRuns: Int = 0,
    val awayWickets: Int = 0,
    val awayLegalBalls: Int = 0,
    val strikerPlayerId: String? = null,
    val nonStrikerPlayerId: String? = null,
    val currentBowlerPlayerId: String? = null,
    val authorizedScorerIdsCsv: String = "",
    val winnerTeamId: String? = null,
    val resultSummary: String? = null,
    val visibility: String = "PUBLIC",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): MatchEntity = MatchEntity(
        id = id,
        homeTeamId = homeTeamId,
        awayTeamId = awayTeamId,
        homeTeamName = homeTeamName,
        awayTeamName = awayTeamName,
        proposerCaptainId = proposerCaptainId,
        status = safeEnumName(status, MatchStatus.PENDING),
        format = safeEnumName(format, MatchFormat.T20),
        oversPerSide = oversPerSide,
        scheduledAtMillis = scheduledAtMillis,
        venue = venue,
        proposalNote = proposalNote,
        lastCounterByTeamName = lastCounterByTeamName,
        tossWinnerTeamId = tossWinnerTeamId,
        tossWinnerName = tossWinnerName,
        tossDecision = tossDecision?.let { safeEnumName(it, TossDecision.BAT) },
        currentInnings = currentInnings,
        battingTeamId = battingTeamId,
        bowlingTeamId = bowlingTeamId,
        homeRuns = homeRuns,
        homeWickets = homeWickets,
        homeLegalBalls = homeLegalBalls,
        awayRuns = awayRuns,
        awayWickets = awayWickets,
        awayLegalBalls = awayLegalBalls,
        strikerPlayerId = strikerPlayerId,
        nonStrikerPlayerId = nonStrikerPlayerId,
        currentBowlerPlayerId = currentBowlerPlayerId,
        authorizedScorerIdsCsv = authorizedScorerIdsCsv,
        winnerTeamId = winnerTeamId,
        resultSummary = resultSummary,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
        updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreBallEventDto(
    @DocumentId val id: String = "",
    val matchId: String = "",
    val scorerUid: String = "",
    val inningsNumber: Int = 1,
    val overNumber: Int = 0,
    val ballInOver: Int = 1,
    val battingTeamId: String = "",
    val bowlingTeamId: String = "",
    val strikerId: String = "",
    val strikerName: String = "",
    val nonStrikerId: String = "",
    val bowlerId: String = "",
    val bowlerName: String = "",
    val runsScored: Int = 0,
    val extraRuns: Int = 0,
    val extraType: String = ExtraType.NONE.name,
    val four: Boolean = false,
    val six: Boolean = false,
    val wicket: Boolean = false,
    val wicketType: String = WicketType.NONE.name,
    val dismissedPlayerId: String? = null,
    val dismissedPlayerName: String? = null,
    val commentary: String = "",
    val visibility: String = "PUBLIC",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toDomain(): BallEventEntity = BallEventEntity(
        id = id,
        matchId = matchId,
        inningsNumber = inningsNumber,
        overNumber = overNumber,
        ballInOver = ballInOver,
        battingTeamId = battingTeamId,
        bowlingTeamId = bowlingTeamId,
        strikerId = strikerId,
        strikerName = strikerName,
        nonStrikerId = nonStrikerId,
        bowlerId = bowlerId,
        bowlerName = bowlerName,
        runsScored = runsScored,
        extraRuns = extraRuns,
        extraType = safeEnumName(extraType, ExtraType.NONE),
        isFour = four,
        isSix = six,
        isWicket = wicket,
        wicketType = safeEnumName(wicketType, WicketType.NONE),
        dismissedPlayerId = dismissedPlayerId,
        dismissedPlayerName = dismissedPlayerName,
        commentary = commentary,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestorePlayerMatchStatDto(
    @DocumentId val id: String = "",
    val matchId: String = "",
    val playerId: String = "",
    val teamId: String = "",
    val playerName: String = "",
    val inningsNumber: Int = 1,
    val runs: Int = 0,
    val ballsFaced: Int = 0,
    val fours: Int = 0,
    val sixes: Int = 0,
    val out: Boolean = false,
    val dismissalText: String = "not out",
    val oversBalls: Int = 0,
    val runsConceded: Int = 0,
    val wickets: Int = 0,
    val matchDateMillis: Long = 0L,
    val opponentName: String = "",
    val visibility: String = "PUBLIC",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): PlayerMatchStatEntity = PlayerMatchStatEntity(
        id = id,
        matchId = matchId,
        playerId = playerId,
        teamId = teamId,
        playerName = playerName,
        inningsNumber = inningsNumber,
        runs = runs,
        ballsFaced = ballsFaced,
        fours = fours,
        sixes = sixes,
        isOut = out,
        dismissalText = dismissalText,
        oversBalls = oversBalls,
        runsConceded = runsConceded,
        wickets = wickets,
        matchDateMillis = matchDateMillis,
        opponentName = opponentName
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreChatMessageDto(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val chatType: String = ChatType.TEAM.name,
    val senderId: String = "",
    val senderName: String = "",
    val senderRole: String = UserRole.PLAYER.name,
    val teamTag: String = "",
    val text: String = "",
    val imageUri: String? = null,
    val announcement: Boolean = false,
    val deleted: Boolean = false,
    val visibility: String = "PUBLIC",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): ChatMessageEntity = ChatMessageEntity(
        id = id,
        channelId = channelId,
        chatType = safeEnumName(chatType, ChatType.TEAM),
        senderId = senderId,
        senderName = senderName,
        senderRole = safeEnumName(senderRole, UserRole.PLAYER),
        teamTag = teamTag,
        text = text,
        imageUri = imageUri,
        isAnnouncement = announcement,
        isDeleted = deleted,
        timestamp = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreNotificationDto(
    @DocumentId val id: String = "",
    val recipientUserId: String = "",
    val senderId: String = "",
    val type: String = NotificationType.INVITE.name,
    val title: String = "",
    val body: String = "",
    val targetMatchId: String? = null,
    val targetChannelId: String? = null,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toDomain(): NotificationEntity = NotificationEntity(
        id = id,
        recipientUserId = recipientUserId,
        type = safeEnumName(type, NotificationType.INVITE),
        title = title,
        body = body,
        targetMatchId = targetMatchId,
        targetChannelId = targetChannelId,
        isRead = read,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreContentReportDto(
    @DocumentId val id: String = "",
    val reporterUserId: String = "",
    val reporterName: String = "",
    val targetMessageId: String = "",
    val targetChannelId: String = "",
    val targetText: String = "",
    val reportedUserId: String = "",
    val reportedUserName: String = "",
    val reason: String = "",
    val status: String = ReportStatus.OPEN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): ContentReportEntity = ContentReportEntity(
        id = id,
        reporterUserId = reporterUserId,
        reporterName = reporterName,
        targetMessageId = targetMessageId,
        targetChannelId = targetChannelId,
        targetText = targetText,
        reportedUserId = reportedUserId,
        reportedUserName = reportedUserName,
        reason = reason,
        status = safeEnumName(status, ReportStatus.OPEN),
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}
