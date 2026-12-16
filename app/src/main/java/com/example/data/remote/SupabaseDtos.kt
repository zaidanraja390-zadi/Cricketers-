package com.example.data.remote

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
import com.squareup.moshi.Json

data class SupabaseUserDto(
    val id: String,
    val name: String = "",
    val username: String = "",
    val role: String = "PLAYER",
    @Json(name = "team_id") val teamId: String? = null,
    @Json(name = "player_id") val playerId: String? = null,
    @Json(name = "avatar_uri") val avatarUri: String? = null,
    val location: String = "",
    @Json(name = "player_role") val playerRole: String = "ALL_ROUNDER",
    @Json(name = "batting_style") val battingStyle: String = "Right-hand bat",
    @Json(name = "bowling_style") val bowlingStyle: String = "Right-arm medium",
    @Json(name = "is_suspended") val isSuspended: Boolean = false,
    @Json(name = "created_at") val createdAt: Long = System.currentTimeMillis()
) {
    fun toEntity(emailOverride: String = "") = UserEntity(
        id = id,
        name = name,
        email = emailOverride,
        username = username,
        passwordHash = "",
        role = role,
        teamId = teamId,
        playerId = playerId,
        avatarUri = avatarUri,
        location = location,
        playerRole = playerRole,
        battingStyle = battingStyle,
        bowlingStyle = bowlingStyle,
        isSuspended = isSuspended,
        createdAt = createdAt
    )
}

fun UserEntity.toSupabaseDto() = SupabaseUserDto(
    id = id,
    name = name,
    username = username,
    role = role,
    teamId = teamId,
    playerId = playerId,
    avatarUri = avatarUri,
    location = location,
    playerRole = playerRole,
    battingStyle = battingStyle,
    bowlingStyle = bowlingStyle,
    isSuspended = isSuspended,
    createdAt = createdAt
)

data class SupabaseTeamDto(
    val id: String,
    val name: String,
    val location: String,
    val category: String = "T20",
    @Json(name = "captain_id") val captainId: String,
    @Json(name = "captain_name") val captainName: String,
    @Json(name = "captain_phone") val captainPhone: String = "",
    val description: String = "",
    @Json(name = "logo_color_hex") val logoColorHex: Long = 0xFF0D4A2E,
    @Json(name = "logo_initials") val logoInitials: String = "CC",
    @Json(name = "logo_uri") val logoUri: String? = null,
    @Json(name = "is_verified") val isVerified: Boolean = true,
    @Json(name = "is_suspended") val isSuspended: Boolean = false,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    @Json(name = "created_at") val createdAt: Long = System.currentTimeMillis()
) {
    fun toEntity() = TeamEntity(
        id = id,
        name = name,
        location = location,
        category = category,
        captainId = captainId,
        captainName = captainName,
        captainPhone = captainPhone,
        description = description,
        logoColorHex = logoColorHex,
        logoInitials = logoInitials,
        logoUri = logoUri,
        isVerified = isVerified,
        isSuspended = isSuspended,
        wins = wins,
        losses = losses,
        draws = draws,
        createdAt = createdAt
    )
}

fun TeamEntity.toSupabaseDto() = SupabaseTeamDto(
    id = id,
    name = name,
    location = location,
    category = category,
    captainId = captainId,
    captainName = captainName,
    captainPhone = captainPhone,
    description = description,
    logoColorHex = logoColorHex,
    logoInitials = logoInitials,
    logoUri = logoUri,
    isVerified = isVerified,
    isSuspended = isSuspended,
    wins = wins,
    losses = losses,
    draws = draws,
    createdAt = createdAt
)

data class SupabasePlayerDto(
    val id: String,
    @Json(name = "team_id") val teamId: String,
    @Json(name = "user_id") val userId: String? = null,
    val name: String,
    @Json(name = "jersey_number") val jerseyNumber: Int,
    val role: String = "BATSMAN",
    @Json(name = "batting_style") val battingStyle: String = "Right-hand bat",
    @Json(name = "bowling_style") val bowlingStyle: String = "Right-arm medium",
    @Json(name = "photo_uri") val photoUri: String? = null,
    @Json(name = "is_authorized_scorer") val isAuthorizedScorer: Boolean = false,
    @Json(name = "matches_played") val matchesPlayed: Int = 0,
    @Json(name = "total_runs") val totalRuns: Int = 0,
    @Json(name = "balls_faced") val ballsFaced: Int = 0,
    val fours: Int = 0,
    val sixes: Int = 0,
    @Json(name = "innings_batted") val inningsBatted: Int = 0,
    @Json(name = "not_outs") val notOuts: Int = 0,
    @Json(name = "high_score") val highScore: Int = 0,
    val wickets: Int = 0,
    @Json(name = "overs_bowled_balls") val oversBowledBalls: Int = 0,
    @Json(name = "runs_conceded") val runsConceded: Int = 0,
    @Json(name = "best_bowling_wickets") val bestBowlingWickets: Int = 0,
    @Json(name = "best_bowling_runs") val bestBowlingRuns: Int = 0
) {
    fun toEntity() = PlayerEntity(
        id = id,
        teamId = teamId,
        userId = userId,
        name = name,
        jerseyNumber = jerseyNumber,
        role = role,
        battingStyle = battingStyle,
        bowlingStyle = bowlingStyle,
        photoUri = photoUri,
        isAuthorizedScorer = isAuthorizedScorer,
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

fun PlayerEntity.toSupabaseDto() = SupabasePlayerDto(
    id = id,
    teamId = teamId,
    userId = userId,
    name = name,
    jerseyNumber = jerseyNumber,
    role = role,
    battingStyle = battingStyle,
    bowlingStyle = bowlingStyle,
    photoUri = photoUri,
    isAuthorizedScorer = isAuthorizedScorer,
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

data class SupabaseMatchDto(
    val id: String,
    @Json(name = "home_team_id") val homeTeamId: String,
    @Json(name = "away_team_id") val awayTeamId: String,
    @Json(name = "home_team_name") val homeTeamName: String,
    @Json(name = "away_team_name") val awayTeamName: String,
    @Json(name = "proposer_captain_id") val proposerCaptainId: String,
    val status: String = "PENDING",
    val format: String = "T20",
    @Json(name = "overs_per_side") val oversPerSide: Int = 20,
    @Json(name = "scheduled_at_millis") val scheduledAtMillis: Long,
    val venue: String,
    @Json(name = "proposal_note") val proposalNote: String = "",
    @Json(name = "last_counter_by_team_name") val lastCounterByTeamName: String = "",
    @Json(name = "toss_winner_team_id") val tossWinnerTeamId: String? = null,
    @Json(name = "toss_winner_name") val tossWinnerName: String? = null,
    @Json(name = "toss_decision") val tossDecision: String? = null,
    @Json(name = "current_innings") val currentInnings: Int = 1,
    @Json(name = "batting_team_id") val battingTeamId: String? = null,
    @Json(name = "bowling_team_id") val bowlingTeamId: String? = null,
    @Json(name = "home_runs") val homeRuns: Int = 0,
    @Json(name = "home_wickets") val homeWickets: Int = 0,
    @Json(name = "home_legal_balls") val homeLegalBalls: Int = 0,
    @Json(name = "away_runs") val awayRuns: Int = 0,
    @Json(name = "away_wickets") val awayWickets: Int = 0,
    @Json(name = "away_legal_balls") val awayLegalBalls: Int = 0,
    @Json(name = "striker_player_id") val strikerPlayerId: String? = null,
    @Json(name = "non_striker_player_id") val nonStrikerPlayerId: String? = null,
    @Json(name = "current_bowler_player_id") val currentBowlerPlayerId: String? = null,
    @Json(name = "authorized_scorer_ids_csv") val authorizedScorerIdsCsv: String = "",
    @Json(name = "winner_team_id") val winnerTeamId: String? = null,
    @Json(name = "result_summary") val resultSummary: String? = null,
    @Json(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @Json(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
) {
    fun toEntity() = MatchEntity(
        id = id,
        homeTeamId = homeTeamId,
        awayTeamId = awayTeamId,
        homeTeamName = homeTeamName,
        awayTeamName = awayTeamName,
        proposerCaptainId = proposerCaptainId,
        status = status,
        format = format,
        oversPerSide = oversPerSide,
        scheduledAtMillis = scheduledAtMillis,
        venue = venue,
        proposalNote = proposalNote,
        lastCounterByTeamName = lastCounterByTeamName,
        tossWinnerTeamId = tossWinnerTeamId,
        tossWinnerName = tossWinnerName,
        tossDecision = tossDecision,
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
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

fun MatchEntity.toSupabaseDto() = SupabaseMatchDto(
    id = id,
    homeTeamId = homeTeamId,
    awayTeamId = awayTeamId,
    homeTeamName = homeTeamName,
    awayTeamName = awayTeamName,
    proposerCaptainId = proposerCaptainId,
    status = status,
    format = format,
    oversPerSide = oversPerSide,
    scheduledAtMillis = scheduledAtMillis,
    venue = venue,
    proposalNote = proposalNote,
    lastCounterByTeamName = lastCounterByTeamName,
    tossWinnerTeamId = tossWinnerTeamId,
    tossWinnerName = tossWinnerName,
    tossDecision = tossDecision,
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
    createdAt = createdAt,
    updatedAt = updatedAt
)

data class SupabaseBallEventDto(
    val id: String,
    @Json(name = "match_id") val matchId: String,
    @Json(name = "innings_number") val inningsNumber: Int,
    @Json(name = "over_number") val overNumber: Int,
    @Json(name = "ball_in_over") val ballInOver: Int,
    @Json(name = "batting_team_id") val battingTeamId: String,
    @Json(name = "bowling_team_id") val bowlingTeamId: String,
    @Json(name = "striker_id") val strikerId: String,
    @Json(name = "striker_name") val strikerName: String,
    @Json(name = "non_striker_id") val nonStrikerId: String = "",
    @Json(name = "bowler_id") val bowlerId: String,
    @Json(name = "bowler_name") val bowlerName: String,
    @Json(name = "runs_scored") val runsScored: Int,
    @Json(name = "extra_runs") val extraRuns: Int = 0,
    @Json(name = "extra_type") val extraType: String = "NONE",
    @Json(name = "is_four") val isFour: Boolean = false,
    @Json(name = "is_six") val isSix: Boolean = false,
    @Json(name = "is_wicket") val isWicket: Boolean = false,
    @Json(name = "wicket_type") val wicketType: String = "NONE",
    @Json(name = "dismissed_player_id") val dismissedPlayerId: String? = null,
    @Json(name = "dismissed_player_name") val dismissedPlayerName: String? = null,
    val commentary: String,
    @Json(name = "created_at") val createdAt: Long = System.currentTimeMillis()
) {
    fun toEntity() = BallEventEntity(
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
        extraType = extraType,
        isFour = isFour,
        isSix = isSix,
        isWicket = isWicket,
        wicketType = wicketType,
        dismissedPlayerId = dismissedPlayerId,
        dismissedPlayerName = dismissedPlayerName,
        commentary = commentary,
        createdAt = createdAt
    )
}

fun BallEventEntity.toSupabaseDto() = SupabaseBallEventDto(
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
    extraType = extraType,
    isFour = isFour,
    isSix = isSix,
    isWicket = isWicket,
    wicketType = wicketType,
    dismissedPlayerId = dismissedPlayerId,
    dismissedPlayerName = dismissedPlayerName,
    commentary = commentary,
    createdAt = createdAt
)

data class SupabasePlayerMatchStatDto(
    val id: String,
    @Json(name = "match_id") val matchId: String,
    @Json(name = "player_id") val playerId: String,
    @Json(name = "team_id") val teamId: String,
    @Json(name = "player_name") val playerName: String,
    @Json(name = "innings_number") val inningsNumber: Int = 1,
    val runs: Int = 0,
    @Json(name = "balls_faced") val ballsFaced: Int = 0,
    val fours: Int = 0,
    val sixes: Int = 0,
    @Json(name = "is_out") val isOut: Boolean = false,
    @Json(name = "dismissal_text") val dismissalText: String = "not out",
    @Json(name = "overs_balls") val oversBalls: Int = 0,
    @Json(name = "runs_conceded") val runsConceded: Int = 0,
    val wickets: Int = 0,
    @Json(name = "match_date_millis") val matchDateMillis: Long,
    @Json(name = "opponent_name") val opponentName: String = ""
) {
    fun toEntity() = PlayerMatchStatEntity(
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
        isOut = isOut,
        dismissalText = dismissalText,
        oversBalls = oversBalls,
        runsConceded = runsConceded,
        wickets = wickets,
        matchDateMillis = matchDateMillis,
        opponentName = opponentName
    )
}

fun PlayerMatchStatEntity.toSupabaseDto() = SupabasePlayerMatchStatDto(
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
    isOut = isOut,
    dismissalText = dismissalText,
    oversBalls = oversBalls,
    runsConceded = runsConceded,
    wickets = wickets,
    matchDateMillis = matchDateMillis,
    opponentName = opponentName
)

data class SupabaseChatMessageDto(
    val id: String,
    @Json(name = "channel_id") val channelId: String,
    @Json(name = "chat_type") val chatType: String = "TEAM",
    @Json(name = "sender_id") val senderId: String,
    @Json(name = "sender_name") val senderName: String,
    @Json(name = "sender_role") val senderRole: String,
    @Json(name = "team_tag") val teamTag: String = "",
    val text: String,
    @Json(name = "image_uri") val imageUri: String? = null,
    @Json(name = "is_announcement") val isAnnouncement: Boolean = false,
    @Json(name = "is_deleted") val isDeleted: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
) {
    fun toEntity() = ChatMessageEntity(
        id = id,
        channelId = channelId,
        chatType = chatType,
        senderId = senderId,
        senderName = senderName,
        senderRole = senderRole,
        teamTag = teamTag,
        text = text,
        imageUri = imageUri,
        isAnnouncement = isAnnouncement,
        isDeleted = isDeleted,
        timestamp = timestamp
    )
}

fun ChatMessageEntity.toSupabaseDto() = SupabaseChatMessageDto(
    id = id,
    channelId = channelId,
    chatType = chatType,
    senderId = senderId,
    senderName = senderName,
    senderRole = senderRole,
    teamTag = teamTag,
    text = text,
    imageUri = imageUri,
    isAnnouncement = isAnnouncement,
    isDeleted = isDeleted,
    timestamp = timestamp
)

data class SupabaseNotificationDto(
    val id: String,
    @Json(name = "recipient_user_id") val recipientUserId: String,
    val type: String = "INVITE",
    val title: String,
    val body: String,
    @Json(name = "target_match_id") val targetMatchId: String? = null,
    @Json(name = "target_channel_id") val targetChannelId: String? = null,
    @Json(name = "is_read") val isRead: Boolean = false,
    @Json(name = "created_at") val createdAt: Long = System.currentTimeMillis()
) {
    fun toEntity() = NotificationEntity(
        id = id,
        recipientUserId = recipientUserId,
        type = type,
        title = title,
        body = body,
        targetMatchId = targetMatchId,
        targetChannelId = targetChannelId,
        isRead = isRead,
        createdAt = createdAt
    )
}

fun NotificationEntity.toSupabaseDto() = SupabaseNotificationDto(
    id = id,
    recipientUserId = recipientUserId,
    type = type,
    title = title,
    body = body,
    targetMatchId = targetMatchId,
    targetChannelId = targetChannelId,
    isRead = isRead,
    createdAt = createdAt
)

data class SupabaseContentReportDto(
    val id: String,
    @Json(name = "reporter_user_id") val reporterUserId: String,
    @Json(name = "reporter_name") val reporterName: String,
    @Json(name = "target_message_id") val targetMessageId: String,
    @Json(name = "target_channel_id") val targetChannelId: String,
    @Json(name = "target_text") val targetText: String,
    @Json(name = "reported_user_id") val reportedUserId: String,
    @Json(name = "reported_user_name") val reportedUserName: String,
    val reason: String,
    val status: String = "OPEN",
    @Json(name = "created_at") val createdAt: Long = System.currentTimeMillis()
) {
    fun toEntity() = ContentReportEntity(
        id = id,
        reporterUserId = reporterUserId,
        reporterName = reporterName,
        targetMessageId = targetMessageId,
        targetChannelId = targetChannelId,
        targetText = targetText,
        reportedUserId = reportedUserId,
        reportedUserName = reportedUserName,
        reason = reason,
        status = status,
        createdAt = createdAt
    )
}

fun ContentReportEntity.toSupabaseDto() = SupabaseContentReportDto(
    id = id,
    reporterUserId = reporterUserId,
    reporterName = reporterName,
    targetMessageId = targetMessageId,
    targetChannelId = targetChannelId,
    targetText = targetText,
    reportedUserId = reportedUserId,
    reportedUserName = reportedUserName,
    reason = reason,
    status = status,
    createdAt = createdAt
)

data class SupabaseTeamJoinRequestDto(
    val id: String,
    @Json(name = "team_id") val teamId: String,
    @Json(name = "team_name") val teamName: String,
    @Json(name = "team_location") val teamLocation: String,
    @Json(name = "team_category") val teamCategory: String,
    @Json(name = "captain_id") val captainId: String,
    @Json(name = "captain_username") val captainUsername: String,
    @Json(name = "player_user_id") val playerUserId: String,
    @Json(name = "player_username") val playerUsername: String,
    val status: String = "PENDING",
    val message: String = "",
    @Json(name = "created_at") val createdAt: Long = System.currentTimeMillis(),
    @Json(name = "updated_at") val updatedAt: Long = System.currentTimeMillis()
) {
    fun toEntity() = TeamJoinRequestEntity(
        id = id,
        teamId = teamId,
        teamName = teamName,
        teamLocation = teamLocation,
        teamCategory = teamCategory,
        captainId = captainId,
        captainUsername = captainUsername,
        playerUserId = playerUserId,
        playerUsername = playerUsername,
        status = status,
        message = message,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

fun TeamJoinRequestEntity.toSupabaseDto() = SupabaseTeamJoinRequestDto(
    id = id,
    teamId = teamId,
    teamName = teamName,
    teamLocation = teamLocation,
    teamCategory = teamCategory,
    captainId = captainId,
    captainUsername = captainUsername,
    playerUserId = playerUserId,
    playerUsername = playerUsername,
    status = status,
    message = message,
    createdAt = createdAt,
    updatedAt = updatedAt
)
