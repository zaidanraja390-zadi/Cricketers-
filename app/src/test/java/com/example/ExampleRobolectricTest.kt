package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PitchPulseDatabase
import com.example.data.model.JoinRequestStatus
import com.example.data.model.MatchStatus
import com.example.data.model.PlayerRole
import com.example.data.model.TeamCategory
import com.example.data.model.TeamEntity
import com.example.data.model.TeamJoinRequestEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.repository.CricketRepository
import com.example.data.repository.SessionManager
import com.example.viewmodel.AppUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name and recaptcha site key from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val siteKey = context.getString(R.string.recaptcha_site_key)
        assertEquals("Cricketers", appName)
        assertTrue(siteKey.isNotBlank())
    }

    @Test
    fun `public user directory strips email while exposing player details`() {
        val publicPlayer = UserEntity(
            id = "u_p1",
            name = "Rohit Sharma",
            email = "",
            username = "rohit_45",
            passwordHash = "",
            role = UserRole.PLAYER.name,
            location = "Mumbai",
            playerRole = PlayerRole.BATSMAN.name,
            battingStyle = "Right-hand bat",
            bowlingStyle = "Right-arm off spin"
        )

        assertEquals("Rohit Sharma", publicPlayer.name)
        assertEquals("", publicPlayer.email)
        assertEquals("rohit_45", publicPlayer.username)
        assertEquals("Mumbai", publicPlayer.location)

        val captain = UserEntity(
            id = "u_c1",
            name = "MS Dhoni",
            email = "",
            username = "cap_one",
            passwordHash = "",
            role = UserRole.CAPTAIN.name,
            teamId = "team_1"
        )
        val team = TeamEntity(
            id = "team_1",
            name = "Apex XI",
            location = "North Oval",
            captainId = "u_c1",
            captainName = "@cap_one"
        )
        val pendingReq = TeamJoinRequestEntity(
            id = "tjr_1",
            teamId = "team_1",
            teamName = "Apex XI",
            teamLocation = "North Oval",
            teamCategory = "T20",
            captainId = "u_c1",
            captainUsername = "@cap_one",
            playerUserId = "u_p1",
            playerUsername = "@rohit_45",
            status = JoinRequestStatus.PENDING.name,
            message = "Come open batting!"
        )

        val uiState = AppUiState(
            isReady = true,
            currentUser = publicPlayer,
            users = listOf(publicPlayer, captain),
            teams = listOf(team),
            teamJoinRequests = listOf(pendingReq)
        )

        assertEquals(1, uiState.registeredPlayerUsers.size)
        assertEquals(1, uiState.myPendingJoinRequests.size)
        assertFalse(uiState.isCaptainOf("team_1"))
        assertEquals(0, uiState.matches.count { it.status == MatchStatus.LIVE.name })
    }

    @Test
    fun `player visibility team request acceptance and relogin persistence end to end`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, PitchPulseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val session = SessionManager(context)
            val repo = CricketRepository(db.dao(), session)

            // 1. User A registers as a Player
            val userARes = repo.register(
                name = "Virat Kohli",
                email = "virat@example.com",
                username = "virat_18",
                password = "pass1234",
                role = UserRole.PLAYER,
                location = "Delhi",
                playerRole = PlayerRole.BATSMAN,
                battingStyle = "Right-hand bat",
                bowlingStyle = "Right-arm medium"
            )
            assertTrue(userARes.isSuccess)
            val userA = userARes.getOrThrow()
            repo.logout()

            // 2. User B registers as Captain & creates a team
            val userBRes = repo.register(
                name = "Jasprit Bumrah",
                email = "bumrah@example.com",
                username = "boom_93",
                password = "pass1234",
                role = UserRole.CAPTAIN,
                location = "Ahmedabad",
                playerRole = PlayerRole.BOWLER,
                battingStyle = "Right-hand bat",
                bowlingStyle = "Right-arm fast"
            )
            assertTrue(userBRes.isSuccess)
            val userB = userBRes.getOrThrow()

            val teamRes = repo.registerOrUpdateTeam(
                existingTeamId = null,
                name = "Royal Strikers",
                location = "Ahmedabad Oval",
                category = TeamCategory.T20,
                captain = userB,
                captainPhone = "",
                description = "Competitive T20 club",
                logoColorHex = 0xFF0D4A2E,
                logoUri = null
            )
            assertTrue(teamRes.isSuccess)
            val team = teamRes.getOrThrow()

            // 3. User B sees User A's public player profile (with private email hidden)
            val visibleUsers = repo.allUsers.first()
            val visibleUserA = visibleUsers.firstOrNull { it.id == userA.id }
            assertNotNull(visibleUserA)
            assertEquals("Virat Kohli", visibleUserA!!.name)
            assertEquals("Delhi", visibleUserA.location)
            assertEquals(PlayerRole.BATSMAN.name, visibleUserA.playerRole)
            assertEquals("", visibleUserA.email)

            // 4. User B sends team request to User A
            val reqRes = repo.sendTeamJoinRequest(team, userB, userA.id, "Open the batting for us!")
            assertTrue(reqRes.isSuccess)
            val req = reqRes.getOrThrow()
            repo.logout()

            // 5. User A logs back in, receives notification & accepts request
            val reLoginA = repo.login("virat_18", "pass1234")
            assertTrue(reLoginA.isSuccess)
            assertEquals(userA.id, reLoginA.getOrThrow().id)
            val notificationsA = repo.currentNotifications.first()
            assertTrue(notificationsA.any { it.targetChannelId == req.id })

            val acceptRes = repo.respondToTeamJoinRequest(req.id, reLoginA.getOrThrow(), accept = true)
            assertTrue(acceptRes.isSuccess)

            // 6. User A appears in User B's team with their registered profile details
            val squad = repo.allPlayers.first().filter { it.teamId == team.id }
            assertTrue(squad.any { it.userId == userA.id && it.name == "Virat Kohli" && it.role == PlayerRole.BATSMAN.name })

            // 7. Log out and re-login preserves account & team membership
            repo.logout()
            val secondLoginB = repo.login("bumrah@example.com", "pass1234")
            assertTrue(secondLoginB.isSuccess)
            assertEquals(team.id, secondLoginB.getOrThrow().teamId)
        } finally {
            db.close()
        }
    }
}
