package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.data.model.NotificationType
import com.example.data.model.UserRole
import com.example.ui.components.CricketFormatters
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TeamCrestAvatar
import com.example.viewmodel.AppUiState

@Composable
fun ProfileScreen(
    uiState: AppUiState,
    onOpenCaptainDashboard: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onOpenAiCoach: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenNotifications: () -> Unit,
    onSignOut: () -> Unit
) {
    val user = uiState.currentUser
    val myTeam = uiState.myTeam
    var showSignOutDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(shape = MaterialTheme.shapes.extraLarge, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TeamCrestAvatar(team = myTeam, size = 56.dp)
                        Column {
                            val handle = user?.username?.removePrefix("@").orEmpty()
                            val displayHandle = if (handle.isNotBlank()) "@$handle" else "@user"
                            Text(
                                text = user?.name?.takeIf { it.isNotBlank() } ?: displayHandle,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = displayHandle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (!user?.email.isNullOrBlank() && user?.email != user?.username) {
                                Text(
                                    text = user?.email.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            StatusPill(uiState.currentRole.label, MaterialTheme.colorScheme.primary)
                        }
                    }

                    Text(
                        text = myTeam?.let { "Club: ${it.name} (${it.location})" } ?: "No club linked yet",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    val publicHandle = user?.username?.removePrefix("@")?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "your username"
                    Text(
                        text = "Private: Only you can see your full name and email. Other users only see $publicHandle.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Text("Role & Feature Shortcuts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (uiState.currentRole == UserRole.CAPTAIN || uiState.currentRole == UserRole.ADMIN) {
                    Button(onClick = onOpenCaptainDashboard, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Dashboard, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Captain Dashboard")
                    }
                }
                if (uiState.currentRole == UserRole.ADMIN) {
                    Button(
                        onClick = onOpenAdminPanel,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Admin Panel")
                    }
                }
                FilledTonalButton(
                    onClick = onOpenAiCoach,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_ai_coach_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("AI Cricket Coach & Strategy")
                }
                FilledTonalButton(onClick = onOpenStats, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Leaderboard, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Player Stats & Leaderboards")
                }
                FilledTonalButton(onClick = onOpenNotifications, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Notifications, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Notifications (${uiState.unreadNotificationCount} unread)")
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { showSignOutDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Sign Out?") },
            text = {
                val handle = user?.username?.removePrefix("@").orEmpty()
                val displayHandle = if (handle.isNotBlank()) "@$handle" else "your account"
                Text(
                    "Are you sure you want to sign out of $displayHandle? You will need to sign in again to access your team and matches."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_sign_out_button")
                ) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSignOutDialog = false },
                    modifier = Modifier.testTag("cancel_sign_out_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun NotificationsScreen(
    uiState: AppUiState,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenMatch: (String) -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenPlayers: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Alerts & Reminders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (uiState.unreadNotificationCount > 0) {
                TextButton(onClick = onMarkAllRead) {
                    Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Mark all read")
                }
            }
        }

        if (uiState.notifications.isEmpty()) {
            Column(modifier = Modifier.padding(16.dp)) {
                EmptyStateCard("All Caught Up", "Match invitations, toss alerts, and team announcements appear here.")
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(uiState.notifications, key = { it.id }) { item ->
                    Card(
                        onClick = {
                            onMarkRead(item.id)
                            when {
                                item.type == NotificationType.TEAM_INVITE.name -> onOpenPlayers()
                                !item.targetMatchId.isNullOrBlank() -> onOpenMatch(item.targetMatchId)
                                !item.targetChannelId.isNullOrBlank() -> onOpenChat(item.targetChannelId)
                            }
                        },
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(
                            containerColor = if (item.isRead) MaterialTheme.colorScheme.surface
                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        )
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                StatusPill(item.type, MaterialTheme.colorScheme.primary)
                                Text(CricketFormatters.formatTime(item.createdAt), style = MaterialTheme.typography.labelSmall)
                            }
                            Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(item.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
