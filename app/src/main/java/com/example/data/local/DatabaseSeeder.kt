package com.example.data.local

import java.security.MessageDigest

object PasswordHasher {
    fun hash(password: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(("pitchpulse:$password").toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

object DatabaseSeeder {
    val legacyBotUserIds = listOf(
        "usr_captain_1",
        "usr_player_1",
        "usr_admin_1",
        "usr_captain_2",
        "usr_captain_3",
        "usr_captain_4"
    )

    private val legacyBotTeamIds = listOf(
        "team_royal",
        "team_thunder",
        "team_mavericks",
        "team_spartans"
    )

    private val legacyBotPlayerIds = listOf(
        "p_royal_1", "p_royal_2", "p_royal_3", "p_royal_4", "p_royal_5", "p_royal_6",
        "p_thunder_1", "p_thunder_2", "p_thunder_3", "p_thunder_4", "p_thunder_5",
        "p_mav_1", "p_mav_2", "p_mav_3", "p_mav_4",
        "p_spar_1", "p_spar_2", "p_spar_3", "p_spar_4"
    )

    private val legacyBotMatchIds = listOf(
        "match_live_1",
        "match_upcoming_1",
        "match_invite_1",
        "match_neg_1",
        "match_done_1",
        "match_done_2"
    )

    private val legacyBotBallEventIds = listOf(
        "be_1", "be_2", "be_3", "be_4", "be_5", "be_6"
    )

    private val legacyBotStatIds = listOf(
        "ms_1", "ms_2", "ms_3", "ms_4", "ms_5", "ms_6", "ms_7", "ms_8", "ms_9", "ms_10",
        "ms_h1", "ms_h2", "ms_h3", "ms_h4", "ms_h5", "ms_h6", "ms_h7", "ms_h8", "ms_h9"
    )

    private val legacyBotMessageIds = listOf(
        "msg_1", "msg_2", "msg_3", "msg_m1", "msg_m2", "msg_m3"
    )

    private val legacyBotNotificationIds = listOf(
        "n_1", "n_2", "n_3", "n_4"
    )

    private val legacyBotReportIds = listOf(
        "rep_1"
    )

    suspend fun seedIfEmpty(dao: PitchPulseDao) {
        // No bot or demo accounts/teams are seeded; only genuine user-registered data exists.
        dao.deleteReportsByIds(legacyBotReportIds)
        dao.deleteNotificationsByIds(legacyBotNotificationIds)
        dao.deleteMessagesByIds(legacyBotMessageIds)
        dao.deleteMatchStatsByIds(legacyBotStatIds)
        dao.deleteBallEventsByIds(legacyBotBallEventIds)
        dao.deleteMatchesByIds(legacyBotMatchIds)
        dao.deletePlayersByIds(legacyBotPlayerIds)
        dao.deleteTeamsByIds(legacyBotTeamIds)
        dao.deleteUsersByIds(legacyBotUserIds)
    }
}
