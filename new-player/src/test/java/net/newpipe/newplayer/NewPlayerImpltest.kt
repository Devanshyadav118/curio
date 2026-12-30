package net.newpipe.newplayer

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.pm.ServiceInfo
import android.os.Looper
import android.text.TextUtils
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import net.newpipe.newplayer.exoplayer.ExoPlayerController
import net.newpipe.newplayer.repository.DelayTestRepository
import net.newpipe.newplayer.repository.MockMediaRepository
import net.newpipe.newplayer.service.NewPlayerService
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Ignore
import org.junit.Test
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class NewPlayerImpltest {
    val mockExoPlayer = mockk<ExoPlayer>(relaxed = true)
    val mockExoPlayerController = mockk<ExoPlayerController>(relaxed = true)
    val mockMediaController = mockk<MediaController>(relaxed = true)
    val mockApp = mockk<Application>(relaxed = true)
    val mockMediaItem = mockk<MediaItem>(relaxed = true)
    val playerActivityClass = Activity::class.java
    val repository = DelayTestRepository(MockMediaRepository(), 100.milliseconds)
    private val currentPlayer = MutableStateFlow<ExoPlayer?>(null)
    private val playerEvents = MutableSharedFlow<ExoPlayerController.ExoPlayerEvent>()
    var exoPlayerBuildCount = 0
    lateinit var player: NewPlayerImpl

    init {
        mockkStatic(Looper::class)
        mockkStatic(TextUtils::class)
        mockkStatic(Log::class)
        mockkConstructor(ComponentName::class)
        mockkConstructor(Intent::class)
        mockkConstructor(SessionToken::class)
        mockkConstructor(MediaController.Builder::class)

        val mockLooper = mockk<Looper>(relaxed = true)
        val mockPackageManager = mockk<PackageManager>(relaxed = true)
        val mockResolveInfo = mockk<ResolveInfo>(relaxed = true)
        val mockServiceInfo = mockk<ServiceInfo>(relaxed = true)
        mockResolveInfo.serviceInfo = mockServiceInfo
        mockServiceInfo.name = "ComponentNameTest"

        every { Looper.myLooper() } returns mockLooper
        every { TextUtils.isEmpty(any()) } returns true
        every { Log.i(any(), any()) } returns 1
        every { anyConstructed<ComponentName>().packageName } returns "net.newpipe.newplayer.test"
        every { anyConstructed<ComponentName>().className } returns "ComponentNameTest"
        every { anyConstructed<ComponentName>().hashCode() } returns 1
        every { anyConstructed<Intent>().setPackage(any()) } returns mockk<Intent>(relaxed = true)
        every { TextUtils.equals(any(), any()) } returns true
        every { anyConstructed<MediaController.Builder>().buildAsync() } returns Futures.immediateFuture(mockMediaController)
        every { mockApp.packageManager } returns mockPackageManager
        every { mockPackageManager.queryIntentServices(any(), any<Int>()) } returns listOf(mockResolveInfo)
    }

    companion object {
        @JvmStatic
        @BeforeClass
        fun init() {
            Dispatchers.setMain(UnconfinedTestDispatcher())

            mockkStatic(Util::class)
            every { Util.isRunningOnEmulator() } returns false
        }

        @JvmStatic
        @AfterClass
        fun reset() {
            Dispatchers.resetMain()
        }
    }

    @Before
    fun resetSpy() {
        clearMocks(mockExoPlayer)
        clearMocks(mockExoPlayerController)
        currentPlayer.value = null
        exoPlayerBuildCount = 0
        every { mockExoPlayerController.currentPlayer } returns currentPlayer
        every { mockExoPlayerController.playerEvents } returns playerEvents
        every { mockExoPlayerController.createExoPlayer() } answers {
            exoPlayerBuildCount++
            currentPlayer.value = mockExoPlayer
        }
        player = newPlayerImpl()
    }

    private fun newPlayerImpl() = NewPlayerImpl(
        mockApp,
        exoPlayerController = mockExoPlayerController,
        playerActivityClass = playerActivityClass,
        repository = repository
    )

    // prepare() is private, adding the first item is what sets the ExoPlayer up.
    private fun setUpExoPlayer() = player.addToPlaylist("item")

    private fun registerErrorHandler(result: PlaybackErrorHandleResult): PlaybackErrorHandler {
        val handler = mockk<PlaybackErrorHandler>()
        every { handler.onError(any()) } returns result
        player.registerPlaybackErrorCallback(handler)
        return handler
    }

    @Test
    fun onPlayBackError_pauseExoPlayer() {
        setUpExoPlayer()
        player.onPlayBackError(Exception("test"))
        verify (exactly = 1) { mockExoPlayer.pause() }
    }

    @Test
    fun onPlayBackError_offerErrorToRegisteredHandler() {
        val handler = registerErrorHandler(PlaybackErrorHandleResult.NOT_RESOLVED)
        setUpExoPlayer()
        // Escalating reads the current item. Letting mockk create that mock on the fly inside the
        // error coroutine breaks MediaItem's class initialization.
        every { mockExoPlayer.currentMediaItem } returns mockMediaItem

        val exception = Exception("test")
        player.onPlayBackError(exception)

        verify (exactly = 1) { handler.onError(exception) }
    }

    @Test
    fun onPlayBackError_notOfferErrorToUnregisteredHandler() {
        val handler = registerErrorHandler(PlaybackErrorHandleResult.RESOLVED)
        player.unregisterPlaybackErrorCallback(handler)
        setUpExoPlayer()
        every { mockExoPlayer.currentMediaItem } returns mockMediaItem

        player.onPlayBackError(Exception("test"))

        verify (exactly = 0) { handler.onError(any()) }
    }

    @Test
    fun onPlayBackError_notPauseExoPlayerIfHandlerResolvedIt() {
        registerErrorHandler(PlaybackErrorHandleResult.RESOLVED)
        setUpExoPlayer()

        player.onPlayBackError(Exception("test"))

        verify (exactly = 0) { mockExoPlayer.pause() }
    }

    @Test
    fun onPlayBackError_pauseExoPlayerIfHandlerDidNotResolveIt() {
        registerErrorHandler(PlaybackErrorHandleResult.NOT_RESOLVED)
        setUpExoPlayer()
        // Escalating reads the current item. Letting mockk create that mock on the fly inside the
        // error coroutine breaks MediaItem's class initialization.
        every { mockExoPlayer.currentMediaItem } returns mockMediaItem

        player.onPlayBackError(Exception("test"))

        verify (exactly = 1) { mockExoPlayer.pause() }
    }

    @Test
    fun addToPlaylist_setupNewExoplayer() {
        setUpExoPlayer()
        assertEquals(1, exoPlayerBuildCount)
        assertSame(mockExoPlayer, player.exoPlayer.value)
        verify(exactly = 1) { mockExoPlayerController.createExoPlayer() }
    }

    @Test
    fun timelineChanged_updatesPlaylistFromCurrentPlayer() {
        setUpExoPlayer()
        val item = MediaItem.Builder().setMediaId("123").build()
        every { mockExoPlayer.mediaItemCount } returns 1
        every { mockExoPlayer.getMediaItemAt(0) } returns item

        runBlocking {
            playerEvents.emit(
                ExoPlayerController.ExoPlayerEvent.TimelineChanged(
                    mockk<Timeline>(), Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED
                )
            )
        }

        assertEquals(listOf(item), player.playlist.value)
    }

    @Test
    fun timelineChanged_otherReasonDoesNotUpdatePlaylist() {
        setUpExoPlayer()
        runBlocking {
            playerEvents.emit(
                ExoPlayerController.ExoPlayerEvent.TimelineChanged(
                    mockk<Timeline>(), Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE
                )
            )
        }

        assertEquals(emptyList<MediaItem>(), player.playlist.value)
        verify(exactly = 0) { mockExoPlayer.getMediaItemAt(any()) }
    }

    @Test
    fun play_notSetupNewExoPlayerWhenReprepared() {
        setUpExoPlayer()
        every { mockExoPlayer.playbackState } returns Player.STATE_IDLE

        player.play()

        assertEquals(1, exoPlayerBuildCount)
    }

    @Test
    fun addToPlaylist_setUpMediaController() {
        setUpExoPlayer()
        verify (exactly = 1) { anyConstructed<MediaController.Builder>().buildAsync() }
    }

    @Test
    fun addToPlaylist_handOverNewPlayerToService() {
        setUpExoPlayer()
        assertSame(player, NewPlayerService.newPlayer)
    }

    @Test
    fun play_notSetUpMediaControllerWhenReprepared() {
        setUpExoPlayer()
        every { mockExoPlayer.playbackState } returns Player.STATE_IDLE

        player.play()

        //Media controller should be built only one time
        verify (exactly = 1) { anyConstructed<MediaController.Builder>().buildAsync() }
    }

    @Test
    fun play_prepareExoPlayerAgainWhenIdle() {
        setUpExoPlayer()
        clearMocks(mockExoPlayer)
        every { mockExoPlayer.playbackState } returns Player.STATE_IDLE

        player.play()

        verify (exactly = 1) { mockExoPlayer.prepare() }
    }

    @Test
    fun play_notSetUpExoPlayerIfThereIsNone() {
        player.play()
        assertEquals(0, exoPlayerBuildCount)
    }

    @Test
    fun play_playIfCurrentMediaItemIsNotNull() {
        setUpExoPlayer()
        every { mockExoPlayer.playbackState } returns Player.STATE_READY
        player.play()
        verify (exactly = 1) { mockExoPlayer.prepare() }
        verify (exactly = 1) { mockExoPlayer.play() }
        verify (exactly = 0) { mockExoPlayer.seekTo(any(), any()) }
    }

    @Test
    fun play_restartsCurrentItemWhenPlaybackEnded() {
        setUpExoPlayer()
        every { mockExoPlayer.playbackState } returns Player.STATE_ENDED
        every { mockExoPlayer.currentMediaItemIndex } returns 2
        player.play()
        verify (exactly = 1) { mockExoPlayer.seekTo(2, 0L) }
        verify (exactly = 1) { mockExoPlayer.play() }
    }

    @Test
    fun play_notPlayIfCurrentMediaItemIsNull() {
        setUpExoPlayer()
        every { mockExoPlayer.currentMediaItem } returns null
        player.play()
        verify (exactly = 0) { mockExoPlayer.play() }
    }

    @Test
    fun pause() {
        setUpExoPlayer()
        player.pause()
        verify (exactly = 1) { mockExoPlayer.pause() }
    }

    @Test
    fun addToPlaylist_prepareExoPlayerIfNotPrepared() {
        player.addToPlaylist("item")
        verify (exactly = 1) { mockExoPlayer.prepare() }
    }

    @Test
    fun addToPlaylist_notPrepareExoPlayerIfAlreadyPrepared() {
        setUpExoPlayer()
        clearMocks(mockExoPlayer)
        player.addToPlaylist("item")
        verify (exactly = 0) { mockExoPlayer.prepare() }
    }

    @Ignore("Find a way to test code inside launchJobAndCollectError")
    @Test
    fun addToPlaylist_addMediaSource() {
        player.addToPlaylist("item")
//        try {
//            Dispatchers.Main.job.join()
//        } catch (e : Exception) { }
//        coVerify (exactly = 2) { mockExoPlayer.addMediaSource(any()) }
    }

    @Test
    fun movePlaylistItem() {
        setUpExoPlayer()
        player.movePlaylistItem(0, 1)
        verify (exactly = 1){ mockExoPlayer.moveMediaItem(0, 1) }
    }

    @Test
    fun removePlaylistItem_removeItem() {
        setUpExoPlayer()
        val mediaItem = MediaItem.Builder().setMediaId("123").build()
        every { mockExoPlayer.mediaItemCount } returns 1
        every { mockExoPlayer.getMediaItemAt(any()) } returns mediaItem
        player.removePlaylistItem(123)
        verify (exactly = 1) { mockExoPlayer.removeMediaItem(0) }
    }

    @Test
    fun removePlaylistItem_notRemoveItem() {
        setUpExoPlayer()
        val mediaItem = MediaItem.Builder().setMediaId("123").build()
        every { mockExoPlayer.mediaItemCount } returns 1
        every { mockExoPlayer.getMediaItemAt(any()) } returns mediaItem
        player.removePlaylistItem(124)
        verify (exactly = 0) { mockExoPlayer.removeMediaItem(0) }
    }

    @Ignore("Mock currentChapters.value and test the selection of a chapter")
    @Test
    fun selectChapter() {
        player.selectChapter(0)
    }

    @Test(expected = IndexOutOfBoundsException::class)
    fun selectChapter_throwsException() {
        player.selectChapter(3)
    }

    @Test
    fun release() {
        setUpExoPlayer()
        player.release()
        verify (exactly = 1) { mockMediaController.release() }
        verify (exactly = 1) { mockExoPlayerController.release() }
        verify (exactly = 0) { mockExoPlayer.release() }
    }

}