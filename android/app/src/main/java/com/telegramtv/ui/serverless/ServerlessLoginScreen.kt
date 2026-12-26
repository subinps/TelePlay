package com.telegramtv.ui.serverless

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.telegramtv.serverless.auth.TelegramAuthState
import com.telegramtv.ui.theme.TVError
import com.telegramtv.ui.theme.TVFocusRing
import com.telegramtv.ui.theme.TVBackground
import com.telegramtv.ui.theme.TVPrimary
import com.telegramtv.ui.theme.TVPrimaryLight
import com.telegramtv.ui.theme.TVSecondary
import com.telegramtv.ui.theme.TVSuccess
import com.telegramtv.ui.theme.TVSurface
import com.telegramtv.ui.theme.TVSurfaceVariant
import com.telegramtv.ui.theme.TVTextDisabled
import com.telegramtv.ui.theme.TVTextPrimary
import com.telegramtv.ui.theme.TVTextSecondary

/**
 * Serverless Telegram sign in for Android TV.
 *
 * Primary path is QR login: TDLib issues a `tg://login?token=...` link, the
 * screen draws it as a QR code, and the user confirms on their phone with
 * Telegram. A D-pad friendly phone plus code fallback is also available for
 * TVs with a remote keyboard. No credentials are bundled; the user enters
 * their own API ID and API hash from my.telegram.org once.
 *
 * Layout uses 5 percent overscan safe margins at 1920x1080 (48 dp sides,
 * 28 dp top and bottom) and large 24 dp rounded surfaces for 10 foot viewing.
 */
@Composable
fun ServerlessLoginScreen(
    onAuthenticated: () -> Unit,
    onSwitchToServerMode: () -> Unit,
    viewModel: ServerlessAuthViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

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
                    colors = listOf(TVBackground, TVSurface, TVBackground)
                )
            )
    ) {
        // Soft accent glow behind the QR card for an expressive, media first look.
        Box(
            modifier = Modifier
                .size(520.dp)
                .align(Alignment.Center)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            TVPrimary.copy(alpha = 0.16f),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ServerlessTvHeader()

            Spacer(modifier = Modifier.height(20.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                when {
                    uiState.needsCredentials -> TvCredentialsPanel(
                        uiState = uiState,
                        onApiIdChange = viewModel::onApiIdChange,
                        onApiHashChange = viewModel::onApiHashChange,
                        onToggleVisibility = viewModel::toggleApiHashVisibility,
                        onSave = viewModel::saveCredentialsAndConnect,
                        onSwitchToServer = onSwitchToServerMode
                    )

                    uiState.showProgress -> TvProgressPanel(
                        label = when (uiState.authState) {
                            is TelegramAuthState.WaitTdlibParameters -> "Starting Telegram engine..."
                            else -> "Connecting to Telegram..."
                        }
                    )

                    uiState.authState is TelegramAuthState.Failed -> TvFailurePanel(
                        message = (uiState.authState as TelegramAuthState.Failed).message,
                        onRetry = viewModel::retry,
                        onEditCredentials = viewModel::editCredentials,
                        onSwitchToServer = onSwitchToServerMode
                    )

                    uiState.authState is TelegramAuthState.ReadyToSubmitPhone &&
                        !uiState.tvUsePhoneFallback -> TvQrIntroPanel(
                        onRequestQr = viewModel::requestQrLogin,
                        onUsePhone = { viewModel.setTvUsePhoneFallback(true) },
                        onSwitchToServer = onSwitchToServerMode
                    )
                    uiState.authState is TelegramAuthState.WaitOtherDeviceConfirmation &&
                        !uiState.tvUsePhoneFallback -> TvQrPanel(
                        uiState = uiState,
                        onRefresh = viewModel::refreshQrToken,
                        onUsePhone = viewModel::switchToPhone,
                        onSwitchToServer = onSwitchToServerMode
                    )

                    uiState.authState is TelegramAuthState.WaitCode ||
                        uiState.authState is TelegramAuthState.WaitPassword ||
                        uiState.authState is TelegramAuthState.ReadyToSubmitPhone ||
                        uiState.authState is TelegramAuthState.WaitOtherDeviceConfirmation -> TvPhonePanel(
                        uiState = uiState,
                        onPhoneChange = viewModel::onPhoneChange,
                        onCodeChange = viewModel::onCodeChange,
                        onPasswordChange = viewModel::onPasswordChange,
                        onSubmitPhone = viewModel::submitPhone,
                        onSubmitCode = viewModel::submitCode,
                        onSubmitPassword = viewModel::submitPassword,
                        onRequestQr = {
                            viewModel.setTvUsePhoneFallback(false)
                            viewModel.requestQrLogin()
                        },
                        onSwitchToServer = onSwitchToServerMode
                    )

                    else -> TvProgressPanel(label = "Checking Telegram session...")
                }
            }

            if (!uiState.needsCredentials && uiState.authState !is TelegramAuthState.Failed) {
                Spacer(modifier = Modifier.height(12.dp))
                TvTextButton(
                    text = "Use TelePlay server instead",
                    onClick = onSwitchToServerMode
                )
            }
        }
    }
}

@Composable
private fun ServerlessTvHeader() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .background(TVPrimary.copy(alpha = 0.14f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = com.telegramtv.R.drawable.app_logo),
                contentDescription = null,
                modifier = Modifier.size(34.dp),
                contentScale = ContentScale.Fit
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(
                text = "TelePlay",
                style = MaterialTheme.typography.headlineMedium,
                color = TVTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Serverless mode  ·  Telegram inside the app",
                style = MaterialTheme.typography.bodySmall,
                color = TVTextSecondary
            )
        }
    }
}

@Composable
private fun TvProgressPanel(label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(
            color = TVPrimary,
            strokeWidth = 5.dp,
            trackColor = TVPrimary.copy(alpha = 0.14f),
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge,
            color = TVTextPrimary
        )
    }
}

@Composable
private fun TvFailurePanel(
    message: String,
    onRetry: () -> Unit,
    onEditCredentials: () -> Unit,
    onSwitchToServer: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(max = 820.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(TVSurface.copy(alpha = 0.92f))
            .border(1.dp, TVError.copy(alpha = 0.35f), RoundedCornerShape(28.dp))
            .padding(horizontal = 40.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .background(TVError.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = TVError,
                modifier = Modifier.size(38.dp)
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "Could not start Telegram",
            style = MaterialTheme.typography.headlineSmall,
            color = TVTextPrimary,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = TVTextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(26.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ExpressiveTvButton(
                text = "Try again",
                icon = Icons.Default.Refresh,
                onClick = onRetry,
                isPrimary = true
            )
            ExpressiveTvButton(
                text = "Edit credentials",
                icon = Icons.Default.Lock,
                onClick = onEditCredentials
            )
            ExpressiveTvButton(
                text = "Server mode",
                icon = Icons.Default.Info,
                onClick = onSwitchToServer
            )
        }
    }
}

@Composable
private fun TvQrIntroPanel(
    onRequestQr: () -> Unit,
    onUsePhone: () -> Unit,
    onSwitchToServer: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    Column(
        modifier = Modifier
            .widthIn(max = 760.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(TVSurface.copy(alpha = 0.94f))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(28.dp))
            .padding(horizontal = 40.dp, vertical = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .background(TVPrimary.copy(alpha = 0.14f), RoundedCornerShape(30.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.QrCode2,
                contentDescription = null,
                tint = TVPrimaryLight,
                modifier = Modifier.size(52.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Sign in with Telegram on your phone",
            style = MaterialTheme.typography.headlineSmall,
            color = TVTextPrimary,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "TelePlay shows a QR code. Scan it in Telegram under Settings > Devices > Link Desktop Device, then confirm on your phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = TVTextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(26.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ExpressiveTvButton(
                text = "Show QR code",
                icon = Icons.Default.QrCode2,
                onClick = onRequestQr,
                isPrimary = true,
                modifier = Modifier.focusRequester(focusRequester)
            )
            ExpressiveTvButton(
                text = "Phone and code",
                icon = Icons.Default.PhoneAndroid,
                onClick = onUsePhone
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        SafetyNote()
    }
    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: Throwable) {
        }
    }
}

@Composable
private fun TvQrPanel(
    uiState: ServerlessAuthUiState,
    onRefresh: () -> Unit,
    onUsePhone: () -> Unit,
    onSwitchToServer: () -> Unit
) {
    val token = uiState.qrToken ?: return
    val refreshFocus = remember { FocusRequester() }

    Row(
        modifier = Modifier
            .widthIn(max = 1080.dp)
            .clip(RoundedCornerShape(32.dp))
            .background(TVSurface.copy(alpha = 0.94f))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(TVPrimary.copy(alpha = 0.55f), TVSecondary.copy(alpha = 0.25f))
                ),
                shape = RoundedCornerShape(32.dp)
            )
            .padding(horizontal = 44.dp, vertical = 34.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(44.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            TelegramQrCode(
                content = token.url,
                size = 300.dp,
                pixelSize = 900
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Code refreshes automatically",
                style = MaterialTheme.typography.labelSmall,
                color = TVTextSecondary
            )
        }

        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.QrCode2,
                    contentDescription = null,
                    tint = TVPrimaryLight,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Scan to sign in",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TVTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Open Telegram on your phone, go to Settings > Devices > Link Desktop Device and scan this code. Then tap Confirm.",
                style = MaterialTheme.typography.bodyMedium,
                color = TVTextSecondary
            )
            Spacer(modifier = Modifier.height(4.dp))
            SurfaceLabel(
                label = "Or open this link",
                value = token.url
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ExpressiveTvButton(
                    text = if (uiState.isBusy) "Refreshing..." else "New QR code",
                    icon = Icons.Default.Refresh,
                    onClick = onRefresh,
                    isPrimary = true,
                    enabled = !uiState.isBusy,
                    modifier = Modifier.focusRequester(refreshFocus)
                )
                ExpressiveTvButton(
                    text = "Phone and code",
                    icon = Icons.Default.PhoneAndroid,
                    onClick = onUsePhone
                )
            }
            if (uiState.error != null) {
                ErrorLine(uiState.error)
            }
            SafetyNote()
        }
    }

    LaunchedEffect(Unit) {
        try {
            refreshFocus.requestFocus()
        } catch (_: Throwable) {
        }
    }
}

@Composable
private fun TvPhonePanel(
    uiState: ServerlessAuthUiState,
    onPhoneChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSubmitPhone: () -> Unit,
    onSubmitCode: () -> Unit,
    onSubmitPassword: () -> Unit,
    onRequestQr: () -> Unit,
    onSwitchToServer: () -> Unit
) {
    val authState = uiState.authState
    val firstFieldFocus = remember { FocusRequester() }
    var firstFocusedOnce by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .widthIn(max = 760.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(TVSurface.copy(alpha = 0.94f))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(28.dp))
            .padding(horizontal = 40.dp, vertical = 30.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = when (authState) {
                is TelegramAuthState.WaitCode -> "Enter the login code"
                is TelegramAuthState.WaitPassword -> "Two step verification"
                else -> "Sign in with your phone number"
            },
            style = MaterialTheme.typography.headlineSmall,
            color = TVTextPrimary,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = when (authState) {
                is TelegramAuthState.WaitCode -> "Telegram sent a code to your Telegram app or by SMS. Enter it below."
                is TelegramAuthState.WaitPassword -> "Your account is protected by a two step verification password."
                else -> "Use the international format, for example +15551234567. On a TV you need a connected keyboard."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = TVTextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(22.dp))

        when (authState) {
            is TelegramAuthState.WaitCode -> {
                TvInputField(
                    label = "Login code",
                    value = uiState.codeInput,
                    onValueChange = onCodeChange,
                    placeholder = "12345",
                    keyboardType = KeyboardType.NumberPassword,
                    modifier = Modifier.focusRequester(firstFieldFocus)
                )
                Spacer(modifier = Modifier.height(20.dp))
                ExpressiveTvButton(
                    text = if (uiState.isBusy) "Verifying..." else "Verify code",
                    icon = Icons.Default.CheckCircle,
                    onClick = onSubmitCode,
                    isPrimary = true,
                    enabled = !uiState.isBusy
                )
            }
            is TelegramAuthState.WaitPassword -> {
                TvInputField(
                    label = "Password",
                    value = uiState.passwordInput,
                    onValueChange = onPasswordChange,
                    placeholder = "Your password",
                    keyboardType = KeyboardType.Password,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.focusRequester(firstFieldFocus)
                )
                Spacer(modifier = Modifier.height(20.dp))
                ExpressiveTvButton(
                    text = if (uiState.isBusy) "Checking..." else "Submit password",
                    icon = Icons.Default.Lock,
                    onClick = onSubmitPassword,
                    isPrimary = true,
                    enabled = !uiState.isBusy
                )
            }
            else -> {
                TvInputField(
                    label = "Phone number",
                    value = uiState.phoneInput,
                    onValueChange = onPhoneChange,
                    placeholder = "+15551234567",
                    keyboardType = KeyboardType.Phone,
                    modifier = Modifier.focusRequester(firstFieldFocus)
                )
                Spacer(modifier = Modifier.height(20.dp))
                ExpressiveTvButton(
                    text = if (uiState.isBusy) "Sending..." else "Send code",
                    icon = Icons.Default.PhoneAndroid,
                    onClick = onSubmitPhone,
                    isPrimary = true,
                    enabled = !uiState.isBusy
                )
            }
        }

        if (uiState.error != null) {
            Spacer(modifier = Modifier.height(14.dp))
            ErrorLine(uiState.error)
        }

        Spacer(modifier = Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ExpressiveTvButton(
                text = "Use QR code instead",
                icon = Icons.Default.QrCode2,
                onClick = onRequestQr,
                enabled = !uiState.isBusy
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        SafetyNote()
    }

    LaunchedEffect(authState) {
        if (!firstFocusedOnce) {
            try {
                firstFieldFocus.requestFocus()
                firstFocusedOnce = true
            } catch (_: Throwable) {
            }
        }
    }
}

@Composable
private fun TvCredentialsPanel(
    uiState: ServerlessAuthUiState,
    onApiIdChange: (String) -> Unit,
    onApiHashChange: (String) -> Unit,
    onToggleVisibility: () -> Unit,
    onSave: () -> Unit,
    onSwitchToServer: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    var requestedOnce by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .widthIn(max = 820.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(TVSurface.copy(alpha = 0.94f))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(28.dp))
            .padding(horizontal = 40.dp, vertical = 30.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(TVPrimary.copy(alpha = 0.14f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = TVPrimaryLight,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = "Connect your Telegram account",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TVTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Step 1 of 2  ·  API credentials",
                    style = MaterialTheme.typography.labelMedium,
                    color = TVPrimaryLight
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Create a Telegram application at my.telegram.org to get an API ID and API hash, then enter them here. They are stored only on this device and are never included in the app.",
            style = MaterialTheme.typography.bodyMedium,
            color = TVTextSecondary
        )
        Spacer(modifier = Modifier.height(20.dp))
        TvInputField(
            label = "API ID",
            value = uiState.apiIdInput,
            onValueChange = onApiIdChange,
            placeholder = "12345678",
            keyboardType = KeyboardType.Number,
            modifier = Modifier.focusRequester(firstFocus)
        )
        Spacer(modifier = Modifier.height(14.dp))
        TvInputField(
            label = "API hash",
            value = uiState.apiHashInput,
            onValueChange = onApiHashChange,
            placeholder = "32 hexadecimal characters",
            keyboardType = KeyboardType.Ascii,
            visualTransformation = if (uiState.apiHashVisible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailing = {
                IconButton(onClick = onToggleVisibility, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = if (uiState.apiHashVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (uiState.apiHashVisible) "Hide API hash" else "Show API hash",
                        tint = TVTextSecondary
                    )
                }
            }
        )
        if (uiState.error != null) {
            Spacer(modifier = Modifier.height(14.dp))
            ErrorLine(uiState.error)
        }
        Spacer(modifier = Modifier.height(22.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvTextButton(text = "Use server mode", onClick = onSwitchToServer)
            ExpressiveTvButton(
                text = if (uiState.isSavingCredentials) "Saving..." else "Save and connect",
                icon = Icons.Default.CheckCircle,
                onClick = onSave,
                isPrimary = true,
                enabled = !uiState.isSavingCredentials &&
                    uiState.apiIdInput.isNotBlank() &&
                    uiState.apiHashInput.isNotBlank()
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        SafetyNote()
    }

    LaunchedEffect(Unit) {
        if (!requestedOnce) {
            try {
                firstFocus.requestFocus()
                requestedOnce = true
            } catch (_: Throwable) {
            }
        }
    }
}

@Composable
private fun SafetyNote() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = null,
            tint = TVSecondary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Signing in gives TelePlay access to this Telegram account until you log out.",
            style = MaterialTheme.typography.bodySmall,
            color = TVTextSecondary
        )
    }
}

@Composable
private fun SurfaceLabel(label: String, value: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(TVSurfaceVariant.copy(alpha = 0.75f))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TVTextSecondary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = TVPrimaryLight,
            maxLines = 2
        )
    }
}

@Composable
private fun ErrorLine(message: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TVError.copy(alpha = 0.12f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.ErrorOutline,
            contentDescription = null,
            tint = TVError,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = TVError
        )
    }
}

@Composable
private fun TvInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (focused) TVPrimaryLight else TVTextSecondary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .background(TVSurfaceVariant, RoundedCornerShape(16.dp))
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) TVFocusRing else Color.White.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(16.dp)
                )
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focused = it.isFocused },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = TVTextPrimary),
                singleLine = true,
                cursorBrush = SolidColor(TVPrimary),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                visualTransformation = visualTransformation,
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TVTextDisabled
                            )
                        }
                        inner()
                    }
                }
            )
            trailing?.invoke()
        }
    }
}

/**
 * Large focus target with visible 3 meter focus state: 5 percent scale, accent
 * ring and spring motion. Minimum height 52 dp.
 */
@Composable
private fun ExpressiveTvButton(
    text: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    enabled: Boolean = true
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.05f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "tvServerlessBtnScale"
    )
    val container = when {
        !enabled -> TVSurfaceVariant.copy(alpha = 0.45f)
        isPrimary && focused -> TVPrimary
        isPrimary -> TVPrimary.copy(alpha = 0.88f)
        focused -> TVSurfaceVariant
        else -> Color.White.copy(alpha = 0.06f)
    }
    val content = when {
        !enabled -> TVTextDisabled
        isPrimary -> Color.White
        else -> TVTextPrimary
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        color = container,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = when {
                !enabled -> Color.Transparent
                focused -> TVFocusRing
                isPrimary -> Color.Transparent
                else -> Color.White.copy(alpha = 0.12f)
            }
        ),
        modifier = modifier
            .scale(scale)
            .onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 52.dp)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = content,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun TvTextButton(
    text: String,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) TVFocusRing else Color.White.copy(alpha = 0.1f)
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .onFocusChanged { focused = it.isFocused }
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (focused) TVTextPrimary else TVTextSecondary
            )
        }
    }
}
