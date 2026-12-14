package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.JoinRequestStatus
import com.example.data.model.MatchStatus
import com.example.data.model.TeamEntity
import com.example.data.model.TeamJoinRequestEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.remote.FirestorePublicProfileDto
import com.example.data.remote.FirestoreTeamJoinRequestDto
import com.example.viewmodel.AppUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name and firestore database id from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val dbId = context.getString(R.string.firestore_database_id)
        assertEquals("Cricketers", appName)
        assertTrue(dbId.isNotBlank())
    }

    @Test
    fun `public profile strips pii and players join requests filter accurately`() {
        val publicPlayer = FirestorePublicProfileDto(
            id = "u_p1",
            userId = "u_p1",
            username = "rohit_45",
            role = UserRole.PLAYER.name,
            visibility = "PUBLIC",
            suspended = false
        ).toDomain()

        assertEquals("", publicPlayer.name)
        assertEquals("", publicPlayer.email)
        assertEquals("rohit_45", publicPlayer.username)

        val captain = UserEntity(
            id = "u_c1",
            name = "Captain Private",
            email = "cap@example.com",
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
        val pendingReq = FirestoreTeamJoinRequestDto(
            id = "tjr_1",
            teamId = "team_1",
            teamName = "Apex XI",
            teamLocation = "North Oval",
            teamCategory = "T20",
            captainId = "u_c1",
            captainUsername = "@cap_one",
            playerUserId = "u_p1",
            playerUsername = "@rohit_45",
            participantUids = listOf("u_c1", "u_p1"),
            status = JoinRequestStatus.PENDING.name,
            message = "Come open batting!"
        ).toDomain()

        val uiState = AppUiState(
            isReady = true,
            currentUser = publicPlayer,
            users = listOf(publicPlayer, captain.copy(name = "", email = "")),
            teams = listOf(team),
            teamJoinRequests = listOf(pendingReq)
        )

        assertEquals(1, uiState.registeredPlayerUsers.size)
        assertEquals(1, uiState.myPendingJoinRequests.size)
        assertFalse(uiState.isCaptainOf("team_1"))
        assertEquals(0, uiState.matches.count { it.status == MatchStatus.LIVE.name })
    }
}
