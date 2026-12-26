package com.telegramtv.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telegramtv.serverless.mode.AppMode
import com.telegramtv.serverless.settings.ServerlessSettingsUiState
import com.telegramtv.ui.components.TVButton
import com.telegramtv.ui.theme.TVError
import com.telegramtv.ui.theme.TVFocusRing
import com.telegramtv.ui.theme.TVPrimary
import com.telegramtv.ui.theme.TVSuccess
import com.telegramtv.ui.theme.TVSurface
import com.telegramtv.ui.theme.TVSurfaceVariant
import com.telegramtv.ui.theme.TVTextDisabled
import com.telegramtv.ui.theme.TVTextPrimary
import com.telegramtv.ui.theme.TVTextSecondary

/**
 * Serverless section for the TV settings screen and the mobile profile screen.
 *
 * Lets the user pick between the existing server mode and the embedded
 * Telegram mode, and stores the API ID and API hash they created at
 * my.telegram.org. The app ships no credentials.
 */
@Composable
fun ServerlessSettingsSection(
    state: ServerlessSettingsUiState,
    onSelectMode: (AppMode) -> Unit,
    onApiIdChange: (String) -> Unit,
    onApiHashChange: (String) -> Unit,
    onToggleHashVisibility: () -> Unit,
    onSaveCredentials: () -> Unit,
    onUseSavedMessages: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Mode switch
        Column {
            SectionHeading("Mode")
            SettingsCard {
                Text(
                    text = "How TelePlay reaches your library",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TVTextPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Server uses your TelePlay backend. Serverless embeds Telegram in the app and needs no server.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TVTextSecondary
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ModeOption(
                        title = "Server",
                        subtitle = "Existing backend",
                        selected = state.appMode == AppMode.SERVER,
                        onClick = { onSelectMode(AppMode.SERVER) },
                        modifier = Modifier.weight(1f)
                    )
                    ModeOption(
                        title = "Serverless",
                        subtitle = "Telegram in the app",
                        selected = state.appMode == AppMode.SERVERLESS,
                        onClick = { onSelectMode(AppMode.SERVERLESS) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // API credentials, only relevant for serverless mode
        AnimatedVisibility(
            visible = state.appMode == AppMode.SERVERLESS,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeading("Telegram API credentials")
                SettingsCard {
                    Text(
                        text = "Create your own credentials at my.telegram.org, then enter them here. They stay on this device and are never bundled with the app.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TVTextSecondary
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    ServerlessTextField(
                        label = "API ID",
                        value = state.apiIdInput,
                        onValueChange = onApiIdChange,
                        placeholder = "12345678",
                        keyboardType = KeyboardType.Number
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    ServerlessTextField(
                        label = "API hash",
                        value = state.apiHashInput,
                        onValueChange = onApiHashChange,
                        placeholder = "32 hexadecimal characters",
                        keyboardType = KeyboardType.Ascii,
                        visualTransformation = if (state.apiHashVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailing = {
                            IconButton(
                                onClick = onToggleHashVisibility,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (state.apiHashVisible) {
                                        Icons.Default.VisibilityOff
                                    } else {
                                        Icons.Default.Visibility
                                    },
                                    contentDescription = if (state.apiHashVisible) {
                                        "Hide API hash"
                                    } else {
                                        "Show API hash"
                                    },
                                    tint = TVTextSecondary
                                )
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        CredentialStatus(state = state)
                        TVButton(
                            text = if (state.isSaving) "Saving" else "Save credentials",
                            onClick = onSaveCredentials,
                            enabled = !state.isSaving &&
                                state.apiIdInput.isNotBlank() &&
                                state.apiHashInput.isNotBlank()
                        )
                    }

                    state.error?.let { message ->
                        Spacer(modifier = Modifier.height(12.dp))
                        StatusLine(
                            text = message,
                            color = TVError,
                            icon = Icons.Default.ErrorOutline
                        )
                    }
                    state.info?.let { message ->
                        Spacer(modifier = Modifier.height(12.dp))
                        StatusLine(
                            text = message,
                            color = TVSuccess,
                            icon = Icons.Default.CheckCircle
                        )
                    }
                }

                SectionHeading("Storage")
                SettingsCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (state.storageChatId == 0L) "Saved Messages" else state.storageChatTitle.ifBlank { "Chat ${state.storageChatId}" },
                                style = MaterialTheme.typography.bodyLarge,
                                color = TVTextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (state.storageChatId == 0L) {
                                    "Files you add in the app will be stored in your own Saved Messages."
                                } else {
                                    "Files you add in the app will be stored in this private channel."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TVTextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        OutlinedButton(
                            onClick = onUseSavedMessages,
                            enabled = state.storageChatId != 0L,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, TVSurfaceVariant)
                        ) {
                            Text(
                                text = "Use Saved Messages",
                                color = if (state.storageChatId != 0L) TVTextPrimary else TVTextDisabled
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    StatusLine(
                        text = "Choosing a private channel and the Telegram login screen arrive with the embedded Telegram engine. Credentials are saved for that step.",
                        color = TVTextSecondary,
                        icon = Icons.Default.Info
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onClear,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, TVError.copy(alpha = 0.5f)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(text = "Clear saved Telegram credentials", color = TVError)
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = TVPrimary,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(bottom = 4.dp)
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TVSurface, RoundedCornerShape(20.dp))
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(20.dp))
            .padding(20.dp)
    ) {
        content()
    }
}

@Composable
private fun ModeOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val scale = if (focused) 1.03f else 1f
    Row(
        modifier = modifier
            .scale(scale)
            .heightIn(min = 64.dp)
            .background(
                color = if (selected) TVPrimary.copy(alpha = 0.16f) else TVSurfaceVariant.copy(alpha = 0.7f),
                shape = RoundedCornerShape(16.dp)
            )
            .border(
                width = if (focused || selected) 2.dp else 1.dp,
                color = when {
                    focused -> TVFocusRing
                    selected -> TVPrimary
                    else -> Color.White.copy(alpha = 0.08f)
                },
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .onFocusChanged { focused = it.isFocused }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (selected) Icons.Default.CheckCircle else Icons.Default.Cloud,
            contentDescription = if (selected) "$title selected" else null,
            tint = if (selected) TVPrimary else TVTextSecondary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TVTextPrimary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TVTextSecondary
            )
        }
    }
}

@Composable
private fun ServerlessTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }

    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = TVTextSecondary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .background(TVSurfaceVariant, RoundedCornerShape(14.dp))
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) TVFocusRing else Color.White.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 16.dp),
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
                                color = TVTextDisabled,
                                modifier = Modifier.alpha(0.9f)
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

@Composable
private fun CredentialStatus(state: ServerlessSettingsUiState) {
    val (label, color) = when {
        state.hasUsableCredentials -> "Saved on this device" to TVSuccess
        state.apiIdInput.isNotBlank() || state.apiHashInput.isNotBlank() -> "Not saved yet" to TVTextSecondary
        else -> "Not configured" to TVTextSecondary
    }
    StatusLine(text = label, color = color, icon = if (state.hasUsableCredentials) Icons.Default.CheckCircle else Icons.Default.Info)
}

@Composable
private fun StatusLine(
    text: String,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = color
        )
    }
}
