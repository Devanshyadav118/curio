package com.example.di

import android.app.Application
import android.content.Context
import androidx.annotation.OptIn
import androidx.core.graphics.drawable.IconCompat
import androidx.media3.common.util.UnstableApi
import androidx.room.Room
import com.example.BuildConfig
import com.example.MainActivity
import com.example.data.auth.YouTubeAccountManager
import com.example.data.download.AdaptiveDownloadBridge
import com.example.data.download.AdaptiveDownloadScheduler
import com.example.data.download.Media3AdaptiveDownloadScheduler
import com.example.data.local.AppDatabase
import com.example.data.local.ContentDao
import com.example.data.local.DownloadDao
import com.example.data.local.FeedSourceDao
import com.example.data.local.HackerTubeDao
import com.example.data.local.PlaylistDao
import com.example.data.local.PreferencesRepository
import com.example.data.player.CurioExoPlayerFactory
import com.example.data.player.CurioMediaRepository
import com.example.data.player.CurioPlayerCoordinator
import com.example.data.remote.HackerTubeApiClient
import com.example.data.remote.HackerTubeDatasetSource
import com.example.data.remote.HackerTubeEndpointConfig
import com.example.data.remote.HackerTubeZipImporter
import com.example.data.remote.HttpClientProvider
import com.example.data.remote.MediaProbeService
import com.example.data.remote.NewPipeVideoStreamExtractor
import com.example.data.remote.OkHttpMediaProbeService
import com.example.data.remote.RssFeedSource
import com.example.data.remote.ShareLinkResolver
import com.example.data.remote.VideoStreamExtractor
import com.example.data.repository.CurioRepository
import com.example.data.repository.DefaultCurioRepository
import com.example.model.ContentItem
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.newpipe.newplayer.NewPlayer
import net.newpipe.newplayer.NewPlayerImpl
import net.newpipe.newplayer.exoplayer.ExoPlayerController
import okhttp3.OkHttpClient
import javax.inject.Named
import javax.inject.Singleton

/**
 * Application-scoped Hilt graph wiring Curio's Room v5 catalogue, live-API-first HackerTube
 * client + official dataset importer, NewPipeExtractor resolver, and vendored TeamNewPipe NewPlayer.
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
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
            )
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
    fun provideHackerTubeDao(database: AppDatabase): HackerTubeDao = database.hackerTubeDao()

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
    fun provideHackerTubeEndpointConfig(): HackerTubeEndpointConfig =
        HackerTubeEndpointConfig(
            apiBaseUrl = BuildConfig.HACKERTUBE_API_BASE_URL,
            datasetUrl = BuildConfig.HACKERTUBE_DATASET_URL,
        )

    @Provides
    @Singleton
    fun provideHackerTubeApiClient(
        okHttpClient: OkHttpClient,
        config: HackerTubeEndpointConfig,
    ): HackerTubeApiClient = HackerTubeApiClient(okHttpClient, config)

    @Provides
    @Singleton
    fun provideHackerTubeZipImporter(
        @ApplicationContext context: Context,
        okHttpClient: OkHttpClient,
        contentDao: ContentDao,
        hackerTubeDao: HackerTubeDao,
    ): HackerTubeZipImporter = HackerTubeZipImporter(context, okHttpClient, contentDao, hackerTubeDao)

    @Provides
    @Singleton
    fun provideYouTubeAccountManager(
        @ApplicationContext context: Context,
    ): YouTubeAccountManager = YouTubeAccountManager.create(context)

    @Provides
    @Singleton
    fun provideVideoStreamExtractor(
        okHttpClient: OkHttpClient,
        contentDao: ContentDao,
        youTubeAccountManager: YouTubeAccountManager,
    ): VideoStreamExtractor =
        NewPipeVideoStreamExtractor(
            okHttpClient = okHttpClient,
            onMetadataExtracted = { meta ->
                val ytId = RssFeedSource.extractYouTubeVideoId(meta.canonicalUrl) ?: return@NewPipeVideoStreamExtractor
                val isLong = meta.durationMs != null && meta.durationMs >= ContentItem.LONG_FORM_DURATION_MS
                contentDao.updateExtractedMetadata(
                    id = ytId,
                    durationMs = meta.durationMs,
                    viewCount = meta.viewCount,
                    thumbnailUrl = meta.thumbnailUrl,
                    description = meta.description,
                    isLongForm = isLong,
                )
            },
            authContextProvider = youTubeAccountManager::currentAuthContext,
            onAuthValidated = youTubeAccountManager::markSessionValidated,
            onAuthRejected = { reason -> youTubeAccountManager.markSessionNeedsReauth(reason) },
        )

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
        hackerTubeEndpointConfig: HackerTubeEndpointConfig,
        videoStreamExtractor: VideoStreamExtractor,
        hackerTubeDao: HackerTubeDao,
        hackerTubeApiClient: HackerTubeApiClient,
        hackerTubeZipImporter: HackerTubeZipImporter,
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
        hackerTubeEndpointConfig = hackerTubeEndpointConfig,
        videoStreamExtractor = videoStreamExtractor,
        hackerTubeDao = hackerTubeDao,
        hackerTubeApiClient = hackerTubeApiClient,
        hackerTubeZipImporter = hackerTubeZipImporter,
    )

    @Provides
    @Singleton
    fun provideCurioMediaRepository(
        curioRepository: CurioRepository,
        videoStreamExtractor: VideoStreamExtractor,
        youTubeAccountManager: YouTubeAccountManager,
    ): CurioMediaRepository = CurioMediaRepository(
        curioRepository = curioRepository,
        videoStreamExtractor = videoStreamExtractor,
    ).also { mediaRepo ->
        youTubeAccountManager.setOnSessionChangedListener {
            mediaRepo.invalidateAll()
        }
    }

    @Provides
    @Singleton
    fun provideCurioPlayerCoordinator(
        @ApplicationContext context: Context,
        curioRepository: CurioRepository,
        curioMediaRepository: CurioMediaRepository,
        youTubeAccountManager: YouTubeAccountManager,
    ): CurioPlayerCoordinator = CurioPlayerCoordinator(
        appContext = context,
        curioRepository = curioRepository,
        curioMediaRepository = curioMediaRepository,
        isSignedInProvider = { youTubeAccountManager.state.value.isSignedIn },
    )

    @OptIn(UnstableApi::class)
    @Provides
    @Singleton
    fun provideExoPlayerController(
        @ApplicationContext context: Context,
        okHttpClient: OkHttpClient,
        adaptiveDownloadBridge: AdaptiveDownloadBridge,
    ): ExoPlayerController = ExoPlayerController(
        context = context,
        exoPlayerFactory = CurioExoPlayerFactory(
            okHttpClient = okHttpClient,
            cacheDataSourceFactory = adaptiveDownloadBridge.cacheDataSourceFactory,
        ),
    )

    @OptIn(UnstableApi::class)
    @Provides
    @Singleton
    fun provideNewPlayer(
        app: Application,
        exoPlayerController: ExoPlayerController,
        curioMediaRepository: CurioMediaRepository,
        coordinator: CurioPlayerCoordinator,
    ): NewPlayer {
        val player = NewPlayerImpl(
            app = app,
            exoPlayerController = exoPlayerController,
            playerActivityClass = MainActivity::class.java,
            repository = curioMediaRepository,
            notificationIcon = IconCompat.createWithResource(
                app,
                net.newpipe.newplayer.R.drawable.new_player_tiny_icon,
            ),
            rescueStreamFault = coordinator::handleStreamFault,
        )
        coordinator.attach(player)
        return player
    }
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
