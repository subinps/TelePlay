package com.telegramtv.serverless.streaming

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.MediaSourceEventListener
import androidx.media3.common.MediaItem as MI

/**
 * Builds [MediaSource] instances for serverless items addressed as
 * `telegram://file/<localId>`.
 *
 * Each media source gets its own [TelegramDataSource] from the shared factory
 * so concurrent loads do not clobber each other while still sharing the chunk
 * cache. Only `telegram://` URIs are served; any other URI scheme is rejected
 * so a server URL can never be routed through the Telegram data source.
 */
@OptIn(UnstableApi::class)
class TelegramMediaSourceFactory(
    private val dataSourceFactory: DataSource.Factory
) : MediaSource.Factory {

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val uri = mediaItem.localConfiguration?.uri
            ?: throw IllegalArgumentException("MediaItem has no local configuration")
        if (!TelegramUris.matches(uri)) {
            throw IllegalArgumentException("Not a Telegram media URI: ${uri}")
        }
        return ProgressiveMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
    }

    override fun getSupportedTypes(): IntArray = intArrayOf(C.CONTENT_TYPE_OTHER)
    override fun setDrmSessionManagerProvider(p0: DrmSessionManagerProvider): MediaSource.Factory = this
    override fun setLoadErrorHandlingPolicy(p0: androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy): MediaSource.Factory = this

    companion object {
        /** Convenience hook if a caller wants the plain data source factory. */
        fun dataSourceFactory(
            locator: TelegramMediaLocator,
            chunkReader: TelegramChunkReader,
            cache: TelegramChunkCache
        ): DataSource.Factory = TelegramDataSource.Factory(locator, chunkReader, cache)
    }
}

/** Addresses a serverless file as an ExoPlayer [MediaItem]. */
fun serverlessMediaItem(localFileId: Long, mediaId: String = localFileId.toString()): MediaItem {
    return MediaItem.Builder()
        .setUri(TelegramUris.forFile(localFileId))
        .setMediaId(mediaId)
        .build()
}

/** DataSpec helper for tests and diagnostics. */
@OptIn(UnstableApi::class)
fun serverlessDataSpec(localFileId: Long, position: Long = 0L, length: Long = C.LENGTH_UNSET.toLong()): DataSpec {
    return DataSpec.Builder()
        .setUri(Uri.parse(TelegramUris.uriString(localFileId)))
        .setPosition(position)
        .setLength(length)
        .build()
}
