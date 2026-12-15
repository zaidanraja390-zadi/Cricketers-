package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.JoinRequestStatus
import com.example.data.model.MatchStatus
import com.example.data.model.PlayerRole
import com.example.data.model.TeamEntity
import com.example.data.model.TeamJoinRequestEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.remote.PlayerDoc
import com.example.data.remote.PrivateUserDoc
import com.example.data.remote.PublicProfileDoc
import com.example.data.remote.TeamDoc
import com.example.data.remote.TeamJoinRequestDoc
import com.example.data.remote.buildFirestoreCreateMap
import com.example.viewmodel.AppUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name firestore database id and recaptcha site key from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val dbId = context.getString(R.string.firestore_database_id)
        val siteKey = context.getString(R.string.recaptcha_site_key)
        assertEquals("Cricketers", appName)
        assertTrue(dbId.isNotBlank())
        assertTrue(siteKey.isNotBlank())
    }

    @Test
    fun `firestore public profile doc hides pii while preserving cricket details`() {
        val publicDoc = PublicProfileDoc(
            id = "uid_p1",
            userId = "uid_p1",
            username = "rohit_45",
            displayName = "Rohit Sharma",
            avatarUri = "https://cdn.example.com/rohit.png",
            location = "Mumbai",
            playerRole = PlayerRole.BATSMAN.name,
            battingStyle = "Right-hand bat",
            bowlingStyle = "Right-arm off spin",
            role = UserRole.PLAYER.name,
            visibility = "PUBLIC",
            suspended = false
        )

        val mapped = publicDoc.toEntity()
        assertEquals("uid_p1", mapped.id)
        assertEquals("Rohit Sharma", mapped.name)
        assertEquals("rohit_45", mapped.username)
        assertEquals("", mapped.email)
        assertEquals("Mumbai", mapped.location)
        assertEquals(PlayerRole.BATSMAN.name, mapped.playerRole)
        assertFalse(mapped.isSuspended)

        val privateDoc = PrivateUserDoc(
            id = "uid_p1",
            userId = "uid_p1",
            name = "Rohit Sharma",
            email = "rohit@example.com",
            username = "rohit_45",
            role = UserRole.PLAYER.name,
            suspended = false
        )
        assertEquals("rohit@example.com", privateDoc.toEntity().email)
    }

    @Test
    fun `firestore map helper omits id and null fields`() {
        val payload = buildFirestoreCreateMap(
            "id" to "should_skip",
            "name" to "Royals XI",
            "logoUri" to null,
            "location" to "Mumbai"
        )
        assertFalse(payload.containsKey("id"))
        assertFalse(payload.containsKey("logoUri"))
        assertEquals("Royals XI", payload["name"])
        assertEquals("Mumbai", payload["location"])
        assertNull(payload["logoUri"])
    }

    @Test
    fun `firestore dto converters map teams players and join requests cleanly`() {
        val team = TeamDoc(
            id = "team_1",
            name = "Apex XI",
            nameLower = "apex xi",
            location = "North Oval",
            captainId = "uid_c1",
            captainName = "@cap_one",
            verified = true,
            suspended = false
        ).toEntity()
        assertTrue(team.isVerified)
        assertFalse(team.isSuspended)

        val player = PlayerDoc(
            id = "p_1",
            teamId = "team_1",
            userId = "uid_p1",
            name = "Rohit Sharma",
            jerseyNumber = 45,
            role = PlayerRole.BATSMAN.name,
            authorizedScorer = true
        ).toEntity()
        assertTrue(player.isAuthorizedScorer)
        assertEquals(45, player.jerseyNumber)

        val request = TeamJoinRequestDoc(
            id = "tjr_1",
            teamId = "team_1",
            teamName = "Apex XI",
            captainId = "uid_c1",
            captainUsername = "@cap_one",
            playerUserId = "uid_p1",
            playerUsername = "@rohit_45",
            status = JoinRequestStatus.PENDING.name,
            message = "Join us!"
        ).toEntity()
        assertEquals(JoinRequestStatus.PENDING.name, request.status)
    }

    @Test
    fun `ui state exposes cross-device players directory join requests and captain checks`() {
        val publicPlayer = UserEntity(
            id = "u_p1",
            name = "Rohit Sharma",
            email = "",
            username = "rohit_45",
            passwordHash = "",
            role = UserRole.PLAYER.name,
            location = "Mumbai",
            playerRole = PlayerRole.BATSMAN.name
        )
        val captain = UserEntity(
            id = "u_c1",
            name = "Skipper",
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

        val playerView = AppUiState(
            isReady = true,
            isLoading = false,
            currentUser = publicPlayer,
            users = listOf(publicPlayer, captain),
            teams = listOf(team),
            teamJoinRequests = listOf(pendingReq)
        )

        assertEquals(1, playerView.registeredPlayerUsers.size)
        assertEquals(1, playerView.myPendingJoinRequests.size)
        assertFalse(playerView.isCaptainOf("team_1"))
        assertEquals(0, playerView.matches.count { it.status == MatchStatus.LIVE.name })

        val captainView = playerView.copy(currentUser = captain)
        assertTrue(captainView.isCaptainOf("team_1"))
        assertEquals(1, captainView.myTeamPendingSentRequests.size)
    }
}
