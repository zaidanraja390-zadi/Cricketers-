package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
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
import kotlinx.coroutines.flow.Flow

@Dao
interface PitchPulseDao {

    // Users
    @Query("SELECT * FROM users ORDER BY createdAt ASC")
    fun observeAllUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    fun observeUserById(userId: String): Flow<UserEntity?>

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    suspend fun getUserById(userId: String): UserEntity?

    @Query("SELECT * FROM users WHERE LOWER(username) = LOWER(:username) LIMIT 1")
    suspend fun getUserByUsername(username: String): UserEntity?

    @Query("SELECT * FROM users WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    suspend fun getUserByEmail(email: String): UserEntity?

    @Query("SELECT COUNT(*) FROM users")
    suspend fun getUserCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: UserEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsers(users: List<UserEntity>)

    @Update
    suspend fun updateUser(user: UserEntity)

    // Teams
    @Query("SELECT * FROM teams ORDER BY wins DESC, name ASC")
    fun observeAllTeams(): Flow<List<TeamEntity>>

    @Query("SELECT * FROM teams WHERE id = :teamId LIMIT 1")
    suspend fun getTeamById(teamId: String): TeamEntity?

    @Query("SELECT * FROM teams WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getTeamByName(name: String): TeamEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTeam(team: TeamEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTeams(teams: List<TeamEntity>)

    @Update
    suspend fun updateTeam(team: TeamEntity)

    @Query("DELETE FROM teams WHERE id = :teamId")
    suspend fun deleteTeamById(teamId: String)

    // Players
    @Query("SELECT * FROM players ORDER BY totalRuns DESC, wickets DESC")
    fun observeAllPlayers(): Flow<List<PlayerEntity>>

    @Query("SELECT * FROM players WHERE teamId = :teamId ORDER BY jerseyNumber ASC")
    fun observePlayersByTeam(teamId: String): Flow<List<PlayerEntity>>

    @Query("SELECT * FROM players WHERE teamId = :teamId")
    suspend fun getPlayersByTeamOnce(teamId: String): List<PlayerEntity>

    @Query("SELECT * FROM players WHERE id = :playerId LIMIT 1")
    suspend fun getPlayerById(playerId: String): PlayerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlayer(player: PlayerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlayers(players: List<PlayerEntity>)

    @Update
    suspend fun updatePlayer(player: PlayerEntity)

    @Query("DELETE FROM players WHERE id = :playerId")
    suspend fun deletePlayerById(playerId: String)

    // Matches
    @Query("SELECT * FROM matches ORDER BY scheduledAtMillis DESC")
    fun observeAllMatches(): Flow<List<MatchEntity>>

    @Query("SELECT * FROM matches WHERE id = :matchId LIMIT 1")
    fun observeMatchById(matchId: String): Flow<MatchEntity?>

    @Query("SELECT * FROM matches WHERE id = :matchId LIMIT 1")
    suspend fun getMatchById(matchId: String): MatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMatch(match: MatchEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMatches(matches: List<MatchEntity>)

    @Update
    suspend fun updateMatch(match: MatchEntity)

    // Ball Events
    @Query("SELECT * FROM ball_events WHERE matchId = :matchId ORDER BY createdAt DESC")
    fun observeBallEventsForMatch(matchId: String): Flow<List<BallEventEntity>>

    @Query("SELECT * FROM ball_events WHERE matchId = :matchId ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatestBallEvent(matchId: String): BallEventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBallEvent(event: BallEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBallEvents(events: List<BallEventEntity>)

    @Query("DELETE FROM ball_events WHERE id = :eventId")
    suspend fun deleteBallEventById(eventId: String)

    // Player Match Stats
    @Query("SELECT * FROM player_match_stats ORDER BY matchDateMillis DESC")
    fun observeAllPlayerMatchStats(): Flow<List<PlayerMatchStatEntity>>

    @Query("SELECT * FROM player_match_stats WHERE matchId = :matchId")
    fun observeMatchStatsForMatch(matchId: String): Flow<List<PlayerMatchStatEntity>>

    @Query("SELECT * FROM player_match_stats WHERE matchId = :matchId AND playerId = :playerId LIMIT 1")
    suspend fun getMatchStatForPlayer(matchId: String, playerId: String): PlayerMatchStatEntity?

    @Query("SELECT * FROM player_match_stats WHERE matchId = :matchId")
    suspend fun getMatchStatsOnce(matchId: String): List<PlayerMatchStatEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlayerMatchStat(stat: PlayerMatchStatEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlayerMatchStats(stats: List<PlayerMatchStatEntity>)

    @Update
    suspend fun updatePlayerMatchStat(stat: PlayerMatchStatEntity)

    // Chat Messages
    @Query("SELECT * FROM chat_messages WHERE isDeleted = 0 ORDER BY timestamp ASC")
    fun observeAllMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE channelId = :channelId AND isDeleted = 0 ORDER BY timestamp ASC")
    fun observeMessagesByChannel(channelId: String): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<ChatMessageEntity>)

    @Query("UPDATE chat_messages SET isDeleted = 1 WHERE id = :messageId")
    suspend fun softDeleteMessage(messageId: String)

    // Notifications
    @Query("SELECT * FROM notifications WHERE recipientUserId = :userId OR recipientUserId = 'ALL' ORDER BY createdAt DESC")
    fun observeNotificationsForUser(userId: String): Flow<List<NotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotification(notification: NotificationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotifications(notifications: List<NotificationEntity>)

    @Query("UPDATE notifications SET isRead = 1 WHERE id = :notificationId")
    suspend fun markNotificationRead(notificationId: String)

    @Query("UPDATE notifications SET isRead = 1 WHERE recipientUserId = :userId OR recipientUserId = 'ALL'")
    suspend fun markAllNotificationsRead(userId: String)

    // Content Reports
    @Query("SELECT * FROM content_reports ORDER BY createdAt DESC")
    fun observeAllReports(): Flow<List<ContentReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: ContentReportEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReports(reports: List<ContentReportEntity>)

    @Query("UPDATE content_reports SET status = :status WHERE id = :reportId")
    suspend fun updateReportStatus(reportId: String, status: String)

    // Purge legacy seeded demo/bot records
    @Query("DELETE FROM users WHERE id IN (:ids)")
    suspend fun deleteUsersByIds(ids: List<String>)

    @Query("DELETE FROM teams WHERE id IN (:ids)")
    suspend fun deleteTeamsByIds(ids: List<String>)

    @Query("DELETE FROM players WHERE id IN (:ids)")
    suspend fun deletePlayersByIds(ids: List<String>)

    @Query("DELETE FROM matches WHERE id IN (:ids)")
    suspend fun deleteMatchesByIds(ids: List<String>)

    @Query("DELETE FROM ball_events WHERE id IN (:ids)")
    suspend fun deleteBallEventsByIds(ids: List<String>)

    @Query("DELETE FROM player_match_stats WHERE id IN (:ids)")
    suspend fun deleteMatchStatsByIds(ids: List<String>)

    @Query("DELETE FROM chat_messages WHERE id IN (:ids)")
    suspend fun deleteMessagesByIds(ids: List<String>)

    @Query("DELETE FROM notifications WHERE id IN (:ids)")
    suspend fun deleteNotificationsByIds(ids: List<String>)

    @Query("DELETE FROM content_reports WHERE id IN (:ids)")
    suspend fun deleteReportsByIds(ids: List<String>)

    // Team deletion cleanup
    @Query("DELETE FROM players WHERE teamId = :teamId")
    suspend fun deletePlayersByTeamId(teamId: String)

    @Query("UPDATE users SET teamId = NULL, playerId = NULL WHERE teamId = :teamId")
    suspend fun clearTeamFromUsers(teamId: String)

    @Query("DELETE FROM chat_messages WHERE channelId = :channelId")
    suspend fun deleteMessagesByChannel(channelId: String)

    @Query("DELETE FROM chat_messages WHERE channelId IN (:channelIds)")
    suspend fun deleteMessagesByChannels(channelIds: List<String>)

    @Query("SELECT id FROM matches WHERE (homeTeamId = :teamId OR awayTeamId = :teamId) AND status != 'COMPLETED'")
    suspend fun getNonCompletedMatchIdsForTeam(teamId: String): List<String>

    @Query("DELETE FROM ball_events WHERE matchId IN (:matchIds)")
    suspend fun deleteBallEventsByMatchIds(matchIds: List<String>)

    @Query("DELETE FROM player_match_stats WHERE matchId IN (:matchIds)")
    suspend fun deleteMatchStatsByMatchIds(matchIds: List<String>)

    @Query("UPDATE users SET teamId = NULL, playerId = NULL WHERE playerId = :playerId")
    suspend fun clearTeamFromUserByPlayerId(playerId: String)

    // Team Join Requests
    @Query("SELECT * FROM team_join_requests ORDER BY updatedAt DESC")
    fun observeAllTeamJoinRequests(): Flow<List<TeamJoinRequestEntity>>

    @Query("SELECT * FROM team_join_requests WHERE id = :requestId LIMIT 1")
    suspend fun getTeamJoinRequestById(requestId: String): TeamJoinRequestEntity?

    @Query("SELECT * FROM team_join_requests WHERE teamId = :teamId AND playerUserId = :playerUserId AND status = 'PENDING' LIMIT 1")
    suspend fun getPendingJoinRequest(teamId: String, playerUserId: String): TeamJoinRequestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTeamJoinRequest(request: TeamJoinRequestEntity)

    @Update
    suspend fun updateTeamJoinRequest(request: TeamJoinRequestEntity)

    @Query("DELETE FROM team_join_requests WHERE teamId = :teamId")
    suspend fun deleteTeamJoinRequestsByTeamId(teamId: String)
}
