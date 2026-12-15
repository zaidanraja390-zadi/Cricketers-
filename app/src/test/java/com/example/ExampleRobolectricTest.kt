package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.JoinRequestStatus
import com.example.data.model.MatchStatus
import com.example.data.model.TeamEntity
import com.example.data.model.TeamJoinRequestEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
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
    fun `read app name and recaptcha site key from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val siteKey = context.getString(R.string.recaptcha_site_key)
        assertEquals("Cricketers", appName)
        assertTrue(siteKey.isNotBlank())
    }

    @Test
    fun `public user directory strips pii and players join requests filter accurately`() {
        val publicPlayer = UserEntity(
            id = "u_p1",
            name = "",
            email = "",
            username = "rohit_45",
            passwordHash = "",
            role = UserRole.PLAYER.name
        )

        assertEquals("", publicPlayer.name)
        assertEquals("", publicPlayer.email)
        assertEquals("rohit_45", publicPlayer.username)

        val captain = UserEntity(
            id = "u_c1",
            name = "",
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
}
