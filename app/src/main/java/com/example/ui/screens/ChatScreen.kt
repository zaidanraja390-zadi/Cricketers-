package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ChatType
import com.example.data.model.UserRole
import com.example.ui.components.CricketFormatters
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.persistPickedImage
import com.example.ui.theme.FloodlightGold
import com.example.viewmodel.AppUiState
import com.example.viewmodel.MainViewModel

private data class ChatRoomDescriptor(
    val channelId: String,
    val title: String,
    val subtitle: String,
    val chatType: ChatType
)

@Composable
fun ChatScreen(
    uiState: AppUiState,
    viewModel: MainViewModel,
    initialChannelId: String? = null
) {
    var activeRoom by remember { mutableStateOf<ChatRoomDescriptor?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }

    val teamRooms = remember(uiState.myTeam, uiState.teams, uiState.currentRole) {
        val visibleTeams = if (uiState.currentRole == UserRole.ADMIN) uiState.teams else listOfNotNull(uiState.myTeam)
        visibleTeams.map { team ->
            ChatRoomDescriptor(
                channelId = team.id,
                title = "${team.name} Locker Room",
                subtitle = "Private Squad Group Chat",
                chatType = ChatType.TEAM
            )
        }
    }

    val matchRooms = remember(uiState.matches, uiState.myTeam, uiState.currentRole) {
        val myTeamId = uiState.myTeam?.id
        val relevant = if (uiState.currentRole == UserRole.ADMIN || myTeamId == null) uiState.matches
        else uiState.matches.filter { it.homeTeamId == myTeamId || it.awayTeamId == myTeamId }

        relevant.map { match ->
            ChatRoomDescriptor(
                channelId = match.id,
                title = "${match.homeTeamName} vs ${match.awayTeamName}",
                subtitle = "${match.status} • ${match.venue}",
                chatType = ChatType.MATCH
            )
        }
    }

    LaunchedEffect(initialChannelId, teamRooms, matchRooms) {
        if (!initialChannelId.isNullOrBlank()) {
            activeRoom = (teamRooms + matchRooms).firstOrNull { it.channelId == initialChannelId }
        }
    }

    if (activeRoom != null) {
        BackHandler { activeRoom = null }
        ChatThreadView(
            room = activeRoom!!,
            uiState = uiState,
            viewModel = viewModel,
            onBack = { activeRoom = null }
        )
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Team Chat (${teamRooms.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Match Chats (${matchRooms.size})") })
            }

            val rooms = if (selectedTab == 0) teamRooms else matchRooms
            if (rooms.isEmpty()) {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        title = if (selectedTab == 0) "No Team Channel" else "No Match Chats Yet",
                        subtitle = if (selectedTab == 0) "Join or register a team to unlock private squad chat." else "Match chats are created automatically when teams challenge each other."
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(rooms, key = { it.channelId }) { room ->
                        val lastMsg = uiState.messages.lastOrNull { it.channelId == room.channelId }
                        Card(
                            onClick = { activeRoom = room },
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
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (room.chatType == ChatType.TEAM) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.size(46.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (room.chatType == ChatType.TEAM) Icons.Default.Groups else Icons.Default.SportsCricket,
                                            contentDescription = null
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(room.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    val lastSenderHandle = lastMsg?.let { msg ->
                                        uiState.users.firstOrNull { it.id == msg.senderId }
                                            ?.username?.removePrefix("@")?.takeIf { it.isNotBlank() }?.let { "@$it" }
                                            ?: msg.senderName
                                    }
                                    Text(
                                        text = lastMsg?.let { "$lastSenderHandle: ${it.text}" } ?: room.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                if (lastMsg != null) {
                                    Text(
                                        text = CricketFormatters.formatTime(lastMsg.timestamp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatThreadView(
    room: ChatRoomDescriptor,
    uiState: AppUiState,
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val messages by viewModel.observeMessages(room.channelId).collectAsStateWithLifecycle(initialValue = emptyList())
    var inputText by remember { mutableStateOf("") }
    var attachedImageUri by remember { mutableStateOf<String?>(null) }
    var postAsAnnouncement by remember { mutableStateOf(false) }
    var reportingMessage by remember { mutableStateOf<ChatMessageEntity?>(null) }

    val context = LocalContext.current
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) attachedImageUri = persistPickedImage(context, uri)
    }

    val isCaptainOrAdmin = uiState.currentRole == UserRole.CAPTAIN || uiState.currentRole == UserRole.ADMIN
    val pinnedAnnouncement = messages.lastOrNull { it.isAnnouncement }

    Column(modifier = Modifier.fillMaxSize()) {
        // Thread Header
        Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Chats")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(room.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(room.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if (pinnedAnnouncement != null) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text(
                        text = pinnedAnnouncement.text,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 2
                    )
                }
            }
        }

        // Messages List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderId == uiState.currentUser?.id
                val senderHandle = uiState.users.firstOrNull { it.id == msg.senderId }
                    ?.username?.removePrefix("@")?.takeIf { it.isNotBlank() }?.let { "@$it" }
                    ?: msg.senderName
                MessageBubble(
                    message = msg,
                    senderDisplayName = senderHandle,
                    isMine = isMine,
                    canDelete = isMine || isCaptainOrAdmin,
                    onDelete = { viewModel.deleteMessage(msg.id) },
                    onReport = { reportingMessage = msg }
                )
            }
        }

        // Composer Bar
        Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (room.chatType == ChatType.TEAM && isCaptainOrAdmin) {
                    FilterChip(
                        selected = postAsAnnouncement,
                        onClick = { postAsAnnouncement = !postAsAnnouncement },
                        label = { Text("Pin as Captain Announcement") },
                        leadingIcon = { Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
                if (attachedImageUri != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(text = "Photo Attached", color = MaterialTheme.colorScheme.primary)
                        TextButton(onClick = { attachedImageUri = null }) { Text("Remove") }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    ) {
                        Icon(Icons.Default.Image, contentDescription = "Attach Photo")
                    }
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("Message ${room.title}...") },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input"),
                        maxLines = 3
                    )
                    IconButton(
                        onClick = {
                            viewModel.sendChatMessage(room.channelId, room.chatType, inputText, attachedImageUri, postAsAnnouncement)
                            inputText = ""
                            attachedImageUri = null
                            postAsAnnouncement = false
                        },
                        modifier = Modifier.testTag("chat_send_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }

    reportingMessage?.let { target ->
        var reason by remember { mutableStateOf("Inappropriate language or spam") }
        AlertDialog(
            onDismissRequest = { reportingMessage = null },
            title = { Text("Report Message") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val targetHandle = uiState.users.firstOrNull { it.id == target.senderId }
                        ?.username?.removePrefix("@")?.takeIf { it.isNotBlank() }?.let { "@$it" }
                        ?: target.senderName
                    Text("Reporting message from $targetHandle:", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason") },
                        maxLines = 3
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.reportMessage(target, reason)
                    reportingMessage = null
                }) { Text("Submit Report") }
            },
            dismissButton = {
                TextButton(onClick = { reportingMessage = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessageEntity,
    senderDisplayName: String,
    isMine: Boolean,
    canDelete: Boolean,
    onDelete: () -> Unit,
    onReport: () -> Unit
) {
    val bgColor = when {
        message.isAnnouncement -> MaterialTheme.colorScheme.secondaryContainer
        isMine -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = bgColor,
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 1.dp,
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = senderDisplayName,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (message.teamTag.isNotBlank()) {
                        Text(
                            text = "• ${message.teamTag}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (message.isAnnouncement) {
                        StatusPill("ANNOUNCEMENT", FloodlightGold)
                    }
                }

                if (!message.imageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = message.imageUri,
                        contentDescription = "Chat image",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                }

                Text(text = message.text, style = MaterialTheme.typography.bodyMedium)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = CricketFormatters.formatTime(message.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row {
                        if (!isMine) {
                            IconButton(onClick = onReport, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Flag, contentDescription = "Report", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (canDelete) {
                            IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}
