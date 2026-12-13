package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PitchPulseDatabase
import com.example.data.model.ExtraType
import com.example.data.model.MatchFormat
import com.example.data.model.MatchStatus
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
    fun `seeding login unique team and live scoring flow work`() = runBlocking {
        repo.ensureSeeded()
        val loginRes = repo.login("captain@pitchpulse.app", "cricket123")
        assertTrue(loginRes.isSuccess)
        val captain = loginRes.getOrThrow()
        assertEquals(UserRole.CAPTAIN.name, captain.role)

        // Unique team name validation
        val dupTeam = repo.registerOrUpdateTeam(
            existingTeamId = null,
            name = "Royal Strikers",
            location = "Test Oval",
            category = TeamCategory.T20,
            captain = captain,
            captainPhone = "555-0100",
            description = "Duplicate test",
            logoColorHex = 0xFF0D4A2E,
            logoUri = null
        )
        assertTrue(dupTeam.isFailure)

        // Matchmaking -> Toss -> Live Scoring -> Undo
        val teams = repo.allTeams.first()
        val home = teams.first { it.id == "team_royal" }
        val away = teams.first { it.id == "team_mavericks" }
        val inviteRes = repo.sendMatchInvitation(
            challengerTeam = home,
            opponentTeam = away,
            proposerUser = captain,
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
}
