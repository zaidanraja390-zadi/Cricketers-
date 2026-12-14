package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.TeamJoinRequestEntity
import com.example.data.model.UserEntity
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PlayerRolePill
import com.example.ui.components.StatusPill
import com.example.ui.components.TeamCrestAvatar
import com.example.viewmodel.AppUiState

private enum class PlayerAvailabilityFilter(val label: String) {
    ALL("All Players"),
    FREE_AGENTS("Free Agents"),
    IN_TEAM("In a Team")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayersScreen(
    uiState: AppUiState,
    onSendJoinRequest: (String, String, () -> Unit) -> Unit,
    onRespondToJoinRequest: (String, Boolean) -> Unit,
    onCancelJoinRequest: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(PlayerAvailabilityFilter.ALL) }
    var invitingUser by remember { mutableStateOf<UserEntity?>(null) }

    val myTeam = uiState.myTeam
    val canInvite = myTeam != null && uiState.isCaptainOf(myTeam.id)
    val myPendingRequests = uiState.myPendingJoinRequests
    val sentPendingByPlayerId = remember(uiState.myTeamPendingSentRequests) {
        uiState.myTeamPendingSentRequests.associateBy { it.playerUserId }
    }

    val filteredPlayers = remember(uiState.registeredPlayerUsers, query, filter) {
        val cleanQuery = query.trim().removePrefix("@")
        uiState.registeredPlayerUsers.filter { user ->
            val handle = user.username.removePrefix("@")
            val matchesSearch = cleanQuery.isBlank() || handle.contains(cleanQuery, ignoreCase = true)
            val matchesFilter = when (filter) {
                PlayerAvailabilityFilter.ALL -> true
                PlayerAvailabilityFilter.FREE_AGENTS -> user.teamId == null
                PlayerAvailabilityFilter.IN_TEAM -> user.teamId != null
            }
            matchesSearch && matchesFilter
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search player by @username...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search players") },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("players_search_input")
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerAvailabilityFilter.entries.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
                        label = { Text(option.label) },
                        modifier = Modifier.testTag("players_filter_${option.name.lowercase()}")
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (myPendingRequests.isNotEmpty()) {
                item {
                    Text(
                        text = "Team Join Requests (${myPendingRequests.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                items(myPendingRequests, key = { "req_${it.id}" }) { req ->
                    val team = uiState.teams.firstOrNull { it.id == req.teamId }
                    TeamJoinRequestCard(
                        request = req,
                        team = team,
                        canAccept = uiState.currentUser?.teamId == null,
                        onAccept = { onRespondToJoinRequest(req.id, true) },
                        onDecline = { onRespondToJoinRequest(req.id, false) }
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Registered Players (${filteredPlayers.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        Icons.Default.PersonSearch,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (filteredPlayers.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = if (uiState.registeredPlayerUsers.isEmpty()) {
                            "No Registered Players Yet"
                        } else {
                            "No Players Matched"
                        },
                        subtitle = if (uiState.registeredPlayerUsers.isEmpty()) {
                            "Users who register with the Player role appear here so captains can invite them."
                        } else {
                            "Try searching another @username or switching the filter."
                        }
                    )
                }
            } else {
                items(filteredPlayers, key = { it.id }) { playerUser ->
                    val handle = playerUser.username.removePrefix("@").ifBlank { "player" }
                    val displayHandle = "@$handle"
                    val team = playerUser.teamId?.let { tid -> uiState.teams.firstOrNull { it.id == tid } }
                    val linkedPlayer = playerUser.playerId?.let { pid -> uiState.players.firstOrNull { it.id == pid } }
                        ?: uiState.players.firstOrNull { it.userId == playerUser.id }
                    val pendingRequest = sentPendingByPlayerId[playerUser.id]
                    val isSelf = playerUser.id == uiState.currentUser?.id

                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("player_directory_card_${playerUser.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = handle.first().uppercaseChar().toString(),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }

                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = displayHandle,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (isSelf) {
                                                StatusPill("YOU", MaterialTheme.colorScheme.secondary)
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (team != null) {
                                                StatusPill(team.name, MaterialTheme.colorScheme.tertiary)
                                            } else {
                                                StatusPill("FREE AGENT", MaterialTheme.colorScheme.primary)
                                            }
                                            if (linkedPlayer != null) {
                                                PlayerRolePill(linkedPlayer.role)
                                            }
                                        }
                                    }
                                }
                            }

                            if (linkedPlayer != null) {
                                Text(
                                    text = "${linkedPlayer.matchesPlayed} matches • ${linkedPlayer.totalRuns} runs • ${linkedPlayer.wickets} wkts",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Text(
                                    text = if (team == null) "Available for squad invitations." else "Active squad member.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (canInvite && !isSelf) {
                                when {
                                    playerUser.teamId == myTeam?.id -> {
                                        StatusPill("IN YOUR SQUAD", MaterialTheme.colorScheme.primary)
                                    }

                                    pendingRequest != null -> {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            StatusPill("REQUEST SENT", MaterialTheme.colorScheme.secondary)
                                            OutlinedButton(
                                                onClick = { onCancelJoinRequest(pendingRequest.id) },
                                                modifier = Modifier.testTag("cancel_invite_player_${playerUser.id}")
                                            ) {
                                                Text("Cancel Request")
                                            }
                                        }
                                    }

                                    playerUser.teamId == null -> {
                                        Button(
                                            onClick = { invitingUser = playerUser },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("invite_player_${playerUser.id}")
                                        ) {
                                            Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Send Team Request")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    invitingUser?.let { target ->
        val targetHandle = "@${target.username.removePrefix("@")}"
        val teamName = myTeam?.name ?: "our team"
        var inviteMessage by remember(target.id) { mutableStateOf("Join $teamName!") }

        AlertDialog(
            onDismissRequest = { invitingUser = null },
            icon = { Icon(Icons.Default.GroupAdd, contentDescription = null) },
            title = { Text("Invite $targetHandle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "$targetHandle will join $teamName only if they accept your request.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = inviteMessage,
                        onValueChange = { inviteMessage = it },
                        label = { Text("Invitation Message (Optional)") },
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("invite_player_message_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSendJoinRequest(target.id, inviteMessage) {
                            invitingUser = null
                        }
                    },
                    modifier = Modifier.testTag("confirm_invite_player_button")
                ) {
                    Text("Send Request")
                }
            },
            dismissButton = {
                TextButton(onClick = { invitingUser = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun TeamJoinRequestCard(
    request: TeamJoinRequestEntity,
    team: com.example.data.model.TeamEntity?,
    canAccept: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("team_join_request_card_${request.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TeamCrestAvatar(team = team, size = 44.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = request.teamName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "From ${request.captainUsername} • ${request.teamLocation} • ${request.teamCategory}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill("INVITE", MaterialTheme.colorScheme.primary)
            }

            if (request.message.isNotBlank()) {
                Text(
                    text = "\"${request.message}\"",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDecline,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("decline_join_request_${request.id}")
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Decline")
                }
                Button(
                    onClick = onAccept,
                    enabled = canAccept,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("accept_join_request_${request.id}")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Accept & Join")
                }
            }
        }
    }
}
