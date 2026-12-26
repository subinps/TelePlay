package com.telegramtv.di

import com.telegramtv.serverless.auth.TelegramSession
import com.telegramtv.serverless.library.RepositoryMediaLocator
import com.telegramtv.serverless.library.RoomServerlessLibraryRepository
import com.telegramtv.serverless.library.ServerlessLibraryRepository
import com.telegramtv.serverless.streaming.TelegramChunkCache
import com.telegramtv.serverless.streaming.TelegramChunkReader
import com.telegramtv.serverless.streaming.TelegramMediaLocator
import com.telegramtv.serverless.tdlib.TdlibChunkReader
import com.telegramtv.serverless.tdlib.TdlibTelegramSession
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt bindings for serverless mode.
 *
 * TDLib backed [TdlibTelegramSession] fails gracefully with a clear message
 * when native libraries are not packaged (see [TdlibNative]). Room backed
 * [RoomServerlessLibraryRepository] stores the local library.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ServerlessModule {

    @Binds
    @Singleton
    abstract fun bindTelegramSession(impl: TdlibTelegramSession): TelegramSession

    @Binds
    @Singleton
    abstract fun bindServerlessLibraryRepository(
        impl: RoomServerlessLibraryRepository
    ): ServerlessLibraryRepository

    @Binds
    @Singleton
    abstract fun bindTelegramChunkReader(impl: TdlibChunkReader): TelegramChunkReader

    @Binds
    @Singleton
    abstract fun bindTelegramMediaLocator(impl: RepositoryMediaLocator): TelegramMediaLocator
}

@Module
@InstallIn(SingletonComponent::class)
object ServerlessCacheModule {

    /**
     * One shared chunk cache per process. 16 MiB at the default chunk size.
     */
    @Provides
    @Singleton
    fun provideTelegramChunkCache(): TelegramChunkCache = TelegramChunkCache()
}
