package com.example

import com.example.data.local.PasswordHasher
import com.example.data.model.JoinRequestStatus
import com.example.data.model.MatchStatus
import com.example.data.model.PlayerRole
import com.example.data.model.TeamEntity
import com.example.data.model.TeamJoinRequestEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.viewmodel.AppUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleRobolectricTest {

    @Test
    fun `password hasher produces deterministic non-plaintext sha256 digest`() {
        val hashA = PasswordHasher.hash("cricket_pass_99")
        val hashB = PasswordHasher.hash("cricket_pass_99")
        val hashOther = PasswordHasher.hash("different_pass")

        assertEquals(hashA, hashB)
        assertNotEquals(hashA, hashOther)
        assertEquals(64, hashA.length)
        assertFalse(hashA.contains("cricket_pass_99"))
    }

    @Test
    fun `ui state exposes players directory join requests and captain permissions`() {
        val player = UserEntity(
            id = "u_p1",
            name = "Arjun Patel",
            email = "arjun@example.com",
            username = "arjun_patel",
            passwordHash = "",
            role = UserRole.PLAYER.name,
            location = "Mumbai",
            playerRole = PlayerRole.BATSMAN.name
        )
        val captain = UserEntity(
            id = "u_c1",
            name = "Skipper",
            email = "skipper@example.com",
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
            playerUsername = "@arjun_patel",
            status = JoinRequestStatus.PENDING.name,
            message = "Join our opening lineup"
        )

        val playerView = AppUiState(
            isReady = true,
            isLoading = false,
            currentUser = player,
            users = listOf(player, captain),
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
