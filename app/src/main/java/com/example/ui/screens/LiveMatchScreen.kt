package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.BallEventEntity
import com.example.data.model.ExtraType
import com.example.data.model.MatchEntity
import com.example.data.model.MatchStatus
import com.example.data.model.PlayerEntity
import com.example.data.model.PlayerMatchStatEntity
import com.example.data.model.TossDecision
import com.example.data.model.WicketType
import com.example.ui.components.CricketFormatters
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LivePulseBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.TeamCrestAvatar
import com.example.ui.theme.CricketCrimson
import com.example.ui.theme.FloodlightGold
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.PitchEmerald
import com.example.viewmodel.AppUiState
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import kotlin.random.Random

@Composable
fun LiveMatchScreen(
    matchId: String,
    uiState: AppUiState,
    viewModel: MainViewModel,
    onOpenMatchChat: (String) -> Unit
) {
    val match by viewModel.observeMatch(matchId).collectAsStateWithLifecycle(initialValue = uiState.matches.firstOrNull { it.id == matchId })
    val ballEvents by viewModel.observeBallEvents(matchId).collectAsStateWithLifecycle(initialValue = emptyList())
    val matchStats by viewModel.observeMatchStats(matchId).collectAsStateWithLifecycle(initialValue = emptyList())

    val currentMatch = match
    if (currentMatch == null) {
        Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            EmptyStateCard(title = "Match Not Found", subtitle = "Select another match from the schedule.")
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showTossDialog by remember { mutableStateOf(currentMatch.status == MatchStatus.ACCEPTED.name) }
    var showWicketDialog by remember { mutableStateOf(false) }
    var showPlayerSelector by remember { mutableStateOf(false) }

    val canScore = uiState.canScoreMatch(currentMatch) && currentMatch.status == MatchStatus.LIVE.name
    val battingTeamId = currentMatch.battingTeamId ?: currentMatch.homeTeamId
    val bowlingTeamId = currentMatch.bowlingTeamId ?: currentMatch.awayTeamId
    val battingPlayers = uiState.players.filter { it.teamId == battingTeamId }
    val bowlingPlayers = uiState.players.filter { it.teamId == bowlingTeamId }

    val striker = battingPlayers.firstOrNull { it.id == currentMatch.strikerPlayerId }
    val nonStriker = battingPlayers.firstOrNull { it.id == currentMatch.nonStrikerPlayerId }
    val bowler = bowlingPlayers.firstOrNull { it.id == currentMatch.currentBowlerPlayerId }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Broadcast Scoreboard Banner
        item {
            ScoreboardHeroCard(
                match = currentMatch,
                uiState = uiState,
                onOpenChat = { onOpenMatchChat(currentMatch.id) },
                onOpenToss = { showTossDialog = true }
            )
        }

        // Current Crease & Recent Balls when LIVE
        if (currentMatch.status == MatchStatus.LIVE.name) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("On The Crease", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (canScore) {
                                TextButton(onClick = { showPlayerSelector = true }) {
                                    Text("Change Batsmen / Bowler")
                                }
                            }
                        }

                        val strikerStat = matchStats.firstOrNull { it.playerId == striker?.id }
                        val nonStrikerStat = matchStats.firstOrNull { it.playerId == nonStriker?.id }
                        val bowlerStat = matchStats.firstOrNull { it.playerId == bowler?.id }

                        CreasePlayerRow(
                            label = "${striker?.name ?: "Select Striker"} *",
                            statText = "${strikerStat?.runs ?: 0} (${strikerStat?.ballsFaced ?: 0}) • 4s:${strikerStat?.fours ?: 0} 6s:${strikerStat?.sixes ?: 0}",
                            isHighlighted = true
                        )
                        CreasePlayerRow(
                            label = nonStriker?.name ?: "Select Non-Striker",
                            statText = "${nonStrikerStat?.runs ?: 0} (${nonStrikerStat?.ballsFaced ?: 0}) • 4s:${nonStrikerStat?.fours ?: 0} 6s:${nonStrikerStat?.sixes ?: 0}",
                            isHighlighted = false
                        )
                        HorizontalDivider()
                        CreasePlayerRow(
                            label = "Bowler: ${bowler?.name ?: "Select Bowler"}",
                            statText = "${CricketFormatters.formatOvers(bowlerStat?.oversBalls ?: 0)} ov • ${bowlerStat?.runsConceded ?: 0} runs • ${bowlerStat?.wickets ?: 0} wkts",
                            isHighlighted = false
                        )

                        if (ballEvents.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Recent Balls", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(ballEvents.take(12), key = { it.id }) { ball ->
                                    BallChip(ball)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Authorized Scorer Console
        if (canScore) {
            item {
                ScorerConsoleCard(
                    match = currentMatch,
                    onRecordBall = { runs, extra ->
                        viewModel.recordBall(currentMatch.id, runs, extra, WicketType.NONE)
                    },
                    onOpenWicket = { showWicketDialog = true },
                    onUndo = { viewModel.undoLastBall(currentMatch.id) },
                    onSwitchInnings = { viewModel.switchInnings(currentMatch.id) },
                    onFinishMatch = { viewModel.finishMatch(currentMatch.id) }
                )
            }
        }

        // Scorecard & Commentary Tabs
        item {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Scorecard") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Commentary (${ballEvents.size})") })
            }
        }

        if (selectedTab == 0) {
            val homeStats = matchStats.filter { it.teamId == currentMatch.homeTeamId }
            val awayStats = matchStats.filter { it.teamId == currentMatch.awayTeamId }

            item {
                TeamScorecardSection(
                    title = "${currentMatch.homeTeamName} Batting & ${currentMatch.awayTeamName} Bowling",
                    battingStats = homeStats.filter { it.ballsFaced > 0 || it.runs > 0 || it.isOut },
                    bowlingStats = awayStats.filter { it.oversBalls > 0 || it.wickets > 0 || it.runsConceded > 0 }
                )
            }
            item {
                TeamScorecardSection(
                    title = "${currentMatch.awayTeamName} Batting & ${currentMatch.homeTeamName} Bowling",
                    battingStats = awayStats.filter { it.ballsFaced > 0 || it.runs > 0 || it.isOut },
                    bowlingStats = homeStats.filter { it.oversBalls > 0 || it.wickets > 0 || it.runsConceded > 0 }
                )
            }
        } else {
            if (ballEvents.isEmpty()) {
                item {
                    EmptyStateCard(title = "No Deliveries Yet", subtitle = "Ball-by-ball commentary appears as soon as scoring starts.")
                }
            } else {
                items(ballEvents, key = { it.id }) { event ->
                    Card(shape = MaterialTheme.shapes.medium) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            BallChip(event)
                            Text(event.commentary, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }

    if (showTossDialog) {
        DigitalTossDialog(
            match = currentMatch,
            onDismiss = { showTossDialog = false },
            onStartMatch = { winnerId, decision ->
                viewModel.recordTossAndStart(currentMatch.id, winnerId, decision) {
                    showTossDialog = false
                }
            }
        )
    }

    if (showWicketDialog) {
        WicketSelectionDialog(
            strikerName = striker?.name ?: "Striker",
            nonStrikerName = nonStriker?.name ?: "Non-Striker",
            onDismiss = { showWicketDialog = false },
            onConfirm = { wktType, isStriker ->
                viewModel.recordBall(currentMatch.id, 0, ExtraType.NONE, wktType, isStriker)
                showWicketDialog = false
            }
        )
    }

    if (showPlayerSelector) {
        ActivePlayersDialog(
            batters = battingPlayers,
            bowlers = bowlingPlayers,
            currentStrikerId = currentMatch.strikerPlayerId,
            currentNonStrikerId = currentMatch.nonStrikerPlayerId,
            currentBowlerId = currentMatch.currentBowlerPlayerId,
            onDismiss = { showPlayerSelector = false },
            onSave = { sId, nsId, bId ->
                viewModel.updateActivePlayers(currentMatch.id, sId, nsId, bId)
                showPlayerSelector = false
            }
        )
    }
}

@Composable
private fun ScoreboardHeroCard(
    match: MatchEntity,
    uiState: AppUiState,
    onOpenChat: () -> Unit,
    onOpenToss: () -> Unit
) {
    val homeTeam = uiState.teams.firstOrNull { it.id == match.homeTeamId }
    val awayTeam = uiState.teams.firstOrNull { it.id == match.awayTeamId }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(
                Brush.linearGradient(listOf(Color(0xFF0A2E1D), Color(0xFF134E32)))
            )
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (match.status == MatchStatus.LIVE.name) LivePulseBadge()
                else StatusPill(match.status, Color(0xFFFFC107))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (match.status == MatchStatus.ACCEPTED.name) {
                        FilledTonalButton(onClick = onOpenToss) {
                            Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Digital Toss")
                        }
                    }
                    FilledTonalButton(onClick = onOpenChat) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Chat")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TeamCrestAvatar(homeTeam, 42.dp)
                    Column {
                        Text(match.homeTeamName, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (match.battingTeamId == match.homeTeamId) "Batting • Innings ${match.currentInnings}" else "Fielding",
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                Text(
                    text = "${match.homeRuns}/${match.homeWickets} (${CricketFormatters.formatOvers(match.homeLegalBalls)})",
                    color = Color.White,
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TeamCrestAvatar(awayTeam, 42.dp)
                    Column {
                        Text(match.awayTeamName, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (match.battingTeamId == match.awayTeamId) "Batting • Innings ${match.currentInnings}" else "Fielding",
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                Text(
                    text = "${match.awayRuns}/${match.awayWickets} (${CricketFormatters.formatOvers(match.awayLegalBalls)})",
                    color = Color.White,
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            match.tossWinnerName?.let { winner ->
                Text(
                    text = "Toss: $winner won and elected to ${match.tossDecision ?: "BAT"}",
                    color = Color(0xFFFFE082),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            match.resultSummary?.let { summary ->
                Surface(color = Color(0xFFFFC107), shape = MaterialTheme.shapes.small) {
                    Text(
                        text = summary,
                        color = Color(0xFF1F1600),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CreasePlayerRow(label: String, statText: String, isHighlighted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Medium,
            color = if (isHighlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = statText,
            fontFamily = MonoFontFamily,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun BallChip(ball: BallEventEntity) {
    val label = when {
        ball.isWicket -> "W"
        ball.extraType == ExtraType.WIDE.name -> "WD"
        ball.extraType == ExtraType.NO_BALL.name -> "NB"
        ball.extraType == ExtraType.BYE.name -> "${ball.runsScored}B"
        ball.extraType == ExtraType.LEG_BYE.name -> "${ball.runsScored}LB"
        else -> "${ball.runsScored}"
    }
    val bg = when {
        ball.isWicket -> CricketCrimson
        ball.isSix -> FloodlightGold
        ball.isFour -> PitchEmerald
        ball.extraType != ExtraType.NONE.name -> Color(0xFF0284C7)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = if (ball.isWicket || ball.isFour || ball.extraType != ExtraType.NONE.name) Color.White
    else if (ball.isSix) Color(0xFF1F1600) else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = fg, fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScorerConsoleCard(
    match: MatchEntity,
    onRecordBall: (Int, ExtraType) -> Unit,
    onOpenWicket: () -> Unit,
    onUndo: () -> Unit,
    onSwitchInnings: () -> Unit,
    onFinishMatch: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Scorer Console", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TextButton(onClick = onUndo, modifier = Modifier.testTag("undo_ball_button")) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Undo Ball")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0, 1, 2, 3, 4, 6).forEach { runs ->
                    Button(
                        onClick = { onRecordBall(runs, ExtraType.NONE) },
                        colors = when (runs) {
                            4 -> ButtonDefaults.buttonColors(containerColor = PitchEmerald)
                            6 -> ButtonDefaults.buttonColors(containerColor = FloodlightGold, contentColor = Color(0xFF1F1600))
                            else -> ButtonDefaults.filledTonalButtonColors()
                        },
                        modifier = Modifier.testTag("score_run_$runs")
                    ) {
                        Text("$runs", fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold)
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(onClick = { onRecordBall(0, ExtraType.WIDE) }) { Text("Wide +1") }
                FilledTonalButton(onClick = { onRecordBall(0, ExtraType.NO_BALL) }) { Text("No-Ball +1") }
                FilledTonalButton(onClick = { onRecordBall(1, ExtraType.BYE) }) { Text("Bye +1") }
                FilledTonalButton(onClick = { onRecordBall(1, ExtraType.LEG_BYE) }) { Text("Leg-Bye +1") }
                Button(
                    onClick = onOpenWicket,
                    colors = ButtonDefaults.buttonColors(containerColor = CricketCrimson),
                    modifier = Modifier.testTag("score_wicket_button")
                ) {
                    Text("WICKET", fontWeight = FontWeight.Bold)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (match.currentInnings == 1) {
                    OutlinedButton(onClick = onSwitchInnings, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("2nd Innings")
                    }
                }
                OutlinedButton(onClick = onFinishMatch, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("End Match")
                }
            }
        }
    }
}

@Composable
private fun TeamScorecardSection(
    title: String,
    battingStats: List<PlayerMatchStatEntity>,
    bowlingStats: List<PlayerMatchStatEntity>
) {
    Card(shape = MaterialTheme.shapes.large) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (battingStats.isEmpty() && bowlingStats.isEmpty()) {
                Text("Innings data not recorded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                if (battingStats.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Batter", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.8f))
                        Text("R (B)", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                        Text("4s/6s", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.8f))
                        Text("SR", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.8f))
                    }
                    HorizontalDivider()
                    battingStats.forEach { st ->
                        val sr = if (st.ballsFaced == 0) 0.0 else (st.runs * 100.0) / st.ballsFaced
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1.8f)) {
                                Text(st.playerName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Text(st.dismissalText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${st.runs} (${st.ballsFaced})", fontFamily = MonoFontFamily, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text("${st.fours}/${st.sixes}", fontFamily = MonoFontFamily, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.8f))
                            Text(String.format("%.1f", sr), fontFamily = MonoFontFamily, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.8f))
                        }
                    }
                }
                if (bowlingStats.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Bowler", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.8f))
                        Text("O", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.7f))
                        Text("R", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.7f))
                        Text("W", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.6f))
                        Text("ECON", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.8f))
                    }
                    HorizontalDivider()
                    bowlingStats.forEach { st ->
                        val econ = if (st.oversBalls == 0) 0.0 else (st.runsConceded * 6.0) / st.oversBalls
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(st.playerName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1.8f))
                            Text(CricketFormatters.formatOvers(st.oversBalls), fontFamily = MonoFontFamily, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.7f))
                            Text("${st.runsConceded}", fontFamily = MonoFontFamily, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.7f))
                            Text("${st.wickets}", fontFamily = MonoFontFamily, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.6f))
                            Text(String.format("%.2f", econ), fontFamily = MonoFontFamily, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.8f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DigitalTossDialog(
    match: MatchEntity,
    onDismiss: () -> Unit,
    onStartMatch: (String, TossDecision) -> Unit
) {
    val scope = rememberCoroutineScope()
    val rotation = remember { Animatable(0f) }
    var calledSide by remember { mutableStateOf("Heads") }
    var flipped by remember { mutableStateOf(false) }
    var coinOutcome by remember { mutableStateOf("Heads") }
    var winnerTeamId by remember { mutableStateOf(match.homeTeamId) }
    var decision by remember { mutableStateOf(TossDecision.BAT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Digital Coin Toss") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "${match.homeTeamName} vs ${match.awayTeamName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Image(
                    painter = painterResource(id = R.drawable.img_toss_coin),
                    contentDescription = "Cricket toss coin",
                    modifier = Modifier
                        .size(110.dp)
                        .clip(CircleShape)
                        .graphicsLayer {
                            rotationY = rotation.value
                            cameraDistance = 12f * density
                        },
                    contentScale = ContentScale.Crop
                )

                if (!flipped) {
                    Text("${match.homeTeamName} calls:", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("Heads", "Tails").forEach { side ->
                            FilterChip(
                                selected = calledSide == side,
                                onClick = { calledSide = side },
                                label = { Text(side) }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                rotation.snapTo(0f)
                                rotation.animateTo(1440f, animationSpec = tween(900, easing = FastOutSlowInEasing))
                                coinOutcome = if (Random.nextBoolean()) "Heads" else "Tails"
                                winnerTeamId = if (coinOutcome == calledSide) match.homeTeamId else match.awayTeamId
                                flipped = true
                            }
                        },
                        modifier = Modifier.testTag("flip_coin_button")
                    ) {
                        Text("Flip Toss Coin")
                    }
                } else {
                    val winnerName = if (winnerTeamId == match.homeTeamId) match.homeTeamName else match.awayTeamName
                    StatusPill(text = "$coinOutcome! $winnerName won the toss", color = PitchEmerald)
                    Text("$winnerName elects to:", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TossDecision.entries.forEach { d ->
                            FilterChip(
                                selected = decision == d,
                                onClick = { decision = d },
                                label = { Text(d.label) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (flipped) {
                Button(onClick = { onStartMatch(winnerTeamId, decision) }) {
                    Text("Save Toss & Start Match")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WicketSelectionDialog(
    strikerName: String,
    nonStrikerName: String,
    onDismiss: () -> Unit,
    onConfirm: (WicketType, Boolean) -> Unit
) {
    var selectedType by remember { mutableStateOf(WicketType.BOWLED) }
    var dismissedStriker by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Wicket") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Dismissal Type", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WicketType.entries.filter { it != WicketType.NONE }.forEach { wt ->
                        FilterChip(selected = selectedType == wt, onClick = { selectedType = wt }, label = { Text(wt.label) })
                    }
                }
                Text("Batter Out", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = dismissedStriker, onClick = { dismissedStriker = true }, label = { Text(strikerName) })
                    FilterChip(selected = !dismissedStriker, onClick = { dismissedStriker = false }, label = { Text(nonStrikerName) })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedType, dismissedStriker) },
                colors = ButtonDefaults.buttonColors(containerColor = CricketCrimson)
            ) {
                Text("Confirm Wicket")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActivePlayersDialog(
    batters: List<PlayerEntity>,
    bowlers: List<PlayerEntity>,
    currentStrikerId: String?,
    currentNonStrikerId: String?,
    currentBowlerId: String?,
    onDismiss: () -> Unit,
    onSave: (String?, String?, String?) -> Unit
) {
    var strikerId by remember { mutableStateOf(currentStrikerId ?: batters.getOrNull(0)?.id) }
    var nonStrikerId by remember { mutableStateOf(currentNonStrikerId ?: batters.getOrNull(1)?.id) }
    var bowlerId by remember { mutableStateOf(currentBowlerId ?: bowlers.getOrNull(0)?.id) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Active Players") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PlayerPickerDropdown("Striker", batters, strikerId) { strikerId = it }
                PlayerPickerDropdown("Non-Striker", batters, nonStrikerId) { nonStrikerId = it }
                PlayerPickerDropdown("Current Bowler", bowlers, bowlerId) { bowlerId = it }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(strikerId, nonStrikerId, bowlerId) }) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerPickerDropdown(
    label: String,
    options: List<PlayerEntity>,
    selectedId: String?,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = options.firstOrNull { it.id == selectedId }?.name ?: "Choose..."

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        OutlinedTextField(
            value = selectedName,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { p ->
                DropdownMenuItem(
                    text = { Text("#${p.jerseyNumber} ${p.name}") },
                    onClick = {
                        onSelect(p.id)
                        expanded = false
                    }
                )
            }
        }
    }
}
