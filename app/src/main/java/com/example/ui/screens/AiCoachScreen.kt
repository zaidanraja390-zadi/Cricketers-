package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.StatusPill
import com.example.viewmodel.AiCoachUiState
import com.example.viewmodel.AiCoachViewModel
import com.example.viewmodel.AppUiState
import com.example.viewmodel.TacticalBrief
import com.example.viewmodel.TacticalBriefUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiCoachScreen(
    appUiState: AppUiState,
    coachViewModel: AiCoachViewModel
) {
    val messages by coachViewModel.messages.collectAsStateWithLifecycle()
    val uiState by coachViewModel.uiState.collectAsStateWithLifecycle()
    val briefState by coachViewModel.briefState.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val isBusy = uiState is AiCoachUiState.Loading || uiState is AiCoachUiState.Streaming

    val quickPrompts = remember(appUiState.myTeam, appUiState.liveMatches.size) {
        buildList {
            if (appUiState.liveMatches.isNotEmpty()) {
                add("Analyze the live match situation and suggest next over tactics")
            }
            if (appUiState.myTeam != null) {
                add("Review my squad balance and suggest an ideal batting order")
            } else {
                add("How can I build a balanced T20 squad and attract players?")
            }
            add("Give me a powerplay bowling & field placement plan")
            add("Share a 30-minute net practice drill for strike rotation")
        }
    }

    LaunchedEffect(messages.size, uiState) {
        val totalItems = messages.size + 3
        if (totalItems > 0 && messages.isNotEmpty()) {
            listState.animateScrollToItem((messages.size).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .navigationBarsPadding()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = MaterialTheme.shapes.extraLarge,
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.tertiary
                                    )
                                ),
                                shape = MaterialTheme.shapes.extraLarge
                            )
                            .padding(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = Color(0xFFFFC107)
                                    )
                                    Text(
                                        text = "AI Cricket Strategist",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                                if (messages.isNotEmpty() || briefState !is TacticalBriefUiState.Idle) {
                                    IconButton(
                                        onClick = { coachViewModel.clearSession() },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("ai_coach_clear_button")
                                    ) {
                                        Icon(
                                            Icons.Default.DeleteSweep,
                                            contentDescription = "Clear Coach Chat",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }

                            val teamContextLabel = appUiState.myTeam?.let {
                                "${it.name} • ${appUiState.myTeamPlayers.size} players • ${appUiState.liveMatches.size} live"
                            } ?: "Personal Cricket Strategist • ${appUiState.liveMatches.size} live match(es)"

                            Text(
                                text = teamContextLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.88f)
                            )

                            FilledTonalButton(
                                onClick = { coachViewModel.generateTacticalBrief(appUiState) },
                                enabled = briefState !is TacticalBriefUiState.Loading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("ai_coach_brief_button")
                            ) {
                                if (briefState is TacticalBriefUiState.Loading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Building Match Brief...")
                                } else {
                                    Icon(Icons.Default.SportsCricket, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Generate Tactical Brief")
                                }
                            }
                        }
                    }
                }
            }

            item {
                AnimatedVisibility(visible = briefState !is TacticalBriefUiState.Idle) {
                    when (val b = briefState) {
                        TacticalBriefUiState.Idle -> Unit
                        TacticalBriefUiState.Loading -> {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                    Text(
                                        text = "Analyzing squad stats and fixture conditions...",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                        is TacticalBriefUiState.Success -> {
                            TacticalBriefCard(brief = b.brief)
                        }
                        is TacticalBriefUiState.Error -> {
                            CoachErrorCard(
                                message = b.message,
                                onRetry = { coachViewModel.generateTacticalBrief(appUiState) }
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Quick Strategy Prompts",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickPrompts.forEachIndexed { index, promptText ->
                        AssistChip(
                            onClick = {
                                if (!isBusy) coachViewModel.sendPrompt(promptText, appUiState)
                            },
                            label = { Text(promptText) },
                            enabled = !isBusy,
                            modifier = Modifier.testTag("ai_coach_quick_prompt_$index")
                        )
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                CoachMessageBubble(isUser = msg.isUser, text = msg.text)
            }

            when (val state = uiState) {
                AiCoachUiState.Loading -> {
                    item {
                        CoachThinkingCard()
                    }
                }
                is AiCoachUiState.Streaming -> {
                    item {
                        CoachMessageBubble(
                            isUser = false,
                            text = state.partialText,
                            isStreaming = true
                        )
                    }
                }
                is AiCoachUiState.Error -> {
                    item {
                        CoachErrorCard(
                            message = state.message,
                            onRetry = { coachViewModel.retryLastPrompt(appUiState) }
                        )
                    }
                }
                else -> Unit
            }
        }

        Surface(
            tonalElevation = 3.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Ask about lineup, chase, bowling...") },
                    maxLines = 3,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_coach_prompt_input")
                )
                Button(
                    onClick = {
                        val toSend = inputText.trim()
                        if (toSend.isNotEmpty() && !isBusy) {
                            inputText = ""
                            coachViewModel.sendPrompt(toSend, appUiState)
                        }
                    },
                    enabled = inputText.isNotBlank() && !isBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(52.dp)
                        .testTag("ai_coach_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Ask Coach")
                }
            }
        }
    }
}

@Composable
private fun TacticalBriefCard(brief: TacticalBrief) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_coach_tactical_brief_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(text = "TACTICAL BRIEF", color = MaterialTheme.colorScheme.primary)
            }
            Text(
                text = brief.headline,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (brief.tossRecommendation.isNotBlank()) {
                BriefSection("Toss Call", brief.tossRecommendation)
            }
            if (brief.powerplayPlan.isNotBlank()) {
                BriefSection("Powerplay Plan", brief.powerplayPlan)
            }
            if (brief.keyFocusArea.isNotBlank()) {
                BriefSection("Key Focus", brief.keyFocusArea)
            }
            if (brief.checklist.isNotEmpty()) {
                Text(
                    text = "Action Checklist",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    brief.checklist.forEach { step ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp)
                            )
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BriefSection(label: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun CoachMessageBubble(
    isUser: Boolean,
    text: String,
    isStreaming: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
            contentColor = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            tonalElevation = if (isUser) 0.dp else 2.dp,
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!isUser) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (isStreaming) "AI Coach • typing..." else "AI Coach",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun CoachThinkingCard() {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(
                text = "AI Coach is analyzing your request...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CoachErrorCard(
    message: String,
    onRetry: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_coach_error_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            OutlinedButton(
                onClick = onRetry,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("ai_coach_retry_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Retry")
            }
        }
    }
}
