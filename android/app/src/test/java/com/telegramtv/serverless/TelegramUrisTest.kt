package com.telegramtv.serverless

import com.telegramtv.serverless.streaming.TelegramChunkReader
import com.telegramtv.serverless.streaming.TelegramUris
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TelegramUrisTest {

    @Test
    fun buildsExpectedUri() {
        assertEquals("telegram://file/42", TelegramUris.uriString(42))
    }

    @Test
    fun parsesPlainUri() {
        assertEquals(42L, TelegramUris.parseLocalFileIdString("telegram://file/42"))
    }

    @Test
    fun parsesUriWithTrailingSlashAndQuery() {
        assertEquals(7L, TelegramUris.parseLocalFileIdString("telegram://file/7/"))
        assertEquals(7L, TelegramUris.parseLocalFileIdString("telegram://file/7?start=10"))
    }

    @Test
    fun schemeAndHostAreCaseInsensitive() {
        assertEquals(9L, TelegramUris.parseLocalFileIdString("TELEGRAM://FILE/9"))
    }

    @Test
    fun rejectsOtherUris() {
        assertNull(TelegramUris.parseLocalFileIdString("http://10.0.0.5:8000/api/stream/42"))
        assertNull(TelegramUris.parseLocalFileIdString("telegram://chat/42"))
        assertNull(TelegramUris.parseLocalFileIdString("telegram://file/"))
        assertNull(TelegramUris.parseLocalFileIdString("telegram://file/abc"))
        assertNull(TelegramUris.parseLocalFileIdString("telegram://file/0"))
        assertNull(TelegramUris.parseLocalFileIdString("telegram://file/-1"))
    }

    @Test
    fun chunkAlignmentAndSizeAreValid() {
        assertEquals(4096L, TelegramChunkReader.CHUNK_ALIGNMENT)
        assertEquals(0, TelegramChunkReader.CHUNK_SIZE % TelegramChunkReader.CHUNK_ALIGNMENT.toInt())
    }
}
