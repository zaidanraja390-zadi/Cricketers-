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
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.model.WicketType
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class PrivateUserDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val email: String = "",
    val username: String = "",
    val role: String = UserRole.PLAYER.name,
    val teamId: String? = null,
    val playerId: String? = null,
    val avatarUri: String? = null,
    val location: String = "",
    val playerRole: String = PlayerRole.ALL_ROUNDER.name,
    val battingStyle: String = "Right-hand bat",
    val bowlingStyle: String = "Right-arm medium",
    val suspended: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): UserEntity = UserEntity(
        id = userId.ifBlank { id },
        name = name,
        email = email,
        username = username,
        passwordHash = "",
        role = enumValues<UserRole>().firstOrNull { it.name == role }?.name ?: UserRole.PLAYER.name,
        teamId = teamId?.takeIf { it.isNotBlank() },
        playerId = playerId?.takeIf { it.isNotBlank() },
        avatarUri = avatarUri?.takeIf { it.isNotBlank() },
        location = location,
        playerRole = enumValues<PlayerRole>().firstOrNull { it.name == playerRole }?.name ?: PlayerRole.ALL_ROUNDER.name,
        battingStyle = battingStyle.ifBlank { "Right-hand bat" },
        bowlingStyle = bowlingStyle.ifBlank { "Right-arm medium" },
        isSuspended = suspended,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class PublicProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val avatarUri: String? = null,
    val location: String = "",
    val playerRole: String = PlayerRole.ALL_ROUNDER.name,
    val battingStyle: String = "Right-hand bat",
    val bowlingStyle: String = "Right-arm medium",
    val role: String = UserRole.PLAYER.name,
    val teamId: String? = null,
    val teamName: String? = null,
    val playerId: String? = null,
    val visibility: String = "PUBLIC",
    val suspended: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(ownEmail: String = ""): UserEntity = UserEntity(
        id = userId.ifBlank { id },
        name = displayName,
        email = ownEmail,
        username = username,
        passwordHash = "",
        role = enumValues<UserRole>().firstOrNull { it.name == role }?.name ?: UserRole.PLAYER.name,
        teamId = teamId?.takeIf { it.isNotBlank() },
        playerId = playerId?.takeIf { it.isNotBlank() },
        avatarUri = avatarUri?.takeIf { it.isNotBlank() },
        location = location,
        playerRole = enumValues<PlayerRole>().firstOrNull { it.name == playerRole }?.name ?: PlayerRole.ALL_ROUNDER.name,
        battingStyle = battingStyle.ifBlank { "Right-hand bat" },
        bowlingStyle = bowlingStyle.ifBlank { "Right-arm medium" },
        isSuspended = suspended,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class TeamDoc(
    @DocumentId val id: String = "",
    val name: String = "",
    val nameLower: String = "",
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
    fun toEntity(): TeamEntity = TeamEntity(
        id = id,
        name = name,
        location = location,
        category = enumValues<TeamCategory>().firstOrNull { it.name == category }?.name ?: TeamCategory.T20.name,
        captainId = captainId,
        captainName = captainName,
        captainPhone = captainPhone,
        description = description,
        logoColorHex = logoColorHex,
        logoInitials = logoInitials.ifBlank { "CC" },
        logoUri = logoUri?.takeIf { it.isNotBlank() },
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
data class PlayerDoc(
    @DocumentId val id: String = "",
    val teamId: String = "",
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
    fun toEntity(): PlayerEntity = PlayerEntity(
        id = id,
        teamId = teamId,
        userId = userId?.takeIf { it.isNotBlank() },
        name = name,
        jerseyNumber = jerseyNumber,
        role = enumValues<PlayerRole>().firstOrNull { it.name == role }?.name ?: PlayerRole.BATSMAN.name,
        battingStyle = battingStyle.ifBlank { "Right-hand bat" },
        bowlingStyle = bowlingStyle.ifBlank { "Right-arm medium" },
        photoUri = photoUri?.takeIf { it.isNotBlank() },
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
data class TeamJoinRequestDoc(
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
    fun toEntity(): TeamJoinRequestEntity = TeamJoinRequestEntity(
        id = id,
        teamId = teamId,
        teamName = teamName,
        teamLocation = teamLocation,
        teamCategory = teamCategory,
        captainId = captainId,
        captainUsername = captainUsername,
        playerUserId = playerUserId,
        playerUsername = playerUsername,
        status = enumValues<JoinRequestStatus>().firstOrNull { it.name == status }?.name ?: JoinRequestStatus.PENDING.name,
        message = message,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
        updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class MatchDoc(
    @DocumentId val id: String = "",
    val homeTeamId: String = "",
    val awayTeamId: String = "",
    val homeTeamName: String = "",
    val awayTeamName: String = "",
    val proposerCaptainId: String = "",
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
    val authorizedScorerIds: List<String> = emptyList(),
    val winnerTeamId: String? = null,
    val resultSummary: String? = null,
    val visibility: String = "PUBLIC",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): MatchEntity = MatchEntity(
        id = id,
        homeTeamId = homeTeamId,
        awayTeamId = awayTeamId,
        homeTeamName = homeTeamName,
        awayTeamName = awayTeamName,
        proposerCaptainId = proposerCaptainId,
        status = enumValues<MatchStatus>().firstOrNull { it.name == status }?.name ?: MatchStatus.PENDING.name,
        format = enumValues<MatchFormat>().firstOrNull { it.name == format }?.name ?: MatchFormat.T20.name,
        oversPerSide = oversPerSide,
        scheduledAtMillis = scheduledAtMillis,
        venue = venue,
        proposalNote = proposalNote,
        lastCounterByTeamName = lastCounterByTeamName,
        tossWinnerTeamId = tossWinnerTeamId?.takeIf { it.isNotBlank() },
        tossWinnerName = tossWinnerName?.takeIf { it.isNotBlank() },
        tossDecision = tossDecision?.takeIf { it.isNotBlank() },
        currentInnings = currentInnings,
        battingTeamId = battingTeamId?.takeIf { it.isNotBlank() },
        bowlingTeamId = bowlingTeamId?.takeIf { it.isNotBlank() },
        homeRuns = homeRuns,
        homeWickets = homeWickets,
        homeLegalBalls = homeLegalBalls,
        awayRuns = awayRuns,
        awayWickets = awayWickets,
        awayLegalBalls = awayLegalBalls,
        strikerPlayerId = strikerPlayerId?.takeIf { it.isNotBlank() },
        nonStrikerPlayerId = nonStrikerPlayerId?.takeIf { it.isNotBlank() },
        currentBowlerPlayerId = currentBowlerPlayerId?.takeIf { it.isNotBlank() },
        authorizedScorerIdsCsv = authorizedScorerIds.joinToString(","),
        winnerTeamId = winnerTeamId?.takeIf { it.isNotBlank() },
        resultSummary = resultSummary?.takeIf { it.isNotBlank() },
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
        updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class BallEventDoc(
    @DocumentId val id: String = "",
    val matchId: String = "",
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
    fun toEntity(): BallEventEntity = BallEventEntity(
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
        extraType = enumValues<ExtraType>().firstOrNull { it.name == extraType }?.name ?: ExtraType.NONE.name,
        isFour = four,
        isSix = six,
        isWicket = wicket,
        wicketType = enumValues<WicketType>().firstOrNull { it.name == wicketType }?.name ?: WicketType.NONE.name,
        dismissedPlayerId = dismissedPlayerId?.takeIf { it.isNotBlank() },
        dismissedPlayerName = dismissedPlayerName?.takeIf { it.isNotBlank() },
        commentary = commentary,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class PlayerMatchStatDoc(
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
    fun toEntity(): PlayerMatchStatEntity = PlayerMatchStatEntity(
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
        dismissalText = dismissalText.ifBlank { "not out" },
        oversBalls = oversBalls,
        runsConceded = runsConceded,
        wickets = wickets,
        matchDateMillis = matchDateMillis,
        opponentName = opponentName
    )
}

@Keep
@IgnoreExtraProperties
data class ChatMessageDoc(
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
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toEntity(): ChatMessageEntity = ChatMessageEntity(
        id = id,
        channelId = channelId,
        chatType = enumValues<ChatType>().firstOrNull { it.name == chatType }?.name ?: ChatType.TEAM.name,
        senderId = senderId,
        senderName = senderName,
        senderRole = senderRole,
        teamTag = teamTag,
        text = text,
        imageUri = imageUri?.takeIf { it.isNotBlank() },
        isAnnouncement = announcement,
        isDeleted = deleted,
        timestamp = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class NotificationDoc(
    @DocumentId val id: String = "",
    val recipientUserId: String = "",
    val senderId: String = "",
    val type: String = NotificationType.INVITE.name,
    val title: String = "",
    val body: String = "",
    val targetMatchId: String? = null,
    val targetChannelId: String? = null,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): NotificationEntity = NotificationEntity(
        id = id,
        recipientUserId = recipientUserId,
        type = enumValues<NotificationType>().firstOrNull { it.name == type }?.name ?: NotificationType.INVITE.name,
        title = title,
        body = body,
        targetMatchId = targetMatchId?.takeIf { it.isNotBlank() },
        targetChannelId = targetChannelId?.takeIf { it.isNotBlank() },
        isRead = read,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

@Keep
@IgnoreExtraProperties
data class ContentReportDoc(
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
    val visibility: String = "MODERATION",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toEntity(): ContentReportEntity = ContentReportEntity(
        id = id,
        reporterUserId = reporterUserId,
        reporterName = reporterName,
        targetMessageId = targetMessageId,
        targetChannelId = targetChannelId,
        targetText = targetText,
        reportedUserId = reportedUserId,
        reportedUserName = reportedUserName,
        reason = reason,
        status = enumValues<ReportStatus>().firstOrNull { it.name == status }?.name ?: ReportStatus.OPEN.name,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

fun buildFirestoreCreateMap(vararg pairs: Pair<String, Any?>): Map<String, Any> {
    val result = linkedMapOf<String, Any>()
    for ((k, v) in pairs) {
        if (k != "id" && v != null) {
            result[k] = v
        }
    }
    return result
}

fun buildServerTimestamps(): Map<String, Any> = mapOf(
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)
