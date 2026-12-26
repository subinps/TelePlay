package com.telegramtv.ui.mobile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.hilt.navigation.compose.hiltViewModel
import com.telegramtv.serverless.auth.TelegramAuthState
import com.telegramtv.serverless.mode.AppMode
import com.telegramtv.ui.mobile.auth.MobileLoginScreen
import com.telegramtv.ui.mobile.home.MobileHomeScreen
import com.telegramtv.ui.mobile.player.MobilePlayerScreen
import com.telegramtv.ui.mobile.profile.MobileProfileScreen
import com.telegramtv.ui.serverless.ServerlessMobileHomeScreen
import com.telegramtv.ui.serverless.ServerlessMobileLoginScreen
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Decides which root destination the mobile app shows at launch.
 *
 * Server mode keeps the existing backend login or dashboard. Serverless mode
 * checks whether the persisted TDLib session is already authorized; if the
 * session is not ready the serverless login screen takes over.
 */
@HiltViewModel
class MobileStartViewModel @Inject constructor(
    private val session: com.telegramtv.serverless.auth.TelegramSession,
    private val settingsRepository: com.telegramtv.data.repository.SettingsRepository,
    private val authRepository: com.telegramtv.data.repository.AuthRepository,
    private val serverlessSettings: com.telegramtv.serverless.settings.ServerlessSettingsRepository
) : ViewModel() {

    private val _route = MutableStateFlow<String?>(null)
    val route: StateFlow<String?> = _route

    /** Live app mode, used to recreate the activity after an in-app mode switch. */
    val appMode: StateFlow<AppMode?> = settingsRepository.appMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch {
            val mode = settingsRepository.getAppMode()
            _route.value = when (mode) {
                AppMode.SERVER -> {
                    if (authRepository.isLoggedIn.first()) "dashboard" else "login"
                }
                AppMode.SERVERLESS -> {
                    val credentials = serverlessSettings.getCredentials()
                    if (!credentials.isUsable) {
                        com.telegramtv.ui.mobile.ROUTE_SERVERLESS_LOGIN
                    } else {
                        try {
                            session.initialize(credentials)
                        } catch (_: Throwable) {
                        }
                        val timeout = withTimeoutOrNull(8_000L) {
                            session.authState.first {
                                it is TelegramAuthState.Ready ||
                                    it is TelegramAuthState.WaitOtherDeviceConfirmation ||
                                    it is TelegramAuthState.ReadyToSubmitPhone ||
                                    it is TelegramAuthState.WaitCode ||
                                    it is TelegramAuthState.WaitPassword ||
                                    it is TelegramAuthState.Failed
                            }
                        }
                        if (timeout is TelegramAuthState.Ready) {
                            com.telegramtv.ui.mobile.ROUTE_SERVERLESS_HOME
                        } else {
                            com.telegramtv.ui.mobile.ROUTE_SERVERLESS_LOGIN
                        }
                    }
                }
            }
        }
    }
}

const val ROUTE_LEGACY_START = "legacy_start"
const val ROUTE_SERVERLESS_LOGIN = "serverless_login"
const val ROUTE_SERVERLESS_HOME = "serverless_home"
const val ROUTE_SERVERLESS_DETAILS = "serverless_details"
const val ROUTE_SERVERLESS_PLAYER = "serverless_player"

sealed class BottomNavItem(
    val route: String,
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    object Home : BottomNavItem("home", "Home", Icons.Filled.Home, Icons.Outlined.Home)
    object Search : BottomNavItem("search", "Search", Icons.Filled.Search, Icons.Outlined.Search)
    object Downloads : BottomNavItem("downloads", "Downloads", Icons.Filled.Download, Icons.Outlined.Download)
    object Profile : BottomNavItem("profile", "Profile", Icons.Filled.Person, Icons.Outlined.Person)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileScaffold(
    startDestination: String = "dashboard" // Changed default to dashboard wrapper
) {
    val rootNavController = rememberNavController()
    val startViewModel: MobileStartViewModel = hiltViewModel()
    val resolvedRoute by startViewModel.route.collectAsState()
    val currentMode by startViewModel.appMode.collectAsState()
    val localContext = LocalContext.current
    var firstMode by remember { mutableStateOf<AppMode?>(null) }

    // Recreate the activity when the user switches AppMode from Settings so the
    // root NavHost is rebuilt with the destination for the new mode.
    LaunchedEffect(currentMode) {
        val mode = currentMode ?: return@LaunchedEffect
        val previous = firstMode
        if (previous == null) {
            firstMode = mode
        } else if (previous != mode) {
            firstMode = mode
            (localContext as? android.app.Activity)?.recreate()
        }
    }

    // Legacy launch flow keeps the previous server mode start destination.
    val actualStart = if (startDestination == ROUTE_LEGACY_START) {
        resolvedRoute
    } else {
        startDestination
    }

    if (actualStart == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    NavHost(
        navController = rootNavController,
        startDestination = actualStart,
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Server mode login screen (existing backend flow)
        composable("login") {
            MobileLoginScreen(
                onLoginSuccess = {
                    rootNavController.navigate("dashboard") {
                        popUpTo("login") { inclusive = true }
                    }
                }
            )
        }

        // 2. Server mode dashboard (tabs with Scaffold)
        composable("dashboard") {
            MainAppScreen(
                onNavigateToPlayer = { fileId ->
                    rootNavController.navigate("player/$fileId")
                },
                onLogout = {
                    rootNavController.navigate("login") {
                        popUpTo("dashboard") { inclusive = true }
                    }
                }
            )
        }

        // 3. Server mode player (true full screen)
        composable(
            route = "player/{fileId}",
            arguments = listOf(navArgument("fileId") { type = NavType.IntType })
        ) {
            MobilePlayerScreen(
                onBack = { rootNavController.popBackStack() }
            )
        }

        // 4. Serverless sign in (phone plus OTP, QR alternative)
        composable(ROUTE_SERVERLESS_LOGIN) {
            ServerlessMobileLoginScreen(
                onAuthenticated = {
                    rootNavController.navigate(ROUTE_SERVERLESS_HOME) {
                        popUpTo(ROUTE_SERVERLESS_LOGIN) { inclusive = true }
                    }
                }
            )
        }

        // 5. Serverless home with tabs (library, search, profile)
        composable(ROUTE_SERVERLESS_HOME) {
            ServerlessMobileScaffold(
                onNavigateToDetails = { localId ->
                    rootNavController.navigate("$ROUTE_SERVERLESS_DETAILS/$localId")
                },
                onNavigateToPlayer = { localId ->
                    rootNavController.navigate("$ROUTE_SERVERLESS_PLAYER/$localId")
                },
                onLoggedOut = {
                    rootNavController.navigate(ROUTE_SERVERLESS_LOGIN) {
                        popUpTo(ROUTE_SERVERLESS_HOME) { inclusive = true }
                    }
                }
            )
        }

        // 6. Serverless details
        composable(
            route = "$ROUTE_SERVERLESS_DETAILS/{localFileId}",
            arguments = listOf(navArgument("localFileId") { type = NavType.LongType })
        ) { entry ->
            val localId = entry.arguments?.getLong("localFileId") ?: 0L
            com.telegramtv.ui.serverless.ServerlessDetailsScreen(
                onPlayClick = { id, resumeMs ->
                    rootNavController.navigate("$ROUTE_SERVERLESS_PLAYER/$id?startPosition=$resumeMs")
                },
                onBackClick = { rootNavController.popBackStack() }
            )
        }

        // 7. Serverless player (same ViewModel as TV, player branch on AppMode)
        composable(
            route = "$ROUTE_SERVERLESS_PLAYER/{localFileId}?startPosition={startPosition}",
            arguments = listOf(
                navArgument("localFileId") { type = NavType.LongType },
                navArgument("startPosition") { type = NavType.LongType; defaultValue = 0L }
            )
        ) {
            MobilePlayerScreen(
                onBack = { rootNavController.popBackStack() }
            )
        }
    }
}

/**
 * Bottom tab shell for serverless mode: Library, Search, Profile/Downloads.
 * Keeps the same Material 3 expressive bottom bar as the server mode shell.
 */
@Composable
fun ServerlessMobileScaffold(
    onNavigateToDetails: (Long) -> Unit,
    onNavigateToPlayer: (Long) -> Unit,
    onLoggedOut: () -> Unit
) {
    val tabNavController = rememberNavController()
    val navBackStackEntry by tabNavController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val authViewModel: com.telegramtv.ui.serverless.ServerlessAuthViewModel = hiltViewModel()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0.dp),
        bottomBar = {
            GlassmorphismBottomNavigation(
                navController = tabNavController,
                currentRoute = currentRoute,
                items = listOf(BottomNavItem.Home, BottomNavItem.Profile)
            )
        }
    ) { innerPadding ->
        NavHost(
            navController = tabNavController,
            startDestination = BottomNavItem.Home.route,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .fillMaxSize()
        ) {
            composable(BottomNavItem.Home.route) {
                ServerlessMobileHomeScreen(
                    onPlayFile = onNavigateToPlayer,
                    onSettingsClick = {
                        tabNavController.navigate(BottomNavItem.Profile.route) {
                            launchSingleTop = true
                        }
                    },
                    onOpenDownloads = { },
                    onLogout = onLoggedOut
                )
            }
            composable(BottomNavItem.Profile.route) {
                MobileProfileScreen(
                    onLogout = { authViewModel.logout(onLoggedOut) }
                )
            }
        }
    }
}

@Composable
fun MainAppScreen(
    onNavigateToPlayer: (Int) -> Unit,
    onLogout: () -> Unit
) {
    val tabNavController = rememberNavController()
    val navBackStackEntry by tabNavController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0.dp), // Fix: Allow content to extend behind system bars
        bottomBar = {
            GlassmorphismBottomNavigation(tabNavController, currentRoute)
        }
    ) { innerPadding ->
        // Inner NavHost for Tabs
        NavHost(
            navController = tabNavController,
            startDestination = BottomNavItem.Home.route + "?folderId={folderId}&folderName={folderName}",
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .fillMaxSize()
        ) {
            composable(
                route = BottomNavItem.Home.route + "?folderId={folderId}&folderName={folderName}",
                arguments = listOf(
                    navArgument("folderId") {
                        type = NavType.IntType
                        defaultValue = -1 // Use -1 to represent null/root
                    },
                    navArgument("folderName") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) {
                MobileHomeScreen(
                    onPlayFile = onNavigateToPlayer,
                    onLogout = onLogout,
                    onSearchClick = {
                        tabNavController.navigate(BottomNavItem.Search.route) {
                            popUpTo(tabNavController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
            composable(BottomNavItem.Search.route) {
                com.telegramtv.ui.mobile.search.MobileSearchScreen(
                    onPlayFile = onNavigateToPlayer,
                    onGoToFolder = { folderId, folderName ->
                         tabNavController.navigate(BottomNavItem.Home.route + "?folderId=$folderId&folderName=$folderName") {
                            popUpTo(tabNavController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
            composable(BottomNavItem.Downloads.route) {
                com.telegramtv.ui.mobile.downloads.MobileDownloadsScreen()
            }
            composable(BottomNavItem.Profile.route) {
                MobileProfileScreen(
                    onLogout = onLogout
                )
            }
        }
    }
}

@Composable
fun GlassmorphismBottomNavigation(
    navController: NavHostController,
    currentRoute: String?,
    items: List<BottomNavItem> = listOf(
        BottomNavItem.Home,
        BottomNavItem.Search,
        BottomNavItem.Downloads,
        BottomNavItem.Profile
    )
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        tonalElevation = 0.dp,
        modifier = Modifier
    ) {
        items.forEach { item ->
            val isSelected = currentRoute?.startsWith(item.route) == true
            NavigationBarItem(
                selected = isSelected,
                onClick = {
                    navController.navigate(item.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = {
                    Icon(
                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.title,
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                label = {
                    Text(
                        text = item.title,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                )
            )
        }
    }
}
