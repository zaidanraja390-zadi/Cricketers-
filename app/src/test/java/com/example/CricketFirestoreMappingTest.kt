package com.example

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

class CricketFirestoreMappingTest {

    @Test
    fun `public profile strips email while preserving cross-device player card details`() {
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
    fun `firestore map helper omits id and null values`() {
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
    fun `firestore dtos map teams players join requests and ui directory state`() {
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

        val req = TeamJoinRequestDoc(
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
        assertEquals(JoinRequestStatus.PENDING.name, req.status)

        val playerUser = UserEntity(
            id = "uid_p1",
            name = "Rohit Sharma",
            email = "",
            username = "rohit_45",
            passwordHash = "",
            role = UserRole.PLAYER.name,
            location = "Mumbai",
            playerRole = PlayerRole.BATSMAN.name
        )
        val captainUser = UserEntity(
            id = "uid_c1",
            name = "Skipper",
            email = "",
            username = "cap_one",
            passwordHash = "",
            role = UserRole.CAPTAIN.name,
            teamId = "team_1"
        )
        val uiState = AppUiState(
            isReady = true,
            isLoading = false,
            currentUser = captainUser,
            users = listOf(playerUser, captainUser),
            teams = listOf(team),
            teamJoinRequests = listOf(
                TeamJoinRequestEntity(
                    id = "tjr_1",
                    teamId = "team_1",
                    teamName = "Apex XI",
                    teamLocation = "North Oval",
                    teamCategory = "T20",
                    captainId = "uid_c1",
                    captainUsername = "@cap_one",
                    playerUserId = "uid_p1",
                    playerUsername = "@rohit_45",
                    status = JoinRequestStatus.PENDING.name
                )
            )
        )

        assertEquals(1, uiState.registeredPlayerUsers.size)
        assertTrue(uiState.isCaptainOf("team_1"))
        assertEquals(1, uiState.myTeamPendingSentRequests.size)
        assertEquals(0, uiState.matches.count { it.status == MatchStatus.LIVE.name })
    }
}
