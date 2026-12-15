package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String,
    val name: String,
    val email: String,
    val username: String,
    val passwordHash: String,
    val role: String = UserRole.PLAYER.name,
    val teamId: String? = null,
    val playerId: String? = null,
    val avatarUri: String? = null,
    val location: String = "",
    val playerRole: String = PlayerRole.ALL_ROUNDER.name,
    val battingStyle: String = "Right-hand bat",
    val bowlingStyle: String = "Right-arm medium",
    val isSuspended: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "teams")
data class TeamEntity(
    @PrimaryKey val id: String,
    val name: String,
    val location: String,
    val category: String = TeamCategory.T20.name,
    val captainId: String,
    val captainName: String,
    val captainPhone: String = "",
    val description: String = "",
    val logoColorHex: Long = 0xFF0D4A2E,
    val logoInitials: String = "CC",
    val logoUri: String? = null,
    val isVerified: Boolean = true,
    val isSuspended: Boolean = false,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "players")
data class PlayerEntity(
    @PrimaryKey val id: String,
    val teamId: String,
    val userId: String? = null,
    val name: String,
    val jerseyNumber: Int,
    val role: String = PlayerRole.BATSMAN.name,
    val battingStyle: String = "Right-hand bat",
    val bowlingStyle: String = "Right-arm medium",
    val photoUri: String? = null,
    val isAuthorizedScorer: Boolean = false,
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
    val bestBowlingRuns: Int = 0
) {
    val battingAverage: Double
        get() {
            val dismissals = (inningsBatted - notOuts).coerceAtLeast(1)
            return if (inningsBatted == 0) 0.0 else totalRuns.toDouble() / dismissals
        }

    val strikeRate: Double
        get() = if (ballsFaced == 0) 0.0 else (totalRuns.toDouble() * 100.0) / ballsFaced

    val bowlingEconomy: Double
        get() = if (oversBowledBalls == 0) 0.0 else (runsConceded.toDouble() * 6.0) / oversBowledBalls

    val formattedOversBowled: String
        get() = "${oversBowledBalls / 6}.${oversBowledBalls % 6}"
}

@Entity(tableName = "matches")
data class MatchEntity(
    @PrimaryKey val id: String,
    val homeTeamId: String,
    val awayTeamId: String,
    val homeTeamName: String,
    val awayTeamName: String,
    val proposerCaptainId: String,
    val status: String = MatchStatus.PENDING.name,
    val format: String = MatchFormat.T20.name,
    val oversPerSide: Int = 20,
    val scheduledAtMillis: Long,
    val venue: String,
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
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ball_events")
data class BallEventEntity(
    @PrimaryKey val id: String,
    val matchId: String,
    val inningsNumber: Int,
    val overNumber: Int,
    val ballInOver: Int,
    val battingTeamId: String,
    val bowlingTeamId: String,
    val strikerId: String,
    val strikerName: String,
    val nonStrikerId: String,
    val bowlerId: String,
    val bowlerName: String,
    val runsScored: Int,
    val extraRuns: Int,
    val extraType: String = ExtraType.NONE.name,
    val isFour: Boolean = false,
    val isSix: Boolean = false,
    val isWicket: Boolean = false,
    val wicketType: String = WicketType.NONE.name,
    val dismissedPlayerId: String? = null,
    val dismissedPlayerName: String? = null,
    val commentary: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "player_match_stats")
data class PlayerMatchStatEntity(
    @PrimaryKey val id: String,
    val matchId: String,
    val playerId: String,
    val teamId: String,
    val playerName: String,
    val inningsNumber: Int = 1,
    val runs: Int = 0,
    val ballsFaced: Int = 0,
    val fours: Int = 0,
    val sixes: Int = 0,
    val isOut: Boolean = false,
    val dismissalText: String = "not out",
    val oversBalls: Int = 0,
    val runsConceded: Int = 0,
    val wickets: Int = 0,
    val matchDateMillis: Long = System.currentTimeMillis(),
    val opponentName: String = ""
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val channelId: String,
    val chatType: String = ChatType.TEAM.name,
    val senderId: String,
    val senderName: String,
    val senderRole: String,
    val teamTag: String = "",
    val text: String,
    val imageUri: String? = null,
    val isAnnouncement: Boolean = false,
    val isDeleted: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "notifications")
data class NotificationEntity(
    @PrimaryKey val id: String,
    val recipientUserId: String, // "ALL" or specific userId
    val type: String = NotificationType.INVITE.name,
    val title: String,
    val body: String,
    val targetMatchId: String? = null,
    val targetChannelId: String? = null,
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "content_reports")
data class ContentReportEntity(
    @PrimaryKey val id: String,
    val reporterUserId: String,
    val reporterName: String,
    val targetMessageId: String,
    val targetChannelId: String,
    val targetText: String,
    val reportedUserId: String,
    val reportedUserName: String,
    val reason: String,
    val status: String = ReportStatus.OPEN.name,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "team_join_requests")
data class TeamJoinRequestEntity(
    @PrimaryKey val id: String,
    val teamId: String,
    val teamName: String,
    val teamLocation: String,
    val teamCategory: String,
    val captainId: String,
    val captainUsername: String,
    val playerUserId: String,
    val playerUsername: String,
    val status: String = JoinRequestStatus.PENDING.name,
    val message: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
