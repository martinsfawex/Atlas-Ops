package com.example

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.GameRepository
import com.example.data.UiState
import com.example.data.authStateFlow
import com.example.ui.AtlasEvent
import com.example.ui.AtlasViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DeployScreen
import com.example.ui.screens.GameArenaScreen
import com.example.ui.screens.MerchScreen
import com.example.ui.screens.SquadScreen
import com.example.ui.theme.AtlasOpsTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private object AtlasRoutes {
    const val DEPLOY = "deploy"
    const val SQUAD = "squad"
    const val MERCH = "merch"
    const val ARENA = "arena/{mapId}?roomCode={roomCode}"

    fun arena(mapId: String, roomCode: String?): String =
        if (roomCode.isNullOrBlank()) "arena/$mapId" else "arena/$mapId?roomCode=$roomCode"
}

private data class AtlasDest(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val atlasDestinations = listOf(
    AtlasDest(AtlasRoutes.DEPLOY, R.string.nav_play, Icons.Filled.Public, Icons.Outlined.Public, "nav_deploy"),
    AtlasDest(AtlasRoutes.SQUAD, R.string.nav_squad, Icons.Filled.Groups, Icons.Outlined.Groups, "nav_squad"),
    AtlasDest(AtlasRoutes.MERCH, R.string.nav_merch, Icons.Filled.Checkroom, Icons.Outlined.Checkroom, "nav_merch"),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AtlasOpsTheme {
                AtlasOpsRoot()
            }
        }
    }
}

@Composable
private fun AtlasOpsRoot() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = false
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateListener drives transition */ })
    } else {
        key(user.uid) {
            AtlasAuthenticatedApp(
                currentUserId = user.uid,
                defaultCallsign = user.displayName?.takeIf { it.isNotBlank() } ?: "Pilot${user.uid.take(4).uppercase()}",
            )
        }
    }
}

@Composable
private fun AtlasAuthenticatedApp(
    currentUserId: String,
    defaultCallsign: String,
) {
    val viewModel: AtlasViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                AtlasViewModel(
                    repository = GameRepository(db, Firebase.auth),
                    currentUserId = currentUserId,
                    defaultCallsign = defaultCallsign,
                )
            }
        },
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val myRoomsState by viewModel.myRoomsState.collectAsStateWithLifecycle()
    val currentRoom by viewModel.currentRoom.collectAsStateWithLifecycle()
    val remotePlayers by viewModel.remotePlayers.collectAsStateWithLifecycle()
    val dropClaims by viewModel.dropClaims.collectAsStateWithLifecycle()
    val selectedMapId by viewModel.selectedMapId.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isArenaRoute = currentRoute?.startsWith("arena/") == true

    val performSignOut: () -> Unit = {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to clear credential state: ${e.message}")
                } finally {
                    Firebase.auth.signOut()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is AtlasEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is AtlasEvent.EnterMatch -> navController.navigate(AtlasRoutes.arena(event.mapId, event.roomCode))
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 700.dp

        val navigateToTab: (String) -> Unit = { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = {
                Box(modifier = Modifier.navigationBarsPadding()) {
                    SnackbarHost(hostState = snackbarHostState)
                }
            },
            bottomBar = {
                if (!isExpanded && !isArenaRoute) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                    ) {
                        val dest = navBackStackEntry?.destination
                        atlasDestinations.forEach { item ->
                            val selected = dest?.hierarchy?.any { it.route == item.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = { Text(stringResource(item.labelRes), maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.testTag(item.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (isExpanded && !isArenaRoute) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        val dest = navBackStackEntry?.destination
                        atlasDestinations.forEach { item ->
                            val selected = dest?.hierarchy?.any { it.route == item.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = { Text(stringResource(item.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag("rail_${item.testTag}"),
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AtlasRoutes.DEPLOY,
                    modifier = Modifier.weight(1f),
                ) {
                    composable(AtlasRoutes.DEPLOY) {
                        DeployScreen(
                            profileState = profileState,
                            selectedMapId = selectedMapId,
                            onSelectMap = viewModel::selectMap,
                            onQuickDrop = viewModel::launchSoloDrop,
                            onOpenSquad = { navigateToTab(AtlasRoutes.SQUAD) },
                            onSignOut = performSignOut,
                        )
                    }

                    composable(AtlasRoutes.SQUAD) {
                        SquadScreen(
                            currentUserId = currentUserId,
                            selectedMapId = selectedMapId,
                            currentRoom = currentRoom,
                            myRoomsState = myRoomsState,
                            isBusy = isBusy,
                            onSelectMap = viewModel::selectMap,
                            onCreateRoom = viewModel::createSquadRoom,
                            onJoinRoom = viewModel::joinSquadRoom,
                            onSelectExistingRoom = viewModel::selectExistingRoom,
                            onLaunchMatch = viewModel::launchMatchFromRoom,
                            onLeaveRoom = viewModel::leaveActiveRoom,
                            onShowToast = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        )
                    }

                    composable(AtlasRoutes.MERCH) {
                        MerchScreen(
                            profileState = profileState,
                            onEquipMerch = viewModel::equipMerch,
                            onUpdateCallsign = viewModel::updateCallsign,
                        )
                    }

                    composable(
                        route = AtlasRoutes.ARENA,
                        arguments = listOf(
                            navArgument("mapId") { type = NavType.StringType },
                            navArgument("roomCode") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            },
                        ),
                    ) { entry ->
                        val mapId = entry.arguments?.getString("mapId") ?: selectedMapId
                        val roomCode = entry.arguments?.getString("roomCode")
                        val profile = (profileState as? UiState.Success)?.data
                        GameArenaScreen(
                            mapId = mapId,
                            roomCode = roomCode,
                            localUid = currentUserId,
                            localCallsign = profile?.callsign ?: defaultCallsign,
                            localAccentHex = profile?.equippedAccentHex ?: 0xFF38BDF8L,
                            remotePlayers = remotePlayers,
                            dropClaims = dropClaims,
                            memberUids = currentRoom?.memberUids ?: listOf(currentUserId),
                            onPublishPresence = viewModel::publishPresence,
                            onMerchPickedUp = viewModel::handleMerchPickedUp,
                            onScoreMilestone = viewModel::handleScoreMilestone,
                            onExitMatch = { navController.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}
