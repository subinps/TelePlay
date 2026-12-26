package com.telegramtv.ui.serverless

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.telegramtv.serverless.auth.TelegramAuthState
import com.telegramtv.serverless.library.LocalWatchProgress
import com.telegramtv.serverless.library.ServerlessFile
import com.telegramtv.serverless.library.ServerlessFolder
import com.telegramtv.ui.theme.MobileBackground
import com.telegramtv.ui.theme.MobilePrimary
import com.telegramtv.ui.theme.MobileSecondary
import com.telegramtv.ui.theme.MobileSurface
import com.telegramtv.ui.theme.MobileTextPrimary
import com.telegramtv.ui.theme.MobileTextSecondary

/**
 * Serverless Telegram sign in for phones.
 *
 * One screen covers every TDLib step: API credentials if the user has not
 * entered them yet, phone number, login code, two step verification and the
 * QR alternative. Expressive Material 3 layout with 24 dp shapes, a single
 * violet accent and progressive disclosure (only the active step is shown).
 */
@Composable
fun ServerlessMobileLoginScreen(
    onAuthenticated: () -> Unit,
    isRestoring: Boolean = false,
    viewModel: ServerlessAuthViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var showQrAlternative by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.start()
    }

    LaunchedEffect(uiState.isReady) {
        if (uiState.isReady) onAuthenticated()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(MobilePrimary.copy(alpha = 0.22f), MobileBackground, MobileBackground)
                )
            )
    ) {
        if (isRestoring) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Restoring your Telegram session...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MobileTextSecondary
                )
            }
            return@Box
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(24.dp))
            MobileServerlessHeader()

            Spacer(modifier = Modifier.height(20.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                when {
                    uiState.needsCredentials -> MobileCredentialsStep(
                        uiState = uiState,
                        onApiIdChange = viewModel::onApiIdChange,
                        onApiHashChange = viewModel::onApiHashChange,
                        onToggleVisibility = viewModel::toggleApiHashVisibility,
                        onSave = viewModel::saveCredentialsAndConnect
                    )

                    uiState.showProgress -> MobileProgressStep(
                        label = when (uiState.authState) {
                            is TelegramAuthState.WaitTdlibParameters -> "Starting Telegram engine..."
                            else -> "Connecting to Telegram..."
                        }
                    )

                    uiState.authState is TelegramAuthState.Failed -> MobileFailureStep(
                        message = (uiState.authState as TelegramAuthState.Failed).message,
                        onRetry = viewModel::retry,
                        onEditCredentials = viewModel::editCredentials
                    )

                    showQrAlternative || uiState.authState is TelegramAuthState.WaitOtherDeviceConfirmation -> {
                        MobileQrStep(
                            uiState = uiState,
                            onRefresh = viewModel::refreshQrToken,
                            onBackToPhone = {
                                showQrAlternative = false
                                viewModel.switchToPhone()
                            }
                        )
                    }

                    else -> MobilePhoneStep(
                        uiState = uiState,
                        onPhoneChange = viewModel::onPhoneChange,
                        onCodeChange = viewModel::onCodeChange,
                        onPasswordChange = viewModel::onPasswordChange,
                        onSubmitPhone = viewModel::submitPhone,
                        onSubmitCode = viewModel::submitCode,
                        onSubmitPassword = viewModel::submitPassword,
                        onUseQr = {
                            showQrAlternative = true
                            viewModel.requestQrLogin()
                        }
                    )
                }
            }

            uiState.error?.let { message ->
                MobileErrorCard(message)
                Spacer(modifier = Modifier.height(12.dp))
            }

            Text(
                text = "Credentials stay on this device. Signing in gives TelePlay access to this Telegram account until you log out.",
                style = MaterialTheme.typography.bodySmall,
                color = MobileTextSecondary.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp)
            )
        }
    }
}

@Composable
private fun MobileServerlessHeader() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(
                text = "TelePlay",
                style = MaterialTheme.typography.headlineSmall,
                color = MobileTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Telegram, inside the app",
                style = MaterialTheme.typography.bodySmall,
                color = MobileTextSecondary
            )
        }
    }
}

@Composable
private fun MobileProgressStep(label: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 4.dp,
            modifier = Modifier.size(56.dp)
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(text = label, style = MaterialTheme.typography.titleMedium, color = MobileTextPrimary)
    }
}

@Composable
private fun MobileFailureStep(
    message: String,
    onRetry: () -> Unit,
    onEditCredentials: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MobileSurface, RoundedCornerShape(24.dp))
            .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(52.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Could not start Telegram",
            style = MaterialTheme.typography.titleLarge,
            color = MobileTextPrimary,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MobileTextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(22.dp))
        Button(
            onClick = onRetry,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Try again", fontWeight = FontWeight.SemiBold)
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onEditCredentials,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Edit API credentials")
        }
    }
}

@Composable
private fun MobileCredentialsStep(
    uiState: ServerlessAuthUiState,
    onApiIdChange: (String) -> Unit,
    onApiHashChange: (String) -> Unit,
    onToggleVisibility: () -> Unit,
    onSave: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Connect your Telegram account",
            style = MaterialTheme.typography.headlineMedium,
            color = MobileTextPrimary,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Enter the API ID and API hash from your application at my.telegram.org. They are stored only on this phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MobileTextSecondary
        )
        OutlinedTextField(
            value = uiState.apiIdInput,
            onValueChange = onApiIdChange,
            label = { Text("API ID") },
            placeholder = { Text("12345678") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = uiState.apiHashInput,
            onValueChange = onApiHashChange,
            label = { Text("API hash") },
            placeholder = { Text("32 hexadecimal characters") },
            singleLine = true,
            visualTransformation = if (uiState.apiHashVisible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                IconButton(onClick = onToggleVisibility) {
                    Icon(
                        imageVector = if (uiState.apiHashVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (uiState.apiHashVisible) "Hide API hash" else "Show API hash"
                    )
                }
            },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(4.dp))
        Button(
            onClick = onSave,
            enabled = !uiState.isSavingCredentials &&
                uiState.apiIdInput.isNotBlank() &&
                uiState.apiHashInput.isNotBlank(),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
        ) {
            Text(
                text = if (uiState.isSavingCredentials) "Saving..." else "Save and continue",
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
        }
    }
}

@Composable
private fun MobilePhoneStep(
    uiState: ServerlessAuthUiState,
    onPhoneChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSubmitPhone: () -> Unit,
    onSubmitCode: () -> Unit,
    onSubmitPassword: () -> Unit,
    onUseQr: () -> Unit
) {
    val authState = uiState.authState
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MobileSurface, RoundedCornerShape(24.dp))
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        when (authState) {
            is TelegramAuthState.WaitCode -> {
                MobileStepTitle(
                    icon = Icons.Default.PhoneAndroid,
                    title = "Enter the login code",
                    subtitle = "Telegram sent a code to your Telegram app or by SMS."
                )
                OutlinedTextField(
                    value = uiState.codeInput,
                    onValueChange = onCodeChange,
                    label = { Text("Login code") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                MobilePrimaryButton(
                    text = if (uiState.isBusy) "Verifying..." else "Verify code",
                    onClick = onSubmitCode,
                    enabled = !uiState.isBusy
                )
            }
            is TelegramAuthState.WaitPassword -> {
                MobileStepTitle(
                    icon = Icons.Default.Lock,
                    title = "Two step verification",
                    subtitle = "Enter the password that protects your Telegram account."
                )
                OutlinedTextField(
                    value = uiState.passwordInput,
                    onValueChange = onPasswordChange,
                    label = { Text("Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                MobilePrimaryButton(
                    text = if (uiState.isBusy) "Checking..." else "Submit password",
                    onClick = onSubmitPassword,
                    enabled = !uiState.isBusy
                )
            }
            else -> {
                MobileStepTitle(
                    icon = Icons.Default.PhoneAndroid,
                    title = "Sign in with your phone",
                    subtitle = "Use the international format, for example +15551234567."
                )
                OutlinedTextField(
                    value = uiState.phoneInput,
                    onValueChange = onPhoneChange,
                    label = { Text("Phone number") },
                    placeholder = { Text("+15551234567") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                MobilePrimaryButton(
                    text = if (uiState.isBusy) "Sending..." else "Send code",
                    onClick = onSubmitPhone,
                    enabled = !uiState.isBusy
                )
            }
        }
        TextButton(
            onClick = onUseQr,
            enabled = !uiState.isBusy,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Sign in on another device with QR instead")
        }
    }
}

@Composable
private fun MobileQrStep(
    uiState: ServerlessAuthUiState,
    onRefresh: () -> Unit,
    onBackToPhone: () -> Unit
) {
    val token = uiState.qrToken
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MobileSurface, RoundedCornerShape(24.dp))
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MobileStepTitle(
            icon = Icons.Default.QrCode2,
            title = "Scan with your phone",
            subtitle = "In Telegram open Settings > Devices > Link Desktop Device, then scan this code."
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (token != null) {
            TelegramQrCode(content = token.url, size = 240.dp, pixelSize = 720)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = token.url,
                style = MaterialTheme.typography.bodySmall,
                color = MobileTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onRefresh,
                enabled = !uiState.isBusy,
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (uiState.isBusy) "Refreshing..." else "New QR code")
            }
        } else {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(12.dp))
            Text("Requesting a QR code...", style = MaterialTheme.typography.bodyMedium, color = MobileTextSecondary)
        }
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(onClick = onBackToPhone) {
            Text("Use phone and code instead")
        }
    }
}

@Composable
private fun MobileStepTitle(icon: ImageVector, title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MobileTextPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MobileTextSecondary
            )
        }
    }
}

@Composable
private fun MobilePrimaryButton(text: String, onClick: () -> Unit, enabled: Boolean) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
}

@Composable
private fun MobileErrorCard(message: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(text = message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

/**
 * Serverless mobile library home. Mirrors the phone home layout: header with
 * greeting, continue watching, recently added, folders, file list, pull to
 * refresh style sync and an upload FAB.
 */
@Composable
fun ServerlessMobileHomeScreen(
    onPlayFile: (Long) -> Unit,
    onSettingsClick: () -> Unit,
    onOpenDownloads: () -> Unit,
    onLogout: () -> Unit,
    viewModel: ServerlessLibraryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val uploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.uploadFromUri(uri)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileBackground)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 16.dp, bottom = 110.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(MobilePrimary.copy(alpha = 0.35f), MobileBackground)
                            )
                        )
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Serverless Library",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MobileTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = uiState.storageChatTitle.ifBlank { "Saved Messages" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MobileTextSecondary
                            )
                        }
                        Row {
                            IconButton(onClick = viewModel::syncNow, enabled = !uiState.isSyncing) {
                                if (uiState.isSyncing) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(Icons.Default.Sync, contentDescription = "Sync from Telegram", tint = MobileTextPrimary)
                                }
                            }
                            IconButton(onClick = onSettingsClick) {
                                Icon(Icons.Default.Settings, contentDescription = "Settings", tint = MobileTextPrimary)
                            }
                            IconButton(onClick = { viewModel.logout(onLogout) }) {
                                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Log out of Telegram", tint = MobileTextPrimary)
                            }
                        }
                    }
                }
            }

            uiState.error?.let { message ->
                item {
                    MobileInlineBanner(
                        text = message,
                        icon = Icons.Default.ErrorOutline,
                        color = MaterialTheme.colorScheme.error,
                        onClick = viewModel::clearMessage
                    )
                }
            }
            uiState.syncSummary?.let { message ->
                item {
                    MobileInlineBanner(
                        text = message,
                        icon = Icons.Default.CheckCircle,
                        color = MobileSecondary,
                        onClick = viewModel::clearMessage
                    )
                }
            }
            uiState.uploadProgress?.let { progress ->
                item {
                    MobileInlineBanner(
                        text = if (progress.isCopying) {
                            "Preparing ${progress.fileName}..."
                        } else {
                            "Uploading ${progress.fileName} to Telegram..."
                        },
                        icon = Icons.Default.CloudDownload,
                        color = MaterialTheme.colorScheme.primary,
                        onClick = null
                    )
                }
            }

            if (uiState.isLoading) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 80.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("Loading your library...", color = MobileTextSecondary)
                    }
                }
            } else if (uiState.isEmpty) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 60.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(88.dp)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Text(
                            text = "Your serverless library is empty",
                            style = MaterialTheme.typography.titleLarge,
                            color = MobileTextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Sync to read files already in your Saved Messages or storage channel, or upload from this phone.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MobileTextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = viewModel::syncNow, shape = RoundedCornerShape(16.dp)) {
                                Text("Sync now")
                            }
                            OutlinedButton(
                                onClick = { uploadLauncher.launch(arrayOf("*/*")) },
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text("Upload")
                            }
                        }
                    }
                }
            } else {
                if (uiState.continueWatching.isNotEmpty()) {
                    item { MobileSectionTitle("Continue watching") }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(uiState.continueWatching, key = { it.id }) { file ->
                                ServerlessMobileContinueCard(
                                    file = file,
                                    progress = uiState.progressByFileId[file.id],
                                    onClick = { onPlayFile(file.id) }
                                )
                            }
                        }
                    }
                }

                if (uiState.recentlyAdded.isNotEmpty()) {
                    item { MobileSectionTitle("Recently added") }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(uiState.recentlyAdded, key = { it.id }) { file ->
                                ServerlessMobileRecentCard(
                                    file = file,
                                    onClick = { if (file.isPlayable) onPlayFile(file.id) }
                                )
                            }
                        }
                    }
                }

                if (uiState.folders.isNotEmpty()) {
                    item { MobileSectionTitle("Folders") }
                    items(uiState.folders, key = { "folder_${it.id}" }) { folder ->
                        MobileFolderRow(folder = folder)
                    }
                }

                if (uiState.files.isNotEmpty()) {
                    item { MobileSectionTitle("All files") }
                    items(uiState.files, key = { "file_${it.id}" }) { file ->
                        MobileFileRow(
                            file = file,
                            onClick = { onPlayFile(file.id) }
                        )
                    }
                }
            }
        }

        // Upload FAB, bottom end
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(20.dp)
        ) {
            Button(
                onClick = { uploadLauncher.launch(arrayOf("*/*")) },
                enabled = uiState.uploadProgress == null,
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(64.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Upload file to Telegram", modifier = Modifier.size(30.dp))
            }
        }
    }
}

@Composable
private fun MobileSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MobileTextPrimary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp)
    )
}

@Composable
private fun MobileInlineBanner(
    text: String,
    icon: ImageVector,
    color: Color,
    onClick: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
            .then(
                if (onClick != null) {
                    Modifier.padding(0.dp)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = color, modifier = Modifier.weight(1f))
        if (onClick != null) {
            TextButton(onClick = onClick) {
                Text("Dismiss", color = color)
            }
        }
    }
}

@Composable
private fun ServerlessMobileContinueCard(
    file: ServerlessFile,
    progress: LocalWatchProgress?,
    onClick: () -> Unit
) {
    val fraction = progress?.let { p ->
        val duration = p.durationSeconds ?: file.ref.durationSeconds
        if (duration != null && duration > 0) (p.positionSeconds.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
    } ?: 0f

    Column(
        modifier = Modifier
            .width(240.dp)
            .background(MobileSurface, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = fileTypeIcon(file),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = file.ref.fileName,
            style = MaterialTheme.typography.bodyMedium,
            color = MobileTextPrimary,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (fraction > 0f) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = Color.White.copy(alpha = 0.1f)
            )
        }
    }
}

@Composable
private fun ServerlessMobileRecentCard(file: ServerlessFile, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(140.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(MobileSurface, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = fileTypeIcon(file),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = file.ref.fileName,
            style = MaterialTheme.typography.bodySmall,
            color = MobileTextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MobileFolderRow(folder: ServerlessFolder) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .background(MobileSurface, RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(text = folder.name, style = MaterialTheme.typography.bodyLarge, color = MobileTextPrimary)
    }
}

@Composable
private fun MobileFileRow(file: ServerlessFile, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .background(MobileSurface, RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = fileTypeIcon(file),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(26.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.ref.fileName,
                style = MaterialTheme.typography.bodyLarge,
                color = MobileTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatSizeCompact(file.ref.sizeBytes),
                style = MaterialTheme.typography.bodySmall,
                color = MobileTextSecondary
            )
        }
        IconButton(onClick = onClick) {
            Icon(Icons.Default.Movie, contentDescription = "Play ${file.ref.fileName}", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

private fun fileTypeIcon(file: ServerlessFile): ImageVector = when {
    file.isVideo -> Icons.Default.Movie
    file.isAudio -> Icons.Default.Audiotrack
    else -> Icons.Default.Movie
}

private fun formatSizeCompact(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var index = 0
    while (value >= 1024.0 && index < units.lastIndex) {
        value /= 1024.0
        index++
    }
    return String.format("%.1f %s", value, units[index])
}
