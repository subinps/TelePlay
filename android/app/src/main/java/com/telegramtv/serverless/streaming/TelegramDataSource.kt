package com.telegramtv.serverless.streaming

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.telegramtv.serverless.auth.TelegramSessionException
import java.io.IOException

/**
 * Media3 data source that serves Telegram files as byte streams.
 *
 * ExoPlayer (or any Media3 Source) asks for a URI such as
 * `telegram://file/42` with an optional byte range described by [DataSpec].
 * This class resolves the local id with [TelegramMediaLocator], then reads the
 * requested range through [TelegramChunkCache] and [TelegramChunkReader].
 *
 * Seeking works because every new read position is translated into a chunk
 * index and offset inside that chunk; there is no dependency on previous reads.
 */
@OptIn(UnstableApi::class)
class TelegramDataSource(
    private val locator: TelegramMediaLocator,
    private val chunkReader: TelegramChunkReader,
    private val cache: TelegramChunkCache
) : BaseDataSource(/* isNetwork = */ true) {

    private var uri: Uri? = null
    private var location: TelegramMediaLocation? = null
    private var readPosition: Long = 0L
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        val localId = TelegramUris.parseLocalFileId(dataSpec.uri)
            ?: throw IOException("Not a Telegram media URI: ${dataSpec.uri}")

        transferInitializing(dataSpec)
        val resolved = runTelegramBlocking("TelegramDataSource.locate") {
            locator.locate(localId)
        } ?: throw IOException("Media item $localId is not in the local library")

        if (!resolved.isPlayable) {
            throw IOException("Media item $localId has no downloadable Telegram file")
        }

        if (dataSpec.position < 0 || dataSpec.position > resolved.sizeBytes) {
            throw IOException(
                "Requested position ${dataSpec.position} is outside file of ${resolved.sizeBytes} bytes"
            )
        }

        uri = dataSpec.uri
        location = resolved
        readPosition = dataSpec.position
        val requestedLength = if (dataSpec.length == C.LENGTH_UNSET.toLong()) {
            C.LENGTH_UNSET.toLong()
        } else {
            dataSpec.length
        }
        val available = resolved.sizeBytes - readPosition
        bytesRemaining = if (requestedLength == C.LENGTH_UNSET.toLong()) {
            available
        } else {
            minOf(requestedLength, available)
        }
        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val currentLocation = location ?: throw IOException("DataSource is not open")
        val toRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), bytesRemaining).toInt()
        }
        if (toRead <= 0) return C.RESULT_END_OF_INPUT

        val data = try {
            runTelegramBlocking("TelegramDataSource.read") {
                cache.read(
                    fileId = currentLocation.telegramFileId,
                    position = readPosition,
                    length = toRead,
                    totalSize = currentLocation.sizeBytes
                ) { _chunkIndex, chunkOffset, chunkSize ->
                    readAlignedChunk(currentLocation, chunkOffset, chunkSize)
                }
            }
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException("Telegram read failed", e)
        }

        if (data.isEmpty()) return C.RESULT_END_OF_INPUT

        System.arraycopy(data, 0, buffer, offset, data.size)
        readPosition += data.size
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= data.size
        }
        bytesTransferred(data.size)
        return data.size
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        if (!opened) return
        opened = false
        transferEnded()
        location = null
        uri = null
    }

    /**
     * Fetch one aligned chunk from Telegram. Stale file ids are refreshed once
     * through the locator's owning session path when the reader reports a stale
     * reference, because Telegram invalidates file ids over time.
     */
    private suspend fun readAlignedChunk(
        location: TelegramMediaLocation,
        chunkOffset: Long,
        chunkSize: Int
    ): ByteArray {
        val alignedOffset = chunkOffset - (chunkOffset % TelegramChunkReader.CHUNK_ALIGNMENT)
        val length = (chunkSize + (chunkOffset - alignedOffset)).toInt()
        return try {
            chunkReader.readChunk(location.telegramFileId, alignedOffset, length)
        } catch (e: TelegramSessionException.StaleFileReference) {
            cache.clear()
            throw IOException(
                "Telegram file reference for item ${location.localFileId} is stale, refresh library metadata",
                e
            )
        } catch (e: TelegramSessionException.FloodWait) {
            throw IOException(
                "Telegram asked to wait ${e.retryAfterSeconds} seconds before reading further",
                e
            )
        } catch (e: TelegramSessionException.NotAuthorized) {
            throw IOException("Telegram session is not authorized", e)
        }
    }

    /**
     * Factory that creates a fresh [TelegramDataSource] per ExoPlayer load.
     */
    class Factory(
        private val locator: TelegramMediaLocator,
        private val chunkReader: TelegramChunkReader,
        private val cache: TelegramChunkCache = TelegramChunkCache()
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            TelegramDataSource(locator, chunkReader, cache)
    }
}
