package com.telegramtv.ui.serverless

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.telegramtv.serverless.auth.TelegramAuthState
import com.telegramtv.serverless.mode.AppMode
import com.telegramtv.serverless.settings.ServerlessSettingsViewModel
import com.telegramtv.ui.settings.ServerlessSettingsSection
import com.telegramtv.ui.theme.TVBackground
import com.telegramtv.ui.theme.TVError
import com.telegramtv.ui.theme.TVPrimary
import com.telegramtv.ui.theme.TVSuccess
import com.telegramtv.ui.theme.TVSurface
import com.telegramtv.ui.theme.TVTextPrimary
import com.telegramtv.ui.theme.TVTextSecondary

/**
 * Serverless settings destination for TV.
 *
 * Reuses [ServerlessSettingsSection] for mode switch and API credentials, adds
 * the signed in Telegram account card and a Telegram logout action.
 */
@Composable
fun ServerlessSettingsScreen(
    onBackClick: () -> Unit,
    onLoggedOut: () -> Unit,
    serverlessViewModel: ServerlessSettingsViewModel = hiltViewModel(),
    authViewModel: ServerlessAuthViewModel = hiltViewModel()
) {
    val settingsState by serverlessViewModel.uiState.collectAsState()
    val authState by authViewModel.uiState.collectAsState()
    var logoutRequested by remember { mutableStateOf(false) }

    LaunchedEffect(authState.authState) {
        if (logoutRequested && authState.authState is TelegramAuthState.Closed) {
            logoutRequested = false
            onLoggedOut()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(TVBackground, TVSurface, TVBackground))
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 64.dp, vertical = 40.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = TVTextPrimary
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Serverless settings",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TVTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .align(Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                TelegramAccountCard(
                    authState = authState.authState,
                    onLogout = {
                        logoutRequested = true
                        authViewModel.logout()
                    }
                )

                ServerlessSettingsSection(
                    state = settingsState,
                    onSelectMode = { serverlessViewModel.selectAppMode(it) },
                    onApiIdChange = { serverlessViewModel.onApiIdChange(it) },
                    onApiHashChange = { serverlessViewModel.onApiHashChange(it) },
                    onToggleHashVisibility = { serverlessViewModel.toggleApiHashVisibility() },
                    onSaveCredentials = { serverlessViewModel.saveCredentials() },
                    onUseSavedMessages = { serverlessViewModel.useSavedMessages() },
                    onClear = { serverlessViewModel.clearServerlessSettings() }
                )
            }
        }
    }
}

@Composable
private fun TelegramAccountCard(
    authState: TelegramAuthState,
    onLogout: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TVSurface, RoundedCornerShape(20.dp))
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(20.dp))
            .padding(20.dp)
    ) {
        Text(
            text = "TELEGRAM ACCOUNT",
            style = MaterialTheme.typography.labelMedium,
            color = TVPrimary,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .background(TVPrimary.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.AccountCircle, contentDescription = null, tint = TVPrimary)
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    val profile = (authState as? TelegramAuthState.Ready)?.profile
                    Text(
                        text = profile?.displayName ?: when (authState) {
                            is TelegramAuthState.Failed -> "Telegram engine unavailable"
                            else -> "Not signed in"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = TVTextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when (authState) {
                            is TelegramAuthState.Ready -> buildString {
                                append("Signed in as Telegram user ${profile?.telegramUserId ?: 0}")
                                profile?.username?.let { append("  ·  @$it") }
                            }
                            is TelegramAuthState.Failed -> authState.message
                            else -> "Sign in from the serverless login screen"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (authState is TelegramAuthState.Failed) TVError else TVTextSecondary
                    )
                }
            }
            if (authState is TelegramAuthState.Ready) {
                OutlinedButton(
                    onClick = onLogout,
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(Icons.Default.Logout, contentDescription = null, tint = TVError, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Log out of Telegram", color = TVError)
                }
            }
        }
        if (authState is TelegramAuthState.Ready) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Logging out calls Telegram logOut, closes the embedded client and deletes the local session database and encryption key.",
                style = MaterialTheme.typography.bodySmall,
                color = TVTextSecondary
            )
        }
    }
}
