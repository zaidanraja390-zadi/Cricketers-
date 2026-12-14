package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ContentReportEntity
import com.example.data.model.ReportStatus
import com.example.data.model.TeamEntity
import com.example.data.model.UserRole
import com.example.ui.components.CricketFormatters
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TeamCrestAvatar
import com.example.viewmodel.AppUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminPanelScreen(
    uiState: AppUiState,
    onUpdateUserRole: (String, UserRole) -> Unit,
    onToggleUserSuspension: (String) -> Unit,
    onToggleTeamVerification: (String) -> Unit,
    onToggleTeamSuspension: (String) -> Unit,
    onDeleteTeam: (String) -> Unit,
    onResolveReport: (ContentReportEntity, Boolean, Boolean, Boolean) -> Unit,
    onOpenLiveMatch: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var pendingDeleteTeam by remember { mutableStateOf<TeamEntity?>(null) }
    val tabs = listOf("Reports", "Users", "Teams", "Matches")

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { idx, title ->
                val badge = if (idx == 0) uiState.reports.count { it.status == ReportStatus.OPEN.name } else 0
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(if (badge > 0) "$title ($badge)" else title) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    if (uiState.reports.isEmpty()) {
                        item { EmptyStateCard("No Moderation Reports", "Reported chat messages and user flags appear here.") }
                    } else {
                        items(uiState.reports, key = { it.id }) { rep ->
                            Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        StatusPill(
                                            text = rep.status,
                                            color = if (rep.status == ReportStatus.OPEN.name) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                        )
                                        Text(CricketFormatters.formatShortDate(rep.createdAt), style = MaterialTheme.typography.labelSmall)
                                    }
                                    val reportedHandle = uiState.users.firstOrNull { it.id == rep.reportedUserId }
                                        ?.username?.removePrefix("@")?.takeIf { it.isNotBlank() }?.let { "@$it" }
                                        ?: rep.reportedUserName
                                    val reporterHandle = uiState.users.firstOrNull { it.id == rep.reporterUserId }
                                        ?.username?.removePrefix("@")?.takeIf { it.isNotBlank() }?.let { "@$it" }
                                        ?: rep.reporterName
                                    Text("Reported User: $reportedHandle", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("Reason: ${rep.reason}", style = MaterialTheme.typography.bodySmall)
                                    Text("Message: \"${rep.targetText}\"", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Reported by: $reporterHandle", style = MaterialTheme.typography.labelSmall)

                                    if (rep.status == ReportStatus.OPEN.name) {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Button(onClick = { onResolveReport(rep, true, false, false) }) {
                                                Text("Delete Msg")
                                            }
                                            Button(
                                                onClick = { onResolveReport(rep, true, true, false) },
                                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                            ) {
                                                Text("Delete & Suspend User")
                                            }
                                            TextButton(onClick = { onResolveReport(rep, false, false, true) }) {
                                                Text("Dismiss")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    items(uiState.users, key = { it.id }) { user ->
                        Card(shape = MaterialTheme.shapes.large) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        val handle = user.username.removePrefix("@")
                                        Text(
                                            text = if (handle.isNotBlank()) "@$handle" else "@user",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (user.isSuspended) {
                                        StatusPill("SUSPENDED", MaterialTheme.colorScheme.error)
                                    } else {
                                        StatusPill(user.role, MaterialTheme.colorScheme.primary)
                                    }
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    UserRole.entries.forEach { role ->
                                        FilterChip(
                                            selected = user.role == role.name,
                                            onClick = { onUpdateUserRole(user.id, role) },
                                            label = { Text(role.label) }
                                        )
                                    }
                                }
                                if (user.id != uiState.currentUser?.id) {
                                    OutlinedButton(onClick = { onToggleUserSuspension(user.id) }) {
                                        Text(if (user.isSuspended) "Reactivate Account" else "Suspend Account")
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    items(uiState.teams, key = { it.id }) { team ->
                        Card(shape = MaterialTheme.shapes.large) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    TeamCrestAvatar(team = team, size = 40.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        val capHandle = uiState.users.firstOrNull { it.id == team.captainId }
                                            ?.username?.removePrefix("@")?.takeIf { it.isNotBlank() }?.let { "@$it" }
                                            ?: team.captainName
                                        Text(team.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("Capt: $capHandle • ${team.location}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (team.isSuspended) StatusPill("SUSPENDED", MaterialTheme.colorScheme.error)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onToggleTeamVerification(team.id) }) {
                                        Text(if (team.isVerified) "Unverify" else "Verify")
                                    }
                                    OutlinedButton(onClick = { onToggleTeamSuspension(team.id) }) {
                                        Text(if (team.isSuspended) "Unsuspend" else "Suspend")
                                    }
                                    TextButton(
                                        onClick = { pendingDeleteTeam = team },
                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Text("Delete")
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    items(uiState.matches, key = { it.id }) { match ->
                        Card(onClick = { onOpenLiveMatch(match.id) }, shape = MaterialTheme.shapes.large) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${match.homeTeamName} vs ${match.awayTeamName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("${CricketFormatters.formatDateTime(match.scheduledAtMillis)} • ${match.venue}", style = MaterialTheme.typography.bodySmall)
                                }
                                StatusPill(match.status, CricketFormatters.statusColor(match.status))
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteTeam?.let { teamToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTeam = null },
            title = { Text("Delete ${teamToDelete.name}?") },
            text = {
                Text("This will permanently remove the team, its squad roster, team chat, and pending fixtures.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTeam(teamToDelete.id)
                        pendingDeleteTeam = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Delete Team")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTeam = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
