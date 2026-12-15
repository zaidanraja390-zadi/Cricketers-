package com.example.data.local

import java.security.MessageDigest

object PasswordHasher {
    fun hash(password: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(password.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

object DatabaseSeeder {
    suspend fun seedIfEmpty(@Suppress("UNUSED_PARAMETER") dao: PitchPulseDao) {
        // Real user accounts and teams are created via registration without hardcoded dummy data.
    }
}
