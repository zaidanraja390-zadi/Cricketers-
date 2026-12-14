package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PitchPulseDatabase
import com.example.data.model.ExtraType
import com.example.data.model.JoinRequestStatus
import com.example.data.model.MatchFormat
import com.example.data.model.MatchStatus
import com.example.data.model.PlayerRole
import com.example.data.model.TeamCategory
import com.example.data.model.TossDecision
import com.example.data.model.UserRole
import com.example.data.model.WicketType
import com.example.data.repository.CricketRepository
import com.example.data.repository.SessionManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var db: PitchPulseDatabase
    private lateinit var repo: CricketRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PitchPulseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = CricketRepository(db.dao(), SessionManager(context))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Cricketers", appName)
    }

    @Test
    fun `no bots seeded and genuine registration unique team and live scoring work`() = runBlocking {
        repo.ensureSeeded()
        assertTrue(repo.allUsers.first().isEmpty())
        assertTrue(repo.allTeams.first().isEmpty())

        // Register two genuine captains with email + username + password, sign in with username only
        val cap1 = repo.register("Real Captain One", "cap1@example.com", "captain_one", "secret12", UserRole.CAPTAIN).getOrThrow()
        repo.logout()
        val loginRes = repo.login("captain_one", "secret12")
        assertTrue(loginRes.isSuccess)
        val home = repo.registerOrUpdateTeam(
            existingTeamId = null,
            name = "City Strikers",
            location = "Central Oval",
            category = TeamCategory.T20,
            captain = cap1,
            captainPhone = "555-0101",
            description = "Genuine club side",
            logoColorHex = 0xFF0D4A2E,
            logoUri = null
        ).getOrThrow()

        // Unique team name validation
        val dupTeam = repo.registerOrUpdateTeam(
            existingTeamId = null,
            name = "City Strikers",
            location = "Test Oval",
            category = TeamCategory.T20,
            captain = cap1,
            captainPhone = "555-0100",
            description = "Duplicate test",
            logoColorHex = 0xFF0D4A2E,
            logoUri = null
        )
        assertTrue(dupTeam.isFailure)

        val cap2 = repo.register("Real Captain Two", "cap2@example.com", "captain_two", "secret12", UserRole.CAPTAIN).getOrThrow()
        val away = repo.registerOrUpdateTeam(
            existingTeamId = null,
            name = "Metro Challengers",
            location = "Metro Park",
            category = TeamCategory.T20,
            captain = cap2,
            captainPhone = "555-0102",
            description = "Challenger club",
            logoColorHex = 0xFF155E75,
            logoUri = null
        ).getOrThrow()

        repo.savePlayer(null, away.id, "Metro Bowler", 99, PlayerRole.BOWLER, "Right-hand bat", "Right-arm fast", null, false).getOrThrow()

        // Matchmaking -> Toss -> Live Scoring -> Undo
        val inviteRes = repo.sendMatchInvitation(
            challengerTeam = home,
            opponentTeam = away,
            proposerUser = cap1,
            format = MatchFormat.T20,
            oversPerSide = 20,
            scheduledAtMillis = System.currentTimeMillis() + 86400_000L,
            venue = "Central Oval",
            note = "Test match"
        )
        assertTrue(inviteRes.isSuccess)
        val match = inviteRes.getOrThrow()

        val tossRes = repo.recordTossAndStartMatch(match.id, home.id, TossDecision.BAT)
        assertTrue(tossRes.isSuccess)
        assertEquals(MatchStatus.LIVE.name, tossRes.getOrThrow().status)

        val ball1 = repo.recordBall(match.id, 6, ExtraType.NONE, WicketType.NONE).getOrThrow()
        assertEquals(6, ball1.homeRuns)
        assertEquals(1, ball1.homeLegalBalls)

        val ball2 = repo.recordBall(match.id, 0, ExtraType.WIDE, WicketType.NONE).getOrThrow()
        assertEquals(7, ball2.homeRuns)
        assertEquals(1, ball2.homeLegalBalls)

        val undone = repo.undoLastBall(match.id).getOrThrow()
        assertEquals(6, undone.homeRuns)
        assertEquals(1, undone.homeLegalBalls)
    }

    @Test
    fun `captain invites player and player joins only after accepting`() = runBlocking {
        repo.ensureSeeded()
        val cap = repo.register("Cap One", "cap@example.com", "cap_user", "secret12", UserRole.CAPTAIN).getOrThrow()
        val team = repo.registerOrUpdateTeam(
            existingTeamId = null,
            name = "Apex XI",
            location = "North Ground",
            category = TeamCategory.T20,
            captain = cap,
            captainPhone = "555-1234",
            description = "Test team",
            logoColorHex = 0xFF0D4A2E,
            logoUri = null
        ).getOrThrow()

        val playerUser = repo.register("Player One", "p1@example.com", "rohit_45", "secret12", UserRole.PLAYER).getOrThrow()
        assertEquals(null, playerUser.teamId)

        val sentReq = repo.sendTeamJoinRequest(team, cap, playerUser.id, "Come open batting!").getOrThrow()
        assertEquals(JoinRequestStatus.PENDING.name, sentReq.status)
        // Player must NOT be in the team until accepting
        assertEquals(null, db.dao().getUserById(playerUser.id)?.teamId)

        // Declining leaves player unlinked
        val declined = repo.respondToTeamJoinRequest(sentReq.id, playerUser, accept = false).getOrThrow()
        assertEquals(JoinRequestStatus.DECLINED.name, declined.status)
        assertEquals(null, db.dao().getUserById(playerUser.id)?.teamId)

        // Resend and accept -> joins squad
        val req2 = repo.sendTeamJoinRequest(team, cap, playerUser.id, "Second invite").getOrThrow()
        val accepted = repo.respondToTeamJoinRequest(req2.id, playerUser, accept = true).getOrThrow()
        assertEquals(JoinRequestStatus.ACCEPTED.name, accepted.status)
        val updatedPlayer = db.dao().getUserById(playerUser.id)!!
        assertEquals(team.id, updatedPlayer.teamId)
        assertTrue(db.dao().getPlayersByTeamOnce(team.id).any { it.userId == playerUser.id })

        // Deleting team unlinks members
        repo.deleteTeam(team.id)
        assertEquals(null, db.dao().getUserById(playerUser.id)?.teamId)
        assertEquals(null, db.dao().getUserById(cap.id)?.teamId)
        assertTrue(db.dao().getPlayersByTeamOnce(team.id).isEmpty())
    }
}
