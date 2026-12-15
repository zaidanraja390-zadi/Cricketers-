package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.MatchEntity
import com.example.data.model.MatchStatus
import com.example.data.model.UserRole
import com.example.ui.components.CricketFormatters
import com.example.ui.components.LivePulseBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.TeamCrestAvatar
import com.example.ui.theme.MonoFontFamily
import com.example.viewmodel.AppUiState

@Composable
fun HomeScreen(
    uiState: AppUiState,
    onOpenLiveMatch: (String) -> Unit,
    onOpenLiveScores: () -> Unit,
    onOpenMyTeam: () -> Unit,
    onOpenFindTeams: () -> Unit,
    onOpenPlayers: () -> Unit,
    onOpenAiCoach: () -> Unit,
    onOpenMatches: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenCaptainDashboard: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onOpenNotifications: () -> Unit
) {
    val user = uiState.currentUser
    val myTeam = uiState.myTeam
    val liveMatches = uiState.liveMatches
    val upcomingMatches = uiState.matches.filter {
        it.status == MatchStatus.ACCEPTED.name || it.status == MatchStatus.PENDING.name || it.status == MatchStatus.NEGOTIATING.name
    }.sortedBy { it.scheduledAtMillis }.take(4)

    val topBatter = uiState.players.maxByOrNull { it.totalRuns }
    val topBowler = uiState.players.maxByOrNull { it.wickets }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Banner Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(MaterialTheme.shapes.extraLarge)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_stadium),
                    contentDescription = "Stadium banner",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF062918).copy(alpha = 0.92f), Color(0xFF062918).copy(alpha = 0.45f))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = uiState.currentRole.label.uppercase(),
                            color = Color(0xFFFFC107)
                        )
                        if (uiState.unreadNotificationCount > 0) {
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.clickable { onOpenNotifications() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.NotificationsActive,
                                        contentDescription = "Notifications",
                                        tint = Color(0xFFFFC107),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "${uiState.unreadNotificationCount} new",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }

                    Column {
                        val handle = user?.username?.removePrefix("@").orEmpty()
                        Text(
                            text = if (handle.isNotBlank()) "Welcome, @$handle" else "Welcome",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = myTeam?.let { "${it.name} • ${it.wins}W - ${it.losses}L - ${it.draws}D" }
                                ?: "Create or join a cricket squad to start scheduling",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        if (uiState.myPendingJoinRequests.isNotEmpty()) {
            item {
                Card(
                    onClick = onOpenPlayers,
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.testTag("home_pending_join_requests_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Team Join Request (${uiState.myPendingJoinRequests.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Tap to accept or decline your team invitation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "View requests",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Live Match Spotlight
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Live Match Center",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                FilledTonalButton(
                    onClick = onOpenLiveScores,
                    modifier = Modifier.testTag("home_live_scores_button")
                ) {
                    Text("All Live (${liveMatches.size})")
                }
            }
        }

        if (liveMatches.isNotEmpty()) {
            items(liveMatches, key = { it.id }) { match ->
                LiveScoreSpotlightCard(
                    match = match,
                    teams = uiState.teams,
                    onClick = { onOpenLiveMatch(match.id) }
                )
            }
        } else {
            item {
                Card(
                    onClick = onOpenMatches,
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("No live matches at this moment", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text("Start a Digital Toss on an accepted fixture to go live.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                    }
                }
            }
        }

        // Quick Action Tiles
        item {
            Text(
                text = "Command & Community",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (uiState.currentRole == UserRole.CAPTAIN || uiState.currentRole == UserRole.ADMIN) {
                    item {
                        QuickHubCard(
                            title = "Captain Hub",
                            subtitle = "Squad & Scorers",
                            icon = Icons.Default.Dashboard,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            onClick = onOpenCaptainDashboard,
                            testTag = "quick_captain_hub"
                        )
                    }
                }
                if (uiState.currentRole == UserRole.ADMIN) {
                    item {
                        QuickHubCard(
                            title = "Admin Panel",
                            subtitle = "${uiState.reports.count { it.status == "OPEN" }} open reports",
                            icon = Icons.Default.AdminPanelSettings,
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            onClick = onOpenAdminPanel,
                            testTag = "quick_admin_panel"
                        )
                    }
                }
                item {
                    QuickHubCard(
                        title = "Leaderboards",
                        subtitle = "Top Bats & Bowlers",
                        icon = Icons.Default.Leaderboard,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        onClick = onOpenStats,
                        testTag = "quick_leaderboards"
                    )
                }
                item {
                    QuickHubCard(
                        title = "My Squad",
                        subtitle = "${uiState.myTeamPlayers.size} players",
                        icon = Icons.Default.Groups,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        onClick = onOpenMyTeam,
                        testTag = "quick_my_team"
                    )
                }
                item {
                    QuickHubCard(
                        title = "Players",
                        subtitle = "${uiState.registeredPlayerUsers.size} registered",
                        icon = Icons.Default.PersonSearch,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        onClick = onOpenPlayers,
                        testTag = "quick_players"
                    )
                }
                item {
                    QuickHubCard(
                        title = "AI Coach",
                        subtitle = "Tactics & Strategy",
                        icon = Icons.Default.AutoAwesome,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        onClick = onOpenAiCoach,
                        testTag = "quick_ai_coach"
                    )
                }
                item {
                    QuickHubCard(
                        title = "Find Teams",
                        subtitle = "${uiState.teams.size} registered",
                        icon = Icons.Default.SportsCricket,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        onClick = onOpenFindTeams,
                        testTag = "quick_find_teams"
                    )
                }
            }
        }

        // Top Performers Preview
        if (topBatter != null || topBowler != null) {
            item {
                Text(
                    text = "Season Leaders",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    topBatter?.let { batter ->
                        Card(
                            onClick = onOpenStats,
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                StatusPill(text = "TOP BATSMAN", color = MaterialTheme.colorScheme.secondary)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(batter.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${batter.totalRuns} runs",
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("SR ${String.format("%.1f", batter.strikeRate)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    topBowler?.let { bowler ->
                        Card(
                            onClick = onOpenStats,
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                StatusPill(text = "TOP BOWLER", color = Color(0xFF6A1B9A))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(bowler.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${bowler.wickets} wkts",
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color(0xFF6A1B9A),
                                    fontWeight = FontWeight.Bold
                                )
                                Text("Econ ${String.format("%.2f", bowler.bowlingEconomy)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // Upcoming & Invitations
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Fixtures & Challenges",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                FilledTonalButton(onClick = onOpenMatches) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Schedule")
                }
            }
        }

        items(upcomingMatches, key = { it.id }) { match ->
            Card(
                onClick = onOpenMatches,
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${match.homeTeamName} vs ${match.awayTeamName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${CricketFormatters.formatDateTime(match.scheduledAtMillis)} • ${match.venue}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    StatusPill(
                        text = match.status,
                        color = CricketFormatters.statusColor(match.status)
                    )
                }
            }
        }
    }
}

@Composable
fun LiveScoreSpotlightCard(
    match: MatchEntity,
    teams: List<com.example.data.model.TeamEntity>,
    onClick: () -> Unit
) {
    val homeTeam = teams.firstOrNull { it.id == match.homeTeamId }
    val awayTeam = teams.firstOrNull { it.id == match.awayTeamId }

    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_match_card_${match.id}")
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LivePulseBadge()
                Text(
                    text = "${match.oversPerSide} Ov • ${match.venue}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TeamCrestAvatar(team = homeTeam, size = 40.dp)
                    Column {
                        Text(match.homeTeamName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (match.battingTeamId == match.homeTeamId) "Batting" else "Bowling",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = "${match.homeRuns}/${match.homeWickets} (${CricketFormatters.formatOvers(match.homeLegalBalls)})",
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TeamCrestAvatar(team = awayTeam, size = 40.dp)
                    Column {
                        Text(match.awayTeamName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (match.battingTeamId == match.awayTeamId) "Batting" else "Bowling",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = "${match.awayRuns}/${match.awayWickets} (${CricketFormatters.formatOvers(match.awayLegalBalls)})",
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            val battingIsHome = match.battingTeamId == match.homeTeamId
            val batRuns = if (battingIsHome) match.homeRuns else match.awayRuns
            val batBalls = if (battingIsHome) match.homeLegalBalls else match.awayLegalBalls
            val targetInfo = if (match.currentInnings == 2) {
                val firstRuns = if (battingIsHome) match.awayRuns else match.homeRuns
                val needed = (firstRuns + 1 - batRuns).coerceAtLeast(0)
                val ballsLeft = (match.oversPerSide * 6 - batBalls).coerceAtLeast(0)
                "Need $needed runs in $ballsLeft balls"
            } else {
                "CRR ${CricketFormatters.formatRunRate(batRuns, batBalls)}"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = targetInfo,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Button(onClick = onClick) {
                    Icon(Icons.Default.EmojiEvents, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Match Center")
                }
            }
        }
    }
}

@Composable
private fun QuickHubCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        modifier = Modifier
            .width(154.dp)
            .testTag(testTag)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
