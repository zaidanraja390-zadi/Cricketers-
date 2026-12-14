package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ChatType
import com.example.data.model.MatchStatus
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.PlayerRolePill
import com.example.ui.components.StatusPill
import com.example.ui.components.TeamCrestAvatar
import com.example.viewmodel.AppUiState

@Composable
fun CaptainDashboardScreen(
    uiState: AppUiState,
    onToggleScorer: (String) -> Unit,
    onPostAnnouncement: (String, String) -> Unit,
    onDeleteTeam: (String) -> Unit,
    onOpenMyTeam: () -> Unit,
    onOpenMatches: () -> Unit,
    onOpenTeamChat: (String) -> Unit,
    onOpenPlayers: () -> Unit
) {
    val team = uiState.myTeam
    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var showDeleteTeamDialog by remember { mutableStateOf(false) }

    if (team == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.Center) {
            EmptyStateCard(
                title = "No Team Managed Yet",
                subtitle = "Register your cricket team in My Team to unlock Captain Dashboard controls.",
                action = { Button(onClick = onOpenMyTeam) { Text("Register Team") } }
            )
        }
        return
    }

    val teamMatches = uiState.matches.filter { it.homeTeamId == team.id || it.awayTeamId == team.id }
    val pendingInvites = teamMatches.count { it.status == MatchStatus.PENDING.name || it.status == MatchStatus.NEGOTIATING.name }
    val upcomingMatches = teamMatches.count { it.status == MatchStatus.ACCEPTED.name || it.status == MatchStatus.LIVE.name }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TeamCrestAvatar(team = team, size = 54.dp)
                        Column {
                            Text("Captain Command", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Text(team.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("${uiState.myTeamPlayers.size} Squad Members", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatMiniBox("Pending Invites", "$pendingInvites", Modifier.weight(1f))
                        StatMiniBox("Active Fixtures", "$upcomingMatches", Modifier.weight(1f))
                        StatMiniBox("Wins", "${team.wins}", Modifier.weight(1f))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onOpenMyTeam, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Groups, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Manage Squad")
                        }
                        FilledTonalButton(onClick = onOpenMatches, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Invites & Schedule")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { onOpenTeamChat(team.id) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Team Chat")
                        }
                        Button(onClick = { showAnnouncementDialog = true }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Campaign, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Announce")
                        }
                    }

                    FilledTonalButton(
                        onClick = onOpenPlayers,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("captain_recruit_players_button")
                    ) {
                        Icon(Icons.Default.GroupAdd, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Recruit Registered Players")
                    }

                    OutlinedButton(
                        onClick = { showDeleteTeamDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("captain_delete_team_button"),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete Team")
                    }
                }
            }
        }

        item {
            Text(
                text = "Authorized Match Scorers",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Grant squad players permission to record live ball-by-ball scores.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(uiState.myTeamPlayers, key = { it.id }) { player ->
            Card(shape = MaterialTheme.shapes.large) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                        PlayerAvatar(player = player, size = 40.dp)
                        Column {
                            Text(player.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PlayerRolePill(player.role)
                                if (player.isAuthorizedScorer) StatusPill("Authorized", MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    Switch(
                        checked = player.isAuthorizedScorer,
                        onCheckedChange = { onToggleScorer(player.id) }
                    )
                }
            }
        }
    }

    if (showAnnouncementDialog) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAnnouncementDialog = false },
            title = { Text("Team Announcement") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Update for ${team.name}") },
                    maxLines = 4
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (text.isNotBlank()) {
                        onPostAnnouncement(team.id, text)
                        showAnnouncementDialog = false
                    }
                }) { Text("Broadcast") }
            },
            dismissButton = {
                TextButton(onClick = { showAnnouncementDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteTeamDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteTeamDialog = false },
            icon = {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Delete ${team.name}?") },
            text = {
                Text("This will permanently remove your team, squad roster, team chat, and pending fixtures. This action cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteTeamDialog = false
                        onDeleteTeam(team.id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("captain_confirm_delete_team_button")
                ) {
                    Text("Delete Team")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteTeamDialog = false },
                    modifier = Modifier.testTag("captain_cancel_delete_team_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
