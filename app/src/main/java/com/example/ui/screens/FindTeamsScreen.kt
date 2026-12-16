package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.MatchFormat
import com.example.data.model.PlayerEntity
import com.example.data.model.TeamCategory
import com.example.data.model.TeamEntity
import com.example.ui.components.CricketFormatters
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.PlayerRolePill
import com.example.ui.components.StatusPill
import com.example.ui.components.TeamCrestAvatar
import com.example.ui.components.TeamTitleWithBadge
import com.example.ui.theme.FloodlightGold
import com.example.ui.theme.PitchEmerald
import com.example.viewmodel.AppUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FindTeamsScreen(
    uiState: AppUiState,
    onSendMatchInvite: (TeamEntity, MatchFormat, Int, Long, String, String, () -> Unit) -> Unit,
    onOpenPlayers: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<TeamCategory?>(null) }
    var viewingTeam by remember { mutableStateOf<TeamEntity?>(null) }
    var challengingTeam by remember { mutableStateOf<TeamEntity?>(null) }

    val filteredTeams = remember(uiState.teams, query, selectedCategory) {
        uiState.teams.filter { team ->
            !team.isSuspended &&
                (selectedCategory == null || team.category == selectedCategory?.name) &&
                (query.isBlank() ||
                    team.name.contains(query, ignoreCase = true) ||
                    team.location.contains(query, ignoreCase = true) ||
                    (uiState.users.firstOrNull { it.id == team.captainId }?.username ?: team.captainName).contains(query, ignoreCase = true))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = true,
                    onClick = {},
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) {
                    Text("Teams (${uiState.teams.size})")
                }
                SegmentedButton(
                    selected = false,
                    onClick = onOpenPlayers,
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    modifier = Modifier.testTag("switch_to_players_tab")
                ) {
                    Text("Players (${uiState.registeredPlayerUsers.size})")
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search by team name, city, or captain...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("find_teams_search")
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All") }
                )
                TeamCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.label) }
                    )
                }
            }
        }

        if (filteredTeams.isEmpty()) {
            Box(modifier = Modifier.padding(16.dp)) {
                EmptyStateCard(
                    title = if (uiState.teams.isEmpty()) "No Registered Teams Yet" else "No Teams Matched",
                    subtitle = if (uiState.teams.isEmpty()) {
                        "Genuine cricket teams registered by captains will appear here."
                    } else {
                        "Try clearing your search or category filter."
                    }
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filteredTeams, key = { it.id }) { team ->
                    val squad = uiState.players.filter { it.teamId == team.id }
                    val isMyTeam = team.id == uiState.myTeam?.id

                    val teamAccent = Color(team.logoColorHex)
                    Card(
                        onClick = { viewingTeam = team },
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, teamAccent.copy(alpha = 0.35f))
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(teamAccent, PitchEmerald, FloodlightGold)
                                        )
                                    )
                            )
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
                                    TeamCrestAvatar(team = team, size = 50.dp)
                                    Column {
                                        TeamTitleWithBadge(team = team)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(team.location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                StatusPill(text = team.category, color = MaterialTheme.colorScheme.primary)
                            }

                            Text(
                                text = team.description.ifBlank { "Registered cricket club." },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val captainHandle = uiState.users.firstOrNull { it.id == team.captainId }
                                    ?.username?.removePrefix("@")?.takeIf { it.isNotBlank() }?.let { "@$it" }
                                    ?: team.captainName
                                Text(
                                    text = "Capt: $captainHandle • ${squad.size} players • ${team.wins}W-${team.losses}L",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewingTeam = team },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("View Squad")
                                }
                                if (!isMyTeam && uiState.myTeam != null) {
                                    Button(
                                        onClick = { challengingTeam = team },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = FloodlightGold,
                                            contentColor = Color(0xFF231500)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("challenge_team_${team.id}")
                                    ) {
                                        Icon(Icons.Default.SportsCricket, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Challenge", fontWeight = FontWeight.Bold)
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

    viewingTeam?.let { team ->
        val squad = uiState.players.filter { it.teamId == team.id }
        TeamSquadPreviewDialog(
            team = team,
            squad = squad,
            canChallenge = team.id != uiState.myTeam?.id && uiState.myTeam != null,
            onChallenge = {
                viewingTeam = null
                challengingTeam = team
            },
            onDismiss = { viewingTeam = null }
        )
    }

    challengingTeam?.let { opponent ->
        ChallengeTeamDialog(
            opponent = opponent,
            onDismiss = { challengingTeam = null },
            onSend = { format, overs, dateMillis, venue, note ->
                onSendMatchInvite(opponent, format, overs, dateMillis, venue, note) {
                    challengingTeam = null
                }
            }
        )
    }
}

@Composable
private fun TeamSquadPreviewDialog(
    team: TeamEntity,
    squad: List<PlayerEntity>,
    canChallenge: Boolean,
    onChallenge: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TeamCrestAvatar(team = team, size = 44.dp)
                Column {
                    TeamTitleWithBadge(team = team)
                    Text("${team.location} • ${team.wins}W - ${team.losses}L", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(team.description, style = MaterialTheme.typography.bodyMedium)
                Text("Squad (${squad.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                squad.forEach { p ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PlayerAvatar(player = p, size = 34.dp)
                            Column {
                                Text(p.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text("${p.totalRuns} runs • ${p.wickets} wkts", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        PlayerRolePill(p.role)
                    }
                }
            }
        },
        confirmButton = {
            if (canChallenge) {
                Button(onClick = onChallenge) { Text("Send Match Invite") }
            } else {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
        dismissButton = {
            if (canChallenge) TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChallengeTeamDialog(
    opponent: TeamEntity,
    onDismiss: () -> Unit,
    onSend: (MatchFormat, Int, Long, String, String) -> Unit
) {
    var format by remember { mutableStateOf(MatchFormat.T20) }
    var oversText by remember { mutableStateOf("20") }
    var daysAhead by remember { mutableIntStateOf(2) }
    var venue by remember { mutableStateOf(opponent.location) }
    var note by remember { mutableStateOf("Friendly turf match — let's confirm timing & ball type.") }

    val baseMillis = remember { System.currentTimeMillis() }
    val scheduledMillis = remember(daysAhead) { baseMillis + daysAhead * 86400_000L }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Challenge ${opponent.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Match Format", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MatchFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = format == fmt,
                            onClick = {
                                format = fmt
                                oversText = fmt.defaultOvers.toString()
                            },
                            label = { Text(fmt.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = oversText,
                    onValueChange = { oversText = it.filter { ch -> ch.isDigit() }.take(2) },
                    label = { Text("Overs Per Side") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )

                Text("Schedule Date (${CricketFormatters.formatDateTime(scheduledMillis)})", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1 to "Tomorrow", 2 to "+2 Days", 5 to "+5 Days", 7 to "Next Week").forEach { (d, label) ->
                        FilterChip(selected = daysAhead == d, onClick = { daysAhead = d }, label = { Text(label) })
                    }
                }

                OutlinedTextField(
                    value = venue,
                    onValueChange = { venue = it },
                    label = { Text("Match Venue") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Invitation Message") },
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSend(format, oversText.toIntOrNull() ?: format.defaultOvers, scheduledMillis, venue, note)
            }) {
                Text("Send Challenge")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
