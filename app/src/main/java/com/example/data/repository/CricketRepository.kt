package com.example.data.repository

import android.content.Context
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
import com.example.data.remote.FirestoreBallEventDto
import com.example.data.remote.FirestoreChatMessageDto
import com.example.data.remote.FirestoreContentReportDto
import com.example.data.remote.FirestoreMatchDto
import com.example.data.remote.FirestoreNotificationDto
import com.example.data.remote.FirestorePlayerDto
import com.example.data.remote.FirestorePlayerMatchStatDto
import com.example.data.remote.FirestorePublicProfileDto
import com.example.data.remote.FirestoreTeamDto
import com.example.data.remote.FirestoreTeamJoinRequestDto
import com.example.data.remote.FirestoreUserDto
import com.example.data.remote.OperationType
import com.example.data.remote.awaitResult
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

data class CurrentUserProfileSnapshot(
    val isLoaded: Boolean = false,
    val user: UserEntity? = null
)

class CricketRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
    private val usernamePattern = Regex("^[a-zA-Z0-9_.]{3,30}$")

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> Flow<T>.withFirestoreLogging(uid: String, operation: OperationType, path: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, operation, path)
            }
            throw error
        }

    private fun observePrivateUser(uid: String): Flow<Pair<Boolean, UserEntity?>> = flow {
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) {
                        true to null
                    } else {
                        true to snap.toObject(FirestoreUserDto::class.java, estimate)?.toDomain()
                    }
                }
                .withFirestoreLogging(uid, OperationType.GET, path)
        )
    }

    private fun observeOwnPublicProfile(uid: String): Flow<UserEntity?> = flow {
        val path = "public_profiles/$uid"
        emitAll(
            db.collection("public_profiles").document(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(FirestorePublicProfileDto::class.java, estimate)?.toDomain()
                }
                .withFirestoreLogging(uid, OperationType.GET, path)
        )
    }

    val currentUserProfile: Flow<CurrentUserProfileSnapshot> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(CurrentUserProfileSnapshot(isLoaded = true, user = null))
            return@flow
        }
        emitAll(
            combine(
                observePrivateUser(uid),
                observeOwnPublicProfile(uid)
            ) { (loaded, privateUser), publicProfile ->
                if (!loaded) {
                    CurrentUserProfileSnapshot(isLoaded = false, user = null)
                } else if (privateUser == null) {
                    CurrentUserProfileSnapshot(isLoaded = true, user = null)
                } else {
                    val isAdminEmail = auth.currentUser?.email == "zaidanraja390@gmail.com" &&
                        auth.currentUser?.isEmailVerified == true
                    val merged = privateUser.copy(
                        role = if (isAdminEmail) UserRole.ADMIN.name else (publicProfile?.role ?: privateUser.role),
                        teamId = if (publicProfile != null) publicProfile.teamId else privateUser.teamId,
                        playerId = if (publicProfile != null) publicProfile.playerId else privateUser.playerId,
                        isSuspended = publicProfile?.isSuspended ?: privateUser.isSuspended
                    )
                    CurrentUserProfileSnapshot(isLoaded = true, user = merged)
                }
            }
        )
    }

    val currentUser: Flow<UserEntity?> = currentUserProfile.map { it.user }

    val allUsers: Flow<List<UserEntity>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "public_profiles"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "PUBLIC")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toObject(FirestorePublicProfileDto::class.java, estimate)?.toDomain() }
                        .sortedBy { it.username.lowercase() }
                }
                .withFirestoreLogging(uid, OperationType.LIST, path)
        )
    }

    val allTeams: Flow<List<TeamEntity>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "teams"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "PUBLIC")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toObject(FirestoreTeamDto::class.java, estimate)?.toDomain() }
                        .sortedByDescending { it.createdAt }
                }
                .withFirestoreLogging(uid, OperationType.LIST, path)
        )
    }

    val allPlayers: Flow<List<PlayerEntity>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "players"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "PUBLIC")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toObject(FirestorePlayerDto::class.java, estimate)?.toDomain() }
                        .sortedBy { it.jerseyNumber }
                }
                .withFirestoreLogging(uid, OperationType.LIST, path)
        )
    }

    val allTeamJoinRequests: Flow<List<TeamJoinRequestEntity>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "team_join_requests"
        emitAll(
            db.collection(path)
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toObject(FirestoreTeamJoinRequestDto::class.java, estimate)?.toDomain() }
                        .sortedByDescending { it.createdAt }
                }
                .withFirestoreLogging(uid, OperationType.LIST, path)
        )
    }

    val allMatches: Flow<List<MatchEntity>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "matches"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "PUBLIC")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toObject(FirestoreMatchDto::class.java, estimate)?.toDomain() }
                        .sortedBy { it.scheduledAtMillis }
                }
                .withFirestoreLogging(uid, OperationType.LIST, path)
        )
    }

    val allMatchStats: Flow<List<PlayerMatchStatEntity>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "player_match_stats"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "PUBLIC")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toObject(FirestorePlayerMatchStatDto::class.java, estimate)?.toDomain() }
                }
                .withFirestoreLogging(uid, OperationType.LIST, path)
        )
    }

    val allMessages: Flow<List<ChatMessageEntity>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "chat_messages"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "PUBLIC")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toObject(FirestoreChatMessageDto::class.java, estimate)?.toDomain() }
                        .filter { !it.isDeleted }
                        .sortedBy { it.timestamp }
                }
                .withFirestoreLogging(uid, OperationType.LIST, path)
        )
    }

    val currentNotifications: Flow<List<NotificationEntity>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "notifications"
        emitAll(
            db.collection(path)
                .whereIn("recipientUserId", listOf(uid, "ALL"))
                .snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toObject(FirestoreNotificationDto::class.java, estimate)?.toDomain() }
                        .sortedByDescending { it.createdAt }
                }
                .withFirestoreLogging(uid, OperationType.LIST, path)
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val allReports: Flow<List<ContentReportEntity>> = currentUser.flatMapLatest { user ->
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || user == null) {
            flowOf(emptyList())
        } else {
            val isAdmin = user.role == UserRole.ADMIN.name
            val path = "content_reports"
            val query = if (isAdmin) {
                db.collection(path)
            } else {
                db.collection(path).whereEqualTo("reporterUserId", uid)
            }
            query.snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toObject(FirestoreContentReportDto::class.java, estimate)?.toDomain() }
                        .sortedByDescending { it.createdAt }
                }
                .withFirestoreLogging(uid, OperationType.LIST, path)
        }
    }

    fun observeMatch(matchId: String): Flow<MatchEntity?> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || matchId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "matches/$matchId"
        emitAll(
            db.collection("matches").document(matchId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(FirestoreMatchDto::class.java, estimate)?.toDomain()
                }
                .withFirestoreLogging(uid, OperationType.GET, path)
        )
    }

    fun observeBallEvents(matchId: String): Flow<List<BallEventEntity>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || matchId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "ball_events"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "PUBLIC")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { it.toObject(FirestoreBallEventDto::class.java, estimate)?.toDomain() }
                        .filter { it.matchId == matchId }
                        .sortedByDescending { it.createdAt }
                }
                .withFirestoreLogging(uid, OperationType.LIST, path)
        )
    }

    fun observeMatchStats(matchId: String): Flow<List<PlayerMatchStatEntity>> =
        allMatchStats.map { stats -> stats.filter { it.matchId == matchId } }

    fun observeMessages(channelId: String): Flow<List<ChatMessageEntity>> =
        allMessages.map { messages -> messages.filter { it.channelId == channelId } }

    // --- Profile Onboarding ---

    suspend fun completeProfile(
        name: String,
        email: String,
        username: String,
        role: UserRole
    ): Result<UserEntity> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            val cleanEmail = email.trim().ifBlank { auth.currentUser?.email.orEmpty().trim() }
            val cleanUsername = username.trim().removePrefix("@")

            if (cleanName.length !in 2..80) {
                return Result.failure(IllegalArgumentException("Full name must be 2–80 characters."))
            }
            if (cleanEmail.length !in 3..120 || !cleanEmail.contains("@") || !cleanEmail.substringAfter("@").contains(".")) {
                return Result.failure(IllegalArgumentException("Enter a valid email address."))
            }
            if (!usernamePattern.matches(cleanUsername)) {
                return Result.failure(
                    IllegalArgumentException("Username must be 3–30 characters using letters, numbers, '_' or '.'.")
                )
            }

            val usernameKey = cleanUsername.lowercase()
            val usernameDocRef = db.collection("usernames").document(usernameKey)
            docPath = usernameDocRef.path
            val existingUsername = usernameDocRef.get().awaitResult()
            if (existingUsername.exists() && existingUsername.getString("userId") != uid) {
                return Result.failure(IllegalArgumentException("Username @$cleanUsername is already taken."))
            }

            val safeRole = if (role == UserRole.CAPTAIN) UserRole.CAPTAIN else UserRole.PLAYER
            val userRef = db.collection("users").document(uid)
            val publicProfileRef = db.collection("public_profiles").document(uid)
            val avatar = auth.currentUser?.photoUrl?.toString()?.take(500)

            val batch = db.batch()
            if (!existingUsername.exists()) {
                batch.set(
                    usernameDocRef,
                    mapOf(
                        "userId" to uid,
                        "username" to cleanUsername,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val userPayload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "email" to cleanEmail,
                "username" to cleanUsername,
                "role" to safeRole.name,
                "avatarUri" to avatar,
                "suspended" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            batch.set(userRef, userPayload)

            val publicPayload = mapOf(
                "userId" to uid,
                "username" to cleanUsername,
                "role" to safeRole.name,
                "visibility" to "PUBLIC",
                "suspended" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(publicProfileRef, publicPayload)

            docPath = userRef.path
            batch.commit().awaitResult()

            Result.success(
                UserEntity(
                    id = uid,
                    name = cleanName,
                    email = cleanEmail,
                    username = cleanUsername,
                    passwordHash = "",
                    role = safeRole.name,
                    avatarUri = avatar
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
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
        var docPath = "teams"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            val cleanLocation = location.trim()
            if (cleanName.length !in 3..80) {
                return Result.failure(IllegalArgumentException("Team name must be 3–80 characters."))
            }
            if (cleanLocation.isBlank() || cleanLocation.length > 100) {
                return Result.failure(IllegalArgumentException("Location must be 1–100 characters."))
            }

            val existingTeamsSnap = db.collection("teams")
                .whereEqualTo("visibility", "PUBLIC")
                .get()
                .awaitResult()
            val duplicate = existingTeamsSnap.documents.firstOrNull { doc ->
                val existingName = doc.getString("name") ?: ""
                existingName.equals(cleanName, ignoreCase = true) && doc.id != existingTeamId
            }
            if (duplicate != null) {
                return Result.failure(IllegalArgumentException("Team name '$cleanName' is already taken."))
            }

            val initials = cleanName.split(" ").filter { it.isNotBlank() }.take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifBlank { "CC" }
                .take(4)

            if (existingTeamId != null) {
                val teamRef = db.collection("teams").document(existingTeamId)
                docPath = teamRef.path
                val currentSnap = teamRef.get().awaitResult()
                val currentDto = currentSnap.toObject(FirestoreTeamDto::class.java, estimate)
                    ?: return Result.failure(IllegalStateException("Team not found."))

                val updates = mutableMapOf<String, Any>(
                    "name" to cleanName,
                    "location" to cleanLocation,
                    "category" to category.name,
                    "captainPhone" to captainPhone.trim().take(30),
                    "description" to description.trim().take(400),
                    "logoColorHex" to logoColorHex,
                    "logoInitials" to initials,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val resolvedLogo = logoUri ?: currentDto.logoUri
                if (!resolvedLogo.isNullOrBlank()) {
                    updates["logoUri"] = resolvedLogo.take(500)
                }
                teamRef.update(updates).awaitResult()

                // Keep teamName in captain's public profile synced if captain
                if (captain.teamId == existingTeamId) {
                    db.collection("public_profiles").document(uid)
                        .update(
                            mapOf(
                                "teamName" to cleanName,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).awaitResult()
                }
                return Result.success(
                    currentDto.toDomain().copy(
                        name = cleanName,
                        location = cleanLocation,
                        category = category.name,
                        captainPhone = captainPhone.trim().take(30),
                        description = description.trim().take(400),
                        logoColorHex = logoColorHex,
                        logoInitials = initials,
                        logoUri = resolvedLogo
                    )
                )
            } else {
                val teamRef = db.collection("teams").document()
                docPath = teamRef.path
                val captainHandle = "@${captain.username.removePrefix("@").ifBlank { "captain" }}".take(40)
                val teamPayload = mapOf(
                    "name" to cleanName,
                    "location" to cleanLocation,
                    "category" to category.name,
                    "captainId" to uid,
                    "captainName" to captainHandle,
                    "captainPhone" to captainPhone.trim().take(30),
                    "description" to description.trim().take(400),
                    "logoColorHex" to logoColorHex,
                    "logoInitials" to initials,
                    "logoUri" to logoUri?.takeIf { it.isNotBlank() }?.take(500),
                    "verified" to true,
                    "suspended" to false,
                    "wins" to 0,
                    "losses" to 0,
                    "draws" to 0,
                    "visibility" to "PUBLIC",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }

                // Write team first so dependent `exists(teams/teamId)` rules succeed
                teamRef.set(teamPayload).awaitResult()

                val playerRef = if (!captain.playerId.isNullOrBlank()) {
                    db.collection("players").document(captain.playerId)
                } else {
                    db.collection("players").document()
                }
                docPath = playerRef.path
                playerRef.set(
                    mapOf(
                        "teamId" to teamRef.id,
                        "captainId" to uid,
                        "userId" to uid,
                        "name" to captainHandle,
                        "jerseyNumber" to 1,
                        "role" to PlayerRole.ALL_ROUNDER.name,
                        "battingStyle" to "Right-hand bat",
                        "bowlingStyle" to "Right-arm medium",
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
                ).awaitResult()

                val profileBatch = db.batch()
                profileBatch.update(
                    db.collection("users").document(uid),
                    mapOf(
                        "teamId" to teamRef.id,
                        "playerId" to playerRef.id,
                        "role" to UserRole.CAPTAIN.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                profileBatch.update(
                    db.collection("public_profiles").document(uid),
                    mapOf(
                        "teamId" to teamRef.id,
                        "teamName" to cleanName,
                        "playerId" to playerRef.id,
                        "role" to UserRole.CAPTAIN.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val msgRef = db.collection("chat_messages").document()
                profileBatch.set(
                    msgRef,
                    mapOf(
                        "channelId" to teamRef.id,
                        "chatType" to ChatType.TEAM.name,
                        "senderId" to uid,
                        "senderName" to captainHandle,
                        "senderRole" to UserRole.CAPTAIN.name,
                        "teamTag" to cleanName,
                        "text" to "Welcome to $cleanName! Team squad channel created.",
                        "announcement" to true,
                        "deleted" to false,
                        "visibility" to "PUBLIC",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                profileBatch.commit().awaitResult()

                Result.success(
                    TeamEntity(
                        id = teamRef.id,
                        name = cleanName,
                        location = cleanLocation,
                        category = category.name,
                        captainId = uid,
                        captainName = captainHandle,
                        captainPhone = captainPhone.trim().take(30),
                        description = description.trim().take(400),
                        logoColorHex = logoColorHex,
                        logoInitials = initials,
                        logoUri = logoUri,
                        isVerified = true
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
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
        var docPath = "players"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            if (cleanName.length !in 2..60) {
                return Result.failure(IllegalArgumentException("Player name must be 2–60 characters."))
            }
            if (jerseyNumber !in 0..999) {
                return Result.failure(IllegalArgumentException("Jersey number must be 0–999."))
            }

            val cleanBat = battingStyle.trim().ifBlank { "Right-hand bat" }.take(60)
            val cleanBowl = bowlingStyle.trim().ifBlank { "Right-arm medium" }.take(60)

            if (existingPlayerId != null) {
                val playerRef = db.collection("players").document(existingPlayerId)
                docPath = playerRef.path
                val snap = playerRef.get().awaitResult()
                val existing = snap.toObject(FirestorePlayerDto::class.java, estimate)
                    ?: return Result.failure(IllegalStateException("Player not found."))

                val updates = mutableMapOf<String, Any>(
                    "name" to cleanName,
                    "jerseyNumber" to jerseyNumber,
                    "role" to role.name,
                    "battingStyle" to cleanBat,
                    "bowlingStyle" to cleanBowl,
                    "authorizedScorer" to isAuthorizedScorer,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val resolvedPhoto = photoUri ?: existing.photoUri
                if (!resolvedPhoto.isNullOrBlank()) {
                    updates["photoUri"] = resolvedPhoto.take(500)
                }
                playerRef.update(updates).awaitResult()
                Result.success(
                    existing.toDomain().copy(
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
                val teamSnap = db.collection("teams").document(teamId).get().awaitResult()
                val captainId = teamSnap.getString("captainId")
                    ?: return Result.failure(IllegalStateException("Team not found."))
                val playerRef = db.collection("players").document()
                docPath = playerRef.path
                val payload = mapOf(
                    "teamId" to teamId,
                    "captainId" to captainId,
                    "name" to cleanName,
                    "jerseyNumber" to jerseyNumber,
                    "role" to role.name,
                    "battingStyle" to cleanBat,
                    "bowlingStyle" to cleanBowl,
                    "photoUri" to photoUri?.takeIf { it.isNotBlank() }?.take(500),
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
                ).filterValues { it != null }
                playerRef.set(payload).awaitResult()
                Result.success(
                    PlayerEntity(
                        id = playerRef.id,
                        teamId = teamId,
                        name = cleanName,
                        jerseyNumber = jerseyNumber,
                        role = role.name,
                        battingStyle = cleanBat,
                        bowlingStyle = cleanBowl,
                        photoUri = photoUri,
                        isAuthorizedScorer = isAuthorizedScorer
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removePlayer(playerId: String): Result<Unit> {
        var docPath = "players/$playerId"
        return try {
            val uid = requireUserId()
            val playerRef = db.collection("players").document(playerId)
            docPath = playerRef.path
            val snap = playerRef.get().awaitResult()
            val playerDto = snap.toObject(FirestorePlayerDto::class.java, estimate)
                ?: return Result.success(Unit)

            val memberUid = playerDto.userId
            if (!memberUid.isNullOrBlank()) {
                val publicRef = db.collection("public_profiles").document(memberUid)
                docPath = publicRef.path
                if (publicRef.get().awaitResult().exists()) {
                    publicRef.update(
                        mapOf(
                            "teamId" to FieldValue.delete(),
                            "teamName" to FieldValue.delete(),
                            "playerId" to FieldValue.delete(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).awaitResult()
                }
                if (memberUid == uid) {
                    db.collection("users").document(uid).update(
                        mapOf(
                            "teamId" to FieldValue.delete(),
                            "playerId" to FieldValue.delete(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).awaitResult()
                }
            }
            docPath = playerRef.path
            playerRef.delete().awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun togglePlayerScorerPermission(playerId: String): Result<Unit> {
        val docPath = "players/$playerId"
        return try {
            requireUserId()
            val ref = db.collection("players").document(playerId)
            val snap = ref.get().awaitResult()
            val current = snap.getBoolean("authorizedScorer")
                ?: return Result.failure(IllegalStateException("Player not found."))
            ref.update(
                mapOf(
                    "authorizedScorer" to !current,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Player Directory & Team Join Requests ---

    suspend fun sendTeamJoinRequest(
        team: TeamEntity,
        captain: UserEntity,
        targetPlayerUserId: String,
        message: String = ""
    ): Result<TeamJoinRequestEntity> {
        var docPath = "team_join_requests"
        return try {
            val uid = requireUserId()
            if (uid == targetPlayerUserId) {
                return Result.failure(IllegalArgumentException("You cannot send a join request to yourself."))
            }
            val targetSnap = db.collection("public_profiles").document(targetPlayerUserId).get().awaitResult()
            val targetProfile = targetSnap.toObject(FirestorePublicProfileDto::class.java, estimate)
                ?: return Result.failure(IllegalStateException("Player account not found."))

            if (targetProfile.suspended) {
                return Result.failure(IllegalStateException("This player account is suspended."))
            }
            if (targetProfile.role != UserRole.PLAYER.name) {
                return Result.failure(IllegalArgumentException("Only users registered as players can receive squad join requests."))
            }
            val targetHandle = targetProfile.username.removePrefix("@")
            if (!targetProfile.teamId.isNullOrBlank()) {
                return Result.failure(IllegalStateException("@$targetHandle is already part of a team."))
            }

            val pendingSnap = db.collection("team_join_requests")
                .whereArrayContains("participantUids", uid)
                .get()
                .awaitResult()
            val alreadyPending = pendingSnap.documents.any { doc ->
                doc.getString("teamId") == team.id &&
                    doc.getString("playerUserId") == targetPlayerUserId &&
                    doc.getString("status") == JoinRequestStatus.PENDING.name
            }
            if (alreadyPending) {
                return Result.failure(IllegalStateException("A join request is already pending for @$targetHandle."))
            }

            val captainHandle = "@${captain.username.removePrefix("@").ifBlank { "captain" }}".take(40)
            val playerHandle = "@$targetHandle".take(40)
            val cleanMessage = message.trim().ifBlank { "Join ${team.name}!" }.take(240)
            val reqRef = db.collection("team_join_requests").document()
            docPath = reqRef.path

            val payload = mapOf(
                "teamId" to team.id,
                "teamName" to team.name.take(80),
                "teamLocation" to team.location.take(100),
                "teamCategory" to team.category,
                "captainId" to uid,
                "captainUsername" to captainHandle,
                "playerUserId" to targetPlayerUserId,
                "playerUsername" to playerHandle,
                "participantUids" to listOf(uid, targetPlayerUserId),
                "status" to JoinRequestStatus.PENDING.name,
                "message" to cleanMessage,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            reqRef.set(payload).awaitResult()

            val notifRef = db.collection("notifications").document()
            docPath = notifRef.path
            notifRef.set(
                mapOf(
                    "recipientUserId" to targetPlayerUserId,
                    "senderId" to uid,
                    "type" to NotificationType.TEAM_INVITE.name,
                    "title" to "Team Request from ${team.name}".take(120),
                    "body" to "$captainHandle invited you to join ${team.name} (${team.location}).".take(300),
                    "targetChannelId" to reqRef.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).awaitResult()

            Result.success(
                TeamJoinRequestEntity(
                    id = reqRef.id,
                    teamId = team.id,
                    teamName = team.name,
                    teamLocation = team.location,
                    teamCategory = team.category,
                    captainId = uid,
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
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun respondToTeamJoinRequest(
        requestId: String,
        playerUser: UserEntity,
        accept: Boolean
    ): Result<TeamJoinRequestEntity> {
        var docPath = "team_join_requests/$requestId"
        return try {
            val uid = requireUserId()
            val reqRef = db.collection("team_join_requests").document(requestId)
            val reqSnap = reqRef.get().awaitResult()
            val request = reqSnap.toObject(FirestoreTeamJoinRequestDto::class.java, estimate)?.toDomain()
                ?: return Result.failure(IllegalStateException("Join request not found."))

            if (request.playerUserId != uid) {
                return Result.failure(IllegalStateException("This request belongs to another player."))
            }
            if (request.status != JoinRequestStatus.PENDING.name) {
                return Result.failure(IllegalStateException("This request has already been handled."))
            }

            val publicProfileSnap = db.collection("public_profiles").document(uid).get().awaitResult()
            val publicProfile = publicProfileSnap.toObject(FirestorePublicProfileDto::class.java, estimate)
            val latestTeamId = publicProfile?.teamId ?: playerUser.teamId
            val playerHandle = "@${(publicProfile?.username ?: playerUser.username).removePrefix("@").ifBlank { "player" }}".take(40)

            if (accept) {
                if (!latestTeamId.isNullOrBlank()) {
                    return Result.failure(IllegalStateException("You are already in a team."))
                }
                val teamSnap = db.collection("teams").document(request.teamId).get().awaitResult()
                val team = teamSnap.toObject(FirestoreTeamDto::class.java, estimate)?.toDomain()
                    ?: return Result.failure(IllegalStateException("This team no longer exists."))

                val existingPlayersSnap = db.collection("players")
                    .whereEqualTo("visibility", "PUBLIC")
                    .get()
                    .awaitResult()
                val teamPlayers = existingPlayersSnap.documents
                    .mapNotNull { it.toObject(FirestorePlayerDto::class.java, estimate) }
                    .filter { it.teamId == team.id }
                val usedJerseys = teamPlayers.map { it.jerseyNumber }.toSet()
                var nextJersey = (teamPlayers.maxOfOrNull { it.jerseyNumber } ?: 10) + 1
                while (nextJersey in usedJerseys && nextJersey < 999) {
                    nextJersey++
                }

                val playerRef = db.collection("players").document()
                docPath = playerRef.path
                val batch = db.batch()
                batch.set(
                    playerRef,
                    mapOf(
                        "teamId" to team.id,
                        "captainId" to team.captainId,
                        "userId" to uid,
                        "name" to playerHandle,
                        "jerseyNumber" to nextJersey.coerceIn(1, 999),
                        "role" to PlayerRole.ALL_ROUNDER.name,
                        "battingStyle" to "Right-hand bat",
                        "bowlingStyle" to "Right-arm medium",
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
                    db.collection("users").document(uid),
                    mapOf(
                        "teamId" to team.id,
                        "playerId" to playerRef.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection("public_profiles").document(uid),
                    mapOf(
                        "teamId" to team.id,
                        "teamName" to team.name.take(80),
                        "playerId" to playerRef.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    reqRef,
                    mapOf(
                        "status" to JoinRequestStatus.ACCEPTED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val notifRef = db.collection("notifications").document()
                batch.set(
                    notifRef,
                    mapOf(
                        "recipientUserId" to request.captainId,
                        "senderId" to uid,
                        "type" to NotificationType.ACCEPTED.name,
                        "title" to "Player Joined ${team.name}".take(120),
                        "body" to "$playerHandle accepted your request and joined ${team.name}.".take(300),
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().awaitResult()
                Result.success(request.copy(status = JoinRequestStatus.ACCEPTED.name))
            } else {
                val batch = db.batch()
                batch.update(
                    reqRef,
                    mapOf(
                        "status" to JoinRequestStatus.DECLINED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val notifRef = db.collection("notifications").document()
                batch.set(
                    notifRef,
                    mapOf(
                        "recipientUserId" to request.captainId,
                        "senderId" to uid,
                        "type" to NotificationType.REJECTED.name,
                        "title" to "Team Request Declined".take(120),
                        "body" to "$playerHandle declined the invitation to join ${request.teamName}.".take(300),
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().awaitResult()
                Result.success(request.copy(status = JoinRequestStatus.DECLINED.name))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun cancelTeamJoinRequest(requestId: String, captainUser: UserEntity): Result<Unit> {
        val docPath = "team_join_requests/$requestId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("team_join_requests").document(requestId)
            val snap = ref.get().awaitResult()
            val req = snap.toObject(FirestoreTeamJoinRequestDto::class.java, estimate)
                ?: return Result.failure(IllegalStateException("Request not found."))

            if (req.captainId != uid && captainUser.role != UserRole.ADMIN.name) {
                return Result.failure(IllegalStateException("Only the requesting captain can cancel this invite."))
            }
            if (req.status == JoinRequestStatus.PENDING.name) {
                ref.update(
                    mapOf(
                        "status" to JoinRequestStatus.CANCELLED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitResult()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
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
        var docPath = "matches"
        return try {
            val uid = requireUserId()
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
            val matchRef = db.collection("matches").document()
            docPath = matchRef.path

            val matchPayload = mapOf(
                "homeTeamId" to challengerTeam.id,
                "awayTeamId" to opponentTeam.id,
                "homeTeamName" to challengerTeam.name.take(80),
                "awayTeamName" to opponentTeam.name.take(80),
                "proposerCaptainId" to uid,
                "captainUids" to captainUids,
                "scorerUids" to captainUids,
                "status" to MatchStatus.PENDING.name,
                "format" to format.name,
                "oversPerSide" to overs,
                "scheduledAtMillis" to scheduledAtMillis,
                "venue" to cleanVenue,
                "proposalNote" to cleanNote,
                "lastCounterByTeamName" to challengerTeam.name.take(80),
                "authorizedScorerIdsCsv" to captainUids.joinToString(","),
                "visibility" to "PUBLIC",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            matchRef.set(matchPayload).awaitResult()

            val handle = "@${proposerUser.username.removePrefix("@").ifBlank { "captain" }}".take(40)
            val batch = db.batch()
            batch.set(
                db.collection("chat_messages").document(),
                mapOf(
                    "channelId" to matchRef.id,
                    "chatType" to ChatType.MATCH.name,
                    "senderId" to uid,
                    "senderName" to handle,
                    "senderRole" to proposerUser.role,
                    "teamTag" to challengerTeam.name.take(80),
                    "text" to "Match Challenge Sent (${format.label} at $cleanVenue): ${cleanNote.ifBlank { "Let's play!" }}".take(1000),
                    "announcement" to false,
                    "deleted" to false,
                    "visibility" to "PUBLIC",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientUserId" to opponentTeam.captainId,
                    "senderId" to uid,
                    "type" to NotificationType.INVITE.name,
                    "title" to "Match Challenge from ${challengerTeam.name}".take(120),
                    "body" to "${format.label} proposed at $cleanVenue.".take(300),
                    "targetMatchId" to matchRef.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().awaitResult()

            Result.success(
                MatchEntity(
                    id = matchRef.id,
                    homeTeamId = challengerTeam.id,
                    awayTeamId = opponentTeam.id,
                    homeTeamName = challengerTeam.name,
                    awayTeamName = opponentTeam.name,
                    proposerCaptainId = uid,
                    status = MatchStatus.PENDING.name,
                    format = format.name,
                    oversPerSide = overs,
                    scheduledAtMillis = scheduledAtMillis,
                    venue = cleanVenue,
                    proposalNote = cleanNote,
                    lastCounterByTeamName = challengerTeam.name,
                    authorizedScorerIdsCsv = captainUids.joinToString(",")
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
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
        val docPath = "matches/$matchId"
        return try {
            val uid = requireUserId()
            val matchRef = db.collection("matches").document(matchId)
            val snap = matchRef.get().awaitResult()
            val match = snap.toObject(FirestoreMatchDto::class.java, estimate)?.toDomain()
                ?: return Result.failure(IllegalStateException("Match not found."))

            val resolvedVenue = counterVenue?.trim()?.takeIf { it.isNotBlank() }?.take(120) ?: match.venue
            val resolvedOvers = counterOvers?.coerceIn(2, 50) ?: match.oversPerSide
            val resolvedDate = counterDateMillis ?: match.scheduledAtMillis
            val resolvedNote = note.trim().ifBlank { match.proposalNote }.take(300)
            val resolvedCounterTeam = actorTeamName.take(80)

            matchRef.update(
                mapOf(
                    "status" to newStatus.name,
                    "venue" to resolvedVenue,
                    "oversPerSide" to resolvedOvers,
                    "scheduledAtMillis" to resolvedDate,
                    "proposalNote" to resolvedNote,
                    "lastCounterByTeamName" to resolvedCounterTeam,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitResult()

            val chatNote = when (newStatus) {
                MatchStatus.ACCEPTED -> "Match confirmed! Looking forward to seeing ${match.homeTeamName} vs ${match.awayTeamName} at $resolvedVenue."
                MatchStatus.REJECTED -> "Declined match invitation. ${note.trim()}"
                MatchStatus.NEGOTIATING -> "Counter-proposal from $actorTeamName: $resolvedOvers overs at $resolvedVenue. ${note.trim()}"
                else -> note.trim()
            }
            val batch = db.batch()
            if (chatNote.isNotBlank()) {
                batch.set(
                    db.collection("chat_messages").document(),
                    mapOf(
                        "channelId" to matchId,
                        "chatType" to ChatType.MATCH.name,
                        "senderId" to uid,
                        "senderName" to "@${actor.username.removePrefix("@").ifBlank { "captain" }}".take(40),
                        "senderRole" to actor.role,
                        "teamTag" to resolvedCounterTeam,
                        "text" to chatNote.take(1000),
                        "announcement" to false,
                        "deleted" to false,
                        "visibility" to "PUBLIC",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val notifType = when (newStatus) {
                MatchStatus.ACCEPTED -> NotificationType.ACCEPTED
                MatchStatus.REJECTED -> NotificationType.REJECTED
                else -> NotificationType.NEGOTIATED
            }
            val homeCap = db.collection("teams").document(match.homeTeamId).get().awaitResult().getString("captainId")
            val awayCap = db.collection("teams").document(match.awayTeamId).get().awaitResult().getString("captainId")
            listOfNotNull(homeCap, awayCap)
                .distinct()
                .filter { it != uid }
                .forEach { recipientId ->
                    batch.set(
                        db.collection("notifications").document(),
                        mapOf(
                            "recipientUserId" to recipientId,
                            "senderId" to uid,
                            "type" to notifType.name,
                            "title" to "${match.homeTeamName} vs ${match.awayTeamName}: ${newStatus.label}".take(120),
                            "body" to chatNote.ifBlank { newStatus.label }.take(300),
                            "targetMatchId" to matchId,
                            "read" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            batch.commit().awaitResult()

            Result.success(
                match.copy(
                    status = newStatus.name,
                    venue = resolvedVenue,
                    oversPerSide = resolvedOvers,
                    scheduledAtMillis = resolvedDate,
                    proposalNote = resolvedNote,
                    lastCounterByTeamName = resolvedCounterTeam
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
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
        val docPath = "matches/$matchId"
        return try {
            val uid = requireUserId()
            val matchRef = db.collection("matches").document(matchId)
            val match = matchRef.get().awaitResult().toObject(FirestoreMatchDto::class.java, estimate)?.toDomain()
                ?: return Result.failure(IllegalStateException("Match not found."))

            val resolvedStatus = if (cancel) MatchStatus.CANCELLED.name else MatchStatus.ACCEPTED.name
            val resolvedVenue = newVenue.trim().ifBlank { match.venue }.take(120)
            val resolvedNote = reason.trim().ifBlank { match.proposalNote }.take(300)

            matchRef.update(
                mapOf(
                    "status" to resolvedStatus,
                    "venue" to resolvedVenue,
                    "scheduledAtMillis" to newTimeMillis,
                    "proposalNote" to resolvedNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitResult()

            val actorHandle = "@${actor.username.removePrefix("@").ifBlank { "captain" }}".take(40)
            val msgText = if (cancel) {
                "Match cancelled by $actorHandle. ${reason.trim()}"
            } else {
                "Schedule updated by $actorHandle: Venue $resolvedVenue. ${reason.trim()}"
            }
            val batch = db.batch()
            batch.set(
                db.collection("chat_messages").document(),
                mapOf(
                    "channelId" to matchId,
                    "chatType" to ChatType.MATCH.name,
                    "senderId" to uid,
                    "senderName" to actorHandle,
                    "senderRole" to actor.role,
                    "teamTag" to "Match Official",
                    "text" to msgText.take(1000),
                    "announcement" to false,
                    "deleted" to false,
                    "visibility" to "PUBLIC",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("notifications").document(),
                mapOf(
                    "recipientUserId" to "ALL",
                    "senderId" to uid,
                    "type" to NotificationType.SCHEDULE_CHANGE.name,
                    "title" to if (cancel) "Match Cancelled" else "Match Rescheduled",
                    "body" to "${match.homeTeamName} vs ${match.awayTeamName}: $msgText".take(300),
                    "targetMatchId" to matchId,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().awaitResult()

            Result.success(
                match.copy(
                    status = resolvedStatus,
                    venue = resolvedVenue,
                    scheduledAtMillis = newTimeMillis,
                    proposalNote = resolvedNote
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Digital Toss & Match Initialization ---

    private suspend fun getPlayersByTeamOnce(teamId: String): List<PlayerEntity> {
        val snap = db.collection("players")
            .whereEqualTo("visibility", "PUBLIC")
            .get()
            .awaitResult()
        return snap.documents
            .mapNotNull { it.toObject(FirestorePlayerDto::class.java, estimate)?.toDomain() }
            .filter { it.teamId == teamId }
            .sortedBy { it.jerseyNumber }
    }

    suspend fun recordTossAndStartMatch(
        matchId: String,
        tossWinnerTeamId: String,
        tossDecision: TossDecision
    ): Result<MatchEntity> {
        val docPath = "matches/$matchId"
        return try {
            val uid = requireUserId()
            val matchRef = db.collection("matches").document(matchId)
            val snap = matchRef.get().awaitResult()
            val dto = snap.toObject(FirestoreMatchDto::class.java, estimate)
                ?: return Result.failure(IllegalStateException("Match not found."))
            val match = dto.toDomain()

            val winnerName = if (tossWinnerTeamId == match.homeTeamId) match.homeTeamName else match.awayTeamName
            val otherTeamId = if (tossWinnerTeamId == match.homeTeamId) match.awayTeamId else match.homeTeamId
            val battingTeamId = if (tossDecision == TossDecision.BAT) tossWinnerTeamId else otherTeamId
            val bowlingTeamId = if (battingTeamId == match.homeTeamId) match.awayTeamId else match.homeTeamId

            val batters = getPlayersByTeamOnce(battingTeamId)
            val bowlers = getPlayersByTeamOnce(bowlingTeamId)
            val striker = batters.getOrNull(0)
            val nonStriker = batters.getOrNull(1)
            val bowler = bowlers.firstOrNull {
                it.role == PlayerRole.BOWLER.name || it.role == PlayerRole.ALL_ROUNDER.name
            } ?: bowlers.firstOrNull()

            val extraScorerUids = (batters + bowlers)
                .filter { it.isAuthorizedScorer }
                .mapNotNull { it.userId }
            val combinedScorerUids = (dto.scorerUids + dto.captainUids + extraScorerUids + uid)
                .distinct()
                .take(25)

            val updates = mapOf(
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
                "scorerUids" to combinedScorerUids,
                "authorizedScorerIdsCsv" to combinedScorerUids.joinToString(",").take(1000),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            matchRef.update(updates).awaitResult()

            db.collection("notifications").document().set(
                mapOf(
                    "recipientUserId" to "ALL",
                    "senderId" to uid,
                    "type" to NotificationType.TOSS.name,
                    "title" to "Toss: $winnerName chose ${tossDecision.label}".take(120),
                    "body" to "${match.homeTeamName} vs ${match.awayTeamName} is now LIVE!".take(300),
                    "targetMatchId" to matchId,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).awaitResult()

            Result.success(
                match.copy(
                    status = MatchStatus.LIVE.name,
                    tossWinnerTeamId = tossWinnerTeamId,
                    tossWinnerName = winnerName,
                    tossDecision = tossDecision.name,
                    currentInnings = 1,
                    battingTeamId = battingTeamId,
                    bowlingTeamId = bowlingTeamId,
                    strikerPlayerId = striker?.id,
                    nonStrikerPlayerId = nonStriker?.id,
                    currentBowlerPlayerId = bowler?.id,
                    authorizedScorerIdsCsv = combinedScorerUids.joinToString(",")
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Live Cricket Scoring Engine ---

    suspend fun updateActivePlayers(
        matchId: String,
        strikerId: String?,
        nonStrikerId: String?,
        bowlerId: String?
    ): Result<Unit> {
        val docPath = "matches/$matchId"
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (strikerId != null) updates["strikerPlayerId"] = strikerId
            if (nonStrikerId != null) updates["nonStrikerPlayerId"] = nonStrikerId
            if (bowlerId != null) updates["currentBowlerPlayerId"] = bowlerId
            db.collection("matches").document(matchId).update(updates).awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun getMatchStatsOnce(matchId: String): List<PlayerMatchStatEntity> {
        val snap = db.collection("player_match_stats")
            .whereEqualTo("visibility", "PUBLIC")
            .get()
            .awaitResult()
        return snap.documents
            .mapNotNull { it.toObject(FirestorePlayerMatchStatDto::class.java, estimate)?.toDomain() }
            .filter { it.matchId == matchId }
    }

    private suspend fun upsertMatchStat(stat: PlayerMatchStatEntity, exists: Boolean) {
        val ref = db.collection("player_match_stats").document(stat.id)
        if (exists) {
            ref.update(
                mapOf(
                    "runs" to stat.runs,
                    "ballsFaced" to stat.ballsFaced,
                    "fours" to stat.fours,
                    "sixes" to stat.sixes,
                    "out" to stat.isOut,
                    "dismissalText" to stat.dismissalText.take(100),
                    "oversBalls" to stat.oversBalls,
                    "runsConceded" to stat.runsConceded,
                    "wickets" to stat.wickets,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitResult()
        } else {
            ref.set(
                mapOf(
                    "matchId" to stat.matchId,
                    "playerId" to stat.playerId,
                    "teamId" to stat.teamId,
                    "playerName" to stat.playerName.take(60),
                    "inningsNumber" to stat.inningsNumber,
                    "runs" to stat.runs,
                    "ballsFaced" to stat.ballsFaced,
                    "fours" to stat.fours,
                    "sixes" to stat.sixes,
                    "out" to stat.isOut,
                    "dismissalText" to stat.dismissalText.take(100),
                    "oversBalls" to stat.oversBalls,
                    "runsConceded" to stat.runsConceded,
                    "wickets" to stat.wickets,
                    "matchDateMillis" to stat.matchDateMillis,
                    "opponentName" to stat.opponentName.take(80),
                    "visibility" to "PUBLIC",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitResult()
        }
    }

    suspend fun recordBall(
        matchId: String,
        runsScored: Int,
        extraType: ExtraType,
        wicketType: WicketType,
        dismissedStriker: Boolean = true
    ): Result<MatchEntity> {
        var docPath = "matches/$matchId"
        return try {
            val uid = requireUserId()
            val matchRef = db.collection("matches").document(matchId)
            val match = matchRef.get().awaitResult().toObject(FirestoreMatchDto::class.java, estimate)?.toDomain()
                ?: return Result.failure(IllegalStateException("Match not found."))
            if (match.status != MatchStatus.LIVE.name) {
                return Result.failure(IllegalStateException("Match is not live."))
            }

            val battingTeamId = match.battingTeamId ?: match.homeTeamId
            val bowlingTeamId = match.bowlingTeamId ?: match.awayTeamId
            val batters = getPlayersByTeamOnce(battingTeamId)
            val bowlers = getPlayersByTeamOnce(bowlingTeamId)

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
            docPath = "player_match_stats/${updatedBatStat.id}"
            upsertMatchStat(updatedBatStat, existingBatStat != null)

            var extraOutId: String? = null
            if (isWicket && dismissedPlayer != null && dismissedPlayer.id != striker.id) {
                val existingNonStrikerStat = statsMap[dismissedPlayer.id]
                val baseNsStat = existingNonStrikerStat ?: PlayerMatchStatEntity(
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
                    existingNonStrikerStat != null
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
                existingBowlStat != null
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

            val ballRef = db.collection("ball_events").document()
            docPath = ballRef.path
            ballRef.set(
                mapOf(
                    "matchId" to matchId,
                    "scorerUid" to uid,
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
                ).filterValues { it != null }
            ).awaitResult()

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
                    nonStrikerPlayerId = nextNonStrikerId
                )
            } else {
                match.copy(
                    awayRuns = newRuns,
                    awayWickets = newWickets,
                    awayLegalBalls = newLegalBalls,
                    strikerPlayerId = nextStrikerId,
                    nonStrikerPlayerId = nextNonStrikerId
                )
            }

            val maxWickets = (batters.size - 1).coerceIn(1, 10)
            val maxBalls = match.oversPerSide * 6
            val inningsEnded = newWickets >= maxWickets || newLegalBalls >= maxBalls

            if (match.currentInnings == 1 && inningsEnded) {
                updatedMatch = performInningsSwitch(updatedMatch)
            } else if (match.currentInnings == 2) {
                val firstInningsRuns = if (isHomeBatting) updatedMatch.awayRuns else updatedMatch.homeRuns
                val target = firstInningsRuns + 1
                if (newRuns >= target || inningsEnded) {
                    updatedMatch = finalizeMatchInternal(updatedMatch)
                }
            }

            docPath = matchRef.path
            val matchUpdate = mutableMapOf<String, Any>(
                "status" to updatedMatch.status,
                "currentInnings" to updatedMatch.currentInnings,
                "homeRuns" to updatedMatch.homeRuns,
                "homeWickets" to updatedMatch.homeWickets,
                "homeLegalBalls" to updatedMatch.homeLegalBalls,
                "awayRuns" to updatedMatch.awayRuns,
                "awayWickets" to updatedMatch.awayWickets,
                "awayLegalBalls" to updatedMatch.awayLegalBalls,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            updatedMatch.battingTeamId?.let { matchUpdate["battingTeamId"] = it }
            updatedMatch.bowlingTeamId?.let { matchUpdate["bowlingTeamId"] = it }
            matchUpdate["strikerPlayerId"] = updatedMatch.strikerPlayerId ?: FieldValue.delete()
            matchUpdate["nonStrikerPlayerId"] = updatedMatch.nonStrikerPlayerId ?: FieldValue.delete()
            matchUpdate["currentBowlerPlayerId"] = updatedMatch.currentBowlerPlayerId ?: FieldValue.delete()
            updatedMatch.winnerTeamId?.let { matchUpdate["winnerTeamId"] = it }
            updatedMatch.resultSummary?.let { matchUpdate["resultSummary"] = it }

            matchRef.update(matchUpdate).awaitResult()
            Result.success(updatedMatch)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun undoLastBall(matchId: String): Result<MatchEntity> {
        var docPath = "matches/$matchId"
        return try {
            requireUserId()
            val matchRef = db.collection("matches").document(matchId)
            val match = matchRef.get().awaitResult().toObject(FirestoreMatchDto::class.java, estimate)?.toDomain()
                ?: return Result.failure(IllegalStateException("Match not found."))

            val eventsSnap = db.collection("ball_events")
                .whereEqualTo("visibility", "PUBLIC")
                .get()
                .awaitResult()
            val latest = eventsSnap.documents
                .mapNotNull { it.toObject(FirestoreBallEventDto::class.java, estimate)?.toDomain() }
                .filter { it.matchId == matchId }
                .maxByOrNull { it.createdAt }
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
                    currentBowlerPlayerId = latest.bowlerId
                )
            } else {
                match.copy(
                    awayRuns = (match.awayRuns - totalDeliveryRuns).coerceAtLeast(0),
                    awayWickets = (match.awayWickets - if (latest.isWicket) 1 else 0).coerceAtLeast(0),
                    awayLegalBalls = (match.awayLegalBalls - if (isLegalBall) 1 else 0).coerceAtLeast(0),
                    strikerPlayerId = latest.strikerId,
                    nonStrikerPlayerId = latest.nonStrikerId.ifBlank { match.nonStrikerPlayerId },
                    currentBowlerPlayerId = latest.bowlerId
                )
            }

            val stats = getMatchStatsOnce(matchId).associateBy { it.playerId }
            stats[latest.strikerId]?.let { batStat ->
                val runsSub = if (latest.extraType == ExtraType.NONE.name || latest.extraType == ExtraType.NO_BALL.name) latest.runsScored else 0
                val ballsSub = if (latest.extraType != ExtraType.WIDE.name) 1 else 0
                upsertMatchStat(
                    batStat.copy(
                        runs = (batStat.runs - runsSub).coerceAtLeast(0),
                        ballsFaced = (batStat.ballsFaced - ballsSub).coerceAtLeast(0),
                        fours = (batStat.fours - if (latest.isFour) 1 else 0).coerceAtLeast(0),
                        sixes = (batStat.sixes - if (latest.isSix) 1 else 0).coerceAtLeast(0),
                        isOut = if (latest.dismissedPlayerId == latest.strikerId) false else batStat.isOut,
                        dismissalText = if (latest.dismissedPlayerId == latest.strikerId) "not out" else batStat.dismissalText
                    ),
                    exists = true
                )
            }

            stats[latest.bowlerId]?.let { bowlStat ->
                val bowlRunsSub = if (latest.extraType == ExtraType.BYE.name || latest.extraType == ExtraType.LEG_BYE.name) 0 else totalDeliveryRuns
                val bowlWktSub = if (latest.isWicket && latest.wicketType != WicketType.RUN_OUT.name) 1 else 0
                upsertMatchStat(
                    bowlStat.copy(
                        oversBalls = (bowlStat.oversBalls - if (isLegalBall) 1 else 0).coerceAtLeast(0),
                        runsConceded = (bowlStat.runsConceded - bowlRunsSub).coerceAtLeast(0),
                        wickets = (bowlStat.wickets - bowlWktSub).coerceAtLeast(0)
                    ),
                    exists = true
                )
            }

            docPath = "ball_events/${latest.id}"
            db.collection("ball_events").document(latest.id).delete().awaitResult()

            docPath = matchRef.path
            matchRef.update(
                mapOf(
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
                ).filterValues { it != null }
            ).awaitResult()

            Result.success(updatedMatch)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun switchInningsManually(matchId: String): Result<MatchEntity> {
        val docPath = "matches/$matchId"
        return try {
            requireUserId()
            val matchRef = db.collection("matches").document(matchId)
            val match = matchRef.get().awaitResult().toObject(FirestoreMatchDto::class.java, estimate)?.toDomain()
                ?: return Result.failure(IllegalStateException("Match not found."))
            if (match.currentInnings != 1) {
                return Result.failure(IllegalStateException("Already in 2nd innings."))
            }
            val switched = performInningsSwitch(match)
            matchRef.update(
                mapOf(
                    "currentInnings" to switched.currentInnings,
                    "battingTeamId" to switched.battingTeamId,
                    "bowlingTeamId" to switched.bowlingTeamId,
                    "strikerPlayerId" to (switched.strikerPlayerId ?: FieldValue.delete()),
                    "nonStrikerPlayerId" to (switched.nonStrikerPlayerId ?: FieldValue.delete()),
                    "currentBowlerPlayerId" to (switched.currentBowlerPlayerId ?: FieldValue.delete()),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            ).awaitResult()
            Result.success(switched)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun finishMatchManually(matchId: String): Result<MatchEntity> {
        val docPath = "matches/$matchId"
        return try {
            requireUserId()
            val matchRef = db.collection("matches").document(matchId)
            val match = matchRef.get().awaitResult().toObject(FirestoreMatchDto::class.java, estimate)?.toDomain()
                ?: return Result.failure(IllegalStateException("Match not found."))
            val finalized = finalizeMatchInternal(match)
            val updates = mutableMapOf<String, Any>(
                "status" to finalized.status,
                "resultSummary" to (finalized.resultSummary ?: "Completed"),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            finalized.winnerTeamId?.let { updates["winnerTeamId"] = it }
            matchRef.update(updates).awaitResult()
            Result.success(finalized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun performInningsSwitch(match: MatchEntity): MatchEntity {
        val uid = requireUserId()
        val nextBatTeamId = match.bowlingTeamId ?: match.awayTeamId
        val nextBowlTeamId = match.battingTeamId ?: match.homeTeamId
        val batters = getPlayersByTeamOnce(nextBatTeamId)
        val bowlers = getPlayersByTeamOnce(nextBowlTeamId)
        val nextBowler = bowlers.firstOrNull {
            it.role == PlayerRole.BOWLER.name || it.role == PlayerRole.ALL_ROUNDER.name
        } ?: bowlers.firstOrNull()

        db.collection("notifications").document().set(
            mapOf(
                "recipientUserId" to "ALL",
                "senderId" to uid,
                "type" to NotificationType.LIVE_UPDATE.name,
                "title" to "Innings Break — ${match.homeTeamName} vs ${match.awayTeamName}".take(120),
                "body" to "2nd Innings underway! Target set.".take(300),
                "targetMatchId" to match.id,
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).awaitResult()

        return match.copy(
            currentInnings = 2,
            battingTeamId = nextBatTeamId,
            bowlingTeamId = nextBowlTeamId,
            strikerPlayerId = batters.getOrNull(0)?.id,
            nonStrikerPlayerId = batters.getOrNull(1)?.id,
            currentBowlerPlayerId = nextBowler?.id
        )
    }

    private suspend fun finalizeMatchInternal(match: MatchEntity): MatchEntity {
        val uid = requireUserId()
        val homeTeamSnap = db.collection("teams").document(match.homeTeamId).get().awaitResult()
        val awayTeamSnap = db.collection("teams").document(match.awayTeamId).get().awaitResult()
        val homeTeam = homeTeamSnap.toObject(FirestoreTeamDto::class.java, estimate)?.toDomain()
        val awayTeam = awayTeamSnap.toObject(FirestoreTeamDto::class.java, estimate)?.toDomain()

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

        if (homeTeam != null && awayTeam != null) {
            when (winnerTeamId) {
                homeTeam.id -> {
                    db.collection("teams").document(homeTeam.id)
                        .update(mapOf("wins" to homeTeam.wins + 1, "updatedAt" to FieldValue.serverTimestamp()))
                        .awaitResult()
                    db.collection("teams").document(awayTeam.id)
                        .update(mapOf("losses" to awayTeam.losses + 1, "updatedAt" to FieldValue.serverTimestamp()))
                        .awaitResult()
                }
                awayTeam.id -> {
                    db.collection("teams").document(awayTeam.id)
                        .update(mapOf("wins" to awayTeam.wins + 1, "updatedAt" to FieldValue.serverTimestamp()))
                        .awaitResult()
                    db.collection("teams").document(homeTeam.id)
                        .update(mapOf("losses" to homeTeam.losses + 1, "updatedAt" to FieldValue.serverTimestamp()))
                        .awaitResult()
                }
                else -> {
                    db.collection("teams").document(homeTeam.id)
                        .update(mapOf("draws" to homeTeam.draws + 1, "updatedAt" to FieldValue.serverTimestamp()))
                        .awaitResult()
                    db.collection("teams").document(awayTeam.id)
                        .update(mapOf("draws" to awayTeam.draws + 1, "updatedAt" to FieldValue.serverTimestamp()))
                        .awaitResult()
                }
            }
        }

        val stats = getMatchStatsOnce(match.id)
        for (st in stats) {
            val playerRef = db.collection("players").document(st.playerId)
            val player = playerRef.get().awaitResult().toObject(FirestorePlayerDto::class.java, estimate)?.toDomain()
                ?: continue
            val batted = st.ballsFaced > 0 || st.runs > 0 || st.isOut
            val isBest = st.wickets > player.bestBowlingWickets ||
                (st.wickets == player.bestBowlingWickets && st.runsConceded < player.bestBowlingRuns)
            val bestWkt = if (isBest) st.wickets else player.bestBowlingWickets
            val bestRuns = if (isBest) st.runsConceded else player.bestBowlingRuns

            playerRef.update(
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
            ).awaitResult()
        }

        db.collection("notifications").document().set(
            mapOf(
                "recipientUserId" to "ALL",
                "senderId" to uid,
                "type" to NotificationType.LIVE_UPDATE.name,
                "title" to "Match Result: $summary".take(120),
                "body" to "${match.homeTeamName} (${match.homeRuns}/${match.homeWickets}) vs ${match.awayTeamName} (${match.awayRuns}/${match.awayWickets})".take(300),
                "targetMatchId" to match.id,
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).awaitResult()

        return match.copy(
            status = MatchStatus.COMPLETED.name,
            winnerTeamId = winnerTeamId,
            resultSummary = summary.take(200)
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
        var docPath = "chat_messages"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim()
            if (cleanText.isBlank() && imageUri.isNullOrBlank()) {
                return Result.failure(IllegalArgumentException("Message cannot be empty."))
            }
            val senderHandle = "@${sender.username.removePrefix("@").ifBlank { "player" }}".take(40)
            val resolvedText = cleanText.ifBlank { "Shared a photo" }.take(1000)
            val msgRef = db.collection("chat_messages").document()
            docPath = msgRef.path
            msgRef.set(
                mapOf(
                    "channelId" to channelId,
                    "chatType" to chatType.name,
                    "senderId" to uid,
                    "senderName" to senderHandle,
                    "senderRole" to sender.role,
                    "teamTag" to teamTag.take(80),
                    "text" to resolvedText,
                    "imageUri" to imageUri?.takeIf { it.isNotBlank() }?.take(500),
                    "announcement" to isAnnouncement,
                    "deleted" to false,
                    "visibility" to "PUBLIC",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
            ).awaitResult()

            if (isAnnouncement) {
                val notifRef = db.collection("notifications").document()
                docPath = notifRef.path
                notifRef.set(
                    mapOf(
                        "recipientUserId" to "ALL",
                        "senderId" to uid,
                        "type" to NotificationType.MESSAGE.name,
                        "title" to "Captain Announcement — $teamTag".take(120),
                        "body" to resolvedText.take(300),
                        "targetChannelId" to channelId,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).awaitResult()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(messageId: String): Result<Unit> {
        val docPath = "chat_messages/$messageId"
        return try {
            requireUserId()
            db.collection("chat_messages").document(messageId)
                .update(mapOf("deleted" to true, "updatedAt" to FieldValue.serverTimestamp()))
                .awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun reportMessage(
        reporter: UserEntity,
        message: ChatMessageEntity,
        reason: String
    ): Result<Unit> {
        var docPath = "content_reports"
        return try {
            val uid = requireUserId()
            val ref = db.collection("content_reports").document()
            docPath = ref.path
            ref.set(
                mapOf(
                    "reporterUserId" to uid,
                    "reporterName" to "@${reporter.username.removePrefix("@").ifBlank { "player" }}".take(40),
                    "targetMessageId" to message.id,
                    "targetChannelId" to message.channelId,
                    "targetText" to message.text.take(1000),
                    "reportedUserId" to message.senderId,
                    "reportedUserName" to message.senderName.take(40),
                    "reason" to reason.trim().ifBlank { "Inappropriate content" }.take(240),
                    "status" to ReportStatus.OPEN.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // --- Notifications ---

    suspend fun markNotificationRead(id: String): Result<Unit> {
        val docPath = "notifications/$id"
        return try {
            requireUserId()
            db.collection("notifications").document(id).update("read", true).awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(userId: String): Result<Unit> {
        val docPath = "notifications"
        return try {
            val uid = requireUserId()
            val snap = db.collection("notifications")
                .whereIn("recipientUserId", listOf(uid, "ALL"))
                .get()
                .awaitResult()
            val unread = snap.documents.filter { it.getBoolean("read") == false }
            if (unread.isNotEmpty()) {
                val batch = db.batch()
                unread.forEach { batch.update(it.reference, "read", true) }
                batch.commit().awaitResult()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Admin & Team Deletion Management ---

    suspend fun updateUserRole(userId: String, newRole: UserRole): Result<Unit> {
        var docPath = "public_profiles/$userId"
        return try {
            requireUserId()
            val batch = db.batch()
            batch.update(
                db.collection("public_profiles").document(userId),
                mapOf("role" to newRole.name, "updatedAt" to FieldValue.serverTimestamp())
            )
            docPath = "users/$userId"
            if (db.collection("users").document(userId).get().awaitResult().exists()) {
                batch.update(
                    db.collection("users").document(userId),
                    mapOf("role" to newRole.name, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleUserSuspension(userId: String): Result<Unit> {
        var docPath = "public_profiles/$userId"
        return try {
            requireUserId()
            val publicRef = db.collection("public_profiles").document(userId)
            val current = publicRef.get().awaitResult().getBoolean("suspended") ?: false
            val batch = db.batch()
            batch.update(
                publicRef,
                mapOf("suspended" to !current, "updatedAt" to FieldValue.serverTimestamp())
            )
            docPath = "users/$userId"
            if (db.collection("users").document(userId).get().awaitResult().exists()) {
                batch.update(
                    db.collection("users").document(userId),
                    mapOf("suspended" to !current, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleTeamVerification(teamId: String): Result<Unit> {
        val docPath = "teams/$teamId"
        return try {
            requireUserId()
            val ref = db.collection("teams").document(teamId)
            val current = ref.get().awaitResult().getBoolean("verified") ?: false
            ref.update(mapOf("verified" to !current, "updatedAt" to FieldValue.serverTimestamp())).awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleTeamSuspension(teamId: String): Result<Unit> {
        val docPath = "teams/$teamId"
        return try {
            requireUserId()
            val ref = db.collection("teams").document(teamId)
            val current = ref.get().awaitResult().getBoolean("suspended") ?: false
            ref.update(mapOf("suspended" to !current, "updatedAt" to FieldValue.serverTimestamp())).awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTeam(teamId: String): Result<Unit> {
        var docPath = "teams/$teamId"
        return try {
            val uid = requireUserId()

            // 1. Fetch & unlink squad members' public profiles BEFORE deleting team (matches exists(teams/teamId) rule)
            val playersSnap = db.collection("players")
                .whereEqualTo("visibility", "PUBLIC")
                .get()
                .awaitResult()
            val teamPlayers = playersSnap.documents
                .filter { it.getString("teamId") == teamId }
            val memberUids = teamPlayers.mapNotNull { it.getString("userId") }.distinct()

            for (memberUid in memberUids) {
                val pubRef = db.collection("public_profiles").document(memberUid)
                docPath = pubRef.path
                if (pubRef.get().awaitResult().exists()) {
                    pubRef.update(
                        mapOf(
                            "teamId" to FieldValue.delete(),
                            "teamName" to FieldValue.delete(),
                            "playerId" to FieldValue.delete(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).awaitResult()
                }
            }
            // Also clear captain's own private /users doc if linked to this team
            val ownUserRef = db.collection("users").document(uid)
            if (ownUserRef.get().awaitResult().getString("teamId") == teamId) {
                ownUserRef.update(
                    mapOf(
                        "teamId" to FieldValue.delete(),
                        "playerId" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).awaitResult()
            }

            // 2. Clean up non-completed matches & their ball events / stats / match chats BEFORE deleting team/matches
            val matchesSnap = db.collection("matches")
                .whereEqualTo("visibility", "PUBLIC")
                .get()
                .awaitResult()
            val nonCompletedMatchIds = matchesSnap.documents
                .filter { doc ->
                    (doc.getString("homeTeamId") == teamId || doc.getString("awayTeamId") == teamId) &&
                        doc.getString("status") != MatchStatus.COMPLETED.name
                }
                .map { it.id }

            if (nonCompletedMatchIds.isNotEmpty()) {
                val matchIdSet = nonCompletedMatchIds.toSet()
                val ballsSnap = db.collection("ball_events").whereEqualTo("visibility", "PUBLIC").get().awaitResult()
                ballsSnap.documents
                    .filter { it.getString("matchId") in matchIdSet }
                    .forEach { it.reference.delete().awaitResult() }

                val statsSnap = db.collection("player_match_stats").whereEqualTo("visibility", "PUBLIC").get().awaitResult()
                statsSnap.documents
                    .filter { it.getString("matchId") in matchIdSet }
                    .forEach { it.reference.delete().awaitResult() }

                val msgSnap = db.collection("chat_messages").whereEqualTo("visibility", "PUBLIC").get().awaitResult()
                msgSnap.documents
                    .filter { it.getString("channelId") in matchIdSet }
                    .forEach { it.reference.delete().awaitResult() }

                nonCompletedMatchIds.forEach { mid ->
                    docPath = "matches/$mid"
                    db.collection("matches").document(mid).delete().awaitResult()
                }
            }

            // 3. Delete join requests for this team
            val reqSnap = db.collection("team_join_requests")
                .whereArrayContains("participantUids", uid)
                .get()
                .awaitResult()
            reqSnap.documents
                .filter { it.getString("teamId") == teamId }
                .forEach {
                    docPath = it.reference.path
                    it.reference.delete().awaitResult()
                }

            // 4. Delete team chat messages BEFORE deleting the team document
            val teamMsgSnap = db.collection("chat_messages").whereEqualTo("visibility", "PUBLIC").get().awaitResult()
            teamMsgSnap.documents
                .filter { it.getString("channelId") == teamId }
                .forEach {
                    docPath = it.reference.path
                    it.reference.delete().awaitResult()
                }

            // 5. Delete squad players
            teamPlayers.forEach {
                docPath = it.reference.path
                it.reference.delete().awaitResult()
            }

            // 6. Delete team document last
            docPath = "teams/$teamId"
            db.collection("teams").document(teamId).delete().awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun resolveReport(
        report: ContentReportEntity,
        deleteOffendingMessage: Boolean,
        suspendUser: Boolean,
        dismissOnly: Boolean
    ): Result<Unit> {
        var docPath = "content_reports/${report.id}"
        return try {
            requireUserId()
            if (deleteOffendingMessage) {
                db.collection("chat_messages").document(report.targetMessageId)
                    .update(mapOf("deleted" to true, "updatedAt" to FieldValue.serverTimestamp()))
                    .awaitResult()
            }
            if (suspendUser) {
                db.collection("public_profiles").document(report.reportedUserId)
                    .update(mapOf("suspended" to true, "updatedAt" to FieldValue.serverTimestamp()))
                    .awaitResult()
                if (db.collection("users").document(report.reportedUserId).get().awaitResult().exists()) {
                    db.collection("users").document(report.reportedUserId)
                        .update(mapOf("suspended" to true, "updatedAt" to FieldValue.serverTimestamp()))
                        .awaitResult()
                }
            }
            val newStatus = if (dismissOnly) ReportStatus.DISMISSED.name else ReportStatus.RESOLVED.name
            db.collection("content_reports").document(report.id)
                .update(mapOf("status" to newStatus, "updatedAt" to FieldValue.serverTimestamp()))
                .awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
}
