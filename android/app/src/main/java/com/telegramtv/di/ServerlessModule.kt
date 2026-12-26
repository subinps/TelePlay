package com.telegramtv.di

import com.telegramtv.serverless.streaming.TelegramChunkCache
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt bindings available for serverless mode in phase 1.
 *
 * TelegramSession, ServerlessLibraryRepository and TelegramChunkReader have no
 * implementation yet because TDLib and Room are not added. They are injected
 * directly once those are implemented; nothing in the current app graph asks
 * for them, so the build stays valid without fake implementations.
 */
@Module
@InstallIn(SingletonComponent::class)
object ServerlessModule {

    /**
     * One shared chunk cache per process. 16 MiB at the default chunk size.
     */
    @Provides
    @Singleton
    fun provideTelegramChunkCache(): TelegramChunkCache = TelegramChunkCache()
}
