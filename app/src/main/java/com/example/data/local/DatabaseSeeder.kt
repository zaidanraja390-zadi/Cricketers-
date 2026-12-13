package com.example.data.local

import com.example.data.model.BallEventEntity
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ChatType
import com.example.data.model.ContentReportEntity
import com.example.data.model.ExtraType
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
import com.example.data.model.TossDecision
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.model.WicketType
import java.security.MessageDigest

object PasswordHasher {
    fun hash(password: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(("pitchpulse:$password").toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

object DatabaseSeeder {
    suspend fun seedIfEmpty(dao: PitchPulseDao) {
        if (dao.getUserCount() > 0) return

        val now = System.currentTimeMillis()
        val hour = 3600_000L
        val day = 86400_000L

        val users = listOf(
            UserEntity(
                id = "usr_captain_1",
                name = "Aarav Sharma",
                email = "captain@pitchpulse.app",
                passwordHash = PasswordHasher.hash("cricket123"),
                role = UserRole.CAPTAIN.name,
                teamId = "team_royal",
                playerId = "p_royal_1"
            ),
            UserEntity(
                id = "usr_player_1",
                name = "Rohan Verma",
                email = "player@pitchpulse.app",
                passwordHash = PasswordHasher.hash("player123"),
                role = UserRole.PLAYER.name,
                teamId = "team_royal",
                playerId = "p_royal_2"
            ),
            UserEntity(
                id = "usr_admin_1",
                name = "Zaidan Admin",
                email = "admin@pitchpulse.app",
                passwordHash = PasswordHasher.hash("admin123"),
                role = UserRole.ADMIN.name,
                teamId = "team_royal",
                playerId = null
            ),
            UserEntity(
                id = "usr_captain_2",
                name = "Vikram Patel",
                email = "vikram@thunderbolts.app",
                passwordHash = PasswordHasher.hash("cricket123"),
                role = UserRole.CAPTAIN.name,
                teamId = "team_thunder",
                playerId = "p_thunder_1"
            ),
            UserEntity(
                id = "usr_captain_3",
                name = "Hamza Tariq",
                email = "hamza@mavericks.app",
                passwordHash = PasswordHasher.hash("cricket123"),
                role = UserRole.CAPTAIN.name,
                teamId = "team_mavericks",
                playerId = "p_mav_1"
            ),
            UserEntity(
                id = "usr_captain_4",
                name = "Daniel Brooks",
                email = "daniel@spartans.app",
                passwordHash = PasswordHasher.hash("cricket123"),
                role = UserRole.CAPTAIN.name,
                teamId = "team_spartans",
                playerId = "p_spar_1"
            )
        )

        val teams = listOf(
            TeamEntity(
                id = "team_royal",
                name = "Royal Strikers",
                location = "Central Oval, Bay Area",
                category = TeamCategory.T20.name,
                captainId = "usr_captain_1",
                captainName = "Aarav Sharma",
                captainPhone = "+1 415-555-0192",
                description = "Competitive floodlight T20 squad playing weekend turf leagues and friendly challenges.",
                logoColorHex = 0xFF0D4A2E,
                logoInitials = "RS",
                isVerified = true,
                wins = 11,
                losses = 3,
                draws = 1
            ),
            TeamEntity(
                id = "team_thunder",
                name = "Thunderbolts XI",
                location = "Riverside Turf, East District",
                category = TeamCategory.CLUB.name,
                captainId = "usr_captain_2",
                captainName = "Vikram Patel",
                captainPhone = "+1 415-555-0147",
                description = "High-tempo club side known for aggressive powerplay batting and yorker specialists.",
                logoColorHex = 0xFF155E75,
                logoInitials = "TB",
                isVerified = true,
                wins = 9,
                losses = 4,
                draws = 0
            ),
            TeamEntity(
                id = "team_mavericks",
                name = "Crest Mavericks",
                location = "Metro Cricket Park",
                category = TeamCategory.CORPORATE.name,
                captainId = "usr_captain_3",
                captainName = "Hamza Tariq",
                captainPhone = "+1 415-555-0183",
                description = "Corporate league champions hosting 20-over and 30-over twilight fixtures.",
                logoColorHex = 0xFF7C2D12,
                logoInitials = "CM",
                isVerified = true,
                wins = 8,
                losses = 5,
                draws = 1
            ),
            TeamEntity(
                id = "team_spartans",
                name = "Emerald Spartans",
                location = "Northside Academy Ground",
                category = TeamCategory.TAPE_BALL.name,
                captainId = "usr_captain_4",
                captainName = "Daniel Brooks",
                captainPhone = "+1 415-555-0124",
                description = "Fast-paced evening tape-ball & T10 challengers open for midweek floodlight games.",
                logoColorHex = 0xFF3F6212,
                logoInitials = "ES",
                isVerified = false,
                wins = 6,
                losses = 4,
                draws = 0
            )
        )

        val players = listOf(
            // Royal Strikers
            PlayerEntity("p_royal_1", "team_royal", "usr_captain_1", "Aarav Sharma", 18, PlayerRole.BATSMAN.name, "Right-hand bat", "Right-arm offbreak", isAuthorizedScorer = true, matchesPlayed = 15, totalRuns = 612, ballsFaced = 438, fours = 58, sixes = 24, inningsBatted = 15, notOuts = 3, highScore = 94, wickets = 3, oversBowledBalls = 36, runsConceded = 41),
            PlayerEntity("p_royal_2", "team_royal", "usr_player_1", "Rohan Verma", 7, PlayerRole.ALL_ROUNDER.name, "Right-hand bat", "Right-arm fast", isAuthorizedScorer = true, matchesPlayed = 15, totalRuns = 428, ballsFaced = 310, fours = 36, sixes = 17, inningsBatted = 14, notOuts = 2, highScore = 76, wickets = 19, oversBowledBalls = 252, runsConceded = 289, bestBowlingWickets = 4, bestBowlingRuns = 19),
            PlayerEntity("p_royal_3", "team_royal", null, "Kabir Malhotra", 45, PlayerRole.WICKETKEEPER.name, "Left-hand bat", "None", matchesPlayed = 14, totalRuns = 385, ballsFaced = 290, fours = 41, sixes = 9, inningsBatted = 13, notOuts = 2, highScore = 68),
            PlayerEntity("p_royal_4", "team_royal", null, "Siddharth Nair", 99, PlayerRole.BOWLER.name, "Right-hand bat", "Left-arm fast", matchesPlayed = 15, totalRuns = 92, ballsFaced = 85, fours = 7, sixes = 2, inningsBatted = 9, notOuts = 4, highScore = 24, wickets = 26, oversBowledBalls = 318, runsConceded = 330, bestBowlingWickets = 4, bestBowlingRuns = 16),
            PlayerEntity("p_royal_5", "team_royal", null, "Devansh Kulkarni", 23, PlayerRole.ALL_ROUNDER.name, "Left-hand bat", "Left-arm orthodox", matchesPlayed = 13, totalRuns = 274, ballsFaced = 215, fours = 22, sixes = 11, inningsBatted = 12, notOuts = 1, highScore = 54, wickets = 14, oversBowledBalls = 216, runsConceded = 218, bestBowlingWickets = 3, bestBowlingRuns = 21),
            PlayerEntity("p_royal_6", "team_royal", null, "Ishaan Mehta", 11, PlayerRole.BOWLER.name, "Right-hand bat", "Leg-break googly", matchesPlayed = 12, totalRuns = 64, ballsFaced = 58, fours = 6, sixes = 1, inningsBatted = 7, notOuts = 2, highScore = 19, wickets = 18, oversBowledBalls = 240, runsConceded = 252, bestBowlingWickets = 3, bestBowlingRuns = 18),

            // Thunderbolts XI
            PlayerEntity("p_thunder_1", "team_thunder", "usr_captain_2", "Vikram Patel", 10, PlayerRole.ALL_ROUNDER.name, "Right-hand bat", "Right-arm medium", isAuthorizedScorer = true, matchesPlayed = 13, totalRuns = 504, ballsFaced = 352, fours = 47, sixes = 21, inningsBatted = 13, notOuts = 2, highScore = 88, wickets = 15, oversBowledBalls = 198, runsConceded = 235, bestBowlingWickets = 3, bestBowlingRuns = 24),
            PlayerEntity("p_thunder_2", "team_thunder", null, "Karan Gill", 33, PlayerRole.BATSMAN.name, "Left-hand bat", "None", matchesPlayed = 13, totalRuns = 476, ballsFaced = 340, fours = 49, sixes = 16, inningsBatted = 13, notOuts = 1, highScore = 82),
            PlayerEntity("p_thunder_3", "team_thunder", null, "Nikhil Rao", 17, PlayerRole.WICKETKEEPER.name, "Right-hand bat", "None", matchesPlayed = 12, totalRuns = 290, ballsFaced = 230, fours = 26, sixes = 8, inningsBatted = 11, notOuts = 2, highScore = 59),
            PlayerEntity("p_thunder_4", "team_thunder", null, "Yashwant Reddy", 91, PlayerRole.BOWLER.name, "Right-hand bat", "Right-arm fast", matchesPlayed = 13, totalRuns = 55, ballsFaced = 49, fours = 5, sixes = 1, inningsBatted = 7, notOuts = 3, highScore = 17, wickets = 22, oversBowledBalls = 282, runsConceded = 310, bestBowlingWickets = 4, bestBowlingRuns = 22),
            PlayerEntity("p_thunder_5", "team_thunder", null, "Pranav Joshi", 27, PlayerRole.BOWLER.name, "Left-hand bat", "Left-arm spin", matchesPlayed = 11, totalRuns = 81, ballsFaced = 74, fours = 8, sixes = 2, inningsBatted = 8, notOuts = 2, highScore = 21, wickets = 16, oversBowledBalls = 228, runsConceded = 244, bestBowlingWickets = 3, bestBowlingRuns = 17),

            // Crest Mavericks
            PlayerEntity("p_mav_1", "team_mavericks", "usr_captain_3", "Hamza Tariq", 56, PlayerRole.BATSMAN.name, "Right-hand bat", "Off-spin", isAuthorizedScorer = true, matchesPlayed = 14, totalRuns = 539, ballsFaced = 402, fours = 52, sixes = 18, inningsBatted = 14, notOuts = 2, highScore = 91, wickets = 6, oversBowledBalls = 72, runsConceded = 84),
            PlayerEntity("p_mav_2", "team_mavericks", null, "Bilal Raza", 9, PlayerRole.BOWLER.name, "Left-hand bat", "Left-arm fast", matchesPlayed = 14, totalRuns = 78, ballsFaced = 63, fours = 6, sixes = 3, inningsBatted = 9, notOuts = 3, highScore = 22, wickets = 24, oversBowledBalls = 294, runsConceded = 315, bestBowlingWickets = 5, bestBowlingRuns = 20),
            PlayerEntity("p_mav_3", "team_mavericks", null, "Usman Qureshi", 4, PlayerRole.WICKETKEEPER.name, "Right-hand bat", "None", matchesPlayed = 13, totalRuns = 312, ballsFaced = 248, fours = 29, sixes = 10, inningsBatted = 12, notOuts = 2, highScore = 64),
            PlayerEntity("p_mav_4", "team_mavericks", null, "Saad Malik", 19, PlayerRole.ALL_ROUNDER.name, "Right-hand bat", "Right-arm medium", matchesPlayed = 13, totalRuns = 345, ballsFaced = 266, fours = 31, sixes = 12, inningsBatted = 12, notOuts = 1, highScore = 71, wickets = 13, oversBowledBalls = 192, runsConceded = 216),

            // Emerald Spartans
            PlayerEntity("p_spar_1", "team_spartans", "usr_captain_4", "Daniel Brooks", 12, PlayerRole.ALL_ROUNDER.name, "Right-hand bat", "Right-arm fast", isAuthorizedScorer = true, matchesPlayed = 10, totalRuns = 310, ballsFaced = 198, fours = 28, sixes = 19, inningsBatted = 10, notOuts = 2, highScore = 74, wickets = 14, oversBowledBalls = 138, runsConceded = 172),
            PlayerEntity("p_spar_2", "team_spartans", null, "Liam Carter", 21, PlayerRole.BATSMAN.name, "Left-hand bat", "None", matchesPlayed = 10, totalRuns = 288, ballsFaced = 185, fours = 24, sixes = 18, inningsBatted = 10, notOuts = 1, highScore = 69),
            PlayerEntity("p_spar_3", "team_spartans", null, "Noah Bennett", 88, PlayerRole.BOWLER.name, "Right-hand bat", "Right-arm medium", matchesPlayed = 10, totalRuns = 45, ballsFaced = 38, fours = 4, sixes = 1, inningsBatted = 6, notOuts = 2, highScore = 15, wickets = 15, oversBowledBalls = 150, runsConceded = 188),
            PlayerEntity("p_spar_4", "team_spartans", null, "Samir Desai", 5, PlayerRole.WICKETKEEPER.name, "Right-hand bat", "None", matchesPlayed = 9, totalRuns = 195, ballsFaced = 142, fours = 19, sixes = 7, inningsBatted = 9, notOuts = 1, highScore = 48)
        )

        val matches = listOf(
            // 1. LIVE MATCH (2nd innings chase!)
            MatchEntity(
                id = "match_live_1",
                homeTeamId = "team_royal",
                awayTeamId = "team_thunder",
                homeTeamName = "Royal Strikers",
                awayTeamName = "Thunderbolts XI",
                proposerCaptainId = "usr_captain_1",
                status = MatchStatus.LIVE.name,
                format = MatchFormat.T20.name,
                oversPerSide = 20,
                scheduledAtMillis = now - (2 * hour),
                venue = "Central Oval Floodlight Ground",
                proposalNote = "League Quarterfinal - White leather ball",
                tossWinnerTeamId = "team_thunder",
                tossWinnerName = "Thunderbolts XI",
                tossDecision = TossDecision.BAT.name,
                currentInnings = 2,
                battingTeamId = "team_royal",
                bowlingTeamId = "team_thunder",
                homeRuns = 118,
                homeWickets = 2,
                homeLegalBalls = 86, // 14.2 overs
                awayRuns = 164,
                awayWickets = 6,
                awayLegalBalls = 120, // 20.0 overs
                strikerPlayerId = "p_royal_1",
                nonStrikerPlayerId = "p_royal_2",
                currentBowlerPlayerId = "p_thunder_4",
                authorizedScorerIdsCsv = "usr_captain_1,usr_captain_2,usr_player_1",
                createdAt = now - (3 * day),
                updatedAt = now
            ),
            // 2. ACCEPTED UPCOMING MATCH (Ready for Digital Toss)
            MatchEntity(
                id = "match_upcoming_1",
                homeTeamId = "team_royal",
                awayTeamId = "team_mavericks",
                homeTeamName = "Royal Strikers",
                awayTeamName = "Crest Mavericks",
                proposerCaptainId = "usr_captain_1",
                status = MatchStatus.ACCEPTED.name,
                format = MatchFormat.T20.name,
                oversPerSide = 20,
                scheduledAtMillis = now + (2 * day),
                venue = "Metro Cricket Park",
                proposalNote = "Sunday Twilight Clash — 20 overs each, powerplay 6 overs.",
                authorizedScorerIdsCsv = "usr_captain_1,usr_captain_3,usr_player_1",
                createdAt = now - day,
                updatedAt = now
            ),
            // 3. PENDING INVITATION (Incoming challenge to Royal Strikers)
            MatchEntity(
                id = "match_invite_1",
                homeTeamId = "team_spartans",
                awayTeamId = "team_royal",
                homeTeamName = "Emerald Spartans",
                awayTeamName = "Royal Strikers",
                proposerCaptainId = "usr_captain_4",
                status = MatchStatus.PENDING.name,
                format = MatchFormat.T10.name,
                oversPerSide = 10,
                scheduledAtMillis = now + (4 * day),
                venue = "Northside Academy Ground",
                proposalNote = "Midweek floodlight T10 challenge! Turf pitch booked from 7:30 PM.",
                lastCounterByTeamName = "Emerald Spartans",
                authorizedScorerIdsCsv = "usr_captain_4,usr_captain_1",
                createdAt = now - (5 * hour),
                updatedAt = now - (5 * hour)
            ),
            // 4. NEGOTIATING INVITATION
            MatchEntity(
                id = "match_neg_1",
                homeTeamId = "team_royal",
                awayTeamId = "team_thunder",
                homeTeamName = "Royal Strikers",
                awayTeamName = "Thunderbolts XI",
                proposerCaptainId = "usr_captain_1",
                status = MatchStatus.NEGOTIATING.name,
                format = MatchFormat.ODI_30.name,
                oversPerSide = 30,
                scheduledAtMillis = now + (7 * day),
                venue = "Central Oval, Bay Area",
                proposalNote = "Counter-proposal: Can we start at 8:30 AM instead of 9:00 AM?",
                lastCounterByTeamName = "Thunderbolts XI",
                authorizedScorerIdsCsv = "usr_captain_1,usr_captain_2",
                createdAt = now - (12 * hour),
                updatedAt = now - (2 * hour)
            ),
            // 5. COMPLETED HISTORICAL MATCH 1
            MatchEntity(
                id = "match_done_1",
                homeTeamId = "team_royal",
                awayTeamId = "team_mavericks",
                homeTeamName = "Royal Strikers",
                awayTeamName = "Crest Mavericks",
                proposerCaptainId = "usr_captain_1",
                status = MatchStatus.COMPLETED.name,
                format = MatchFormat.T20.name,
                oversPerSide = 20,
                scheduledAtMillis = now - (6 * day),
                venue = "Central Oval, Bay Area",
                tossWinnerTeamId = "team_royal",
                tossWinnerName = "Royal Strikers",
                tossDecision = TossDecision.BAT.name,
                currentInnings = 2,
                homeRuns = 178,
                homeWickets = 5,
                homeLegalBalls = 120,
                awayRuns = 162,
                awayWickets = 8,
                awayLegalBalls = 120,
                winnerTeamId = "team_royal",
                resultSummary = "Royal Strikers won by 16 runs",
                createdAt = now - (10 * day),
                updatedAt = now - (6 * day)
            ),
            // 6. COMPLETED HISTORICAL MATCH 2
            MatchEntity(
                id = "match_done_2",
                homeTeamId = "team_thunder",
                awayTeamId = "team_spartans",
                homeTeamName = "Thunderbolts XI",
                awayTeamName = "Emerald Spartans",
                proposerCaptainId = "usr_captain_2",
                status = MatchStatus.COMPLETED.name,
                format = MatchFormat.T20.name,
                oversPerSide = 20,
                scheduledAtMillis = now - (11 * day),
                venue = "Riverside Turf, East District",
                tossWinnerTeamId = "team_spartans",
                tossWinnerName = "Emerald Spartans",
                tossDecision = TossDecision.BOWL.name,
                currentInnings = 2,
                homeRuns = 152,
                homeWickets = 7,
                homeLegalBalls = 120,
                awayRuns = 155,
                awayWickets = 4,
                awayLegalBalls = 111,
                winnerTeamId = "team_spartans",
                resultSummary = "Emerald Spartans won by 6 wickets",
                createdAt = now - (14 * day),
                updatedAt = now - (11 * day)
            )
        )

        val liveBalls = listOf(
            BallEventEntity("be_1", "match_live_1", 2, 13, 3, "team_royal", "team_thunder", "p_royal_1", "Aarav Sharma", "p_royal_2", "p_thunder_4", "Yashwant Reddy", 1, 0, ExtraType.NONE.name, false, false, false, WicketType.NONE.name, commentary = "13.3: Aarav Sharma pushes to mid-off for a quick single.", createdAt = now - 300_000),
            BallEventEntity("be_2", "match_live_1", 2, 13, 4, "team_royal", "team_thunder", "p_royal_2", "Rohan Verma", "p_royal_1", "p_thunder_4", "Yashwant Reddy", 4, 0, ExtraType.NONE.name, true, false, false, WicketType.NONE.name, commentary = "13.4: FOUR! Rohan Verma drives crisply through extra cover!", createdAt = now - 240_000),
            BallEventEntity("be_3", "match_live_1", 2, 13, 5, "team_royal", "team_thunder", "p_royal_2", "Rohan Verma", "p_royal_1", "p_thunder_4", "Yashwant Reddy", 2, 0, ExtraType.NONE.name, false, false, false, WicketType.NONE.name, commentary = "13.5: Flicked into the deep midwicket gap for two runs.", createdAt = now - 180_000),
            BallEventEntity("be_4", "match_live_1", 2, 13, 6, "team_royal", "team_thunder", "p_royal_2", "Rohan Verma", "p_royal_1", "p_thunder_4", "Yashwant Reddy", 1, 0, ExtraType.NONE.name, false, false, false, WicketType.NONE.name, commentary = "13.6: Worked down to third man to keep strike.", createdAt = now - 120_000),
            BallEventEntity("be_5", "match_live_1", 2, 14, 1, "team_royal", "team_thunder", "p_royal_1", "Aarav Sharma", "p_royal_2", "p_thunder_4", "Yashwant Reddy", 6, 0, ExtraType.NONE.name, false, true, false, WicketType.NONE.name, commentary = "14.1: SIX! Massive lofted straight drive over the sightscreen!", createdAt = now - 60_000),
            BallEventEntity("be_6", "match_live_1", 2, 14, 2, "team_royal", "team_thunder", "p_royal_1", "Aarav Sharma", "p_royal_2", "p_thunder_4", "Yashwant Reddy", 0, 0, ExtraType.NONE.name, false, false, false, WicketType.NONE.name, commentary = "14.2: Good length delivery, defended solidly back to the bowler.", createdAt = now - 30_000)
        )

        val matchStats = listOf(
            // Live match 1st innings (Thunderbolts XI)
            PlayerMatchStatEntity("ms_1", "match_live_1", "p_thunder_1", "team_thunder", "Vikram Patel", 1, runs = 68, ballsFaced = 44, fours = 7, sixes = 3, isOut = true, dismissalText = "c Kabir b Siddharth", oversBalls = 18, runsConceded = 24, wickets = 1, matchDateMillis = now, opponentName = "Royal Strikers"),
            PlayerMatchStatEntity("ms_2", "match_live_1", "p_thunder_2", "team_thunder", "Karan Gill", 1, runs = 54, ballsFaced = 38, fours = 6, sixes = 2, isOut = true, dismissalText = "b Rohan Verma", matchDateMillis = now, opponentName = "Royal Strikers"),
            PlayerMatchStatEntity("ms_3", "match_live_1", "p_thunder_3", "team_thunder", "Nikhil Rao", 1, runs = 26, ballsFaced = 21, fours = 2, sixes = 1, isOut = false, dismissalText = "not out", matchDateMillis = now, opponentName = "Royal Strikers"),
            PlayerMatchStatEntity("ms_4", "match_live_1", "p_thunder_4", "team_thunder", "Yashwant Reddy", 1, runs = 8, ballsFaced = 7, fours = 1, sixes = 0, isOut = true, dismissalText = "run out", oversBalls = 20, runsConceded = 29, wickets = 1, matchDateMillis = now, opponentName = "Royal Strikers"),
            PlayerMatchStatEntity("ms_5", "match_live_1", "p_thunder_5", "team_thunder", "Pranav Joshi", 1, oversBalls = 24, runsConceded = 31, wickets = 1, matchDateMillis = now, opponentName = "Royal Strikers"),
            // Live match 2nd innings (Royal Strikers)
            PlayerMatchStatEntity("ms_6", "match_live_1", "p_royal_1", "team_royal", "Aarav Sharma", 2, runs = 58, ballsFaced = 34, fours = 5, sixes = 3, isOut = false, dismissalText = "not out", matchDateMillis = now, opponentName = "Thunderbolts XI"),
            PlayerMatchStatEntity("ms_7", "match_live_1", "p_royal_2", "team_royal", "Rohan Verma", 2, runs = 31, ballsFaced = 22, fours = 4, sixes = 1, isOut = false, dismissalText = "not out", oversBalls = 24, runsConceded = 28, wickets = 2, matchDateMillis = now, opponentName = "Thunderbolts XI"),
            PlayerMatchStatEntity("ms_8", "match_live_1", "p_royal_3", "team_royal", "Kabir Malhotra", 2, runs = 21, ballsFaced = 19, fours = 3, sixes = 0, isOut = true, dismissalText = "c Nikhil b Vikram", matchDateMillis = now, opponentName = "Thunderbolts XI"),
            PlayerMatchStatEntity("ms_9", "match_live_1", "p_royal_4", "team_royal", "Siddharth Nair", 2, oversBalls = 24, runsConceded = 26, wickets = 3, matchDateMillis = now, opponentName = "Thunderbolts XI"),
            PlayerMatchStatEntity("ms_10", "match_live_1", "p_royal_6", "team_royal", "Ishaan Mehta", 2, oversBalls = 24, runsConceded = 34, wickets = 1, matchDateMillis = now, opponentName = "Thunderbolts XI"),

            // Historical match done_1 stats for performance charts
            PlayerMatchStatEntity("ms_h1", "match_done_1", "p_royal_1", "team_royal", "Aarav Sharma", 1, runs = 82, ballsFaced = 49, fours = 8, sixes = 4, isOut = true, dismissalText = "c Saad b Bilal", matchDateMillis = now - (6 * day), opponentName = "Crest Mavericks"),
            PlayerMatchStatEntity("ms_h2", "match_done_1", "p_royal_2", "team_royal", "Rohan Verma", 1, runs = 44, ballsFaced = 28, fours = 4, sixes = 2, isOut = false, dismissalText = "not out", oversBalls = 24, runsConceded = 24, wickets = 3, matchDateMillis = now - (6 * day), opponentName = "Crest Mavericks"),
            PlayerMatchStatEntity("ms_h3", "match_done_1", "p_royal_4", "team_royal", "Siddharth Nair", 1, runs = 6, ballsFaced = 5, fours = 1, sixes = 0, isOut = false, dismissalText = "not out", oversBalls = 24, runsConceded = 19, wickets = 3, matchDateMillis = now - (6 * day), opponentName = "Crest Mavericks"),
            PlayerMatchStatEntity("ms_h4", "match_done_1", "p_mav_1", "team_mavericks", "Hamza Tariq", 2, runs = 71, ballsFaced = 46, fours = 7, sixes = 2, isOut = true, dismissalText = "b Siddharth", matchDateMillis = now - (6 * day), opponentName = "Royal Strikers"),
            PlayerMatchStatEntity("ms_h5", "match_done_1", "p_mav_2", "team_mavericks", "Bilal Raza", 2, runs = 12, ballsFaced = 9, fours = 1, sixes = 1, isOut = true, dismissalText = "b Rohan Verma", oversBalls = 24, runsConceded = 27, wickets = 3, matchDateMillis = now - (6 * day), opponentName = "Royal Strikers"),

            // Extra historical entries for graphs
            PlayerMatchStatEntity("ms_h6", "match_prev_a", "p_royal_1", "team_royal", "Aarav Sharma", 1, runs = 47, ballsFaced = 33, fours = 5, sixes = 1, isOut = true, dismissalText = "lbw", matchDateMillis = now - (13 * day), opponentName = "Emerald Spartans"),
            PlayerMatchStatEntity("ms_h7", "match_prev_b", "p_royal_1", "team_royal", "Aarav Sharma", 1, runs = 94, ballsFaced = 55, fours = 9, sixes = 5, isOut = false, dismissalText = "not out", matchDateMillis = now - (20 * day), opponentName = "Thunderbolts XI"),
            PlayerMatchStatEntity("ms_h8", "match_prev_a", "p_royal_2", "team_royal", "Rohan Verma", 1, runs = 62, ballsFaced = 39, fours = 6, sixes = 3, isOut = true, dismissalText = "caught", oversBalls = 24, runsConceded = 21, wickets = 2, matchDateMillis = now - (13 * day), opponentName = "Emerald Spartans"),
            PlayerMatchStatEntity("ms_h9", "match_prev_b", "p_royal_2", "team_royal", "Rohan Verma", 1, runs = 29, ballsFaced = 20, fours = 3, sixes = 1, isOut = true, dismissalText = "bowled", oversBalls = 24, runsConceded = 32, wickets = 1, matchDateMillis = now - (20 * day), opponentName = "Thunderbolts XI")
        )

        val messages = listOf(
            // Team Group Chat: Royal Strikers
            ChatMessageEntity("msg_1", "team_royal", ChatType.TEAM.name, "usr_captain_1", "Aarav Sharma", UserRole.CAPTAIN.name, "Royal Strikers", "Team Announcement: Practice nets tomorrow at 6:00 PM at Central Oval. Bring match whites!", isAnnouncement = true, timestamp = now - (5 * hour)),
            ChatMessageEntity("msg_2", "team_royal", ChatType.TEAM.name, "usr_player_1", "Rohan Verma", UserRole.PLAYER.name, "Royal Strikers", "Copy that skip! Bringing the new practice balls too.", timestamp = now - (4 * hour)),
            ChatMessageEntity("msg_3", "team_royal", ChatType.TEAM.name, "usr_captain_1", "Aarav Sharma", UserRole.CAPTAIN.name, "Royal Strikers", "Rohan & Kabir are confirmed as authorized scorers for tonight's live fixture.", timestamp = now - (3 * hour)),

            // Match Chat: match_upcoming_1
            ChatMessageEntity("msg_m1", "match_upcoming_1", ChatType.MATCH.name, "usr_captain_1", "Aarav Sharma", UserRole.CAPTAIN.name, "Royal Strikers", "Hey Hamza! Looking forward to Sunday's T20 at Metro Park. Are turf spikes allowed?", timestamp = now - (6 * hour)),
            ChatMessageEntity("msg_m2", "match_upcoming_1", ChatType.MATCH.name, "usr_captain_3", "Hamza Tariq", UserRole.CAPTAIN.name, "Crest Mavericks", "Rubber studs or turf shoes only on the astro-turf strip. Gates open 30 mins before toss!", timestamp = now - (5 * hour)),

            // Match Chat: match_neg_1
            ChatMessageEntity("msg_m3", "match_neg_1", ChatType.MATCH.name, "usr_captain_2", "Vikram Patel", UserRole.CAPTAIN.name, "Thunderbolts XI", "Morning Aarav, 30 overs sounds great. Can we push start to 8:30 AM for better light?", timestamp = now - (2 * hour))
        )

        val notifications = listOf(
            NotificationEntity("n_1", "ALL", NotificationType.LIVE_UPDATE.name, "LIVE: Royal Strikers vs Thunderbolts XI", "Royal Strikers are 118/2 (14.2 ov) chasing 165!", targetMatchId = "match_live_1", isRead = false, createdAt = now - 60_000),
            NotificationEntity("n_2", "usr_captain_1", NotificationType.INVITE.name, "New T10 Challenge from Emerald Spartans", "Daniel Brooks invited Royal Strikers for a 10-over floodlight match.", targetMatchId = "match_invite_1", isRead = false, createdAt = now - (5 * hour)),
            NotificationEntity("n_3", "usr_captain_1", NotificationType.NEGOTIATED.name, "Thunderbolts XI Counter-Proposed", "Vikram Patel requested 8:30 AM start at Central Oval.", targetMatchId = "match_neg_1", isRead = false, createdAt = now - (2 * hour)),
            NotificationEntity("n_4", "ALL", NotificationType.MESSAGE.name, "Team Announcement — Royal Strikers", "Practice nets tomorrow at 6:00 PM at Central Oval.", targetChannelId = "team_royal", isRead = true, createdAt = now - (5 * hour))
        )

        val reports = listOf(
            ContentReportEntity(
                id = "rep_1",
                reporterUserId = "usr_player_1",
                reporterName = "Rohan Verma",
                targetMessageId = "msg_m2",
                targetChannelId = "match_upcoming_1",
                targetText = "Sample flagged scheduling dispute message for admin review.",
                reportedUserId = "usr_captain_3",
                reportedUserName = "Hamza Tariq",
                reason = "Unsportsmanlike remark in match chat",
                status = ReportStatus.OPEN.name,
                createdAt = now - (4 * hour)
            )
        )

        dao.insertUsers(users)
        dao.insertTeams(teams)
        dao.insertPlayers(players)
        dao.insertMatches(matches)
        dao.insertBallEvents(liveBalls)
        dao.insertPlayerMatchStats(matchStats)
        dao.insertMessages(messages)
        dao.insertNotifications(notifications)
        dao.insertReports(reports)
    }
}
