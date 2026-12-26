package com.telegramtv.ui.serverless

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.foundation.lazy.list.TvLazyColumn
import androidx.tv.foundation.lazy.list.TvLazyRow
import androidx.tv.foundation.lazy.list.items as tvItems
import com.telegramtv.serverless.library.LocalWatchProgress
import com.telegramtv.serverless.library.ServerlessFile
import com.telegramtv.serverless.library.ServerlessFolder
import com.telegramtv.ui.theme.TVBackground
import com.telegramtv.ui.theme.TVError
import com.telegramtv.ui.theme.TVFocusRing
import com.telegramtv.ui.theme.TVPrimary
import com.telegramtv.ui.theme.TVPrimaryLight
import com.telegramtv.ui.theme.TVSecondary
import com.telegramtv.ui.theme.TVSuccess
import com.telegramtv.ui.theme.TVSurface
import com.telegramtv.ui.theme.TVSurfaceVariant
import com.telegramtv.ui.theme.TVTextPrimary
import com.telegramtv.ui.theme.TVTextSecondary

/**
 * Serverless library home for Android TV.
 *
 * Reads only from the local Room library. Sync pulls the storage chat history
 * through TDLib, and Upload sends a picked file back to the storage chat.
 * D-pad focus is visible at 3 meters: 5 percent scale, accent ring, 24 dp
 * rounded cards, 5 percent overscan safe margins.
 */
@Composable
fun ServerlessHomeScreen(
    onPlayFile: (Long) -> Unit,
    onOpenDetails: (Long) -> Unit,
    onSettingsClick: () -> Unit,
    onLogout: () -> Unit,
    viewModel: ServerlessLibraryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var activeFolder by remember { mutableStateOf<ServerlessFolder?>(null) }
    val uploadLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.uploadFromUri(uri)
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
        TvLazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 28.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                ServerlessTvTopBar(
                    storageTitle = uiState.storageChatTitle.ifBlank { "Saved Messages" },
                    isSyncing = uiState.isSyncing,
                    onSync = viewModel::syncNow,
                    onUpload = { uploadLauncher.launch(arrayOf("*/*")) },
                    onSettings = onSettingsClick,
                    onLogout = { viewModel.logout(onLogout) }
                )
            }

            uiState.error?.let { message ->
                item {
                    ServerlessBanner(
                        text = message,
                        color = TVError,
                        icon = Icons.Default.ErrorOutline,
                        onDismiss = viewModel::clearMessage
                    )
                }
            }

            activeFolder?.let { folder ->
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ServerlessTvAction(
                            label = "Back to library",
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            onClick = {
                                activeFolder = null
                                viewModel.openFolder(null)
                            }
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = folder.name,
                            style = MaterialTheme.typography.headlineSmall,
                            color = TVTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            uiState.syncSummary?.let { message ->
                item {
                    ServerlessBanner(
                        text = message,
                        color = TVSuccess,
                        icon = Icons.Default.Sync,
                        onDismiss = viewModel::clearMessage
                    )
                }
            }
            uiState.uploadProgress?.let { progress ->
                item {
                    ServerlessBanner(
                        text = if (progress.isCopying) {
                            "Preparing ${progress.fileName}..."
                        } else {
                            "Uploading ${progress.fileName} to Telegram..."
                        },
                        color = TVSecondary,
                        icon = Icons.Default.CloudDownload,
                        showSpinner = true,
                        onDismiss = null
                    )
                }
            }

            when {
                uiState.isLoading -> item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = TVPrimary, strokeWidth = 5.dp)
                    }
                }

                uiState.isEmpty -> item {
                    ServerlessTvEmptyState(
                        onSync = viewModel::syncNow,
                        onUpload = { uploadLauncher.launch(arrayOf("*/*")) }
                    )
                }

                else -> {
                    if (activeFolder == null && uiState.continueWatching.isNotEmpty()) {
                        item {
                            ServerlessTvSectionHeader("Continue watching", "${uiState.continueWatching.size} in progress")
                        }
                        item {
                            TvLazyRow(
                                horizontalArrangement = Arrangement.spacedBy(18.dp),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                tvItems(uiState.continueWatching, key = { "cw_${it.id}" }) { file ->
                                    ServerlessTvMediaCard(
                                        file = file,
                                        progress = uiState.progressByFileId[file.id],
                                        onClick = { if (file.isPlayable) onPlayFile(file.id) else onOpenDetails(file.id) },
                                        large = true
                                    )
                                }
                            }
                        }
                    }

                    if (activeFolder == null && uiState.recentlyAdded.isNotEmpty()) {
                        item {
                            ServerlessTvSectionHeader("Recently added", "${uiState.recentlyAdded.size} items")
                        }
                        item {
                            TvLazyRow(
                                horizontalArrangement = Arrangement.spacedBy(18.dp),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                tvItems(uiState.recentlyAdded, key = { "recent_${it.id}" }) { file ->
                                    ServerlessTvMediaCard(
                                        file = file,
                                        progress = uiState.progressByFileId[file.id],
                                        onClick = { if (file.isPlayable) onPlayFile(file.id) else onOpenDetails(file.id) }
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.folders.isNotEmpty()) {
                        item {
                            ServerlessTvSectionHeader("Folders", "${uiState.folders.size} folders")
                        }
                        item {
                            TvLazyRow(
                                horizontalArrangement = Arrangement.spacedBy(18.dp),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                tvItems(uiState.folders, key = { "folder_${it.id}" }) { folder ->
                                    ServerlessTvFolderCard(
                                        folder = folder,
                                        onClick = {
                                            activeFolder = folder
                                            viewModel.openFolder(folder.id)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.files.isNotEmpty()) {
                        item {
                            ServerlessTvSectionHeader("All files", "${uiState.files.size} items")
                        }
                        item {
                            TvLazyRow(
                                horizontalArrangement = Arrangement.spacedBy(18.dp),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                tvItems(uiState.files, key = { "file_${it.id}" }) { file ->
                                    ServerlessTvMediaCard(
                                        file = file,
                                        progress = uiState.progressByFileId[file.id],
                                        onClick = { if (file.isPlayable) onPlayFile(file.id) else onOpenDetails(file.id) }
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

@Composable
private fun ServerlessTvTopBar(
    storageTitle: String,
    isSyncing: Boolean,
    onSync: () -> Unit,
    onUpload: () -> Unit,
    onSettings: () -> Unit,
    onLogout: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = "TelePlay",
                style = MaterialTheme.typography.headlineMedium,
                color = TVTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Serverless library  ·  $storageTitle",
                style = MaterialTheme.typography.bodySmall,
                color = TVTextSecondary
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ServerlessTvAction(
                label = if (isSyncing) "Syncing..." else "Sync",
                icon = Icons.Default.Sync,
                onClick = onSync,
                enabled = !isSyncing,
                primary = true
            )
            ServerlessTvAction(
                label = "Upload",
                icon = Icons.Default.Add,
                onClick = onUpload
            )
            IconButton(onClick = onSettings) {
                Icon(Icons.Default.Settings, contentDescription = "Settings", tint = TVTextSecondary)
            }
            IconButton(onClick = onLogout) {
                Icon(Icons.Default.Logout, contentDescription = "Log out of Telegram", tint = TVTextSecondary)
            }
        }
    }
}

@Composable
private fun ServerlessTvAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    primary: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = when {
            !enabled -> TVSurfaceVariant.copy(alpha = 0.5f)
            primary && focused -> TVPrimary
            primary -> TVPrimary.copy(alpha = 0.85f)
            focused -> TVSurfaceVariant
            else -> Color.White.copy(alpha = 0.06f)
        },
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) TVFocusRing else Color.White.copy(alpha = 0.1f)
        ),
        modifier = Modifier
            .height(52.dp)
            .onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = if (primary) Color.White else TVTextPrimary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(label, color = if (primary) Color.White else TVTextPrimary, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ServerlessTvSectionHeader(title: String, subtitle: String) {
    Row(
        modifier = Modifier.padding(top = 14.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(26.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(TVPrimary)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = TVTextPrimary,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = TVTextSecondary
        )
    }
}

@Composable
private fun ServerlessTvMediaCard(
    file: ServerlessFile,
    progress: LocalWatchProgress?,
    onClick: () -> Unit,
    large: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.05f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "serverlessCardScale"
    )
    val width = if (large) 320.dp else 240.dp
    val height = if (large) 200.dp else 160.dp
    val fraction = progress?.let { p ->
        val duration = p.durationSeconds ?: file.ref.durationSeconds
        if (duration != null && duration > 0) (p.positionSeconds.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
    } ?: 0f

    Surface(
        onClick = onClick,
        color = if (focused) TVSurfaceVariant else TVSurface,
        shape = RoundedCornerShape(24.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = if (focused) 3.dp else 1.dp,
            color = if (focused) TVFocusRing else Color.White.copy(alpha = 0.06f)
        ),
        modifier = Modifier
            .width(width)
            .height(height)
            .scale(scale)
            .onFocusChanged { focused = it.isFocused }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                TVPrimary.copy(alpha = if (focused) 0.28f else 0.14f),
                                TVSurfaceVariant.copy(alpha = 0.6f)
                            )
                        )
                    )
            )
            Icon(
                imageVector = when {
                    file.isVideo -> Icons.Default.Movie
                    file.isAudio -> Icons.Default.MusicNote
                    else -> Icons.Default.Folder
                },
                contentDescription = null,
                tint = TVPrimaryLight.copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(if (large) 56.dp else 44.dp)
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
            ) {
                Text(
                    text = file.ref.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TVTextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatBytes(file.ref.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = TVTextSecondary
                )
            }
            if (fraction > 0f) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .align(Alignment.BottomCenter),
                    color = TVPrimary,
                    trackColor = Color.White.copy(alpha = 0.12f)
                )
            }
            if (focused) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .size(28.dp)
                )
            }
        }
    }
}

@Composable
private fun ServerlessTvFolderCard(
    folder: ServerlessFolder,
    onClick: () -> Unit = {}
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        color = if (focused) TVSurfaceVariant else TVSurface,
        shape = RoundedCornerShape(24.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = if (focused) 3.dp else 1.dp,
            color = if (focused) TVFocusRing else Color.White.copy(alpha = 0.06f)
        ),
        modifier = Modifier
            .width(220.dp)
            .height(120.dp)
            .onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Folder, contentDescription = null, tint = TVPrimaryLight, modifier = Modifier.size(36.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = folder.name,
                style = MaterialTheme.typography.titleMedium,
                color = TVTextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ServerlessTvEmptyState(
    onSync: () -> Unit,
    onUpload: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .background(TVPrimary.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.CloudDownload, contentDescription = null, tint = TVPrimaryLight, modifier = Modifier.size(48.dp))
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Your serverless library is empty",
            style = MaterialTheme.typography.headlineSmall,
            color = TVTextPrimary,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Sync to read files already in your Saved Messages or storage channel, or upload a file from this device.",
            style = MaterialTheme.typography.bodyMedium,
            color = TVTextSecondary
        )
        Spacer(modifier = Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ServerlessTvAction(label = "Sync now", icon = Icons.Default.Sync, onClick = onSync, primary = true)
            ServerlessTvAction(label = "Upload file", icon = Icons.Default.Add, onClick = onUpload)
        }
    }
}

@Composable
private fun ServerlessBanner(
    text: String,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onDismiss: (() -> Unit)?,
    showSpinner: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showSpinner) {
            CircularProgressIndicator(color = color, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        } else {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            modifier = Modifier.weight(1f)
        )
        if (onDismiss != null) {
            Text(
                text = "Dismiss",
                style = MaterialTheme.typography.labelMedium,
                color = color,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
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
