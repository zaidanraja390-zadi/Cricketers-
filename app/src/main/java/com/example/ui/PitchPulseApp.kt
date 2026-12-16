package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.model.ChatType
import com.example.ui.components.AppLaunchSplash
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LivePulseBadge
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AiCoachScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CaptainDashboardScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.FindTeamsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LiveMatchScreen
import com.example.ui.screens.LiveScoreSpotlightCard
import com.example.ui.screens.MatchesScreen
import com.example.ui.screens.MyTeamScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PlayersScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.StatsScreen
import com.example.viewmodel.AiCoachViewModel
import com.example.viewmodel.MainViewModel

private data class TopNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

private val primaryNavItems = listOf(
    TopNavItem("home", "Home", Icons.Default.Home, "nav_home"),
    TopNavItem("my_team", "My Team", Icons.Default.Groups, "nav_my_team"),
    TopNavItem("find_teams", "Find Teams", Icons.Default.Search, "nav_find_teams"),
    TopNavItem("matches?tab=0", "Matches", Icons.Default.CalendarMonth, "nav_matches"),
    TopNavItem("chat", "Chat", Icons.AutoMirrored.Filled.Chat, "nav_chat")
)

private enum class AppGateState {
    AUTH,
    SUSPENDED,
    READY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PitchPulseApp(
    viewModel: MainViewModel,
    coachViewModel: AiCoachViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val isSubmittingAuth by viewModel.isSubmittingAuth.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showLaunchSplash by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(viewModel) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val gateState = when {
        uiState.currentUser == null -> AppGateState.AUTH
        uiState.currentUser?.isSuspended == true -> AppGateState.SUSPENDED
        else -> AppGateState.READY
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (uiState.isReady) {
            AnimatedContent(
                targetState = gateState,
                transitionSpec = {
                    (fadeIn(tween(260)) + scaleIn(initialScale = 0.97f, animationSpec = tween(260)))
                        .togetherWith(fadeOut(tween(200)))
                },
                label = "app_gate_transition"
            ) { gate ->
                when (gate) {
                    AppGateState.AUTH -> {
                        AuthScreen(
                            authError = authError,
                            isSubmitting = isSubmittingAuth,
                            onLogin = viewModel::login,
                            onRegister = viewModel::register,
                            onClearError = viewModel::clearAuthError
                        )
                    }

                    AppGateState.SUSPENDED -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                EmptyStateCard(
                                    title = "Account Suspended",
                                    subtitle = "This account has been suspended by an administrator."
                                )
                                Button(
                                    onClick = {
                                        coachViewModel.clearSession()
                                        viewModel.logout()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Sign Out")
                                }
                            }
                        }
                    }

                    AppGateState.READY -> {
                        val navController = rememberNavController()
                        val backStackEntry by navController.currentBackStackEntryAsState()
                        val currentRoute = backStackEntry?.destination?.route ?: "home"

                        val isTopLevel = currentRoute in listOf(
                            "home", "my_team", "find_teams", "matches?tab={tab}", "chat?channelId={channelId}"
                        )

                        val screenTitle = when {
                            currentRoute == "home" -> "Cricketers"
                            currentRoute == "my_team" -> "My Team"
                            currentRoute == "find_teams" -> "Find Teams"
                            currentRoute == "players" -> "Players"
                            currentRoute == "ai_coach" -> "AI Cricket Coach"
                            currentRoute.startsWith("matches") -> "Matches & Schedule"
                            currentRoute == "live_scores" -> "Live Scores"
                            currentRoute.startsWith("live_match") -> "Match Center"
                            currentRoute.startsWith("chat") -> "Locker & Match Chat"
                            currentRoute == "stats" -> "Stats & Leaderboards"
                            currentRoute == "captain_dashboard" -> "Captain Dashboard"
                            currentRoute == "admin_panel" -> "Admin Panel"
                            currentRoute == "notifications" -> "Notifications"
                            currentRoute == "profile" -> "Profile"
                            else -> "Cricketers"
                        }

                        fun navigateTopLevel(route: String) {
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }

                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val useRail = maxWidth >= 600.dp

                            Scaffold(
                                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                                topBar = {
                                    TopAppBar(
                                        colors = TopAppBarDefaults.topAppBarColors(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            titleContentColor = MaterialTheme.colorScheme.onSurface
                                        ),
                                        title = {
                                            Text(
                                                text = screenTitle,
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        navigationIcon = {
                                            if (!isTopLevel) {
                                                IconButton(onClick = { navController.popBackStack() }) {
                                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                                }
                                            } else {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.primaryContainer,
                                                    shape = MaterialTheme.shapes.small,
                                                    modifier = Modifier.padding(start = 12.dp, end = 6.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.SportsCricket,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(6.dp)
                                                    )
                                                }
                                            }
                                        },
                                        actions = {
                                            Surface(
                                                onClick = { navController.navigate("live_scores") },
                                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                                                shape = MaterialTheme.shapes.small,
                                                modifier = Modifier.testTag("topbar_live_button")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    LivePulseBadge()
                                                    if (uiState.liveMatches.isNotEmpty()) {
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            text = "${uiState.liveMatches.size}",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onErrorContainer
                                                        )
                                                    }
                                                }
                                            }

                                            IconButton(
                                                onClick = viewModel::refreshData,
                                                modifier = Modifier.testTag("topbar_sync_button")
                                            ) {
                                                Icon(
                                                    Icons.Default.Refresh,
                                                    contentDescription = "Sync with Supabase",
                                                    tint = MaterialTheme.colorScheme.tertiary
                                                )
                                            }

                                            IconButton(
                                                onClick = { navController.navigate("notifications") },
                                                modifier = Modifier.testTag("topbar_notifications_button")
                                            ) {
                                                BadgedBox(
                                                    badge = {
                                                        if (uiState.unreadNotificationCount > 0) {
                                                            Badge(
                                                                containerColor = MaterialTheme.colorScheme.secondary,
                                                                contentColor = MaterialTheme.colorScheme.onSecondary
                                                            ) { Text("${uiState.unreadNotificationCount}") }
                                                        }
                                                    }
                                                ) {
                                                    Icon(
                                                        Icons.Default.Notifications,
                                                        contentDescription = "Notifications",
                                                        tint = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }

                                            IconButton(
                                                onClick = { navController.navigate("profile") },
                                                modifier = Modifier.testTag("topbar_profile_button")
                                            ) {
                                                Icon(
                                                    Icons.Default.AccountCircle,
                                                    contentDescription = "Profile",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    )
                                },
                                bottomBar = {
                                    if (!useRail && isTopLevel) {
                                        NavigationBar(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            tonalElevation = 6.dp
                                        ) {
                                            primaryNavItems.forEach { item ->
                                                val selected = when {
                                                    item.route == "home" -> currentRoute == "home"
                                                    item.route == "my_team" -> currentRoute == "my_team"
                                                    item.route == "find_teams" -> currentRoute == "find_teams"
                                                    item.route.startsWith("matches") -> currentRoute.startsWith("matches")
                                                    item.route.startsWith("chat") -> currentRoute.startsWith("chat")
                                                    else -> false
                                                }
                                                NavigationBarItem(
                                                    selected = selected,
                                                    onClick = { navigateTopLevel(item.route) },
                                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                                    label = { Text(item.label, maxLines = 1, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                                                    colors = NavigationBarItemDefaults.colors(
                                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                    ),
                                                    modifier = Modifier.testTag(item.testTag)
                                                )
                                            }
                                        }
                                    }
                                }
                            ) { innerPadding ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                ) {
                                    if (uiState.isLoading) {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    }
                                    if (!uiState.errorMessage.isNullOrBlank()) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = uiState.errorMessage.orEmpty(),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                TextButton(onClick = viewModel::refreshData) {
                                                    Text("Retry")
                                                }
                                                TextButton(onClick = viewModel::dismissError) {
                                                    Text("Dismiss")
                                                }
                                            }
                                        }
                                    }
                                    Row(modifier = Modifier.weight(1f)) {
                                    if (useRail) {
                                        NavigationRail {
                                            primaryNavItems.forEach { item ->
                                                val selected = currentRoute.startsWith(item.route.substringBefore("?"))
                                                NavigationRailItem(
                                                    selected = selected,
                                                    onClick = { navigateTopLevel(item.route) },
                                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                                    label = { Text(item.label) }
                                                )
                                            }
                                            NavigationRailItem(
                                                selected = currentRoute == "players",
                                                onClick = { navController.navigate("players") },
                                                icon = { Icon(Icons.Default.PersonSearch, contentDescription = "Players") },
                                                label = { Text("Players") }
                                            )
                                            NavigationRailItem(
                                                selected = currentRoute == "ai_coach",
                                                onClick = { navController.navigate("ai_coach") },
                                                icon = { Icon(Icons.Default.AutoAwesome, contentDescription = "AI Coach") },
                                                label = { Text("AI Coach") }
                                            )
                                            NavigationRailItem(
                                                selected = currentRoute == "live_scores",
                                                onClick = { navController.navigate("live_scores") },
                                                icon = { Icon(Icons.Default.SportsCricket, contentDescription = "Live Scores") },
                                                label = { Text("Live") }
                                            )
                                            NavigationRailItem(
                                                selected = currentRoute == "profile",
                                                onClick = { navController.navigate("profile") },
                                                icon = { Icon(Icons.Default.AccountCircle, contentDescription = "Profile") },
                                                label = { Text("Profile") }
                                            )
                                        }
                                    }

                                    NavHost(
                                        navController = navController,
                                        startDestination = "home",
                                        modifier = Modifier.weight(1f),
                                        enterTransition = {
                                            fadeIn(tween(220)) + slideInHorizontally(initialOffsetX = { it / 12 }, animationSpec = tween(220))
                                        },
                                        exitTransition = {
                                            fadeOut(tween(180))
                                        },
                                        popEnterTransition = {
                                            fadeIn(tween(220)) + slideInHorizontally(initialOffsetX = { -it / 12 }, animationSpec = tween(220))
                                        },
                                        popExitTransition = {
                                            fadeOut(tween(180)) + slideOutHorizontally(targetOffsetX = { it / 12 }, animationSpec = tween(180))
                                        }
                                    ) {
                                        composable("home") {
                                            HomeScreen(
                                                uiState = uiState,
                                                onOpenLiveMatch = { matchId -> navController.navigate("live_match/$matchId") },
                                                onOpenLiveScores = { navController.navigate("live_scores") },
                                                onOpenMyTeam = { navigateTopLevel("my_team") },
                                                onOpenFindTeams = { navigateTopLevel("find_teams") },
                                                onOpenPlayers = { navController.navigate("players") },
                                                onOpenAiCoach = { navController.navigate("ai_coach") },
                                                onOpenMatches = { navigateTopLevel("matches?tab=0") },
                                                onOpenStats = { navController.navigate("stats") },
                                                onOpenCaptainDashboard = { navController.navigate("captain_dashboard") },
                                                onOpenAdminPanel = { navController.navigate("admin_panel") },
                                                onOpenNotifications = { navController.navigate("notifications") }
                                            )
                                        }

                                        composable("my_team") {
                                            MyTeamScreen(
                                                uiState = uiState,
                                                onSaveTeam = viewModel::saveTeam,
                                                onDeleteTeam = viewModel::deleteTeam,
                                                onSavePlayer = viewModel::savePlayer,
                                                onRemovePlayer = viewModel::removePlayer,
                                                onOpenTeamChat = { teamId -> navController.navigate("chat?channelId=$teamId") },
                                                onOpenCaptainDashboard = { navController.navigate("captain_dashboard") },
                                                onOpenPlayers = { navController.navigate("players") },
                                                onRespondToJoinRequest = viewModel::respondToTeamJoinRequest
                                            )
                                        }

                                        composable("find_teams") {
                                            FindTeamsScreen(
                                                uiState = uiState,
                                                onSendMatchInvite = viewModel::sendMatchInvite,
                                                onOpenPlayers = { navController.navigate("players") }
                                            )
                                        }

                                        composable("players") {
                                            PlayersScreen(
                                                uiState = uiState,
                                                onSendJoinRequest = viewModel::sendTeamJoinRequest,
                                                onRespondToJoinRequest = viewModel::respondToTeamJoinRequest,
                                                onCancelJoinRequest = viewModel::cancelTeamJoinRequest,
                                                onOpenMyTeam = { navigateTopLevel("my_team") },
                                                onDismissError = viewModel::dismissError
                                            )
                                        }

                                        composable("ai_coach") {
                                            AiCoachScreen(
                                                appUiState = uiState,
                                                coachViewModel = coachViewModel
                                            )
                                        }

                                        composable(
                                            route = "matches?tab={tab}",
                                            arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 })
                                        ) { entry ->
                                            val tab = entry.arguments?.getInt("tab") ?: 0
                                            MatchesScreen(
                                                uiState = uiState,
                                                initialTab = tab,
                                                onOpenLiveMatch = { matchId -> navController.navigate("live_match/$matchId") },
                                                onOpenMatchChat = { matchId -> navController.navigate("chat?channelId=$matchId") },
                                                onRespondInvite = viewModel::respondToInvite,
                                                onRescheduleOrCancel = viewModel::rescheduleOrCancelMatch,
                                                onRecordTossAndStart = viewModel::recordTossAndStart
                                            )
                                        }

                                        composable("live_scores") {
                                            LazyColumn(
                                                modifier = Modifier.fillMaxSize(),
                                                contentPadding = PaddingValues(16.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                if (uiState.liveMatches.isEmpty()) {
                                                    item {
                                                        EmptyStateCard(
                                                            title = "No Live Matches Right Now",
                                                            subtitle = "Start a Digital Toss on any accepted fixture in Matches to begin live scoring."
                                                        )
                                                    }
                                                } else {
                                                    items(uiState.liveMatches, key = { it.id }) { match ->
                                                        LiveScoreSpotlightCard(
                                                            match = match,
                                                            teams = uiState.teams,
                                                            onClick = { navController.navigate("live_match/${match.id}") }
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        composable(
                                            route = "live_match/{matchId}",
                                            arguments = listOf(navArgument("matchId") { type = NavType.StringType })
                                        ) { entry ->
                                            val matchId = entry.arguments?.getString("matchId") ?: ""
                                            LiveMatchScreen(
                                                matchId = matchId,
                                                uiState = uiState,
                                                viewModel = viewModel,
                                                onOpenMatchChat = { id -> navController.navigate("chat?channelId=$id") }
                                            )
                                        }

                                        composable(
                                            route = "chat?channelId={channelId}",
                                            arguments = listOf(navArgument("channelId") { type = NavType.StringType; nullable = true; defaultValue = null })
                                        ) { entry ->
                                            val channelId = entry.arguments?.getString("channelId")
                                            ChatScreen(
                                                uiState = uiState,
                                                viewModel = viewModel,
                                                initialChannelId = channelId
                                            )
                                        }

                                        composable("stats") {
                                            StatsScreen(uiState = uiState)
                                        }

                                        composable("captain_dashboard") {
                                            CaptainDashboardScreen(
                                                uiState = uiState,
                                                onToggleScorer = viewModel::toggleScorerPermission,
                                                onPostAnnouncement = { teamId, text ->
                                                    viewModel.sendChatMessage(teamId, ChatType.TEAM, text, null, isAnnouncement = true)
                                                },
                                                onDeleteTeam = viewModel::deleteTeam,
                                                onOpenMyTeam = { navigateTopLevel("my_team") },
                                                onOpenMatches = { navigateTopLevel("matches?tab=1") },
                                                onOpenTeamChat = { teamId -> navController.navigate("chat?channelId=$teamId") },
                                                onOpenPlayers = { navController.navigate("players") }
                                            )
                                        }

                                        composable("admin_panel") {
                                            AdminPanelScreen(
                                                uiState = uiState,
                                                onUpdateUserRole = viewModel::updateUserRole,
                                                onToggleUserSuspension = viewModel::toggleUserSuspension,
                                                onToggleTeamVerification = viewModel::toggleTeamVerification,
                                                onToggleTeamSuspension = viewModel::toggleTeamSuspension,
                                                onDeleteTeam = viewModel::deleteTeam,
                                                onResolveReport = viewModel::resolveReport,
                                                onOpenLiveMatch = { matchId -> navController.navigate("live_match/$matchId") }
                                            )
                                        }

                                        composable("notifications") {
                                            NotificationsScreen(
                                                uiState = uiState,
                                                onMarkRead = viewModel::markNotificationRead,
                                                onMarkAllRead = viewModel::markAllNotificationsRead,
                                                onOpenMatch = { matchId -> navController.navigate("live_match/$matchId") },
                                                onOpenChat = { channelId -> navController.navigate("chat?channelId=$channelId") },
                                                onOpenPlayers = { navController.navigate("players") }
                                            )
                                        }

                                        composable("profile") {
                                            ProfileScreen(
                                                uiState = uiState,
                                                onOpenCaptainDashboard = { navController.navigate("captain_dashboard") },
                                                onOpenAdminPanel = { navController.navigate("admin_panel") },
                                                onOpenAiCoach = { navController.navigate("ai_coach") },
                                                onOpenStats = { navController.navigate("stats") },
                                                onOpenNotifications = { navController.navigate("notifications") },
                                                onUpdateProfile = viewModel::updateProfile,
                                                onSignOut = {
                                                    coachViewModel.clearSession()
                                                    viewModel.logout()
                                                }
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
        }

        AnimatedVisibility(
            visible = showLaunchSplash || !uiState.isReady,
            exit = fadeOut(tween(380)) + scaleOut(targetScale = 1.08f, animationSpec = tween(380)),
            label = "app_launch_splash"
        ) {
            AppLaunchSplash(
                isDataReady = uiState.isReady,
                onSplashFinished = { showLaunchSplash = false }
            )
        }
    }
}
