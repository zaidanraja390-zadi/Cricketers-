package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.MatchEntity
import com.example.data.model.MatchStatus
import com.example.data.model.TossDecision
import com.example.data.model.UserRole
import com.example.ui.components.CricketFormatters
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LivePulseBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.TeamCrestAvatar
import com.example.ui.theme.MonoFontFamily
import com.example.viewmodel.AppUiState

@Composable
fun MatchesScreen(
    uiState: AppUiState,
    initialTab: Int = 0,
    onOpenLiveMatch: (String) -> Unit,
    onOpenMatchChat: (String) -> Unit,
    onRespondInvite: (String, MatchStatus, String?, Int?, Long?, String) -> Unit,
    onRescheduleOrCancel: (String, Boolean, String, Long, String) -> Unit,
    onRecordTossAndStart: (String, String, TossDecision, () -> Unit) -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var negotiatingMatch by remember { mutableStateOf<MatchEntity?>(null) }
    var reschedulingMatch by remember { mutableStateOf<MatchEntity?>(null) }
    var tossMatch by remember { mutableStateOf<MatchEntity?>(null) }
    var selectedCalendarDayOffset by remember { mutableStateOf<Int?>(null) }

    val tabs = listOf("Calendar", "Invites", "Live", "History")

    val calendarMatches = remember(uiState.matches, selectedCalendarDayOffset) {
        val base = uiState.matches.filter {
            it.status == MatchStatus.ACCEPTED.name || it.status == MatchStatus.LIVE.name
        }.sortedBy { it.scheduledAtMillis }
        if (selectedCalendarDayOffset == null) base
        else {
            val now = System.currentTimeMillis()
            val dayStart = now + selectedCalendarDayOffset!! * 86400_000L - 43200_000L
            val dayEnd = dayStart + 86400_000L
            base.filter { it.scheduledAtMillis in dayStart..dayEnd }
        }
    }

    val inviteMatches = uiState.matches.filter {
        it.status == MatchStatus.PENDING.name ||
            it.status == MatchStatus.NEGOTIATING.name ||
            it.status == MatchStatus.REJECTED.name
    }.sortedByDescending { it.updatedAt }

    val liveMatches = uiState.liveMatches
    val historyMatches = uiState.matches.filter {
        it.status == MatchStatus.COMPLETED.name || it.status == MatchStatus.CANCELLED.name
    }.sortedByDescending { it.scheduledAtMillis }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { idx, title ->
                val countSuffix = when (idx) {
                    1 -> inviteMatches.count { it.status == MatchStatus.PENDING.name || it.status == MatchStatus.NEGOTIATING.name }
                    2 -> liveMatches.size
                    else -> 0
                }
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(if (countSuffix > 0) "$title ($countSuffix)" else title)
                    },
                    modifier = Modifier.testTag("matches_tab_$idx")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    item {
                        Text("Match Calendar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        val now = System.currentTimeMillis()
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedCalendarDayOffset == null,
                                    onClick = { selectedCalendarDayOffset = null },
                                    label = { Text("All Scheduled") }
                                )
                            }
                            items((-1..7).toList()) { offset ->
                                val dayMillis = now + offset * 86400_000L
                                val label = when (offset) {
                                    0 -> "Today"
                                    1 -> "Tomorrow"
                                    else -> CricketFormatters.formatShortDate(dayMillis)
                                }
                                FilterChip(
                                    selected = selectedCalendarDayOffset == offset,
                                    onClick = { selectedCalendarDayOffset = offset },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    if (calendarMatches.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No Scheduled Matches",
                                subtitle = "Accept an invitation or challenge a team in Find Teams."
                            )
                        }
                    } else {
                        items(calendarMatches, key = { it.id }) { match ->
                            MatchCalendarCard(
                                match = match,
                                uiState = uiState,
                                onOpenLiveMatch = { onOpenLiveMatch(match.id) },
                                onOpenMatchChat = { onOpenMatchChat(match.id) },
                                onOpenToss = { tossMatch = match },
                                onOpenReschedule = { reschedulingMatch = match }
                            )
                        }
                    }
                }

                1 -> {
                    if (inviteMatches.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No Match Invitations",
                                subtitle = "Challenge another club from Find Teams to start matchmaking."
                            )
                        }
                    } else {
                        items(inviteMatches, key = { it.id }) { match ->
                            MatchInvitationCard(
                                match = match,
                                uiState = uiState,
                                onAccept = {
                                    onRespondInvite(match.id, MatchStatus.ACCEPTED, null, null, null, "Challenge accepted!")
                                },
                                onReject = {
                                    onRespondInvite(match.id, MatchStatus.REJECTED, null, null, null, "Unavailable for this slot.")
                                },
                                onNegotiate = { negotiatingMatch = match },
                                onOpenChat = { onOpenMatchChat(match.id) }
                            )
                        }
                    }
                }

                2 -> {
                    if (liveMatches.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No Live Matches Running",
                                subtitle = "Conduct a Digital Toss on an accepted match in Calendar to start live scoring."
                            )
                        }
                    } else {
                        items(liveMatches, key = { it.id }) { match ->
                            LiveScoreSpotlightCard(
                                match = match,
                                teams = uiState.teams,
                                onClick = { onOpenLiveMatch(match.id) }
                            )
                        }
                    }
                }

                3 -> {
                    if (historyMatches.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No Completed Matches",
                                subtitle = "Finished matches and full scorecards appear here."
                            )
                        }
                    } else {
                        items(historyMatches, key = { it.id }) { match ->
                            MatchHistoryCard(
                                match = match,
                                uiState = uiState,
                                onViewScorecard = { onOpenLiveMatch(match.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    negotiatingMatch?.let { match ->
        NegotiateMatchDialog(
            match = match,
            onDismiss = { negotiatingMatch = null },
            onSubmit = { venue, overs, timeMillis, note ->
                onRespondInvite(match.id, MatchStatus.NEGOTIATING, venue, overs, timeMillis, note)
                negotiatingMatch = null
            }
        )
    }

    reschedulingMatch?.let { match ->
        RescheduleMatchDialog(
            match = match,
            onDismiss = { reschedulingMatch = null },
            onSave = { cancel, venue, timeMillis, reason ->
                onRescheduleOrCancel(match.id, cancel, venue, timeMillis, reason)
                reschedulingMatch = null
            }
        )
    }

    tossMatch?.let { match ->
        DigitalTossDialog(
            match = match,
            onDismiss = { tossMatch = null },
            onStartMatch = { winnerId, decision ->
                onRecordTossAndStart(match.id, winnerId, decision) {
                    tossMatch = null
                    onOpenLiveMatch(match.id)
                }
            }
        )
    }
}

@Composable
private fun MatchCalendarCard(
    match: MatchEntity,
    uiState: AppUiState,
    onOpenLiveMatch: () -> Unit,
    onOpenMatchChat: () -> Unit,
    onOpenToss: () -> Unit,
    onOpenReschedule: () -> Unit
) {
    val homeTeam = uiState.teams.firstOrNull { it.id == match.homeTeamId }
    val awayTeam = uiState.teams.firstOrNull { it.id == match.awayTeamId }
    val isCaptainInvolved = uiState.currentRole == UserRole.ADMIN ||
        (uiState.currentRole == UserRole.CAPTAIN &&
            (uiState.myTeam?.id == match.homeTeamId || uiState.myTeam?.id == match.awayTeamId))

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (match.status == MatchStatus.LIVE.name) LivePulseBadge()
                else StatusPill(match.status, CricketFormatters.statusColor(match.status))
                Text("${match.oversPerSide} Overs", style = MaterialTheme.typography.labelLarge, fontFamily = MonoFontFamily)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeamCrestAvatar(homeTeam, size = 36.dp)
                    Text(match.homeTeamName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text("VS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(match.awayTeamName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    TeamCrestAvatar(awayTeam, size = 36.dp)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "${CricketFormatters.formatDateTime(match.scheduledAtMillis)} • ${match.venue}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (match.status == MatchStatus.LIVE.name) {
                    Button(onClick = onOpenLiveMatch, modifier = Modifier.weight(1f)) {
                        Text("Live Scoreboard")
                    }
                } else if (isCaptainInvolved) {
                    Button(
                        onClick = onOpenToss,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("start_toss_${match.id}")
                    ) {
                        Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Digital Toss")
                    }
                }

                OutlinedButton(onClick = onOpenMatchChat, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Match Chat")
                }

                if (isCaptainInvolved && match.status == MatchStatus.ACCEPTED.name) {
                    FilledTonalButton(onClick = onOpenReschedule) {
                        Icon(Icons.Default.EditCalendar, contentDescription = "Reschedule", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchInvitationCard(
    match: MatchEntity,
    uiState: AppUiState,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onNegotiate: () -> Unit,
    onOpenChat: () -> Unit
) {
    val myTeamId = uiState.myTeam?.id
    val canAct = uiState.currentRole == UserRole.ADMIN ||
        (uiState.currentRole == UserRole.CAPTAIN && (myTeamId == match.homeTeamId || myTeamId == match.awayTeamId))

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(match.status, CricketFormatters.statusColor(match.status))
                Text("${match.oversPerSide} Overs", fontFamily = MonoFontFamily, style = MaterialTheme.typography.labelMedium)
            }
            Text("${match.homeTeamName} vs ${match.awayTeamName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("${CricketFormatters.formatDateTime(match.scheduledAtMillis)} • ${match.venue}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (match.proposalNote.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${match.lastCounterByTeamName.ifBlank { "Note" }}: ${match.proposalNote}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canAct && match.status != MatchStatus.REJECTED.name) {
                    Button(onClick = onAccept, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Accept")
                    }
                    FilledTonalButton(onClick = onNegotiate, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Handshake, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Negotiate")
                    }
                    OutlinedButton(onClick = onReject) {
                        Icon(Icons.Default.Close, contentDescription = "Decline", modifier = Modifier.size(16.dp))
                    }
                }
                OutlinedButton(onClick = onOpenChat) {
                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "Match Chat", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun MatchHistoryCard(
    match: MatchEntity,
    uiState: AppUiState,
    onViewScorecard: () -> Unit
) {
    val homeTeam = uiState.teams.firstOrNull { it.id == match.homeTeamId }
    val awayTeam = uiState.teams.firstOrNull { it.id == match.awayTeamId }

    Card(
        onClick = onViewScorecard,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(match.status, CricketFormatters.statusColor(match.status))
                Text(CricketFormatters.formatShortDate(match.scheduledAtMillis), style = MaterialTheme.typography.bodySmall)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeamCrestAvatar(homeTeam, 32.dp)
                    Text(match.homeTeamName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    "${match.homeRuns}/${match.homeWickets} (${CricketFormatters.formatOvers(match.homeLegalBalls)})",
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeamCrestAvatar(awayTeam, 32.dp)
                    Text(match.awayTeamName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                Text(
                    "${match.awayRuns}/${match.awayWickets} (${CricketFormatters.formatOvers(match.awayLegalBalls)})",
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
            match.resultSummary?.let {
                Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NegotiateMatchDialog(
    match: MatchEntity,
    onDismiss: () -> Unit,
    onSubmit: (String, Int, Long, String) -> Unit
) {
    var venue by remember { mutableStateOf(match.venue) }
    var overs by remember { mutableStateOf(match.oversPerSide.toString()) }
    var dayShift by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Negotiate Match Terms") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = venue, onValueChange = { venue = it }, label = { Text("Proposed Venue") }, singleLine = true)
                OutlinedTextField(
                    value = overs,
                    onValueChange = { overs = it.filter { ch -> ch.isDigit() }.take(2) },
                    label = { Text("Overs Per Side") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Text("Adjust Date", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Keep Date", 1 to "+1 Day", 2 to "+2 Days", -1 to "-1 Day").forEach { (d, lbl) ->
                        FilterChip(selected = dayShift == d, onClick = { dayShift = d }, label = { Text(lbl) })
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Counter-Proposal Note") }, maxLines = 3)
            }
        },
        confirmButton = {
            Button(onClick = {
                onSubmit(venue, overs.toIntOrNull() ?: match.oversPerSide, match.scheduledAtMillis + dayShift * 86400_000L, note)
            }) {
                Text("Send Counter-Proposal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RescheduleMatchDialog(
    match: MatchEntity,
    onDismiss: () -> Unit,
    onSave: (Boolean, String, Long, String) -> Unit
) {
    var venue by remember { mutableStateOf(match.venue) }
    var dayShift by remember { mutableIntStateOf(1) }
    var reason by remember { mutableStateOf("Adjusted for ground availability.") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reschedule or Cancel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = venue, onValueChange = { venue = it }, label = { Text("Venue") }, singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Same Day", 1 to "+1 Day", 3 to "+3 Days", 7 to "+1 Week").forEach { (d, lbl) ->
                        FilterChip(selected = dayShift == d, onClick = { dayShift = d }, label = { Text(lbl) })
                    }
                }
                OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason / Note") }, maxLines = 2)
            }
        },
        confirmButton = {
            Button(onClick = { onSave(false, venue, match.scheduledAtMillis + dayShift * 86400_000L, reason) }) {
                Text("Reschedule")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = { onSave(true, venue, match.scheduledAtMillis, reason) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Cancel Match")
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}
