package com.telegramtv.serverless

import com.telegramtv.serverless.streaming.TelegramChunkCache
import com.telegramtv.serverless.streaming.TelegramChunkReader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class TelegramChunkCacheTest {

    private val chunkSize = 1024 * 1024

    /** Fake file of 2.5 chunks, each byte derived from its absolute offset. */
    private fun fakeLoader(loads: MutableList<Long>, data: ByteArray): suspend (Long, Long, Int) -> ByteArray {
        return { chunkIndex, offset, size ->
            loads.add(chunkIndex)
            val start = (chunkIndex * chunkSize).toInt()
            val end = minOf(start + size, data.size)
            if (start >= data.size) ByteArray(0) else data.copyOfRange(start, end)
        }
    }

    @Test
    fun sequentialReadInsideFirstChunkLoadsOnce() = runBlocking {
        val data = ByteArray(chunkSize + 4096) { (it % 251).toByte() }
        val loads = mutableListOf<Long>()
        val cache = TelegramChunkCache(maxChunks = 4, chunkSize = chunkSize)

        val first = cache.read("f1", position = 100, length = 200, totalSize = data.size.toLong(), loader = fakeLoader(loads, data))
        val second = cache.read("f1", position = 1000, length = 4096, totalSize = data.size.toLong(), loader = fakeLoader(loads, data))

        assertEquals(listOf(0L), loads)
        assertArrayEquals(data.copyOfRange(100, 300), first)
        assertArrayEquals(data.copyOfRange(1000, 5096), second)
    }

    @Test
    fun readAcrossChunkBoundaryJoinsBothChunks() = runBlocking {
        val data = ByteArray(chunkSize + 4096) { (it % 251).toByte() }
        val loads = mutableListOf<Long>()
        val cache = TelegramChunkCache(maxChunks = 4, chunkSize = chunkSize)

        val start = chunkSize - 10
        val result = cache.read("f1", position = start.toLong(), length = 100, totalSize = data.size.toLong(), loader = fakeLoader(loads, data))

        assertEquals(listOf(0L, 1L), loads)
        assertArrayEquals(data.copyOfRange(start, start + 100), result)
    }

    @Test
    fun seekReadsCorrectAlignedChunkAndTrimsOffset() = runBlocking {
        val data = ByteArray(chunkSize * 2 + 123) { ((it * 7) % 251).toByte() }
        val loads = mutableListOf<Long>()
        val cache = TelegramChunkCache(maxChunks = 4, chunkSize = chunkSize)

        val position = chunkSize + 5000L
        val result = cache.read("f1", position = position, length = 300, totalSize = data.size.toLong(), loader = fakeLoader(loads, data))

        assertEquals(listOf(1L), loads)
        assertArrayEquals(data.copyOfRange(position.toInt(), position.toInt() + 300), result)
    }

    @Test
    fun readPastEndReturnsShortArray() = runBlocking {
        val data = ByteArray(chunkSize + 100) { 9 }
        val loads = mutableListOf<Long>()
        val cache = TelegramChunkCache(maxChunks = 4, chunkSize = chunkSize)

        val position = chunkSize + 50L
        val result = cache.read("f1", position = position, length = 500, totalSize = data.size.toLong(), loader = fakeLoader(loads, data))

        assertEquals(50, result.size)
        assertArrayEquals(ByteArray(50) { 9 }, result)
    }

    @Test
    fun evictionKeepsCacheWithinLimit() = runBlocking {
        val data = ByteArray(chunkSize * 4) { (it % 251).toByte() }
        val loads = mutableListOf<Long>()
        val cache = TelegramChunkCache(maxChunks = 2, chunkSize = chunkSize)
        val loader = fakeLoader(loads, data)

        cache.read("f1", position = 0L, length = 16, totalSize = data.size.toLong(), loader = loader)
        cache.read("f1", position = chunkSize.toLong(), length = 16, totalSize = data.size.toLong(), loader = loader)
        cache.read("f1", position = chunkSize * 2L, length = 16, totalSize = data.size.toLong(), loader = loader)
        // Chunk 0 was evicted, chunk 2 is cached.
        cache.read("f1", position = chunkSize * 2L, length = 16, totalSize = data.size.toLong(), loader = loader)
        cache.read("f1", position = 0L, length = 16, totalSize = data.size.toLong(), loader = loader)

        assertEquals(listOf(0L, 1L, 2L, 0L), loads)
    }

    @Test
    fun cacheIsSharedAcrossDataSources() = runBlocking {
        val data = ByteArray(chunkSize) { 3 }
        val loads = mutableListOf<Long>()
        val cache = TelegramChunkCache(maxChunks = 2, chunkSize = chunkSize)
        val loader = fakeLoader(loads, data)

        cache.read("file-a", 0L, 10, data.size.toLong(), loader)
        cache.read("file-b", 0L, 10, data.size.toLong(), loader)
        cache.read("file-a", 5L, 10, data.size.toLong(), loader)

        // Same chunk index, different files must not collide.
        assertEquals(listOf(0L, 0L), loads)
    }

    @Test
    fun chunkSizeMustBeAligned() {
        try {
            TelegramChunkCache(maxChunks = 1, chunkSize = 100)
            throw AssertionError("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun defaultChunkSizeMatchesReaderConstant() {
        assertEquals(TelegramChunkReader.CHUNK_SIZE, TelegramChunkCache().chunkSize())
    }
}
