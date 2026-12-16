package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.PlayerEntity
import com.example.data.model.PlayerRole
import com.example.data.model.TeamCategory
import com.example.data.model.TeamEntity
import com.example.data.model.UserRole
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.PlayerAvatar
import com.example.ui.components.PlayerRolePill
import com.example.ui.components.StatusPill
import com.example.ui.components.TeamCrestAvatar
import com.example.ui.components.TeamTitleWithBadge
import com.example.ui.components.persistPickedImage
import com.example.ui.theme.MonoFontFamily
import com.example.viewmodel.AppUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyTeamScreen(
    uiState: AppUiState,
    onSaveTeam: (String?, String, String, TeamCategory, String, String, Long, String?, () -> Unit) -> Unit,
    onDeleteTeam: (String) -> Unit,
    onSavePlayer: (String?, String, String, Int, PlayerRole, String, String, String?, Boolean, () -> Unit) -> Unit,
    onRemovePlayer: (String, String) -> Unit,
    onOpenTeamChat: (String) -> Unit,
    onOpenCaptainDashboard: () -> Unit,
    onOpenPlayers: () -> Unit,
    onRespondToJoinRequest: (String, Boolean) -> Unit
) {
    val myTeam = uiState.myTeam
    val canManage = myTeam != null && uiState.isCaptainOf(myTeam.id)
    var selectedRoleFilter by remember { mutableStateOf<PlayerRole?>(null) }
    var showTeamDialog by remember { mutableStateOf(false) }
    var showDeleteTeamDialog by remember { mutableStateOf(false) }
    var editingPlayer by remember { mutableStateOf<PlayerEntity?>(null) }
    var showAddPlayerDialog by remember { mutableStateOf(false) }
    var detailPlayer by remember { mutableStateOf<PlayerEntity?>(null) }

    val filteredPlayers = remember(uiState.myTeamPlayers, selectedRoleFilter) {
        if (selectedRoleFilter == null) uiState.myTeamPlayers
        else uiState.myTeamPlayers.filter { it.role == selectedRoleFilter?.name }
    }

    Scaffold(
        floatingActionButton = {
            if (canManage && myTeam != null) {
                FloatingActionButton(
                    onClick = { showAddPlayerDialog = true },
                    modifier = Modifier.testTag("add_player_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Player")
                }
            }
        }
    ) { innerPadding ->
        if (myTeam == null) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (uiState.myPendingJoinRequests.isNotEmpty()) {
                    item {
                        Text(
                            text = "Team Join Requests (${uiState.myPendingJoinRequests.size})",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(uiState.myPendingJoinRequests, key = { "my_req_${it.id}" }) { req ->
                        val team = uiState.teams.firstOrNull { it.id == req.teamId }
                        TeamJoinRequestCard(
                            request = req,
                            team = team,
                            canAccept = true,
                            onAccept = { onRespondToJoinRequest(req.id, true) },
                            onDecline = { onRespondToJoinRequest(req.id, false) }
                        )
                    }
                }

                item {
                    EmptyStateCard(
                        title = if (uiState.currentRole == UserRole.PLAYER) {
                            "Not on a Team Yet"
                        } else {
                            "No Team Registered Yet"
                        },
                        subtitle = if (uiState.currentRole == UserRole.PLAYER) {
                            "Accept a captain's join request to join their squad, or register your own club."
                        } else {
                            "Register your cricket club to recruit players, send challenges, and track live match scores."
                        },
                        action = {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { showTeamDialog = true },
                                    modifier = Modifier.testTag("create_team_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Register Cricket Team")
                                }
                                OutlinedButton(
                                    onClick = onOpenPlayers,
                                    modifier = Modifier.testTag("my_team_browse_players_button")
                                ) {
                                    Icon(Icons.Default.PersonSearch, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("View Players & Requests")
                                }
                            }
                        }
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    TeamCrestAvatar(team = myTeam, size = 60.dp)
                                    Column {
                                        TeamTitleWithBadge(team = myTeam)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Spacer(modifier = Modifier.width(2.dp))
                                            Text(myTeam.location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        StatusPill(text = myTeam.category, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                if (canManage) {
                                    Row {
                                        IconButton(
                                            onClick = { showTeamDialog = true },
                                            modifier = Modifier.testTag("edit_team_button")
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit Team")
                                        }
                                        IconButton(
                                            onClick = { showDeleteTeamDialog = true },
                                            modifier = Modifier.testTag("delete_team_button")
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Delete Team",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }

                            Text(
                                text = myTeam.description.ifBlank { "No team bio added yet." },
                                style = MaterialTheme.typography.bodyMedium
                            )

                            val captainHandle = uiState.users.firstOrNull { it.id == myTeam.captainId }
                                ?.username?.removePrefix("@")?.takeIf { it.isNotBlank() }?.let { "@$it" }
                                ?: myTeam.captainName
                            Text(
                                text = "Captain: $captainHandle${if (myTeam.captainPhone.isNotBlank()) " • ${myTeam.captainPhone}" else ""}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatMiniBox("Matches", "${myTeam.wins + myTeam.losses + myTeam.draws}", Modifier.weight(1f))
                                StatMiniBox("Wins", "${myTeam.wins}", Modifier.weight(1f))
                                StatMiniBox("Losses", "${myTeam.losses}", Modifier.weight(1f))
                                StatMiniBox("Squad", "${uiState.myTeamPlayers.size}", Modifier.weight(1f))
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { onOpenTeamChat(myTeam.id) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Team Chat")
                                }
                                if (uiState.currentRole == UserRole.CAPTAIN || uiState.currentRole == UserRole.ADMIN) {
                                    FilledTonalButton(
                                        onClick = onOpenCaptainDashboard,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Dashboard, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Captain Hub")
                                    }
                                }
                            }

                            if (canManage) {
                                OutlinedButton(
                                    onClick = onOpenPlayers,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("invite_players_button")
                                ) {
                                    Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Invite Registered Players")
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Squad Roster (${filteredPlayers.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedRoleFilter == null,
                            onClick = { selectedRoleFilter = null },
                            label = { Text("All") }
                        )
                        PlayerRole.entries.forEach { role ->
                            FilterChip(
                                selected = selectedRoleFilter == role,
                                onClick = { selectedRoleFilter = role },
                                label = { Text(role.shortCode) }
                            )
                        }
                    }
                }

                items(filteredPlayers, key = { it.id }) { player ->
                    Card(
                        onClick = { detailPlayer = player },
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
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PlayerAvatar(player = player)
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(player.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        PlayerRolePill(player.role)
                                        if (player.isAuthorizedScorer) {
                                            StatusPill("SCORER", MaterialTheme.colorScheme.secondary)
                                        }
                                    }
                                    Text(
                                        text = "${player.totalRuns} runs • ${player.wickets} wkts • HS ${player.highScore}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (canManage) {
                                Row {
                                    IconButton(onClick = { editingPlayer = player }) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit ${player.name}")
                                    }
                                    IconButton(onClick = { onRemovePlayer(player.id, player.name) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Remove ${player.name}", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTeamDialog) {
        TeamFormDialog(
            existing = myTeam,
            onDismiss = { showTeamDialog = false },
            onDeleteRequested = if (canManage) {
                {
                    showTeamDialog = false
                    showDeleteTeamDialog = true
                }
            } else null,
            onSave = { name, loc, cat, phone, desc, colorHex, logoUri ->
                onSaveTeam(myTeam?.id, name, loc, cat, phone, desc, colorHex, logoUri) {
                    showTeamDialog = false
                }
            }
        )
    }

    if (showDeleteTeamDialog && myTeam != null) {
        AlertDialog(
            onDismissRequest = { showDeleteTeamDialog = false },
            icon = {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Delete ${myTeam.name}?") },
            text = {
                Text("This will permanently remove your team, squad roster, team chat, and pending fixtures. This action cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteTeamDialog = false
                        onDeleteTeam(myTeam.id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_delete_team_button")
                ) {
                    Text("Delete Team")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteTeamDialog = false },
                    modifier = Modifier.testTag("cancel_delete_team_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAddPlayerDialog || editingPlayer != null) {
        val targetTeamId = myTeam?.id ?: ""
        PlayerFormDialog(
            existing = editingPlayer,
            onDismiss = {
                showAddPlayerDialog = false
                editingPlayer = null
            },
            onSave = { name, jersey, role, batStyle, bowlStyle, photoUri, isScorer ->
                onSavePlayer(
                    editingPlayer?.id,
                    targetTeamId,
                    name,
                    jersey,
                    role,
                    batStyle,
                    bowlStyle,
                    photoUri,
                    isScorer
                ) {
                    showAddPlayerDialog = false
                    editingPlayer = null
                }
            }
        )
    }

    detailPlayer?.let { player ->
        PlayerProfileDialog(player = player, onDismiss = { detailPlayer = null })
    }
}

@Composable
fun StatMiniBox(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontFamily = MonoFontFamily, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TeamFormDialog(
    existing: TeamEntity?,
    onDismiss: () -> Unit,
    onDeleteRequested: (() -> Unit)? = null,
    onSave: (String, String, TeamCategory, String, String, Long, String?) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var location by remember { mutableStateOf(existing?.location ?: "") }
    var category by remember {
        mutableStateOf(enumValues<TeamCategory>().firstOrNull { it.name == existing?.category } ?: TeamCategory.T20)
    }
    var phone by remember { mutableStateOf(existing?.captainPhone ?: "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var logoColor by remember { mutableLongStateOf(existing?.logoColorHex ?: 0xFF0D4A2E) }
    var logoUri by remember { mutableStateOf(existing?.logoUri) }

    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) logoUri = persistPickedImage(context, uri)
    }
    val palette = listOf(0xFF0D4A2E, 0xFF155E75, 0xFF7C2D12, 0xFF4C1D95, 0xFF1E3A8A, 0xFFB91C1C)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Register Cricket Team" else "Edit Team Profile") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Unique Team Name") }, singleLine = true)
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Home Ground / City") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Captain Contact") }, singleLine = true)
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Team Info / Bio") }, maxLines = 3)

                Text("Category", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TeamCategory.entries.forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat.label) })
                    }
                }

                Text("Crest Color & Logo", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    palette.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (logoColor == hex) 3.dp else 1.dp,
                                    color = if (logoColor == hex) MaterialTheme.colorScheme.primary else Color.White,
                                    shape = CircleShape
                                )
                                .clickable { logoColor = hex }
                        )
                    }
                }
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (logoUri != null) "Logo Selected (Change)" else "Pick Custom Team Logo")
                }

                if (existing != null && onDeleteRequested != null) {
                    OutlinedButton(
                        onClick = onDeleteRequested,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_delete_team_button"),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete Team")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, location, category, phone, description, logoColor, logoUri) }) {
                Text("Save Team")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerFormDialog(
    existing: PlayerEntity?,
    onDismiss: () -> Unit,
    onSave: (String, Int, PlayerRole, String, String, String?, Boolean) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var jerseyText by remember { mutableStateOf(existing?.jerseyNumber?.toString() ?: "18") }
    var role by remember {
        mutableStateOf(enumValues<PlayerRole>().firstOrNull { it.name == existing?.role } ?: PlayerRole.BATSMAN)
    }
    var batStyle by remember { mutableStateOf(existing?.battingStyle ?: "Right-hand bat") }
    var bowlStyle by remember { mutableStateOf(existing?.bowlingStyle ?: "Right-arm medium") }
    var photoUri by remember { mutableStateOf(existing?.photoUri) }
    var isScorer by remember { mutableStateOf(existing?.isAuthorizedScorer ?: false) }

    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) photoUri = persistPickedImage(context, uri)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Register Player" else "Edit Player") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Player Name") }, singleLine = true)
                OutlinedTextField(
                    value = jerseyText,
                    onValueChange = { jerseyText = it.filter { ch -> ch.isDigit() }.take(3) },
                    label = { Text("Jersey Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Text("Playing Role", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PlayerRole.entries.forEach { r ->
                        FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r.label) })
                    }
                }
                OutlinedTextField(value = batStyle, onValueChange = { batStyle = it }, label = { Text("Batting Style") }, singleLine = true)
                OutlinedTextField(value = bowlStyle, onValueChange = { bowlStyle = it }, label = { Text("Bowling Style") }, singleLine = true)

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isScorer, onCheckedChange = { isScorer = it })
                    Text("Authorized Match Scorer", style = MaterialTheme.typography.bodyMedium)
                }

                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (photoUri != null) "Photo Attached (Change)" else "Pick Player Photo")
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    name,
                    jerseyText.toIntOrNull() ?: 0,
                    role,
                    batStyle,
                    bowlStyle,
                    photoUri,
                    isScorer
                )
            }) {
                Text("Save Player")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun PlayerProfileDialog(player: PlayerEntity, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PlayerAvatar(player = player, size = 50.dp)
                Column {
                    Text(player.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("Jersey #${player.jerseyNumber}", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerRolePill(player.role)
                Text("${player.battingStyle} • ${player.bowlingStyle}", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatMiniBox("Matches", "${player.matchesPlayed}", Modifier.weight(1f))
                    StatMiniBox("Runs", "${player.totalRuns}", Modifier.weight(1f))
                    StatMiniBox("Avg", String.format("%.1f", player.battingAverage), Modifier.weight(1f))
                    StatMiniBox("SR", String.format("%.1f", player.strikeRate), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatMiniBox("High", "${player.highScore}", Modifier.weight(1f))
                    StatMiniBox("4s / 6s", "${player.fours}/${player.sixes}", Modifier.weight(1f))
                    StatMiniBox("Wkts", "${player.wickets}", Modifier.weight(1f))
                    StatMiniBox("Econ", String.format("%.2f", player.bowlingEconomy), Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
