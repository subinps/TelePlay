package com.telegramtv.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.telegramtv.data.repository.AuthRepository
import com.telegramtv.data.repository.SettingsRepository
import com.telegramtv.serverless.mode.AppMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.telegramtv.ui.auth.LoginScreen
import com.telegramtv.ui.browse.FolderScreen
import com.telegramtv.ui.details.DetailsScreen
import com.telegramtv.ui.home.HomeScreen
import com.telegramtv.ui.player.PlayerScreen
import com.telegramtv.ui.search.SearchScreen
import com.telegramtv.ui.serverless.ServerlessDetailsScreen
import com.telegramtv.ui.serverless.ServerlessHomeScreen
import com.telegramtv.ui.serverless.ServerlessLoginScreen
import com.telegramtv.ui.serverless.ServerlessSettingsScreen
import com.telegramtv.ui.settings.SettingsScreen

/**
 * Main navigation graph for Android TV.
 *
 * The graph branches on the persisted [AppMode]:
 * - SERVER keeps the existing backend flow (login via backend code -> home).
 * - SERVERLESS starts at [Screen.ServerlessLogin] (TV QR + phone fallback) and
 *   uses the Room backed serverless library and Telegram streaming player.
 *
 * Settings stays reachable from both modes so the user can switch back without
 * reinstalling.
 */
@Composable
fun NavGraph(
    navController: NavHostController,
    authRepository: AuthRepository,
    settingsRepository: SettingsRepository,
    startMode: AppMode = AppMode.SERVER
) {
    val appMode by settingsRepository.appMode.collectAsState(initial = startMode)
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    // Load the per-user home destination once, before composing the NavHost.
    var resolvedStart by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        resolvedStart = when {
            startMode == AppMode.SERVERLESS -> Screen.ServerlessLogin.route
            authRepository.isLoggedIn.first() -> Screen.Home.route
            else -> Screen.Login.route
        }
    }

    // React to an in-app mode switch (Settings) by recreating the activity so
    // the NavHost start destination matches the new mode; MainActivity reads
    // AppMode synchronously before composing the graph.
    var lastObservedMode by remember { mutableStateOf(startMode) }
    LaunchedEffect(appMode) {
        if (appMode != lastObservedMode) {
            lastObservedMode = appMode
            (context as? android.app.Activity)?.recreate()
        }
    }

    // Wait for the resolved start route before creating the graph; the
    // NavHost startDestination must be stable for the lifetime of the host.
    if (resolvedStart == null) return

    NavHost(
        navController = navController,
        startDestination = resolvedStart!!
    ) {
        // ---- Server mode login ----
        composable(Screen.Login.route) {
            LoginScreen(
                onLoginSuccess = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                }
            )
        }

        // ---- Serverless sign in (TV QR, phone fallback) ----
        composable(Screen.ServerlessLogin.route) {
            ServerlessLoginScreen(
                onAuthenticated = {
                    navController.navigate(Screen.ServerlessHome.route) {
                        popUpTo(Screen.ServerlessLogin.route) { inclusive = true }
                    }
                },
                onSwitchToServerMode = {
                    // Persist SERVER so the mode observer recreates the activity
                    // at the server start destination; navigate now as well so
                    // the switch is immediate even before recreation.
                    scope.launch {
                        settingsRepository.setAppMode(AppMode.SERVER)
                    }
                    navController.navigate(Screen.Login.route) {
                        popUpTo(Screen.ServerlessLogin.route) { inclusive = true }
                    }
                }
            )
        }

        // ---- Serverless library home ----
        composable(Screen.ServerlessHome.route) {
            ServerlessHomeScreen(
                onPlayFile = { localId ->
                    navController.navigate(Screen.ServerlessPlayer.createRoute(localId))
                },
                onOpenDetails = { localId ->
                    navController.navigate(Screen.ServerlessDetails.createRoute(localId))
                },
                onSettingsClick = {
                    navController.navigate(Screen.Settings.route)
                },
                onLogout = {
                    navController.navigate(Screen.ServerlessLogin.route) {
                        popUpTo(Screen.ServerlessHome.route) { inclusive = true }
                    }
                }
            )
        }

        // ---- Serverless item details ----
        composable(
            route = Screen.ServerlessDetails.route,
            arguments = listOf(navArgument("localFileId") { type = NavType.LongType })
        ) { backStackEntry ->
            val localFileId = backStackEntry.arguments?.getLong("localFileId") ?: return@composable
            ServerlessDetailsScreen(
                onPlayClick = { id, resumePosition ->
                    navController.navigate(Screen.ServerlessPlayer.createRoute(id, resumePosition))
                },
                onBackClick = { navController.popBackStack() }
            )
        }

        // ---- Serverless player ----
        composable(
            route = Screen.ServerlessPlayer.route,
            arguments = listOf(
                navArgument("localFileId") { type = NavType.LongType },
                navArgument("startPosition") { type = NavType.LongType; defaultValue = 0L }
            )
        ) {
            PlayerScreen(onBackClick = { navController.popBackStack() })
        }

        // ---- Server mode home ----
        composable(Screen.Home.route) {
            HomeScreen(
                onFileClick = { fileId ->
                    navController.navigate(Screen.Details.createRoute(fileId))
                },
                onFolderClick = { folderId ->
                    navController.navigate(Screen.Folder.createRoute(folderId))
                },
                onSearchClick = {
                    navController.navigate(Screen.Search.route)
                },
                onSettingsClick = {
                    navController.navigate(Screen.Settings.route)
                }
            )
        }

        // ---- Server mode folder ----
        composable(
            route = Screen.Folder.route,
            arguments = listOf(
                navArgument("folderId") { type = NavType.IntType }
            )
        ) {
            FolderScreen(
                onFileClick = { fileId ->
                    navController.navigate(Screen.Details.createRoute(fileId))
                },
                onFolderClick = { subFolderId ->
                    navController.navigate(Screen.Folder.createRoute(subFolderId))
                },
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }

        // ---- Server mode details ----
        composable(
            route = Screen.Details.route,
            arguments = listOf(
                navArgument("fileId") { type = NavType.IntType }
            )
        ) { backStackEntry ->
            val fileId = backStackEntry.arguments?.getInt("fileId") ?: return@composable
            DetailsScreen(
                fileId = fileId,
                onPlayClick = { id, resumePosition ->
                    navController.navigate(Screen.Player.createRoute(id, resumePosition))
                },
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }

        // ---- Server mode player ----
        composable(
            route = Screen.Player.route,
            arguments = listOf(
                navArgument("fileId") { type = NavType.IntType },
                navArgument("startPosition") { type = NavType.LongType; defaultValue = 0L }
            )
        ) {
            PlayerScreen(
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }

        // ---- Server mode search ----
        composable(Screen.Search.route) {
            SearchScreen(
                onFileClick = { fileId ->
                    navController.navigate(Screen.Details.createRoute(fileId))
                },
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }

        // ---- Settings (shared) ----
        composable(Screen.Settings.route) {
            if (appMode == AppMode.SERVERLESS) {
                ServerlessSettingsScreen(
                    onBackClick = { navController.popBackStack() },
                    onLoggedOut = {
                        navController.navigate(Screen.ServerlessLogin.route) {
                            popUpTo(Screen.ServerlessHome.route) { inclusive = true }
                        }
                    }
                )
            } else {
                SettingsScreen(
                    onBackClick = {
                        navController.popBackStack()
                    },
                    onLogout = {
                        navController.navigate(Screen.Login.route) {
                            popUpTo(Screen.Home.route) { inclusive = true }
                        }
                    }
                )
            }
        }
    }
}
