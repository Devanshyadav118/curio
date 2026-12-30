package com.example.di

import android.content.Context
import androidx.room.Room
import com.example.data.download.AdaptiveDownloadBridge
import com.example.data.download.AdaptiveDownloadScheduler
import com.example.data.download.Media3AdaptiveDownloadScheduler
import com.example.data.local.AppDatabase
import com.example.data.local.ContentDao
import com.example.data.local.DownloadDao
import com.example.data.local.FeedSourceDao
import com.example.data.local.PlaylistDao
import com.example.data.local.PreferencesRepository
import com.example.data.remote.HackerTubeDatasetSource
import com.example.data.remote.HttpClientProvider
import com.example.data.remote.MediaProbeService
import com.example.data.remote.OkHttpMediaProbeService
import com.example.data.remote.RssFeedSource
import com.example.data.remote.ShareLinkResolver
import com.example.data.repository.CurioRepository
import com.example.data.repository.DefaultCurioRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import javax.inject.Named
import javax.inject.Singleton

/**
 * Application-scoped Hilt graph preparing Curio for TeamNewPipe NewPlayer integration
 * (which requires Hilt for binding its MediaRepository implementation).
 */
@Module
@InstallIn(SingletonComponent::class)
object CurioHiltModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = HttpClientProvider.createOkHttpClient()

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "curio.db",
        )
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .build()

    @Provides
    fun provideContentDao(database: AppDatabase): ContentDao = database.contentDao()

    @Provides
    fun provideFeedSourceDao(database: AppDatabase): FeedSourceDao = database.feedSourceDao()

    @Provides
    fun providePlaylistDao(database: AppDatabase): PlaylistDao = database.playlistDao()

    @Provides
    fun provideDownloadDao(database: AppDatabase): DownloadDao = database.downloadDao()

    @Provides
    @Singleton
    fun provideAdaptiveDownloadBridge(
        @ApplicationContext context: Context,
        okHttpClient: OkHttpClient,
        downloadDao: DownloadDao,
    ): AdaptiveDownloadBridge = AdaptiveDownloadBridge(context, okHttpClient, downloadDao)

    @Provides
    @Singleton
    fun provideAdaptiveDownloadScheduler(
        @ApplicationContext context: Context,
    ): AdaptiveDownloadScheduler = Media3AdaptiveDownloadScheduler(context)

    @Provides
    @Singleton
    fun providePreferencesRepository(@ApplicationContext context: Context): PreferencesRepository =
        PreferencesRepository(context)

    @Provides
    @Singleton
    fun provideMediaProbeService(okHttpClient: OkHttpClient): MediaProbeService =
        OkHttpMediaProbeService(okHttpClient)

    @Provides
    @Singleton
    @Named("rss")
    fun provideRssFeedSource(okHttpClient: OkHttpClient): com.example.data.remote.ContentSource =
        RssFeedSource(okHttpClient)

    @Provides
    @Singleton
    @Named("hackertube")
    fun provideHackerTubeSource(okHttpClient: OkHttpClient): com.example.data.remote.ContentSource =
        HackerTubeDatasetSource(okHttpClient)

    @Provides
    @Singleton
    fun provideShareLinkResolver(okHttpClient: OkHttpClient): ShareLinkResolver =
        ShareLinkResolver(okHttpClient)

    @Provides
    @Singleton
    fun provideCurioRepository(
        @ApplicationContext context: Context,
        contentDao: ContentDao,
        feedSourceDao: FeedSourceDao,
        playlistDao: PlaylistDao,
        downloadDao: DownloadDao,
        preferencesRepository: PreferencesRepository,
        probeService: MediaProbeService,
        @Named("rss") rssFeedSource: com.example.data.remote.ContentSource,
        @Named("hackertube") hackerTubeSource: com.example.data.remote.ContentSource,
        shareLinkResolver: ShareLinkResolver,
        adaptiveDownloadScheduler: AdaptiveDownloadScheduler,
    ): CurioRepository = DefaultCurioRepository(
        context = context,
        contentDao = contentDao,
        feedSourceDao = feedSourceDao,
        playlistDao = playlistDao,
        downloadDao = downloadDao,
        preferencesRepository = preferencesRepository,
        probeService = probeService,
        rssFeedSource = rssFeedSource,
        hackerTubeSource = hackerTubeSource,
        shareLinkResolver = shareLinkResolver,
        adaptiveDownloadScheduler = adaptiveDownloadScheduler,
    )
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DownloadWorkerEntryPoint {
    fun database(): AppDatabase
    fun okHttpClient(): OkHttpClient
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface MediaDownloadServiceEntryPoint {
    fun adaptiveDownloadBridge(): AdaptiveDownloadBridge
}
