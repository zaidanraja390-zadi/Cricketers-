package com.example

import com.example.data.model.JoinRequestStatus
import com.example.data.model.MatchStatus
import com.example.data.model.PlayerEntity
import com.example.data.model.PlayerRole
import com.example.data.model.TeamEntity
import com.example.data.model.TeamJoinRequestEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.remote.SupabaseClient
import com.example.data.remote.SupabaseConfig
import com.example.data.remote.toSupabaseDto
import com.example.data.repository.CricketRepository
import com.example.viewmodel.AppUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleRobolectricTest {

    @Test
    fun `supabase dto roundtrip preserves user team player and join request fields`() {
        val user = UserEntity(
            id = "auth-uuid-1",
            name = "Arjun Patel",
            email = "arjun@example.com",
            username = "arjun_patel",
            passwordHash = "should_never_leave_client",
            role = UserRole.PLAYER.name,
            teamId = "team_1",
            playerId = "p_1",
            avatarUri = "https://example.supabase.co/storage/v1/object/public/cricketers-media/avatars/a.jpg",
            location = "Mumbai",
            playerRole = PlayerRole.BATSMAN.name,
            battingStyle = "Right-hand bat",
            bowlingStyle = "Right-arm off spin"
        )
        val mappedUser = user.toSupabaseDto().toEntity(emailOverride = "arjun@example.com")
        assertEquals(user.id, mappedUser.id)
        assertEquals(user.name, mappedUser.name)
        assertEquals(user.username, mappedUser.username)
        assertEquals("", mappedUser.passwordHash)
        assertEquals("arjun@example.com", mappedUser.email)
        assertEquals(user.avatarUri, mappedUser.avatarUri)

        val team = TeamEntity(
            id = "team_1",
            name = "Apex XI",
            location = "North Oval",
            captainId = "auth-uuid-2",
            captainName = "@cap_one",
            wins = 3,
            losses = 1
        )
        assertEquals(team, team.toSupabaseDto().toEntity())

        val player = PlayerEntity(
            id = "p_1",
            teamId = "team_1",
            userId = "auth-uuid-1",
            name = "Arjun Patel",
            jerseyNumber = 7,
            role = PlayerRole.BATSMAN.name,
            isAuthorizedScorer = true,
            totalRuns = 150
        )
        assertEquals(player, player.toSupabaseDto().toEntity())

        val request = TeamJoinRequestEntity(
            id = "tjr_1",
            teamId = "team_1",
            teamName = "Apex XI",
            teamLocation = "North Oval",
            teamCategory = "T20",
            captainId = "auth-uuid-2",
            captainUsername = "@cap_one",
            playerUserId = "auth-uuid-1",
            playerUsername = "@arjun_patel",
            status = JoinRequestStatus.PENDING.name,
            message = "Open the batting for us!"
        )
        assertEquals(request, request.toSupabaseDto().toEntity())
    }

    @Test
    fun `supabase client validates url and maps database errors cleanly`() {
        assertTrue(SupabaseClient.validateUrl("https://abcdefg.supabase.co"))
        assertFalse(SupabaseClient.validateUrl("https://YOUR_PROJECT_REF.supabase.co"))
        assertFalse(SupabaseClient.validateUrl("http://insecure.supabase.co"))

        val missingTableMsg = SupabaseClient.parseSupabaseError(
            statusCode = 404,
            rawBody = """{"code":"PGRST205","message":"Could not find the table 'public.users' in the schema cache"}"""
        )
        assertTrue(missingTableMsg.contains("supabase/schema.sql"))

        val missingRpcMsg = SupabaseClient.parseSupabaseError(
            statusCode = 404,
            rawBody = """{"code":"PGRST202","message":"Could not find the function public.is_username_available"}"""
        )
        assertTrue(missingRpcMsg.contains("supabase/schema.sql"))

        assertFalse(SupabaseClient.isJwtToken("sb_publishable_example_opaque_key"))
        assertTrue(SupabaseClient.isJwtToken("eyJhbGciOi.eyJyb2xlIjoi.c2lnbmF0dXJl"))

        assertEquals(
            "https://lazpmaauhbibdulqgvoi.supabase.co",
            SupabaseConfig.normalizeUrl(" \"https://lazpmaauhbibdulqgvoi.supabase.co/rest/v1/\" ")
        )
        assertEquals(
            "https://lazpmaauhbibdulqgvoi.supabase.co",
            SupabaseConfig.normalizeUrl("lazpmaauhbibdulqgvoi")
        )
        val swappedKeyIssue = SupabaseConfig.diagnoseConfiguration(
            "https://lazpmaauhbibdulqgvoi.supabase.co",
            "lazpmaauhbibdulqgvoi"
        )
        assertTrue(swappedKeyIssue?.contains("Project ID") == true)
        assertEquals(
            null,
            SupabaseConfig.diagnoseConfiguration(
                "https://lazpmaauhbibdulqgvoi.supabase.co",
                "sb_publishable_example_valid_key_123"
            )
        )

        val duplicateMsg = SupabaseClient.parseSupabaseError(
            statusCode = 409,
            rawBody = """{"code":"23505","message":"duplicate key value violates unique constraint"}"""
        )
        assertTrue(duplicateMsg.contains("already taken"))

        val rateLimitMsg = SupabaseClient.parseSupabaseError(
            statusCode = 429,
            rawBody = """{"code":429,"error_code":"over_email_send_rate_limit","msg":"email rate limit exceeded"}"""
        )
        assertTrue(rateLimitMsg.contains("Confirm email"))

        val signupsDisabledMsg = SupabaseClient.parseSupabaseError(
            statusCode = 422,
            rawBody = """{"code":422,"error_code":"signup_disabled","msg":"Signups not allowed for this instance"}"""
        )
        assertTrue(signupsDisabledMsg.contains("Allow new users to sign up"))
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

    @Test
    fun `file reader returns bytes for valid files and throws clear error on missing or empty files`() {
        val tempDir = java.nio.file.Files.createTempDirectory("cricketers_media_test").toFile()
        try {
            val validFile = java.io.File(tempDir, "avatar.jpg").apply {
                writeBytes(byteArrayOf(1, 2, 3, 4))
            }
            val bytes = SupabaseClient.readExistingFileBytes(validFile)
            assertEquals(4, bytes.size)

            val missingFile = java.io.File(tempDir, "missing.jpg")
            var missingError: String? = null
            try {
                SupabaseClient.readExistingFileBytes(missingFile)
            } catch (e: java.io.IOException) {
                missingError = e.message
            }
            assertTrue(missingError?.contains("Failed to read file") == true)

            val emptyFile = java.io.File(tempDir, "empty.jpg").apply { createNewFile() }
            var emptyError: String? = null
            try {
                SupabaseClient.readExistingFileBytes(emptyFile)
            } catch (e: java.io.IOException) {
                emptyError = e.message
            }
            assertTrue(emptyError?.contains("empty") == true)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `username-only registration builds valid unique internal auth emails`() {
        val a = CricketRepository.buildInternalAuthEmail("@Virat.Kohli")
        val b = CricketRepository.buildInternalAuthEmail("virat_kohli")
        val c = CricketRepository.buildInternalAuthEmail("virat.kohli")

        assertEquals(c, a)
        assertTrue(a.endsWith("@cricketers.app"))
        assertTrue(b.endsWith("@cricketers.app"))
        assertFalse(a == b)
        assertFalse(a.substringBefore("@").contains("."))
    }
}
