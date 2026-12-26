package com.telegramtv.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.telegramtv.data.repository.AuthRepository
import com.telegramtv.data.repository.SettingsRepository
import com.telegramtv.serverless.mode.AppMode
import com.telegramtv.ui.navigation.NavGraph
import com.telegramtv.ui.theme.TelePlayTheme
import com.telegramtv.ui.theme.TVBackground
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.runBlocking

/**
 * Main Activity for TelePlay.
 * Serves as the entry point and hosts the Compose navigation.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var authRepository: AuthRepository

    @Inject
    lateinit var settingsRepository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Snapshot the persisted mode before the graph is built. The graph
        // still observes the mode flow live for in-app switches.
        val startMode = runBlocking { settingsRepository.getAppMode() }

        setContent {
            TelePlayTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = TVBackground
                ) {
                    val navController = rememberNavController()
                    NavGraph(
                        navController = navController,
                        authRepository = authRepository,
                        settingsRepository = settingsRepository,
                        startMode = startMode
                    )
                }
            }
        }
    }
}
