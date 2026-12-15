package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.BallEventEntity
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ChatType
import com.example.data.model.ContentReportEntity
import com.example.data.model.ExtraType
import com.example.data.model.JoinRequestStatus
import com.example.data.model.MatchEntity
import com.example.data.model.MatchFormat
import com.example.data.model.MatchStatus
import com.example.data.model.NotificationEntity
import com.example.data.model.NotificationType
import com.example.data.model.PlayerEntity
import com.example.data.model.PlayerMatchStatEntity
import com.example.data.model.PlayerRole
import com.example.data.model.ReportStatus
import com.example.data.model.TeamCategory
import com.example.data.model.TeamEntity
import com.example.data.model.TeamJoinRequestEntity
import com.example.data.model.TossDecision
import com.example.data.model.UserEntity
import com.example.data.model.UserRole
import com.example.data.model.WicketType
import com.example.data.remote.BallEventDoc
import com.example.data.remote.ChatMessageDoc
import com.example.data.remote.ContentReportDoc
import com.example.data.remote.MatchDoc
import com.example.data.remote.NotificationDoc
import com.example.data.remote.OperationType
import com.example.data.remote.PlayerDoc
import com.example.data.remote.PlayerMatchStatDoc
import com.example.data.remote.PrivateUserDoc
import com.example.data.remote.PublicProfileDoc
import com.example.data.remote.TeamDoc
import com.example.data.remote.TeamJoinRequestDoc
import com.example.data.remote.buildFirestoreCreateMap
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class CurrentUserLoadState(
    val isLoaded: Boolean = false,
    val user: UserEntity? = null
)

class CricketRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    companion object {
        private const val TAG = "CricketRepository"
        const val BOOTSTRAPPED_ADMIN_EMAIL = "zaidanraja390@gmail.com"

        fun create(context: Context): CricketRepository {
            val dbId = context.getString(R.string.firestore_database_id)
            val firestore = FirebaseFirestore.getInstance(dbId)
            return CricketRepository(firestore, Firebase.auth)
        }
    }

    private val usernamePattern = Regex("^[a-zA-Z0-9_.]{3,30}$")

    // --- Real-Time Firestore Snapshot Helpers ---

    private fun <T> observeQueryList(
        path: String,
        query: Query,
        mapper: (DocumentSnapshot) -> T?
    ): Flow<List<T>> = callbackFlow {
        val registration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.e(TAG, "Snapshot listener failed on $path", error)
                close(error)
                return@addSnapshotListener
            }
            val items = snapshot?.documents?.mapNotNull { doc ->
                try {
                    mapper(doc)
                } catch (e: Exception) {
                    Log.w(TAG, "Skipping malformed doc ${doc.id} in $path", e)
                    null
                }
            } ?: emptyList()
            trySend(items)
        }
        awaitClose { registration.remove() }
    }

    private fun <T> observeDocument(
        path: String,
        docRef: com.google.firebase.firestore.DocumentReference,
        mapper: (DocumentSnapshot) -> T?
    ): Flow<T?> = callbackFlow {
        val registration = docRef.addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.e(TAG, "Document listener failed on $path", error)
                close(error)
                return@addSnapshotListener
            }
            val item = if (snapshot != null && snapshot.exists()) {
                try {
                    mapper(snapshot)
                } catch (e: Exception) {
                    Log.w(TAG, "Malformed document ${snapshot.id} at $path", e)
                    null
                }
            } else {
                null
            }
            trySend(item)
        }
        awaitClose { registration.remove() }
    }

    // --- Observed Streams (Scoped by UID) ---

    fun observeCurrentUserState(uid: String): Flow<CurrentUserLoadState> = callbackFlow {
        if (uid.isBlank()) {
            trySend(CurrentUserLoadState(isLoaded = true, user = null))
            awaitClose { }
            return@callbackFlow
        }
        val registration = db.collection("users").document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Current user listener failed for uid=$uid", error)
                    close(error)
                    return@addSnapshotListener
                }
                val entity = if (snapshot != null && snapshot.exists()) {
                    snapshot.toObject(PrivateUserDoc::class.java)?.toEntity()
                } else {
                    null
                }
                trySend(CurrentUserLoadState(isLoaded = true, user = entity))
            }
        awaitClose { registration.remove() }
    }

    fun observeAllUsers(currentUid: String, currentEmail: String): Flow<List<UserEntity>> =
        observeQueryList(
            path = "public_profiles",
            query = db.collection("public_profiles").whereEqualTo("visibility", "PUBLIC")
        ) { doc ->
            doc.toObject(PublicProfileDoc::class.java)?.let { profile ->
                val ownEmail = if (profile.userId == currentUid) currentEmail else ""
                profile.toEntity(ownEmail = ownEmail)
            }
        }.map { list ->
            list.sortedBy { (it.name.ifBlank { it.username }).lowercase() }
        }

    val allTeams: Flow<List<TeamEntity>> =
        observeQueryList(
            path = "teams",
            query = db.collection("teams").whereEqualTo("visibility", "PUBLIC")
        ) { doc ->
            doc.toObject(TeamDoc::class.java)?.toEntity()
        }.map { list -> list.sortedBy { it.name.lowercase() } }

    val allPlayers: Flow<List<PlayerEntity>> =
        observeQueryList(
            path = "players",
            query = db.collection("players").whereEqualTo("visibility", "PUBLIC")
        ) { doc ->
            doc.toObject(PlayerDoc::class.java)?.toEntity()
        }.map { list -> list.sortedBy { it.jerseyNumber } }

    val allMatches: Flow<List<MatchEntity>> =
        observeQueryList(
            path = "matches",
            query = db.collection("matches").whereEqualTo("visibility", "PUBLIC")
        ) { doc ->
            doc.toObject(MatchDoc::class.java)?.toEntity()
        }.map { list -> list.sortedByDescending { it.scheduledAtMillis } }

    val allMatchStats: Flow<List<PlayerMatchStatEntity>> =
        observeQueryList(
            path = "player_match_stats",
            query = db.collection("player_match_stats").whereEqualTo("visibility", "PUBLIC")
        ) { doc ->
            doc.toObject(PlayerMatchStatDoc::class.java)?.toEntity()
        }

    val allMessages: Flow<List<ChatMessageEntity>> =
        observeQueryList(
            path = "chat_messages",
            query = db.collection("chat_messages").whereEqualTo("visibility", "PUBLIC")
        ) { doc ->
            doc.toObject(ChatMessageDoc::class.java)?.toEntity()
        }.map { list -> list.sortedBy { it.timestamp } }

    fun observeNotifications(uid: String): Flow<List<NotificationEntity>> {
        if (uid.isBlank()) return flowOf(emptyList())
        return observeQueryList(
            path = "notifications",
            query = db.collection("notifications").whereIn("recipientUserId", listOf(uid, "ALL"))
        ) { doc ->
            doc.toObject(NotificationDoc::class.java)?.toEntity()
        }.map { list -> list.sortedByDescending { it.createdAt } }
    }

    fun observeTeamJoinRequests(uid: String): Flow<List<TeamJoinRequestEntity>> {
        if (uid.isBlank()) return flowOf(emptyList())
        return observeQueryList(
            path = "team_join_requests",
            query = db.collection("team_join_requests").whereArrayContains("participantUids", uid)
        ) { doc ->
            doc.toObject(TeamJoinRequestDoc::class.java)?.toEntity()
        }.map { list -> list.sortedByDescending { it.updatedAt } }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeReports(uid: String, currentUserFlow: Flow<UserEntity?>): Flow<List<ContentReportEntity>> {
        if (uid.isBlank()) return flowOf(emptyList())
        return currentUserFlow.flatMapLatest { user ->
            val isAdmin = user?.role == UserRole.ADMIN.name ||
                (auth.currentUser?.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) &&
                    auth.currentUser?.isEmailVerified == true)
            val query = if (isAdmin) {
                db.collection("content_reports").whereEqualTo("visibility", "MODERATION")
            } else {
                db.collection("content_reports").whereEqualTo("reporterUserId", uid)
            }
            observeQueryList("content_reports", query) { doc ->
                doc.toObject(ContentReportDoc::class.java)?.toEntity()
            }.map { list -> list.sortedByDescending { it.createdAt } }
        }
    }

    fun observeMatch(matchId: String): Flow<MatchEntity?> =
        observeDocument("matches/$matchId", db.collection("matches").document(matchId)) { doc ->
            doc.toObject(MatchDoc::class.java)?.toEntity()
        }

    fun observeBallEvents(matchId: String): Flow<List<BallEventEntity>> =
        observeQueryList(
            path = "ball_events",
            query = db.collection("ball_events")
                .whereEqualTo("matchId", matchId)
                .whereEqualTo("visibility", "PUBLIC")
        ) { doc ->
            doc.toObject(BallEventDoc::class.java)?.toEntity()
        }.map { list ->
            list.sortedWith(
                compareByDescending<BallEventEntity> { it.inningsNumber }
                    .thenByDescending { it.overNumber }
                    .thenByDescending { it.ballInOver }
                    .thenByDescending { it.createdAt }
            )
        }

    fun observeMatchStats(matchId: String): Flow<List<PlayerMatchStatEntity>> =
        observeQueryList(
            path = "player_match_stats",
            query = db.collection("player_match_stats")
                .whereEqualTo("matchId", matchId)
                .whereEqualTo("visibility", "PUBLIC")
        ) { doc ->
            doc.toObject(PlayerMatchStatDoc::class.java)?.toEntity()
        }

    fun observeMessages(channelId: String): Flow<List<ChatMessageEntity>> =
        observeQueryList(
            path = "chat_messages",
            query = db.collection("chat_messages")
                .whereEqualTo("channelId", channelId)
                .whereEqualTo("visibility", "PUBLIC")
        ) { doc ->
            doc.toObject(ChatMessageDoc::class.java)?.toEntity()
        }.map { list -> list.sortedBy { it.timestamp } }

    // --- Profile Completion & Updates ---

    suspend fun completeUserProfile(
        firebaseUser: FirebaseUser,
        name: String,
        username: String,
        role: UserRole,
        location: String,
        playerRole: PlayerRole,
        battingStyle: String,
        bowlingStyle: String,
        avatarUri: String?
    ): Result<UserEntity> {
        val uid = firebaseUser.uid
        val cleanName = name.trim()
        val cleanUsername = username.trim().removePrefix("@")
        if (cleanName.length !in 2..80) {
            return Result.failure(IllegalArgumentException("Full name must be 2–80 characters."))
        }
        if (!usernamePattern.matches(cleanUsername)) {
            return Result.failure(
                IllegalArgumentException("Username must be 3–30 characters using letters, numbers, '_' or '.'.")
            )
        }

        val email = firebaseUser.email?.trim()?.takeIf { it.length in 3..120 }
            ?: "${uid.take(24)}@cricketers.app"

        return try {
            val existingUserSnap = db.collection("users").document(uid).get().await()
            if (existingUserSnap.exists()) {
                val existing = existingUserSnap.toObject(PrivateUserDoc::class.java)?.toEntity()
                if (existing != null) {
                    return Result.success(existing)
                }
            }

            val usernameLower = cleanUsername.lowercase()
            val handleSnap = db.collection("usernames").document(usernameLower).get().await()
            if (handleSnap.exists() && handleSnap.getString("userId") != uid) {
                return Result.failure(IllegalArgumentException("Username @$cleanUsername is already taken."))
            }

            val isAdminAccount = firebaseUser.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) &&
                firebaseUser.isEmailVerified
            val resolvedRole = when {
                isAdminAccount -> UserRole.ADMIN
                role == UserRole.CAPTAIN -> UserRole.CAPTAIN
                else -> UserRole.PLAYER
            }

            val cleanLocation = location.trim().take(100)
            val cleanBat = battingStyle.trim().ifBlank { "Right-hand bat" }.take(60)
            val cleanBowl = bowlingStyle.trim().ifBlank { "Right-arm medium" }.take(60)
            val resolvedAvatar = avatarUri?.takeIf { it.isNotBlank() }?.take(500)
                ?: firebaseUser.photoUrl?.toString()?.takeIf { it.isNotBlank() }?.take(500)

            val batch = db.batch()
            batch.set(
                db.collection("usernames").document(usernameLower),
                mapOf(
                    "userId" to uid,
                    "username" to cleanUsername,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("users").document(uid),
                buildFirestoreCreateMap(
                    "userId" to uid,
                    "name" to cleanName,
                    "email" to email,
                    "username" to cleanUsername,
                    "role" to resolvedRole.name,
                    "avatarUri" to resolvedAvatar,
                    "location" to cleanLocation,
                    "playerRole" to playerRole.name,
                    "battingStyle" to cleanBat,
                    "bowlingStyle" to cleanBowl,
                    "suspended" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("public_profiles").document(uid),
                buildFirestoreCreateMap(
                    "userId" to uid,
                    "username" to cleanUsername,
                    "displayName" to cleanName,
                    "avatarUri" to resolvedAvatar,
                    "location" to cleanLocation,
                    "playerRole" to playerRole.name,
                    "battingStyle" to cleanBat,
                    "bowlingStyle" to cleanBowl,
                    "role" to resolvedRole.name,
                    "visibility" to "PUBLIC",
                    "suspended" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            Result.success(
                UserEntity(
                    id = uid,
                    name = cleanName,
                    email = email,
                    username = cleanUsername,
                    passwordHash = "",
                    role = resolvedRole.name,
                    avatarUri = resolvedAvatar,
                    location = cleanLocation,
                    playerRole = playerRole.name,
                    battingStyle = cleanBat,
                    bowlingStyle = cleanBowl
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.WRITE, "users/$uid", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun updateUserProfile(
        userId: String,
        name: String,
        location: String,
        playerRole: PlayerRole,
        battingStyle: String,
        bowlingStyle: String,
        avatarUri: String?
    ): Result<UserEntity> {
        val cleanName = name.trim()
        if (cleanName.length !in 2..80) {
            return Result.failure(IllegalArgumentException("Full name must be 2–80 characters."))
        }
        val cleanLocation = location.trim().take(100)
        val cleanBat = battingStyle.trim().ifBlank { "Right-hand bat" }.take(60)
        val cleanBowl = bowlingStyle.trim().ifBlank { "Right-arm medium" }.take(60)

        return try {
            val snap = db.collection("users").document(userId).get().await()
            val existing = snap.toObject(PrivateUserDoc::class.java)?.toEntity()
                ?: return Result.failure(IllegalStateException("Account not found."))

            val resolvedAvatar = (avatarUri ?: existing.avatarUri)?.takeIf { it.isNotBlank() }?.take(500)
            val batch = db.batch()

            val userUpdates = buildFirestoreCreateMap(
                "name" to cleanName,
                "location" to cleanLocation,
                "playerRole" to playerRole.name,
                "battingStyle" to cleanBat,
                "bowlingStyle" to cleanBowl,
                "avatarUri" to resolvedAvatar,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.update(db.collection("users").document(userId), userUpdates)

            val publicUpdates = buildFirestoreCreateMap(
                "displayName" to cleanName,
                "location" to cleanLocation,
                "playerRole" to playerRole.name,
                "battingStyle" to cleanBat,
                "bowlingStyle" to cleanBowl,
                "avatarUri" to resolvedAvatar,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.update(db.collection("public_profiles").document(userId), publicUpdates)

            existing.playerId?.let { pid ->
                val playerSnap = db.collection("players").document(pid).get().await()
                if (playerSnap.exists()) {
                    val playerUpdates = buildFirestoreCreateMap(
                        "name" to cleanName,
                        "role" to playerRole.name,
                        "battingStyle" to cleanBat,
                        "bowlingStyle" to cleanBowl,
                        "photoUri" to resolvedAvatar,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    batch.update(db.collection("players").document(pid), playerUpdates)
                }
            }

            batch.commit().await()
            Result.success(
                existing.copy(
                    name = cleanName,
                    location = cleanLocation,
                    playerRole = playerRole.name,
                    battingStyle = cleanBat,
                    bowlingStyle = cleanBowl,
                    avatarUri = resolvedAvatar
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "users/$userId", auth) }.exceptionOrNull() ?: e)
        }
    }

    // --- Team & Player Management ---

    suspend fun registerOrUpdateTeam(
        existingTeamId: String?,
        name: String,
        location: String,
        category: TeamCategory,
        captain: UserEntity,
        captainPhone: String,
        description: String,
        logoColorHex: Long,
        logoUri: String?
    ): Result<TeamEntity> {
        val cleanName = name.trim()
        val cleanLocation = location.trim()
        if (cleanName.length !in 3..80) {
            return Result.failure(IllegalArgumentException("Team name must be 3–80 characters."))
        }
        if (cleanLocation.isBlank() || cleanLocation.length > 100) {
            return Result.failure(IllegalArgumentException("Location must be 1–100 characters."))
        }

        return try {
            val dupSnap = db.collection("teams")
                .whereEqualTo("nameLower", cleanName.lowercase())
                .whereEqualTo("visibility", "PUBLIC")
                .get()
                .await()
            val duplicate = dupSnap.documents.firstOrNull { it.id != existingTeamId }
            if (duplicate != null) {
                return Result.failure(IllegalArgumentException("Team name '$cleanName' is already taken."))
            }

            val initials = cleanName.split(" ").filter { it.isNotBlank() }.take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifBlank { "CC" }
                .take(4)

            if (existingTeamId != null) {
                val currentSnap = db.collection("teams").document(existingTeamId).get().await()
                val current = currentSnap.toObject(TeamDoc::class.java)?.toEntity()
                    ?: return Result.failure(IllegalStateException("Team not found."))
                val resolvedLogoUri = (logoUri ?: current.logoUri)?.takeIf { it.isNotBlank() }?.take(500)
                val resolvedPhone = captainPhone.trim().take(30)
                val resolvedDesc = description.trim().take(400)

                val updates = buildFirestoreCreateMap(
                    "name" to cleanName,
                    "nameLower" to cleanName.lowercase(),
                    "location" to cleanLocation,
                    "category" to category.name,
                    "captainPhone" to resolvedPhone,
                    "description" to resolvedDesc,
                    "logoColorHex" to logoColorHex,
                    "logoInitials" to initials,
                    "logoUri" to resolvedLogoUri,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val batch = db.batch()
                batch.update(db.collection("teams").document(existingTeamId), updates)
                if (captain.teamId == existingTeamId) {
                    batch.update(
                        db.collection("public_profiles").document(captain.id),
                        mapOf("teamName" to cleanName, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
                batch.commit().await()
                Result.success(
                    current.copy(
                        name = cleanName,
                        location = cleanLocation,
                        category = category.name,
                        captainPhone = resolvedPhone,
                        description = resolvedDesc,
                        logoColorHex = logoColorHex,
                        logoInitials = initials,
                        logoUri = resolvedLogoUri
                    )
                )
            } else {
                val captainHandle = "@${captain.username.removePrefix("@").ifBlank { "captain" }}".take(40)
                val newTeamId = "team_${UUID.randomUUID().toString().take(8)}"
                val resolvedLogoUri = logoUri?.takeIf { it.isNotBlank() }?.take(500)
                val resolvedPhone = captainPhone.trim().take(30)
                val resolvedDesc = description.trim().take(400)

                // Step 1: Create team document first so rules evaluate exists(/teams/{newTeamId}) cleanly
                val teamMap = buildFirestoreCreateMap(
                    "name" to cleanName,
                    "nameLower" to cleanName.lowercase(),
                    "location" to cleanLocation,
                    "category" to category.name,
                    "captainId" to captain.id,
                    "captainName" to captainHandle,
                    "captainPhone" to resolvedPhone,
                    "description" to resolvedDesc,
                    "logoColorHex" to logoColorHex,
                    "logoInitials" to initials,
                    "logoUri" to resolvedLogoUri,
                    "verified" to true,
                    "suspended" to false,
                    "wins" to 0,
                    "losses" to 0,
                    "draws" to 0,
                    "visibility" to "PUBLIC",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("teams").document(newTeamId).set(teamMap).await()

                val storedUser = db.collection("users").document(captain.id).get().await()
                    .toObject(PrivateUserDoc::class.java)?.toEntity() ?: captain
                val captainPlayerId = storedUser.playerId ?: "p_${UUID.randomUUID().toString().take(8)}"
                val nextRole = if (storedUser.role == UserRole.ADMIN.name) UserRole.ADMIN.name else UserRole.CAPTAIN.name

                // Step 2: Create captain squad player, link user + public profile, and welcome chat message
                val batch = db.batch()
                batch.set(
                    db.collection("players").document(captainPlayerId),
                    buildFirestoreCreateMap(
                        "teamId" to newTeamId,
                        "userId" to captain.id,
                        "name" to storedUser.name.ifBlank { captainHandle },
                        "jerseyNumber" to 1,
                        "role" to storedUser.playerRole,
                        "battingStyle" to storedUser.battingStyle,
                        "bowlingStyle" to storedUser.bowlingStyle,
                        "photoUri" to storedUser.avatarUri?.takeIf { it.isNotBlank() }?.take(500),
                        "authorizedScorer" to true,
                        "matchesPlayed" to 0,
                        "totalRuns" to 0,
                        "ballsFaced" to 0,
                        "fours" to 0,
                        "sixes" to 0,
                        "inningsBatted" to 0,
                        "notOuts" to 0,
                        "highScore" to 0,
                        "wickets" to 0,
                        "oversBowledBalls" to 0,
                        "runsConceded" to 0,
                        "bestBowlingWickets" to 0,
                        "bestBowlingRuns" to 0,
                        "visibility" to "PUBLIC",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection("users").document(captain.id),
                    mapOf(
                        "teamId" to newTeamId,
                        "playerId" to captainPlayerId,
                        "role" to nextRole,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection("public_profiles").document(captain.id),
                    mapOf(
                        "teamId" to newTeamId,
                        "teamName" to cleanName,
                        "playerId" to captainPlayerId,
                        "role" to nextRole,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("chat_messages").document("msg_${UUID.randomUUID().toString().take(8)}"),
                    buildFirestoreCreateMap(
                        "channelId" to newTeamId,
                        "chatType" to ChatType.TEAM.name,
                        "senderId" to captain.id,
                        "senderName" to captainHandle,
                        "senderRole" to storedUser.role,
                        "teamTag" to cleanName,
                        "text" to "Welcome to $cleanName! Team squad channel created.",
                        "announcement" to true,
                        "deleted" to false,
                        "visibility" to "PUBLIC",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()

                Result.success(
                    TeamEntity(
                        id = newTeamId,
                        name = cleanName,
                        location = cleanLocation,
                        category = category.name,
                        captainId = captain.id,
                        captainName = captainHandle,
                        captainPhone = resolvedPhone,
                        description = resolvedDesc,
                        logoColorHex = logoColorHex,
                        logoInitials = initials,
                        logoUri = resolvedLogoUri,
                        isVerified = true
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.WRITE, "teams", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun savePlayer(
        existingPlayerId: String?,
        teamId: String,
        name: String,
        jerseyNumber: Int,
        role: PlayerRole,
        battingStyle: String,
        bowlingStyle: String,
        photoUri: String?,
        isAuthorizedScorer: Boolean
    ): Result<PlayerEntity> {
        val cleanName = name.trim()
        if (cleanName.length !in 2..60) {
            return Result.failure(IllegalArgumentException("Player name must be 2–60 characters."))
        }
        if (jerseyNumber !in 0..999) {
            return Result.failure(IllegalArgumentException("Jersey number must be 0–999."))
        }
        val cleanBat = battingStyle.trim().ifBlank { "Right-hand bat" }.take(60)
        val cleanBowl = bowlingStyle.trim().ifBlank { "Right-arm medium" }.take(60)

        return try {
            if (existingPlayerId != null) {
                val snap = db.collection("players").document(existingPlayerId).get().await()
                val existing = snap.toObject(PlayerDoc::class.java)?.toEntity()
                    ?: return Result.failure(IllegalStateException("Player not found."))
                val resolvedPhoto = (photoUri ?: existing.photoUri)?.takeIf { it.isNotBlank() }?.take(500)
                db.collection("players").document(existingPlayerId).update(
                    buildFirestoreCreateMap(
                        "name" to cleanName,
                        "jerseyNumber" to jerseyNumber,
                        "role" to role.name,
                        "battingStyle" to cleanBat,
                        "bowlingStyle" to cleanBowl,
                        "photoUri" to resolvedPhoto,
                        "authorizedScorer" to isAuthorizedScorer,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(
                    existing.copy(
                        name = cleanName,
                        jerseyNumber = jerseyNumber,
                        role = role.name,
                        battingStyle = cleanBat,
                        bowlingStyle = cleanBowl,
                        photoUri = resolvedPhoto,
                        isAuthorizedScorer = isAuthorizedScorer
                    )
                )
            } else {
                val newId = "p_${UUID.randomUUID().toString().take(8)}"
                val resolvedPhoto = photoUri?.takeIf { it.isNotBlank() }?.take(500)
                db.collection("players").document(newId).set(
                    buildFirestoreCreateMap(
                        "teamId" to teamId,
                        "name" to cleanName,
                        "jerseyNumber" to jerseyNumber,
                        "role" to role.name,
                        "battingStyle" to cleanBat,
                        "bowlingStyle" to cleanBowl,
                        "photoUri" to resolvedPhoto,
                        "authorizedScorer" to isAuthorizedScorer,
                        "matchesPlayed" to 0,
                        "totalRuns" to 0,
                        "ballsFaced" to 0,
                        "fours" to 0,
                        "sixes" to 0,
                        "inningsBatted" to 0,
                        "notOuts" to 0,
                        "highScore" to 0,
                        "wickets" to 0,
                        "oversBowledBalls" to 0,
                        "runsConceded" to 0,
                        "bestBowlingWickets" to 0,
                        "bestBowlingRuns" to 0,
                        "visibility" to "PUBLIC",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(
                    PlayerEntity(
                        id = newId,
                        teamId = teamId,
                        name = cleanName,
                        jerseyNumber = jerseyNumber,
                        role = role.name,
                        battingStyle = cleanBat,
                        bowlingStyle = cleanBowl,
                        photoUri = resolvedPhoto,
                        isAuthorizedScorer = isAuthorizedScorer
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.WRITE, "players", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun removePlayer(playerId: String): Result<Unit> {
        return try {
            val playerSnap = db.collection("players").document(playerId).get().await()
            val player = playerSnap.toObject(PlayerDoc::class.java)?.toEntity()
            val batch = db.batch()
            if (player?.userId != null) {
                batch.update(
                    db.collection("users").document(player.userId),
                    mapOf(
                        "teamId" to FieldValue.delete(),
                        "playerId" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection("public_profiles").document(player.userId),
                    mapOf(
                        "teamId" to FieldValue.delete(),
                        "teamName" to FieldValue.delete(),
                        "playerId" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.delete(db.collection("players").document(playerId))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.DELETE, "players/$playerId", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun togglePlayerScorerPermission(playerId: String): Result<Unit> {
        return try {
            val snap = db.collection("players").document(playerId).get().await()
            val player = snap.toObject(PlayerDoc::class.java)?.toEntity()
                ?: return Result.failure(IllegalStateException("Player not found."))
            db.collection("players").document(playerId).update(
                mapOf(
                    "authorizedScorer" to !player.isAuthorizedScorer,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "players/$playerId", auth) }.exceptionOrNull() ?: e)
        }
    }

    // --- Player Directory & Team Join Requests ---

    suspend fun sendTeamJoinRequest(
        team: TeamEntity,
        captain: UserEntity,
        targetPlayerUserId: String,
        message: String = ""
    ): Result<TeamJoinRequestEntity> {
        if (captain.id == targetPlayerUserId) {
            return Result.failure(IllegalArgumentException("You cannot send a join request to yourself."))
        }
        return try {
            val targetSnap = db.collection("public_profiles").document(targetPlayerUserId).get().await()
            val targetProfile = targetSnap.toObject(PublicProfileDoc::class.java)?.toEntity()
                ?: return Result.failure(IllegalStateException("Player account not found."))

            if (targetProfile.isSuspended) {
                return Result.failure(IllegalStateException("This player account is suspended."))
            }
            if (targetProfile.role != UserRole.PLAYER.name) {
                return Result.failure(IllegalArgumentException("Only users registered as players can receive squad join requests."))
            }
            val targetHandle = targetProfile.username.removePrefix("@")
            if (!targetProfile.teamId.isNullOrBlank()) {
                return Result.failure(IllegalStateException("@$targetHandle is already part of a team."))
            }

            val existingRequests = db.collection("team_join_requests")
                .whereArrayContains("participantUids", captain.id)
                .get()
                .await()
            val duplicatePending = existingRequests.documents
                .mapNotNull { it.toObject(TeamJoinRequestDoc::class.java) }
                .any {
                    it.teamId == team.id &&
                        it.playerUserId == targetPlayerUserId &&
                        it.status == JoinRequestStatus.PENDING.name
                }
            if (duplicatePending) {
                return Result.failure(IllegalStateException("A join request is already pending for @$targetHandle."))
            }

            val captainHandle = "@${captain.username.removePrefix("@").ifBlank { "captain" }}".take(40)
            val playerHandle = "@$targetHandle".take(40)
            val cleanMessage = message.trim().ifBlank { "Join ${team.name}!" }.take(240)
            val reqId = "tjr_${UUID.randomUUID().toString().take(8)}"
            val notifId = "n_${UUID.randomUUID().toString().take(8)}"

            val batch = db.batch()
            batch.set(
                db.collection("team_join_requests").document(reqId),
                mapOf(
                    "teamId" to team.id,
                    "teamName" to team.name.take(80),
                    "teamLocation" to team.location.take(100),
                    "teamCategory" to team.category,
                    "captainId" to captain.id,
                    "captainUsername" to captainHandle,
                    "playerUserId" to targetPlayerUserId,
                    "playerUsername" to playerHandle,
                    "participantUids" to listOf(captain.id, targetPlayerUserId),
                    "status" to JoinRequestStatus.PENDING.name,
                    "message" to cleanMessage,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(notifId),
                mapOf(
                    "recipientUserId" to targetPlayerUserId,
                    "senderId" to captain.id,
                    "type" to NotificationType.TEAM_INVITE.name,
                    "title" to "Team Request from ${team.name}".take(120),
                    "body" to "$captainHandle invited you to join ${team.name} (${team.location}).".take(300),
                    "targetChannelId" to reqId,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            Result.success(
                TeamJoinRequestEntity(
                    id = reqId,
                    teamId = team.id,
                    teamName = team.name.take(80),
                    teamLocation = team.location.take(100),
                    teamCategory = team.category,
                    captainId = captain.id,
                    captainUsername = captainHandle,
                    playerUserId = targetPlayerUserId,
                    playerUsername = playerHandle,
                    status = JoinRequestStatus.PENDING.name,
                    message = cleanMessage
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.CREATE, "team_join_requests", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun respondToTeamJoinRequest(
        requestId: String,
        playerUser: UserEntity,
        accept: Boolean
    ): Result<TeamJoinRequestEntity> {
        return try {
            val reqSnap = db.collection("team_join_requests").document(requestId).get().await()
            val request = reqSnap.toObject(TeamJoinRequestDoc::class.java)?.toEntity()
                ?: return Result.failure(IllegalStateException("Join request not found."))

            if (request.playerUserId != playerUser.id) {
                return Result.failure(IllegalStateException("This request belongs to another player."))
            }
            if (request.status != JoinRequestStatus.PENDING.name) {
                return Result.failure(IllegalStateException("This request has already been handled."))
            }

            val storedUser = db.collection("users").document(playerUser.id).get().await()
                .toObject(PrivateUserDoc::class.java)?.toEntity() ?: playerUser
            val playerHandle = "@${storedUser.username.removePrefix("@").ifBlank { "player" }}".take(40)

            if (accept) {
                if (!storedUser.teamId.isNullOrBlank()) {
                    return Result.failure(IllegalStateException("You are already in a team."))
                }
                val teamSnap = db.collection("teams").document(request.teamId).get().await()
                val team = teamSnap.toObject(TeamDoc::class.java)?.toEntity()
                    ?: return Result.failure(IllegalStateException("This team no longer exists."))

                val teamPlayers = db.collection("players")
                    .whereEqualTo("teamId", team.id)
                    .whereEqualTo("visibility", "PUBLIC")
                    .get()
                    .await()
                    .documents
                    .mapNotNull { it.toObject(PlayerDoc::class.java)?.toEntity() }

                // Prevent duplicate membership
                if (teamPlayers.any { it.userId == storedUser.id }) {
                    return Result.failure(IllegalStateException("You are already listed in ${team.name}'s squad."))
                }

                val usedJerseys = teamPlayers.map { it.jerseyNumber }.toSet()
                var nextJersey = (teamPlayers.maxOfOrNull { it.jerseyNumber } ?: 10) + 1
                while (nextJersey in usedJerseys && nextJersey < 999) {
                    nextJersey++
                }

                val newPlayerId = "p_${UUID.randomUUID().toString().take(8)}"
                val notifId = "n_${UUID.randomUUID().toString().take(8)}"
                val resolvedJersey = nextJersey.coerceIn(1, 999)

                val batch = db.batch()
                batch.set(
                    db.collection("players").document(newPlayerId),
                    buildFirestoreCreateMap(
                        "teamId" to team.id,
                        "userId" to storedUser.id,
                        "name" to storedUser.name.ifBlank { playerHandle },
                        "jerseyNumber" to resolvedJersey,
                        "role" to storedUser.playerRole,
                        "battingStyle" to storedUser.battingStyle,
                        "bowlingStyle" to storedUser.bowlingStyle,
                        "photoUri" to storedUser.avatarUri?.takeIf { it.isNotBlank() }?.take(500),
                        "authorizedScorer" to false,
                        "matchesPlayed" to 0,
                        "totalRuns" to 0,
                        "ballsFaced" to 0,
                        "fours" to 0,
                        "sixes" to 0,
                        "inningsBatted" to 0,
                        "notOuts" to 0,
                        "highScore" to 0,
                        "wickets" to 0,
                        "oversBowledBalls" to 0,
                        "runsConceded" to 0,
                        "bestBowlingWickets" to 0,
                        "bestBowlingRuns" to 0,
                        "visibility" to "PUBLIC",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection("users").document(storedUser.id),
                    mapOf(
                        "teamId" to team.id,
                        "playerId" to newPlayerId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection("public_profiles").document(storedUser.id),
                    mapOf(
                        "teamId" to team.id,
                        "teamName" to team.name,
                        "playerId" to newPlayerId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection("team_join_requests").document(requestId),
                    mapOf(
                        "status" to JoinRequestStatus.ACCEPTED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("notifications").document(notifId),
                    mapOf(
                        "recipientUserId" to request.captainId,
                        "senderId" to storedUser.id,
                        "type" to NotificationType.ACCEPTED.name,
                        "title" to "Player Joined ${team.name}".take(120),
                        "body" to "$playerHandle accepted your request and joined ${team.name}.".take(300),
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
                Result.success(request.copy(status = JoinRequestStatus.ACCEPTED.name, updatedAt = System.currentTimeMillis()))
            } else {
                val notifId = "n_${UUID.randomUUID().toString().take(8)}"
                val batch = db.batch()
                batch.update(
                    db.collection("team_join_requests").document(requestId),
                    mapOf(
                        "status" to JoinRequestStatus.DECLINED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("notifications").document(notifId),
                    mapOf(
                        "recipientUserId" to request.captainId,
                        "senderId" to storedUser.id,
                        "type" to NotificationType.REJECTED.name,
                        "title" to "Team Request Declined".take(120),
                        "body" to "$playerHandle declined the invitation to join ${request.teamName}.".take(300),
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
                Result.success(request.copy(status = JoinRequestStatus.DECLINED.name, updatedAt = System.currentTimeMillis()))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "team_join_requests/$requestId", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun cancelTeamJoinRequest(requestId: String, captainUser: UserEntity): Result<Unit> {
        return try {
            val snap = db.collection("team_join_requests").document(requestId).get().await()
            val req = snap.toObject(TeamJoinRequestDoc::class.java)?.toEntity()
                ?: return Result.failure(IllegalStateException("Request not found."))
            if (req.captainId != captainUser.id && captainUser.role != UserRole.ADMIN.name) {
                return Result.failure(IllegalStateException("Only the requesting captain can cancel this invite."))
            }
            if (req.status == JoinRequestStatus.PENDING.name) {
                db.collection("team_join_requests").document(requestId).update(
                    mapOf(
                        "status" to JoinRequestStatus.CANCELLED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "team_join_requests/$requestId", auth) }.exceptionOrNull() ?: e)
        }
    }

    // --- Matchmaking, Invitations & Scheduling ---

    suspend fun sendMatchInvitation(
        challengerTeam: TeamEntity,
        opponentTeam: TeamEntity,
        proposerUser: UserEntity,
        format: MatchFormat,
        oversPerSide: Int,
        scheduledAtMillis: Long,
        venue: String,
        note: String
    ): Result<MatchEntity> {
        if (challengerTeam.id == opponentTeam.id) {
            return Result.failure(IllegalArgumentException("You cannot challenge your own team."))
        }
        val cleanVenue = venue.trim()
        if (cleanVenue.isBlank() || cleanVenue.length > 120) {
            return Result.failure(IllegalArgumentException("Venue must be 1–120 characters."))
        }
        val overs = oversPerSide.coerceIn(2, 50)
        val cleanNote = note.trim().take(300)
        val captainUids = listOf(challengerTeam.captainId, opponentTeam.captainId).distinct()
        val matchId = "match_${UUID.randomUUID().toString().take(8)}"
        val handle = "@${proposerUser.username.removePrefix("@").ifBlank { "captain" }}".take(40)

        return try {
            val batch = db.batch()
            batch.set(
                db.collection("matches").document(matchId),
                buildFirestoreCreateMap(
                    "homeTeamId" to challengerTeam.id,
                    "awayTeamId" to opponentTeam.id,
                    "homeTeamName" to challengerTeam.name.take(80),
                    "awayTeamName" to opponentTeam.name.take(80),
                    "proposerCaptainId" to proposerUser.id,
                    "status" to MatchStatus.PENDING.name,
                    "format" to format.name,
                    "oversPerSide" to overs,
                    "scheduledAtMillis" to scheduledAtMillis,
                    "venue" to cleanVenue,
                    "proposalNote" to cleanNote,
                    "lastCounterByTeamName" to challengerTeam.name.take(80),
                    "authorizedScorerIds" to captainUids,
                    "homeRuns" to 0,
                    "homeWickets" to 0,
                    "homeLegalBalls" to 0,
                    "awayRuns" to 0,
                    "awayWickets" to 0,
                    "awayLegalBalls" to 0,
                    "currentInnings" to 1,
                    "visibility" to "PUBLIC",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("chat_messages").document("msg_${UUID.randomUUID().toString().take(8)}"),
                buildFirestoreCreateMap(
                    "channelId" to matchId,
                    "chatType" to ChatType.MATCH.name,
                    "senderId" to proposerUser.id,
                    "senderName" to handle,
                    "senderRole" to proposerUser.role,
                    "teamTag" to challengerTeam.name.take(80),
                    "text" to "Match Challenge Sent (${format.label} at $cleanVenue): ${cleanNote.ifBlank { "Let's play!" }}".take(1000),
                    "announcement" to false,
                    "deleted" to false,
                    "visibility" to "PUBLIC",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document("n_${UUID.randomUUID().toString().take(8)}"),
                buildFirestoreCreateMap(
                    "recipientUserId" to opponentTeam.captainId,
                    "senderId" to proposerUser.id,
                    "type" to NotificationType.INVITE.name,
                    "title" to "Match Challenge from ${challengerTeam.name}".take(120),
                    "body" to "${format.label} proposed at $cleanVenue.".take(300),
                    "targetMatchId" to matchId,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            Result.success(
                MatchEntity(
                    id = matchId,
                    homeTeamId = challengerTeam.id,
                    awayTeamId = opponentTeam.id,
                    homeTeamName = challengerTeam.name.take(80),
                    awayTeamName = opponentTeam.name.take(80),
                    proposerCaptainId = proposerUser.id,
                    status = MatchStatus.PENDING.name,
                    format = format.name,
                    oversPerSide = overs,
                    scheduledAtMillis = scheduledAtMillis,
                    venue = cleanVenue,
                    proposalNote = cleanNote,
                    lastCounterByTeamName = challengerTeam.name.take(80),
                    authorizedScorerIdsCsv = captainUids.joinToString(",")
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.CREATE, "matches", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun respondToInvitation(
        matchId: String,
        actor: UserEntity,
        actorTeamName: String,
        newStatus: MatchStatus,
        counterVenue: String? = null,
        counterOvers: Int? = null,
        counterDateMillis: Long? = null,
        note: String = ""
    ): Result<MatchEntity> {
        return try {
            val match = db.collection("matches").document(matchId).get().await()
                .toObject(MatchDoc::class.java)?.toEntity()
                ?: return Result.failure(IllegalStateException("Match not found."))

            val resolvedVenue = counterVenue?.trim()?.takeIf { it.isNotBlank() }?.take(120) ?: match.venue
            val resolvedOvers = counterOvers?.coerceIn(2, 50) ?: match.oversPerSide
            val resolvedDate = counterDateMillis ?: match.scheduledAtMillis
            val resolvedNote = note.trim().ifBlank { match.proposalNote }.take(300)
            val resolvedCounterTeam = actorTeamName.take(80)

            val batch = db.batch()
            batch.update(
                db.collection("matches").document(matchId),
                mapOf(
                    "status" to newStatus.name,
                    "venue" to resolvedVenue,
                    "oversPerSide" to resolvedOvers,
                    "scheduledAtMillis" to resolvedDate,
                    "proposalNote" to resolvedNote,
                    "lastCounterByTeamName" to resolvedCounterTeam,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val chatNote = when (newStatus) {
                MatchStatus.ACCEPTED -> "Match confirmed! Looking forward to seeing ${match.homeTeamName} vs ${match.awayTeamName} at $resolvedVenue."
                MatchStatus.REJECTED -> "Declined match invitation. ${note.trim()}"
                MatchStatus.NEGOTIATING -> "Counter-proposal from $actorTeamName: $resolvedOvers overs at $resolvedVenue. ${note.trim()}"
                else -> note.trim()
            }
            if (chatNote.isNotBlank()) {
                batch.set(
                    db.collection("chat_messages").document("msg_${UUID.randomUUID().toString().take(8)}"),
                    buildFirestoreCreateMap(
                        "channelId" to matchId,
                        "chatType" to ChatType.MATCH.name,
                        "senderId" to actor.id,
                        "senderName" to "@${actor.username.removePrefix("@").ifBlank { "captain" }}".take(40),
                        "senderRole" to actor.role,
                        "teamTag" to resolvedCounterTeam,
                        "text" to chatNote.take(1000),
                        "announcement" to false,
                        "deleted" to false,
                        "visibility" to "PUBLIC",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val notifType = when (newStatus) {
                MatchStatus.ACCEPTED -> NotificationType.ACCEPTED
                MatchStatus.REJECTED -> NotificationType.REJECTED
                else -> NotificationType.NEGOTIATED
            }
            val homeCap = db.collection("teams").document(match.homeTeamId).get().await().getString("captainId")
            val awayCap = db.collection("teams").document(match.awayTeamId).get().await().getString("captainId")
            listOfNotNull(homeCap, awayCap).distinct().filter { it != actor.id }.forEach { recipientId ->
                batch.set(
                    db.collection("notifications").document("n_${UUID.randomUUID().toString().take(8)}"),
                    buildFirestoreCreateMap(
                        "recipientUserId" to recipientId,
                        "senderId" to actor.id,
                        "type" to notifType.name,
                        "title" to "${match.homeTeamName} vs ${match.awayTeamName}: ${newStatus.label}".take(120),
                        "body" to chatNote.ifBlank { newStatus.label }.take(300),
                        "targetMatchId" to matchId,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(
                match.copy(
                    status = newStatus.name,
                    venue = resolvedVenue,
                    oversPerSide = resolvedOvers,
                    scheduledAtMillis = resolvedDate,
                    proposalNote = resolvedNote,
                    lastCounterByTeamName = resolvedCounterTeam,
                    updatedAt = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "matches/$matchId", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun rescheduleOrCancelMatch(
        matchId: String,
        actor: UserEntity,
        cancel: Boolean,
        newVenue: String,
        newTimeMillis: Long,
        reason: String
    ): Result<MatchEntity> {
        return try {
            val match = db.collection("matches").document(matchId).get().await()
                .toObject(MatchDoc::class.java)?.toEntity()
                ?: return Result.failure(IllegalStateException("Match not found."))

            val resolvedStatus = if (cancel) MatchStatus.CANCELLED.name else MatchStatus.ACCEPTED.name
            val resolvedVenue = newVenue.trim().ifBlank { match.venue }.take(120)
            val resolvedNote = reason.trim().ifBlank { match.proposalNote }.take(300)
            val actorHandle = "@${actor.username.removePrefix("@").ifBlank { "captain" }}".take(40)
            val msgText = if (cancel) {
                "Match cancelled by $actorHandle. ${reason.trim()}"
            } else {
                "Schedule updated by $actorHandle: Venue $resolvedVenue. ${reason.trim()}"
            }

            val batch = db.batch()
            batch.update(
                db.collection("matches").document(matchId),
                mapOf(
                    "status" to resolvedStatus,
                    "venue" to resolvedVenue,
                    "scheduledAtMillis" to newTimeMillis,
                    "proposalNote" to resolvedNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("chat_messages").document("msg_${UUID.randomUUID().toString().take(8)}"),
                buildFirestoreCreateMap(
                    "channelId" to matchId,
                    "chatType" to ChatType.MATCH.name,
                    "senderId" to actor.id,
                    "senderName" to actorHandle,
                    "senderRole" to actor.role,
                    "teamTag" to "Match Official",
                    "text" to msgText.take(1000),
                    "announcement" to false,
                    "deleted" to false,
                    "visibility" to "PUBLIC",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document("n_${UUID.randomUUID().toString().take(8)}"),
                buildFirestoreCreateMap(
                    "recipientUserId" to "ALL",
                    "senderId" to actor.id,
                    "type" to NotificationType.SCHEDULE_CHANGE.name,
                    "title" to if (cancel) "Match Cancelled" else "Match Rescheduled",
                    "body" to "${match.homeTeamName} vs ${match.awayTeamName}: $msgText".take(300),
                    "targetMatchId" to matchId,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            Result.success(
                match.copy(
                    status = resolvedStatus,
                    venue = resolvedVenue,
                    scheduledAtMillis = newTimeMillis,
                    proposalNote = resolvedNote,
                    updatedAt = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "matches/$matchId", auth) }.exceptionOrNull() ?: e)
        }
    }

    // --- Digital Toss & Live Scoring Engine ---

    private suspend fun getPlayersByTeamOnce(teamId: String): List<PlayerEntity> =
        db.collection("players")
            .whereEqualTo("teamId", teamId)
            .whereEqualTo("visibility", "PUBLIC")
            .get()
            .await()
            .documents
            .mapNotNull { it.toObject(PlayerDoc::class.java)?.toEntity() }

    private suspend fun getMatchStatsOnce(matchId: String): List<PlayerMatchStatEntity> =
        db.collection("player_match_stats")
            .whereEqualTo("matchId", matchId)
            .whereEqualTo("visibility", "PUBLIC")
            .get()
            .await()
            .documents
            .mapNotNull { it.toObject(PlayerMatchStatDoc::class.java)?.toEntity() }

    suspend fun recordTossAndStartMatch(
        matchId: String,
        tossWinnerTeamId: String,
        tossDecision: TossDecision
    ): Result<MatchEntity> {
        val actorUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Sign in required."))
        return try {
            val match = db.collection("matches").document(matchId).get().await()
                .toObject(MatchDoc::class.java)?.toEntity()
                ?: return Result.failure(IllegalStateException("Match not found."))

            val winnerName = if (tossWinnerTeamId == match.homeTeamId) match.homeTeamName else match.awayTeamName
            val otherTeamId = if (tossWinnerTeamId == match.homeTeamId) match.awayTeamId else match.homeTeamId
            val battingTeamId = if (tossDecision == TossDecision.BAT) tossWinnerTeamId else otherTeamId
            val bowlingTeamId = if (battingTeamId == match.homeTeamId) match.awayTeamId else match.homeTeamId

            val batters = getPlayersByTeamOnce(battingTeamId).sortedBy { it.jerseyNumber }
            val bowlers = getPlayersByTeamOnce(bowlingTeamId).sortedBy { it.jerseyNumber }
            val striker = batters.getOrNull(0)
            val nonStriker = batters.getOrNull(1)
            val bowler = bowlers.firstOrNull {
                it.role == PlayerRole.BOWLER.name || it.role == PlayerRole.ALL_ROUNDER.name
            } ?: bowlers.firstOrNull()

            val existingScorers = match.authorizedScorerIdsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
            val extraScorers = (batters + bowlers).filter { it.isAuthorizedScorer }.mapNotNull { it.userId }
            val combinedScorers = (existingScorers + extraScorers).distinct()

            val batch = db.batch()
            batch.update(
                db.collection("matches").document(matchId),
                buildFirestoreCreateMap(
                    "status" to MatchStatus.LIVE.name,
                    "tossWinnerTeamId" to tossWinnerTeamId,
                    "tossWinnerName" to winnerName.take(80),
                    "tossDecision" to tossDecision.name,
                    "currentInnings" to 1,
                    "battingTeamId" to battingTeamId,
                    "bowlingTeamId" to bowlingTeamId,
                    "strikerPlayerId" to striker?.id,
                    "nonStrikerPlayerId" to nonStriker?.id,
                    "currentBowlerPlayerId" to bowler?.id,
                    "authorizedScorerIds" to combinedScorers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document("n_${UUID.randomUUID().toString().take(8)}"),
                buildFirestoreCreateMap(
                    "recipientUserId" to "ALL",
                    "senderId" to actorUid,
                    "type" to NotificationType.TOSS.name,
                    "title" to "Toss: $winnerName chose ${tossDecision.label}".take(120),
                    "body" to "${match.homeTeamName} vs ${match.awayTeamName} is now LIVE!".take(300),
                    "targetMatchId" to matchId,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            Result.success(
                match.copy(
                    status = MatchStatus.LIVE.name,
                    tossWinnerTeamId = tossWinnerTeamId,
                    tossWinnerName = winnerName.take(80),
                    tossDecision = tossDecision.name,
                    currentInnings = 1,
                    battingTeamId = battingTeamId,
                    bowlingTeamId = bowlingTeamId,
                    strikerPlayerId = striker?.id,
                    nonStrikerPlayerId = nonStriker?.id,
                    currentBowlerPlayerId = bowler?.id,
                    authorizedScorerIdsCsv = combinedScorers.joinToString(","),
                    updatedAt = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "matches/$matchId", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun updateActivePlayers(
        matchId: String,
        strikerId: String?,
        nonStrikerId: String?,
        bowlerId: String?
    ): Result<Unit> {
        return try {
            val match = db.collection("matches").document(matchId).get().await()
                .toObject(MatchDoc::class.java)?.toEntity()
                ?: return Result.failure(IllegalStateException("Match not found."))

            db.collection("matches").document(matchId).update(
                buildFirestoreCreateMap(
                    "strikerPlayerId" to (strikerId ?: match.strikerPlayerId),
                    "nonStrikerPlayerId" to (nonStrikerId ?: match.nonStrikerPlayerId),
                    "currentBowlerPlayerId" to (bowlerId ?: match.currentBowlerPlayerId),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "matches/$matchId", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun recordBall(
        matchId: String,
        runsScored: Int,
        extraType: ExtraType,
        wicketType: WicketType,
        dismissedStriker: Boolean = true
    ): Result<MatchEntity> {
        return try {
            val match = db.collection("matches").document(matchId).get().await()
                .toObject(MatchDoc::class.java)?.toEntity()
                ?: return Result.failure(IllegalStateException("Match not found."))
            if (match.status != MatchStatus.LIVE.name) {
                return Result.failure(IllegalStateException("Match is not live."))
            }

            val battingTeamId = match.battingTeamId ?: match.homeTeamId
            val bowlingTeamId = match.bowlingTeamId ?: match.awayTeamId
            val batters = getPlayersByTeamOnce(battingTeamId).sortedBy { it.jerseyNumber }
            val bowlers = getPlayersByTeamOnce(bowlingTeamId).sortedBy { it.jerseyNumber }

            val striker = batters.firstOrNull { it.id == match.strikerPlayerId } ?: batters.firstOrNull()
            val nonStriker = batters.firstOrNull { it.id == match.nonStrikerPlayerId && it.id != striker?.id }
                ?: batters.firstOrNull { it.id != striker?.id }
            val bowler = bowlers.firstOrNull { it.id == match.currentBowlerPlayerId } ?: bowlers.firstOrNull()

            if (striker == null || bowler == null) {
                return Result.failure(IllegalStateException("Assign at least 1 batsman and 1 bowler before scoring."))
            }

            val isHomeBatting = battingTeamId == match.homeTeamId
            val currentRuns = if (isHomeBatting) match.homeRuns else match.awayRuns
            val currentWickets = if (isHomeBatting) match.homeWickets else match.awayWickets
            val currentBalls = if (isHomeBatting) match.homeLegalBalls else match.awayLegalBalls

            val isLegalBall = extraType != ExtraType.WIDE && extraType != ExtraType.NO_BALL
            val penaltyExtra = if (extraType == ExtraType.WIDE || extraType == ExtraType.NO_BALL) 1 else 0
            val totalDeliveryRuns = runsScored + penaltyExtra
            val isWicket = wicketType != WicketType.NONE
            val isFour = runsScored == 4 && (extraType == ExtraType.NONE || extraType == ExtraType.NO_BALL)
            val isSix = runsScored == 6 && (extraType == ExtraType.NONE || extraType == ExtraType.NO_BALL)

            val overNumber = currentBalls / 6
            val ballInOver = (currentBalls % 6) + 1
            val newLegalBalls = currentBalls + if (isLegalBall) 1 else 0
            val newRuns = currentRuns + totalDeliveryRuns
            val newWickets = (currentWickets + if (isWicket) 1 else 0).coerceAtMost(10)

            val dismissedPlayer = if (isWicket) {
                if (dismissedStriker || nonStriker == null) striker else nonStriker
            } else null

            val opponentName = if (isHomeBatting) match.awayTeamName else match.homeTeamName
            val statsBefore = getMatchStatsOnce(matchId)
            val statsMap = statsBefore.associateBy { it.playerId }

            val batch = db.batch()

            fun upsertMatchStat(stat: PlayerMatchStatEntity, isNew: Boolean) {
                val ref = db.collection("player_match_stats").document(stat.id)
                if (isNew) {
                    batch.set(
                        ref,
                        buildFirestoreCreateMap(
                            "matchId" to stat.matchId,
                            "playerId" to stat.playerId,
                            "teamId" to stat.teamId,
                            "playerName" to stat.playerName,
                            "inningsNumber" to stat.inningsNumber,
                            "runs" to stat.runs,
                            "ballsFaced" to stat.ballsFaced,
                            "fours" to stat.fours,
                            "sixes" to stat.sixes,
                            "out" to stat.isOut,
                            "dismissalText" to stat.dismissalText,
                            "oversBalls" to stat.oversBalls,
                            "runsConceded" to stat.runsConceded,
                            "wickets" to stat.wickets,
                            "matchDateMillis" to stat.matchDateMillis,
                            "opponentName" to stat.opponentName,
                            "visibility" to "PUBLIC",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.update(
                        ref,
                        mapOf(
                            "runs" to stat.runs,
                            "ballsFaced" to stat.ballsFaced,
                            "fours" to stat.fours,
                            "sixes" to stat.sixes,
                            "out" to stat.isOut,
                            "dismissalText" to stat.dismissalText,
                            "oversBalls" to stat.oversBalls,
                            "runsConceded" to stat.runsConceded,
                            "wickets" to stat.wickets,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            val existingBatStat = statsMap[striker.id]
            val baseBatStat = existingBatStat ?: PlayerMatchStatEntity(
                id = "ms_${matchId}_${striker.id}",
                matchId = matchId,
                playerId = striker.id,
                teamId = battingTeamId,
                playerName = striker.name,
                inningsNumber = match.currentInnings,
                matchDateMillis = match.scheduledAtMillis,
                opponentName = opponentName
            )
            val batsmanRunsToAdd = if (extraType == ExtraType.NONE || extraType == ExtraType.NO_BALL) runsScored else 0
            val batsmanBallsToAdd = if (extraType != ExtraType.WIDE) 1 else 0
            val updatedBatStat = baseBatStat.copy(
                runs = baseBatStat.runs + batsmanRunsToAdd,
                ballsFaced = baseBatStat.ballsFaced + batsmanBallsToAdd,
                fours = baseBatStat.fours + if (isFour) 1 else 0,
                sixes = baseBatStat.sixes + if (isSix) 1 else 0,
                isOut = baseBatStat.isOut || (isWicket && dismissedPlayer?.id == striker.id),
                dismissalText = if (isWicket && dismissedPlayer?.id == striker.id) {
                    "${wicketType.label} b ${bowler.name}"
                } else baseBatStat.dismissalText
            )
            upsertMatchStat(updatedBatStat, isNew = existingBatStat == null)

            var extraOutId: String? = null
            if (isWicket && dismissedPlayer != null && dismissedPlayer.id != striker.id) {
                val existingNsStat = statsMap[dismissedPlayer.id]
                val baseNsStat = existingNsStat ?: PlayerMatchStatEntity(
                    id = "ms_${matchId}_${dismissedPlayer.id}",
                    matchId = matchId,
                    playerId = dismissedPlayer.id,
                    teamId = battingTeamId,
                    playerName = dismissedPlayer.name,
                    inningsNumber = match.currentInnings,
                    matchDateMillis = match.scheduledAtMillis,
                    opponentName = opponentName
                )
                upsertMatchStat(
                    baseNsStat.copy(isOut = true, dismissalText = "${wicketType.label} b ${bowler.name}"),
                    isNew = existingNsStat == null
                )
                extraOutId = dismissedPlayer.id
            }

            val existingBowlStat = statsMap[bowler.id]
            val baseBowlStat = existingBowlStat ?: PlayerMatchStatEntity(
                id = "ms_${matchId}_${bowler.id}",
                matchId = matchId,
                playerId = bowler.id,
                teamId = bowlingTeamId,
                playerName = bowler.name,
                inningsNumber = match.currentInnings,
                matchDateMillis = match.scheduledAtMillis,
                opponentName = if (isHomeBatting) match.homeTeamName else match.awayTeamName
            )
            val bowlerRunsToAdd = if (extraType == ExtraType.BYE || extraType == ExtraType.LEG_BYE) 0 else totalDeliveryRuns
            val bowlerWicketToAdd = if (isWicket && wicketType != WicketType.RUN_OUT) 1 else 0
            upsertMatchStat(
                baseBowlStat.copy(
                    oversBalls = baseBowlStat.oversBalls + if (isLegalBall) 1 else 0,
                    runsConceded = baseBowlStat.runsConceded + bowlerRunsToAdd,
                    wickets = baseBowlStat.wickets + bowlerWicketToAdd
                ),
                isNew = existingBowlStat == null
            )

            val commentary = buildString {
                append("$overNumber.$ballInOver: ")
                append("${bowler.name} to ${striker.name}, ")
                when {
                    isWicket -> append("OUT! ${wicketType.label} — ${dismissedPlayer?.name ?: striker.name} departs!")
                    isSix -> append("SIX! Launched high and handsome over the boundary!")
                    isFour -> append("FOUR! Cracked cleanly to the ropes!")
                    extraType != ExtraType.NONE -> append("${extraType.label} (+$totalDeliveryRuns runs)")
                    runsScored == 0 -> append("dot ball, tight line.")
                    else -> append("$runsScored ${if (runsScored == 1) "run" else "runs"}.")
                }
            }.take(300)

            val ballId = "be_${UUID.randomUUID().toString().take(8)}"
            batch.set(
                db.collection("ball_events").document(ballId),
                buildFirestoreCreateMap(
                    "matchId" to matchId,
                    "inningsNumber" to match.currentInnings,
                    "overNumber" to overNumber,
                    "ballInOver" to ballInOver.coerceIn(1, 6),
                    "battingTeamId" to battingTeamId,
                    "bowlingTeamId" to bowlingTeamId,
                    "strikerId" to striker.id,
                    "strikerName" to striker.name.take(80),
                    "nonStrikerId" to (nonStriker?.id ?: ""),
                    "bowlerId" to bowler.id,
                    "bowlerName" to bowler.name.take(80),
                    "runsScored" to runsScored.coerceIn(0, 12),
                    "extraRuns" to penaltyExtra.coerceIn(0, 12),
                    "extraType" to extraType.name,
                    "four" to isFour,
                    "six" to isSix,
                    "wicket" to isWicket,
                    "wicketType" to wicketType.name,
                    "dismissedPlayerId" to dismissedPlayer?.id,
                    "dismissedPlayerName" to dismissedPlayer?.name?.take(80),
                    "commentary" to commentary,
                    "visibility" to "PUBLIC",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            val outIds = buildSet {
                statsBefore.filter { it.isOut }.forEach { add(it.playerId) }
                if (updatedBatStat.isOut) add(updatedBatStat.playerId)
                if (extraOutId != null) add(extraOutId)
            }
            var nextStrikerId: String? = striker.id
            var nextNonStrikerId: String? = nonStriker?.id

            if (isWicket && dismissedPlayer != null) {
                val replacement = batters.firstOrNull {
                    it.id !in outIds && it.id != striker.id && it.id != nonStriker?.id
                }
                if (dismissedPlayer.id == striker.id) {
                    nextStrikerId = replacement?.id
                } else {
                    nextNonStrikerId = replacement?.id
                }
            }
            if (runsScored % 2 == 1 && nextStrikerId != null && nextNonStrikerId != null) {
                val tmp = nextStrikerId
                nextStrikerId = nextNonStrikerId
                nextNonStrikerId = tmp
            }
            if (isLegalBall && newLegalBalls % 6 == 0 && nextStrikerId != null && nextNonStrikerId != null) {
                val tmp = nextStrikerId
                nextStrikerId = nextNonStrikerId
                nextNonStrikerId = tmp
            }

            var updatedMatch = if (isHomeBatting) {
                match.copy(
                    homeRuns = newRuns,
                    homeWickets = newWickets,
                    homeLegalBalls = newLegalBalls,
                    strikerPlayerId = nextStrikerId,
                    nonStrikerPlayerId = nextNonStrikerId,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                match.copy(
                    awayRuns = newRuns,
                    awayWickets = newWickets,
                    awayLegalBalls = newLegalBalls,
                    strikerPlayerId = nextStrikerId,
                    nonStrikerPlayerId = nextNonStrikerId,
                    updatedAt = System.currentTimeMillis()
                )
            }

            batch.commit().await()

            val maxWickets = (batters.size - 1).coerceIn(1, 10)
            val maxBalls = match.oversPerSide * 6
            val inningsEnded = newWickets >= maxWickets || newLegalBalls >= maxBalls

            updatedMatch = if (match.currentInnings == 1 && inningsEnded) {
                performInningsSwitch(updatedMatch)
            } else if (match.currentInnings == 2) {
                val firstInningsRuns = if (isHomeBatting) updatedMatch.awayRuns else updatedMatch.homeRuns
                val target = firstInningsRuns + 1
                if (newRuns >= target || inningsEnded) {
                    finalizeMatchInternal(updatedMatch)
                } else {
                    updatedMatch
                }
            } else {
                updatedMatch
            }

            db.collection("matches").document(matchId).update(
                buildFirestoreCreateMap(
                    "status" to updatedMatch.status,
                    "currentInnings" to updatedMatch.currentInnings,
                    "battingTeamId" to updatedMatch.battingTeamId,
                    "bowlingTeamId" to updatedMatch.bowlingTeamId,
                    "homeRuns" to updatedMatch.homeRuns,
                    "homeWickets" to updatedMatch.homeWickets,
                    "homeLegalBalls" to updatedMatch.homeLegalBalls,
                    "awayRuns" to updatedMatch.awayRuns,
                    "awayWickets" to updatedMatch.awayWickets,
                    "awayLegalBalls" to updatedMatch.awayLegalBalls,
                    "strikerPlayerId" to updatedMatch.strikerPlayerId,
                    "nonStrikerPlayerId" to updatedMatch.nonStrikerPlayerId,
                    "currentBowlerPlayerId" to updatedMatch.currentBowlerPlayerId,
                    "winnerTeamId" to updatedMatch.winnerTeamId,
                    "resultSummary" to updatedMatch.resultSummary,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(updatedMatch)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "matches/$matchId", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun undoLastBall(matchId: String): Result<MatchEntity> {
        return try {
            val match = db.collection("matches").document(matchId).get().await()
                .toObject(MatchDoc::class.java)?.toEntity()
                ?: return Result.failure(IllegalStateException("Match not found."))

            val events = db.collection("ball_events")
                .whereEqualTo("matchId", matchId)
                .whereEqualTo("visibility", "PUBLIC")
                .get()
                .await()
                .documents
                .mapNotNull { it.toObject(BallEventDoc::class.java)?.toEntity() }
            val latest = events.maxByOrNull { it.createdAt }
                ?: return Result.failure(IllegalStateException("No ball events to undo."))

            val isHomeBatting = latest.battingTeamId == match.homeTeamId
            val isLegalBall = latest.extraType != ExtraType.WIDE.name && latest.extraType != ExtraType.NO_BALL.name
            val totalDeliveryRuns = latest.runsScored + latest.extraRuns

            val updatedMatch = if (isHomeBatting) {
                match.copy(
                    homeRuns = (match.homeRuns - totalDeliveryRuns).coerceAtLeast(0),
                    homeWickets = (match.homeWickets - if (latest.isWicket) 1 else 0).coerceAtLeast(0),
                    homeLegalBalls = (match.homeLegalBalls - if (isLegalBall) 1 else 0).coerceAtLeast(0),
                    strikerPlayerId = latest.strikerId,
                    nonStrikerPlayerId = latest.nonStrikerId.ifBlank { match.nonStrikerPlayerId },
                    currentBowlerPlayerId = latest.bowlerId,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                match.copy(
                    awayRuns = (match.awayRuns - totalDeliveryRuns).coerceAtLeast(0),
                    awayWickets = (match.awayWickets - if (latest.isWicket) 1 else 0).coerceAtLeast(0),
                    awayLegalBalls = (match.awayLegalBalls - if (isLegalBall) 1 else 0).coerceAtLeast(0),
                    strikerPlayerId = latest.strikerId,
                    nonStrikerPlayerId = latest.nonStrikerId.ifBlank { match.nonStrikerPlayerId },
                    currentBowlerPlayerId = latest.bowlerId,
                    updatedAt = System.currentTimeMillis()
                )
            }

            val stats = getMatchStatsOnce(matchId).associateBy { it.playerId }
            val batch = db.batch()

            stats[latest.strikerId]?.let { batStat ->
                val runsSub = if (latest.extraType == ExtraType.NONE.name || latest.extraType == ExtraType.NO_BALL.name) latest.runsScored else 0
                val ballsSub = if (latest.extraType != ExtraType.WIDE.name) 1 else 0
                batch.update(
                    db.collection("player_match_stats").document(batStat.id),
                    mapOf(
                        "runs" to (batStat.runs - runsSub).coerceAtLeast(0),
                        "ballsFaced" to (batStat.ballsFaced - ballsSub).coerceAtLeast(0),
                        "fours" to (batStat.fours - if (latest.isFour) 1 else 0).coerceAtLeast(0),
                        "sixes" to (batStat.sixes - if (latest.isSix) 1 else 0).coerceAtLeast(0),
                        "out" to if (latest.dismissedPlayerId == latest.strikerId) false else batStat.isOut,
                        "dismissalText" to if (latest.dismissedPlayerId == latest.strikerId) "not out" else batStat.dismissalText,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            stats[latest.bowlerId]?.let { bowlStat ->
                val bowlRunsSub = if (latest.extraType == ExtraType.BYE.name || latest.extraType == ExtraType.LEG_BYE.name) 0 else totalDeliveryRuns
                val bowlWktSub = if (latest.isWicket && latest.wicketType != WicketType.RUN_OUT.name) 1 else 0
                batch.update(
                    db.collection("player_match_stats").document(bowlStat.id),
                    mapOf(
                        "oversBalls" to (bowlStat.oversBalls - if (isLegalBall) 1 else 0).coerceAtLeast(0),
                        "runsConceded" to (bowlStat.runsConceded - bowlRunsSub).coerceAtLeast(0),
                        "wickets" to (bowlStat.wickets - bowlWktSub).coerceAtLeast(0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.delete(db.collection("ball_events").document(latest.id))
            batch.update(
                db.collection("matches").document(matchId),
                buildFirestoreCreateMap(
                    "homeRuns" to updatedMatch.homeRuns,
                    "homeWickets" to updatedMatch.homeWickets,
                    "homeLegalBalls" to updatedMatch.homeLegalBalls,
                    "awayRuns" to updatedMatch.awayRuns,
                    "awayWickets" to updatedMatch.awayWickets,
                    "awayLegalBalls" to updatedMatch.awayLegalBalls,
                    "strikerPlayerId" to updatedMatch.strikerPlayerId,
                    "nonStrikerPlayerId" to updatedMatch.nonStrikerPlayerId,
                    "currentBowlerPlayerId" to updatedMatch.currentBowlerPlayerId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(updatedMatch)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "matches/$matchId", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun switchInningsManually(matchId: String): Result<MatchEntity> {
        return try {
            val match = db.collection("matches").document(matchId).get().await()
                .toObject(MatchDoc::class.java)?.toEntity()
                ?: return Result.failure(IllegalStateException("Match not found."))
            if (match.currentInnings != 1) {
                return Result.failure(IllegalStateException("Already in 2nd innings."))
            }
            val switched = performInningsSwitch(match)
            db.collection("matches").document(matchId).update(
                buildFirestoreCreateMap(
                    "currentInnings" to switched.currentInnings,
                    "battingTeamId" to switched.battingTeamId,
                    "bowlingTeamId" to switched.bowlingTeamId,
                    "strikerPlayerId" to switched.strikerPlayerId,
                    "nonStrikerPlayerId" to switched.nonStrikerPlayerId,
                    "currentBowlerPlayerId" to switched.currentBowlerPlayerId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(switched)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "matches/$matchId", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun finishMatchManually(matchId: String): Result<MatchEntity> {
        return try {
            val match = db.collection("matches").document(matchId).get().await()
                .toObject(MatchDoc::class.java)?.toEntity()
                ?: return Result.failure(IllegalStateException("Match not found."))
            val finalized = finalizeMatchInternal(match)
            db.collection("matches").document(matchId).update(
                buildFirestoreCreateMap(
                    "status" to finalized.status,
                    "winnerTeamId" to finalized.winnerTeamId,
                    "resultSummary" to finalized.resultSummary,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(finalized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "matches/$matchId", auth) }.exceptionOrNull() ?: e)
        }
    }

    private suspend fun performInningsSwitch(match: MatchEntity): MatchEntity {
        val nextBatTeamId = match.bowlingTeamId ?: match.awayTeamId
        val nextBowlTeamId = match.battingTeamId ?: match.homeTeamId
        val batters = getPlayersByTeamOnce(nextBatTeamId).sortedBy { it.jerseyNumber }
        val bowlers = getPlayersByTeamOnce(nextBowlTeamId).sortedBy { it.jerseyNumber }
        val nextBowler = bowlers.firstOrNull {
            it.role == PlayerRole.BOWLER.name || it.role == PlayerRole.ALL_ROUNDER.name
        } ?: bowlers.firstOrNull()

        auth.currentUser?.uid?.let { senderUid ->
            db.collection("notifications").document("n_${UUID.randomUUID().toString().take(8)}").set(
                buildFirestoreCreateMap(
                    "recipientUserId" to "ALL",
                    "senderId" to senderUid,
                    "type" to NotificationType.LIVE_UPDATE.name,
                    "title" to "Innings Break — ${match.homeTeamName} vs ${match.awayTeamName}".take(120),
                    "body" to "2nd Innings underway! Target set.".take(300),
                    "targetMatchId" to match.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        return match.copy(
            currentInnings = 2,
            battingTeamId = nextBatTeamId,
            bowlingTeamId = nextBowlTeamId,
            strikerPlayerId = batters.getOrNull(0)?.id,
            nonStrikerPlayerId = batters.getOrNull(1)?.id,
            currentBowlerPlayerId = nextBowler?.id,
            updatedAt = System.currentTimeMillis()
        )
    }

    private suspend fun finalizeMatchInternal(match: MatchEntity): MatchEntity {
        val homeTeam = db.collection("teams").document(match.homeTeamId).get().await()
            .toObject(TeamDoc::class.java)?.toEntity()
        val awayTeam = db.collection("teams").document(match.awayTeamId).get().await()
            .toObject(TeamDoc::class.java)?.toEntity()

        val secondBatIsHome = match.battingTeamId == match.homeTeamId
        val winnerTeamId: String?
        val summary: String

        when {
            match.homeRuns > match.awayRuns -> {
                winnerTeamId = match.homeTeamId
                summary = if (secondBatIsHome) {
                    val wktsLeft = (10 - match.homeWickets).coerceAtLeast(1)
                    "${match.homeTeamName} won by $wktsLeft wickets"
                } else {
                    "${match.homeTeamName} won by ${match.homeRuns - match.awayRuns} runs"
                }
            }
            match.awayRuns > match.homeRuns -> {
                winnerTeamId = match.awayTeamId
                summary = if (!secondBatIsHome) {
                    val wktsLeft = (10 - match.awayWickets).coerceAtLeast(1)
                    "${match.awayTeamName} won by $wktsLeft wickets"
                } else {
                    "${match.awayTeamName} won by ${match.awayRuns - match.homeRuns} runs"
                }
            }
            else -> {
                winnerTeamId = null
                summary = "Match Tied!"
            }
        }

        val batch = db.batch()
        if (homeTeam != null && awayTeam != null) {
            when (winnerTeamId) {
                homeTeam.id -> {
                    batch.update(
                        db.collection("teams").document(homeTeam.id),
                        mapOf("wins" to homeTeam.wins + 1, "updatedAt" to FieldValue.serverTimestamp())
                    )
                    batch.update(
                        db.collection("teams").document(awayTeam.id),
                        mapOf("losses" to awayTeam.losses + 1, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
                awayTeam.id -> {
                    batch.update(
                        db.collection("teams").document(awayTeam.id),
                        mapOf("wins" to awayTeam.wins + 1, "updatedAt" to FieldValue.serverTimestamp())
                    )
                    batch.update(
                        db.collection("teams").document(homeTeam.id),
                        mapOf("losses" to homeTeam.losses + 1, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
                else -> {
                    batch.update(
                        db.collection("teams").document(homeTeam.id),
                        mapOf("draws" to homeTeam.draws + 1, "updatedAt" to FieldValue.serverTimestamp())
                    )
                    batch.update(
                        db.collection("teams").document(awayTeam.id),
                        mapOf("draws" to awayTeam.draws + 1, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
            }
        }

        val stats = getMatchStatsOnce(match.id)
        for (st in stats) {
            val player = db.collection("players").document(st.playerId).get().await()
                .toObject(PlayerDoc::class.java)?.toEntity() ?: continue
            val batted = st.ballsFaced > 0 || st.runs > 0 || st.isOut
            val isBest = st.wickets > player.bestBowlingWickets ||
                (st.wickets == player.bestBowlingWickets && st.runsConceded < player.bestBowlingRuns)
            val bestWkt = if (isBest) st.wickets else player.bestBowlingWickets
            val bestRuns = if (isBest) st.runsConceded else player.bestBowlingRuns

            batch.update(
                db.collection("players").document(player.id),
                mapOf(
                    "matchesPlayed" to player.matchesPlayed + 1,
                    "totalRuns" to player.totalRuns + st.runs,
                    "ballsFaced" to player.ballsFaced + st.ballsFaced,
                    "fours" to player.fours + st.fours,
                    "sixes" to player.sixes + st.sixes,
                    "inningsBatted" to player.inningsBatted + if (batted) 1 else 0,
                    "notOuts" to player.notOuts + if (batted && !st.isOut) 1 else 0,
                    "highScore" to maxOf(player.highScore, st.runs),
                    "wickets" to player.wickets + st.wickets,
                    "oversBowledBalls" to player.oversBowledBalls + st.oversBalls,
                    "runsConceded" to player.runsConceded + st.runsConceded,
                    "bestBowlingWickets" to bestWkt,
                    "bestBowlingRuns" to bestRuns,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        auth.currentUser?.uid?.let { senderUid ->
            batch.set(
                db.collection("notifications").document("n_${UUID.randomUUID().toString().take(8)}"),
                buildFirestoreCreateMap(
                    "recipientUserId" to "ALL",
                    "senderId" to senderUid,
                    "type" to NotificationType.LIVE_UPDATE.name,
                    "title" to "Match Result: $summary".take(120),
                    "body" to "${match.homeTeamName} (${match.homeRuns}/${match.homeWickets}) vs ${match.awayTeamName} (${match.awayRuns}/${match.awayWickets})".take(300),
                    "targetMatchId" to match.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()

        return match.copy(
            status = MatchStatus.COMPLETED.name,
            winnerTeamId = winnerTeamId,
            resultSummary = summary.take(200),
            updatedAt = System.currentTimeMillis()
        )
    }

    // --- Chats, Announcements & Moderation ---

    suspend fun sendMessage(
        channelId: String,
        chatType: ChatType,
        sender: UserEntity,
        teamTag: String,
        text: String,
        imageUri: String? = null,
        isAnnouncement: Boolean = false
    ): Result<Unit> {
        val cleanText = text.trim()
        if (cleanText.isBlank() && imageUri.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Message cannot be empty."))
        }
        val senderHandle = "@${sender.username.removePrefix("@").ifBlank { "player" }}".take(40)
        val resolvedText = cleanText.ifBlank { "Shared a photo" }.take(1000)

        return try {
            val batch = db.batch()
            batch.set(
                db.collection("chat_messages").document("msg_${UUID.randomUUID().toString().take(8)}"),
                buildFirestoreCreateMap(
                    "channelId" to channelId,
                    "chatType" to chatType.name,
                    "senderId" to sender.id,
                    "senderName" to senderHandle,
                    "senderRole" to sender.role,
                    "teamTag" to teamTag.take(80),
                    "text" to resolvedText,
                    "imageUri" to imageUri?.takeIf { it.isNotBlank() }?.take(500),
                    "announcement" to isAnnouncement,
                    "deleted" to false,
                    "visibility" to "PUBLIC",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (isAnnouncement) {
                batch.set(
                    db.collection("notifications").document("n_${UUID.randomUUID().toString().take(8)}"),
                    buildFirestoreCreateMap(
                        "recipientUserId" to "ALL",
                        "senderId" to sender.id,
                        "type" to NotificationType.MESSAGE.name,
                        "title" to "Captain Announcement — $teamTag".take(120),
                        "body" to resolvedText.take(300),
                        "targetChannelId" to channelId,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.CREATE, "chat_messages", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun deleteMessage(messageId: String): Result<Unit> {
        return try {
            db.collection("chat_messages").document(messageId).update("deleted", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "chat_messages/$messageId", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun reportMessage(
        reporter: UserEntity,
        message: ChatMessageEntity,
        reason: String
    ): Result<Unit> {
        return try {
            db.collection("content_reports").document("rep_${UUID.randomUUID().toString().take(8)}").set(
                buildFirestoreCreateMap(
                    "reporterUserId" to reporter.id,
                    "reporterName" to "@${reporter.username.removePrefix("@").ifBlank { "player" }}".take(40),
                    "targetMessageId" to message.id,
                    "targetChannelId" to message.channelId,
                    "targetText" to message.text.take(1000),
                    "reportedUserId" to message.senderId,
                    "reportedUserName" to message.senderName.take(40),
                    "reason" to reason.trim().ifBlank { "Inappropriate content" }.take(240),
                    "status" to ReportStatus.OPEN.name,
                    "visibility" to "MODERATION",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.CREATE, "content_reports", auth) }.exceptionOrNull() ?: e)
        }
    }

    // --- Notifications ---

    suspend fun markNotificationRead(id: String): Result<Unit> {
        return try {
            db.collection("notifications").document(id).update(
                mapOf("read" to true, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "notifications/$id", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun markAllNotificationsRead(userId: String): Result<Unit> {
        return try {
            val snap = db.collection("notifications")
                .whereIn("recipientUserId", listOf(userId, "ALL"))
                .get()
                .await()
            val unread = snap.documents.filter { it.getBoolean("read") == false }
            if (unread.isNotEmpty()) {
                val batch = db.batch()
                unread.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf("read" to true, "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "notifications", auth) }.exceptionOrNull() ?: e)
        }
    }

    // --- Admin & Team Deletion Management ---

    suspend fun updateUserRole(userId: String, newRole: UserRole): Result<Unit> {
        return try {
            val batch = db.batch()
            batch.update(
                db.collection("users").document(userId),
                mapOf("role" to newRole.name, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("public_profiles").document(userId),
                mapOf("role" to newRole.name, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "users/$userId", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun toggleUserSuspension(userId: String): Result<Unit> {
        return try {
            val profile = db.collection("public_profiles").document(userId).get().await()
                .toObject(PublicProfileDoc::class.java)
                ?: return Result.failure(IllegalStateException("User not found."))
            val next = !profile.suspended
            val batch = db.batch()
            batch.update(
                db.collection("users").document(userId),
                mapOf("suspended" to next, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.update(
                db.collection("public_profiles").document(userId),
                mapOf("suspended" to next, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "users/$userId", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun toggleTeamVerification(teamId: String): Result<Unit> {
        return try {
            val team = db.collection("teams").document(teamId).get().await()
                .toObject(TeamDoc::class.java)
                ?: return Result.failure(IllegalStateException("Team not found."))
            db.collection("teams").document(teamId).update(
                mapOf("verified" to !team.verified, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "teams/$teamId", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun toggleTeamSuspension(teamId: String): Result<Unit> {
        return try {
            val team = db.collection("teams").document(teamId).get().await()
                .toObject(TeamDoc::class.java)
                ?: return Result.failure(IllegalStateException("Team not found."))
            db.collection("teams").document(teamId).update(
                mapOf("suspended" to !team.suspended, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "teams/$teamId", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun deleteTeam(teamId: String): Result<Unit> {
        return try {
            val allMatches = db.collection("matches")
                .whereEqualTo("visibility", "PUBLIC")
                .get()
                .await()
                .documents
                .mapNotNull { it.toObject(MatchDoc::class.java)?.toEntity() }
            val nonCompletedMatchIds = allMatches
                .filter { (it.homeTeamId == teamId || it.awayTeamId == teamId) && it.status != MatchStatus.COMPLETED.name }
                .map { it.id }

            // 1. Delete match-linked ball_events, player_match_stats, and chat_messages BEFORE deleting matches
            for (matchId in nonCompletedMatchIds) {
                val ballDocs = db.collection("ball_events")
                    .whereEqualTo("matchId", matchId)
                    .whereEqualTo("visibility", "PUBLIC")
                    .get().await().documents
                val statDocs = db.collection("player_match_stats")
                    .whereEqualTo("matchId", matchId)
                    .whereEqualTo("visibility", "PUBLIC")
                    .get().await().documents
                val matchChats = db.collection("chat_messages")
                    .whereEqualTo("channelId", matchId)
                    .whereEqualTo("visibility", "PUBLIC")
                    .get().await().documents

                if (ballDocs.isNotEmpty() || statDocs.isNotEmpty() || matchChats.isNotEmpty()) {
                    val b = db.batch()
                    ballDocs.forEach { b.delete(it.reference) }
                    statDocs.forEach { b.delete(it.reference) }
                    matchChats.forEach { b.delete(it.reference) }
                    b.commit().await()
                }
            }

            if (nonCompletedMatchIds.isNotEmpty()) {
                val matchBatch = db.batch()
                nonCompletedMatchIds.forEach { id -> matchBatch.delete(db.collection("matches").document(id)) }
                matchBatch.commit().await()
            }

            // 2. Delete team chat messages & join requests
            val teamChats = db.collection("chat_messages")
                .whereEqualTo("channelId", teamId)
                .whereEqualTo("visibility", "PUBLIC")
                .get().await().documents
            val actorUid = auth.currentUser?.uid
            val reqDocs = if (!actorUid.isNullOrBlank()) {
                db.collection("team_join_requests")
                    .whereArrayContains("participantUids", actorUid)
                    .get().await().documents
                    .filter { it.getString("teamId") == teamId }
            } else emptyList()

            // 3. Find team members from public_profiles & players, clear team membership BEFORE deleting /teams/{teamId}
            val memberProfiles = db.collection("public_profiles")
                .whereEqualTo("teamId", teamId)
                .whereEqualTo("visibility", "PUBLIC")
                .get().await().documents
            val teamPlayers = db.collection("players")
                .whereEqualTo("teamId", teamId)
                .whereEqualTo("visibility", "PUBLIC")
                .get().await().documents

            val memberUids = (memberProfiles.map { it.id } + teamPlayers.mapNotNull { it.getString("userId") }).distinct()

            val cleanupBatch = db.batch()
            teamChats.forEach { cleanupBatch.delete(it.reference) }
            reqDocs.forEach { cleanupBatch.delete(it.reference) }
            memberUids.forEach { uid ->
                cleanupBatch.update(
                    db.collection("users").document(uid),
                    mapOf(
                        "teamId" to FieldValue.delete(),
                        "playerId" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                cleanupBatch.update(
                    db.collection("public_profiles").document(uid),
                    mapOf(
                        "teamId" to FieldValue.delete(),
                        "teamName" to FieldValue.delete(),
                        "playerId" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            teamPlayers.forEach { cleanupBatch.delete(it.reference) }
            if (teamChats.isNotEmpty() || reqDocs.isNotEmpty() || memberUids.isNotEmpty() || teamPlayers.isNotEmpty()) {
                cleanupBatch.commit().await()
            }

            // 4. Finally delete the team document itself
            db.collection("teams").document(teamId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.DELETE, "teams/$teamId", auth) }.exceptionOrNull() ?: e)
        }
    }

    suspend fun resolveReport(
        report: ContentReportEntity,
        deleteOffendingMessage: Boolean,
        suspendUser: Boolean,
        dismissOnly: Boolean
    ): Result<Unit> {
        return try {
            val batch = db.batch()
            if (deleteOffendingMessage) {
                batch.update(db.collection("chat_messages").document(report.targetMessageId), "deleted", true)
            }
            if (suspendUser) {
                batch.update(
                    db.collection("users").document(report.reportedUserId),
                    mapOf("suspended" to true, "updatedAt" to FieldValue.serverTimestamp())
                )
                batch.update(
                    db.collection("public_profiles").document(report.reportedUserId),
                    mapOf("suspended" to true, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            val newStatus = if (dismissOnly) ReportStatus.DISMISSED.name else ReportStatus.RESOLVED.name
            batch.update(
                db.collection("content_reports").document(report.id),
                mapOf("status" to newStatus, "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(runCatching { handleFirestoreError(e, OperationType.UPDATE, "content_reports/${report.id}", auth) }.exceptionOrNull() ?: e)
        }
    }
}
