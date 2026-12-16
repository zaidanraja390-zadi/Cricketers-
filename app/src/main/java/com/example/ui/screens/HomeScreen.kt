package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.ButtonDefaults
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
import com.example.ui.theme.BowlerViolet
import com.example.ui.theme.CoachIndigo
import com.example.ui.theme.CricketCrimson
import com.example.ui.theme.FloodlightGold
import com.example.ui.theme.FloodlightGoldBright
import com.example.ui.theme.MatchOrange
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PitchEmerald
import com.example.ui.theme.TurfTeal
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
        // Vibrant Hero Banner Card with Instant Role & Cloud Status
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(196.dp)
                    .clip(MaterialTheme.shapes.extraLarge)
                    .border(
                        width = 1.5.dp,
                        brush = Brush.horizontalGradient(
                            listOf(Color(0xFF34D399), FloodlightGoldBright, Color(0xFF38BDF8))
                        ),
                        shape = MaterialTheme.shapes.extraLarge
                    )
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
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFF064E3B).copy(alpha = 0.94f),
                                    Color(0xFF075985).copy(alpha = 0.82f),
                                    Color(0xFF1E1B4B).copy(alpha = 0.72f)
                                )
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
                        val roleBadgeColor = when (uiState.currentRole) {
                            UserRole.CAPTAIN -> FloodlightGoldBright
                            UserRole.ADMIN -> CricketCrimson
                            UserRole.PLAYER -> Color(0xFF38BDF8)
                        }
                        Surface(
                            color = roleBadgeColor.copy(alpha = 0.24f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, roleBadgeColor.copy(alpha = 0.7f))
                        ) {
                            Text(
                                text = uiState.currentRole.label.uppercase(),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }

                        if (uiState.unreadNotificationCount > 0) {
                            Surface(
                                color = FloodlightGoldBright.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, FloodlightGoldBright.copy(alpha = 0.6f)),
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
                                        tint = FloodlightGoldBright,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "${uiState.unreadNotificationCount} new",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val handle = user?.username?.removePrefix("@").orEmpty()
                        val displayName = user?.name?.trim().orEmpty().ifBlank {
                            if (handle.isNotBlank()) "@$handle" else "Cricketer"
                        }
                        Text(
                            text = "Welcome, $displayName",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = myTeam?.let { "${it.name} • ${it.wins}W - ${it.losses}L - ${it.draws}D" }
                                ?: if (uiState.currentRole == UserRole.CAPTAIN) {
                                    "Create your team in My Squad & invite players"
                                } else {
                                    "Free Agent • Tap Players or Find Teams to join a squad"
                                },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HeroStatChip("${uiState.registeredPlayerUsers.size} Players", Color(0xFF38BDF8), onOpenPlayers)
                            HeroStatChip("${uiState.teams.size} Teams", Color(0xFF34D399), onOpenFindTeams)
                            HeroStatChip("${liveMatches.size} Live", FloodlightGoldBright, onOpenLiveScores)
                        }
                    }
                }
            }
        }

        if (uiState.myPendingJoinRequests.isNotEmpty()) {
            item {
                Card(
                    onClick = onOpenPlayers,
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    border = BorderStroke(1.5.dp, FloodlightGold.copy(alpha = 0.55f)),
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
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Tap to accept or decline your team invitation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "View requests",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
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
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = CricketCrimson.copy(alpha = 0.14f),
                        contentColor = CricketCrimson
                    ),
                    modifier = Modifier.testTag("home_live_scores_button")
                ) {
                    Text("All Live (${liveMatches.size})", fontWeight = FontWeight.Bold)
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
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, TurfTeal.copy(alpha = 0.28f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(TurfTeal.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.SportsCricket,
                                contentDescription = null,
                                tint = TurfTeal
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("No live matches right now", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Start a Digital Toss on an accepted fixture to go live.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = TurfTeal)
                    }
                }
            }
        }

        // Colorful Quick Action Tiles
        item {
            Text(
                text = "Explore & Manage",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (uiState.currentRole == UserRole.CAPTAIN || uiState.currentRole == UserRole.ADMIN) {
                    item {
                        QuickHubCard(
                            title = "Captain Hub",
                            subtitle = "Squad & Scorers",
                            icon = Icons.Default.Dashboard,
                            gradientColors = listOf(Color(0xFF047857), Color(0xFF10B981)),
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
                            gradientColors = listOf(Color(0xFFBE123C), Color(0xFFF43F5E)),
                            onClick = onOpenAdminPanel,
                            testTag = "quick_admin_panel"
                        )
                    }
                }
                item {
                    QuickHubCard(
                        title = "Players",
                        subtitle = "${uiState.registeredPlayerUsers.size} registered",
                        icon = Icons.Default.PersonSearch,
                        gradientColors = listOf(Color(0xFF0369A1), Color(0xFF0EA5E9)),
                        onClick = onOpenPlayers,
                        testTag = "quick_players"
                    )
                }
                item {
                    QuickHubCard(
                        title = "My Squad",
                        subtitle = "${uiState.myTeamPlayers.size} players",
                        icon = Icons.Default.Groups,
                        gradientColors = listOf(Color(0xFF0F766E), Color(0xFF14B8A6)),
                        onClick = onOpenMyTeam,
                        testTag = "quick_my_team"
                    )
                }
                item {
                    QuickHubCard(
                        title = "Leaderboards",
                        subtitle = "Top Bats & Bowlers",
                        icon = Icons.Default.Leaderboard,
                        gradientColors = listOf(Color(0xFFD97706), Color(0xFFF59E0B)),
                        onClick = onOpenStats,
                        testTag = "quick_leaderboards"
                    )
                }
                item {
                    QuickHubCard(
                        title = "AI Coach",
                        subtitle = "Tactics & Strategy",
                        icon = Icons.Default.AutoAwesome,
                        gradientColors = listOf(CoachIndigo, BowlerViolet),
                        onClick = onOpenAiCoach,
                        testTag = "quick_ai_coach"
                    )
                }
                item {
                    QuickHubCard(
                        title = "Find Teams",
                        subtitle = "${uiState.teams.size} registered",
                        icon = Icons.Default.SportsCricket,
                        gradientColors = listOf(MatchOrange, FloodlightGold),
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
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.5.dp, FloodlightGold.copy(alpha = 0.45f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                StatusPill(text = "TOP BATSMAN", color = FloodlightGold)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(batter.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${batter.totalRuns} runs",
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = PitchEmerald,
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
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.5.dp, BowlerViolet.copy(alpha = 0.45f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                StatusPill(text = "TOP BOWLER", color = BowlerViolet)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(bowler.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${bowler.wickets} wkts",
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = BowlerViolet,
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
                FilledTonalButton(
                    onClick = onOpenMatches,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Schedule", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        items(upcomingMatches, key = { it.id }) { match ->
            val accent = CricketFormatters.statusColor(match.status)
            Card(
                onClick = onOpenMatches,
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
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
                        color = accent
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroStatChip(
    label: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = accentColor.copy(alpha = 0.22f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.65f))
    ) {
        Text(
            text = label,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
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
        border = BorderStroke(1.5.dp, CricketCrimson.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_match_card_${match.id}")
    ) {
        Column {
            // Broadcast scoreboard header strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF064E3B), Color(0xFF075985))
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LivePulseBadge()
                    Text(
                        text = "${match.oversPerSide} Ov • ${match.venue}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                color = if (match.battingTeamId == match.homeTeamId) PitchEmerald else TurfTeal,
                                fontWeight = FontWeight.SemiBold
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
                                color = if (match.battingTeamId == match.awayTeamId) PitchEmerald else TurfTeal,
                                fontWeight = FontWeight.SemiBold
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
                    StatusPill(text = targetInfo, color = PitchEmerald)
                    Button(
                        onClick = onClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FloodlightGold,
                            contentColor = Color(0xFF231500)
                        )
                    ) {
                        Icon(Icons.Default.EmojiEvents, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Match Center", fontWeight = FontWeight.Bold)
                    }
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
    gradientColors: List<Color>,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = Color.Transparent,
        shadowElevation = 3.dp,
        modifier = Modifier
            .width(158.dp)
            .clip(MaterialTheme.shapes.large)
            .background(Brush.linearGradient(gradientColors))
            .testTag(testTag)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
