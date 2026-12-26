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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.telegramtv.ui.theme.TVBackground
import com.telegramtv.ui.theme.TVError
import com.telegramtv.ui.theme.TVFocusRing
import com.telegramtv.ui.theme.TVPrimary
import com.telegramtv.ui.theme.TVSurface
import com.telegramtv.ui.theme.TVTextPrimary
import com.telegramtv.ui.theme.TVTextSecondary

/**
 * TV details view for a serverless library item.
 *
 * Shows metadata from the local Room row and a Resume action based on local
 * watch progress. Playback streams through Telegram directly.
 */
@Composable
fun ServerlessDetailsScreen(
    onPlayClick: (Long, Long) -> Unit,
    onBackClick: () -> Unit,
    viewModel: ServerlessDetailsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(TVBackground, TVSurface, TVBackground))
            )
    ) {
        when {
            uiState.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = TVPrimary)
            }

            uiState.file == null -> Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = uiState.error ?: "Item not found",
                    style = MaterialTheme.typography.titleLarge,
                    color = TVError
                )
                Spacer(modifier = Modifier.height(16.dp))
                ServerlessTvSimpleButton(text = "Back", onClick = onBackClick)
            }

            else -> {
                val file = uiState.file!!
                val progress = uiState.progress
                Column(
                    modifier = Modifier
                        .fillMaxSize()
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
                            text = file.ref.fileName,
                            style = MaterialTheme.typography.headlineLarge,
                            color = TVTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(28.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Box(
                            modifier = Modifier
                                .size(220.dp)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), RoundedCornerShape(24.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Movie,
                                contentDescription = null,
                                tint = TVPrimary,
                                modifier = Modifier.size(72.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Stored in Telegram chat ${file.ref.chatId}, message ${file.ref.messageId}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TVTextSecondary
                            )
                            Text(
                                text = "Size ${formatBytes(file.ref.sizeBytes)}" +
                                    (file.ref.mimeType?.let { "  ·  $it" } ?: ""),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TVTextSecondary
                            )
                            progress?.let { p ->
                                val percent = p.durationSeconds?.takeIf { it > 0 }?.let {
                                    (p.positionSeconds * 100 / it).coerceIn(0, 100)
                                }
                                Text(
                                    text = if (p.completed) "Watched" else "Resume at ${formatTime(p.positionSeconds)}" +
                                        (percent?.let { "  ($it%)" } ?: ""),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TVPrimary
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                ServerlessTvSimpleButton(
                                    text = if (progress != null && !progress.completed && progress.positionSeconds > 0) {
                                        "Resume"
                                    } else {
                                        "Play"
                                    },
                                    icon = Icons.Default.PlayArrow,
                                    primary = true,
                                    onClick = { onPlayClick(file.id, viewModel.resumePositionMs()) }
                                )
                                ServerlessTvSimpleButton(
                                    text = "Forget locally",
                                    icon = Icons.Default.DeleteForever,
                                    onClick = { viewModel.forget() }
                                )
                            }
                            uiState.error?.let { error ->
                                Text(text = error, color = TVTextSecondary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerlessTvSimpleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    primary: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        color = if (primary) TVPrimary else TVSurface,
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = if (focused) 3.dp else 1.dp,
            color = if (focused) TVFocusRing else Color.White.copy(alpha = 0.1f)
        ),
        modifier = modifier.onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 26.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(text, color = Color.White, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun formatBytes(bytes: Long): String {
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

private fun formatTime(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
}
