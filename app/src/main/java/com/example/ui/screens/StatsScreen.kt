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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.CricketFormatters
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.PlayerPerformanceChart
import com.example.ui.components.PlayerRolePill
import com.example.ui.components.StatusPill
import com.example.ui.theme.FloodlightGold
import com.example.ui.theme.MonoFontFamily
import com.example.viewmodel.AppUiState

@Composable
fun StatsScreen(uiState: AppUiState) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val topBatsmen = remember(uiState.players) { uiState.players.sortedByDescending { it.totalRuns } }
    val topBowlers = remember(uiState.players) { uiState.players.sortedByDescending { it.wickets } }
    var selectedPlayerId by remember(uiState.players) {
        mutableStateOf(uiState.players.maxByOrNull { it.totalRuns }?.id)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Top Batsmen") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Top Bowlers") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Performance") })
        }

        when (selectedTab) {
            0 -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(topBatsmen, key = { _, p -> p.id }) { idx, player ->
                        val teamName = uiState.teams.firstOrNull { it.id == player.teamId }?.name ?: ""
                        Card(shape = MaterialTheme.shapes.large) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "#${idx + 1}",
                                        fontFamily = MonoFontFamily,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (idx == 0) FloodlightGold else MaterialTheme.colorScheme.primary
                                    )
                                    PlayerAvatar(player = player, size = 42.dp)
                                    Column {
                                        Text(player.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(teamName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${player.totalRuns} runs", fontFamily = MonoFontFamily, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = "Avg ${String.format("%.1f", player.battingAverage)} • SR ${String.format("%.1f", player.strikeRate)}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(topBowlers, key = { _, p -> p.id }) { idx, player ->
                        val teamName = uiState.teams.firstOrNull { it.id == player.teamId }?.name ?: ""
                        Card(shape = MaterialTheme.shapes.large) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "#${idx + 1}",
                                        fontFamily = MonoFontFamily,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (idx == 0) Color(0xFF6A1B9A) else MaterialTheme.colorScheme.primary
                                    )
                                    PlayerAvatar(player = player, size = 42.dp)
                                    Column {
                                        Text(player.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(teamName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${player.wickets} wkts", fontFamily = MonoFontFamily, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF6A1B9A))
                                    Text(
                                        text = "Econ ${String.format("%.2f", player.bowlingEconomy)} • ${player.formattedOversBowled} ov",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                val player = uiState.players.firstOrNull { it.id == selectedPlayerId } ?: uiState.players.firstOrNull()
                val playerStats = player?.let { p ->
                    uiState.matchStats.filter { it.playerId == p.id }.sortedByDescending { it.matchDateMillis }
                } ?: emptyList()

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text("Select Player", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(uiState.players, key = { it.id }) { p ->
                                FilterChip(
                                    selected = p.id == player?.id,
                                    onClick = { selectedPlayerId = p.id },
                                    label = { Text(p.name) }
                                )
                            }
                        }
                    }

                    if (player != null) {
                        item {
                            Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        PlayerAvatar(player = player, size = 50.dp)
                                        Column {
                                            Text(player.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            PlayerRolePill(player.role)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        StatMiniBox("Runs", "${player.totalRuns}", Modifier.weight(1f))
                                        StatMiniBox("Avg", String.format("%.1f", player.battingAverage), Modifier.weight(1f))
                                        StatMiniBox("SR", String.format("%.1f", player.strikeRate), Modifier.weight(1f))
                                        StatMiniBox("Wkts", "${player.wickets}", Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        item {
                            PlayerPerformanceChart(stats = playerStats)
                        }

                        item {
                            Text("Match History Log", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }

                        items(playerStats, key = { it.id }) { st ->
                            Card(shape = MaterialTheme.shapes.medium) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("vs ${st.opponentName.ifBlank { "Opponent" }}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(CricketFormatters.formatShortDate(st.matchDateMillis), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        StatusPill("${st.runs} (${st.ballsFaced})", MaterialTheme.colorScheme.primary)
                                        if (st.oversBalls > 0 || st.wickets > 0) {
                                            StatusPill("${st.wickets}/${st.runsConceded}", Color(0xFF6A1B9A))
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
}
