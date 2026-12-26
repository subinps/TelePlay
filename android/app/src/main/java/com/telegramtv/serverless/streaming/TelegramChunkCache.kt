package com.telegramtv.serverless.streaming

import java.io.IOException
import kotlinx.coroutines.runBlocking

/**
 * In memory cache of Telegram chunks with LRU eviction.
 *
 * ExoPlayer reads small ranges (often tens of kilobytes) while Telegram returns
 * 1 MiB chunks. The cache keeps a few recent chunks so consecutive reads inside
 * the same chunk do not repeat network requests.
 *
 * Thread safety: [get] and [put] are synchronized on the cache instance. The
 * loader is intentionally called outside the lock so two threads never block
 * each other on network IO.
 */
class TelegramChunkCache(
    private val maxChunks: Int = DEFAULT_MAX_CHUNKS,
    private val chunkSize: Int = TelegramChunkReader.CHUNK_SIZE
) {
    init {
        require(maxChunks > 0) { "maxChunks must be positive" }
        require(chunkSize > 0 && chunkSize % TelegramChunkReader.CHUNK_ALIGNMENT.toInt() == 0) {
            "chunkSize must be a positive multiple of ${TelegramChunkReader.CHUNK_ALIGNMENT}"
        }
    }

    private data class Key(val fileId: String, val chunkIndex: Long)

    private val entries = object : LinkedHashMap<Key, ByteArray>(maxChunks, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, ByteArray>?): Boolean {
            return size > maxChunks
        }
    }

    fun chunkSize(): Int = chunkSize

    /**
     * Return the chunk at [chunkIndex] for [fileId], loading it with [loader]
     * when missing. Concurrent callers may both load the same chunk; the later
     * result simply replaces the earlier one, which is harmless for immutable
     * media bytes.
     */
    suspend fun getOrLoad(
        fileId: String,
        chunkIndex: Long,
        loader: suspend () -> ByteArray
    ): ByteArray {
        val key = Key(fileId, chunkIndex)
        synchronized(this) {
            entries[key]?.let { return it }
        }
        val data = loader()
        if (data.isNotEmpty()) {
            synchronized(this) {
                entries[key] = data
            }
        }
        return data
    }

    /**
     * Copy [length] bytes starting at [position] of the file, fetching chunks
     * through [loader] as needed. [position] and [length] are absolute file
     * offsets. [totalSize] bounds the final read so a short last chunk is
     * handled correctly.
     */
    suspend fun read(
        fileId: String,
        position: Long,
        length: Int,
        totalSize: Long,
        loader: suspend (chunkIndex: Long, offset: Long, size: Int) -> ByteArray
    ): ByteArray {
        if (length <= 0) return ByteArray(0)
        val available = (totalSize - position).coerceAtLeast(0L)
        val toRead = minOf(length.toLong(), available).toInt()
        if (toRead == 0) return ByteArray(0)

        val out = ByteArray(toRead)
        var copied = 0
        var cursor = position
        while (copied < toRead) {
            val chunkIndex = cursor / chunkSize
            val offsetInChunk = (cursor % chunkSize).toInt()
            val chunk = getOrLoad(fileId, chunkIndex) {
                loader(chunkIndex, chunkIndex * chunkSize, chunkSize)
            }
            if (chunk.isEmpty()) break
            if (offsetInChunk >= chunk.size) break
            val n = minOf(toRead - copied, chunk.size - offsetInChunk)
            System.arraycopy(chunk, offsetInChunk, out, copied, n)
            copied += n
            cursor += n
        }
        return if (copied == toRead) out else out.copyOf(copied)
    }

    /** Drop all cached chunks, for example after logout or a stale file error. */
    fun clear() {
        synchronized(this) { entries.clear() }
    }

    companion object {
        /**
         * 16 MiB of media at the default 1 MiB chunk size. Large enough for
         * smooth sequential reads, small enough for low memory TV boxes.
         */
        const val DEFAULT_MAX_CHUNKS: Int = 16
    }
}

/**
 * Blocking bridge used by the Media3 data source, which calls read on its own
 * loader thread and cannot suspend.
 */
internal fun <T> runTelegramBlocking(tag: String, block: suspend () -> T): T {
    return try {
        runBlocking { block() }
    } catch (e: IOException) {
        throw e
    } catch (e: Exception) {
        throw IOException("$tag failed: ${e.message ?: e.javaClass.simpleName}", e)
    }
}
