package net.newpipe.newplayer.uiModel

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.VideoSize
import androidx.media3.common.Player
import androidx.media3.common.util.Size
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.verify
import android.text.TextUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import androidx.media3.common.Format
import net.newpipe.newplayer.data.Chapter
import net.newpipe.newplayer.InternalNewPlayer
import net.newpipe.newplayer.NewPlayer
import net.newpipe.newplayer.data.PlayMode
import net.newpipe.newplayer.data.RepeatMode
import net.newpipe.newplayer.PlaybackErrorHandleResult
import net.newpipe.newplayer.PlaybackErrorHandleResult.NOT_RESOLVED
import net.newpipe.newplayer.PlaybackErrorHandleResult.RESOLVED
import net.newpipe.newplayer.PlaybackErrorHandler
import net.newpipe.newplayer.repository.MediaRepository
import net.newpipe.newplayer.ui.ContentScale
import net.newpipe.newplayer.uiModel.uiState.DeviceControlsUiState
import net.newpipe.newplayer.uiModel.uiState.MediaDetailsUiState
import net.newpipe.newplayer.uiModel.uiState.PlaybackProgressUiState
import net.newpipe.newplayer.uiModel.uiState.PlaybackSettingsUiState
import net.newpipe.newplayer.uiModel.uiState.PlaybackUiState
import net.newpipe.newplayer.uiModel.uiState.PresentationUiState
import net.newpipe.newplayer.uiModel.uiState.VideoUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.AfterClass
import org.junit.BeforeClass
import org.junit.Test
import java.net.URL

@OptIn(ExperimentalCoroutinesApi::class)
class NewPlayerViewModelImpltest {
    private val mockNewPlayer = mockk<InternalNewPlayer>(relaxed = true)
    val mockExoPlayer = mockk<StateFlow<Player?>>(relaxed = true)
    val mockApp = mockk<Application>(relaxed = true)
    var playerViewModel: NewPlayerViewModelImpl

    init {
        mockkStatic(Uri::class)
        mockkStatic(ContextCompat::class)
        mockkStatic(Log::class)
        mockkStatic(SystemClock::class)

        val mockAudioManager = mockk<AudioManager>(relaxed = true)

        every { Uri.parse(any()) } returns mockk<Uri>(relaxed = true)
        every { Log.i(any(), any()) } returns 1
        every { Log.d(any(), any()) } returns 1
        every { SystemClock.elapsedRealtime() } returns 0L
        every { mockAudioManager.getStreamVolume(any()) } returns 0
        every { mockAudioManager.getStreamMaxVolume(any()) } returns 1
        every { ContextCompat.getSystemService(any(), AudioManager::class.java) } returns mockAudioManager
        every { mockApp.applicationContext } returns mockk<Context>(relaxed = true)
        every { mockNewPlayer.playBackMode } returns MutableStateFlow(PlayMode.IDLE)
        every { mockNewPlayer.playlist } returns MutableStateFlow(listOf(
            playlistItem("0"),
            playlistItem("1"),
            playlistItem("2")
        ))
        every { mockNewPlayer.exoPlayer } returns mockExoPlayer
        // Collecting a relaxed mock flow throws, so the flows the view model collects are either
        // real flows or suspend forever.
        coEvery { mockExoPlayer.collect(any()) } coAnswers { awaitCancellation() }
        every { mockNewPlayer.currentlyPlaying } returns MutableStateFlow(null)
        every { mockNewPlayer.currentChapters } returns MutableStateFlow(emptyList())
        every { mockNewPlayer.currentlyAvailableTracks } returns MutableStateFlow(emptyList())
        every { mockNewPlayer.currentlyPlayingTracks } returns MutableStateFlow(emptyList())
        every { mockExoPlayer.value?.isPlaying } returns false
        every { mockExoPlayer.value?.isLoading } returns false

        playerViewModel = NewPlayerViewModelImpl(mockApp, mockNewPlayer)
    }

    companion object {
        @JvmStatic
        @BeforeClass
        fun init() {
            mockkStatic(TextUtils::class)
            every { TextUtils.isEmpty(any()) } returns true
            VideoSize.UNKNOWN
            Dispatchers.setMain(UnconfinedTestDispatcher())
        }

        @JvmStatic
        @AfterClass
        fun reset() {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun playbackUpdates_preserveBufferingAndActivePlaybackDistinction() {
        val player = mockk<Player>(relaxed = true)
        val players = MutableStateFlow<Player?>(player)
        val listener = slot<Player.Listener>()
        every { player.addListener(capture(listener)) } returns Unit
        every { player.isPlaying } returns true
        every { player.playWhenReady } returns true
        every { player.playbackState } returns Player.STATE_READY
        every { mockNewPlayer.exoPlayer } returns players
        playerViewModel = NewPlayerViewModelImpl(mockApp, mockNewPlayer)
        val original = playerViewModel.uiState.value

        assertEquals(PlaybackUiState(true, true, false), original.playback)

        every { player.isPlaying } returns false
        every { player.playbackState } returns Player.STATE_BUFFERING
        listener.captured.onIsPlayingChanged(false)
        listener.captured.onPlaybackStateChanged(Player.STATE_BUFFERING)

        assertEquals(PlaybackUiState(false, true, true), playerViewModel.uiState.value.playback)

        every { player.playWhenReady } returns false
        listener.captured.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)

        assertEquals(PlaybackUiState(false, false, true), playerViewModel.uiState.value.playback)

        players.value = null

        assertEquals(PlaybackUiState(false, false, false), playerViewModel.uiState.value.playback)
        assertEquals(original.progress, playerViewModel.uiState.value.progress)
        assertEquals(original.seeking, playerViewModel.uiState.value.seeking)
        assertEquals(original.playlist, playerViewModel.uiState.value.playlist)
        assertEquals(original.mediaDetails, playerViewModel.uiState.value.mediaDetails)
    }

    @Test
    fun videoUpdates_preserveFitModeAndOtherUiState() {
        val player = mockk<Player>(relaxed = true)
        val players = MutableStateFlow<Player?>(player)
        val listener = slot<Player.Listener>()
        every { player.addListener(capture(listener)) } returns Unit
        every { mockNewPlayer.exoPlayer } returns players
        playerViewModel = NewPlayerViewModelImpl(mockApp, mockNewPlayer)
        playerViewModel.contentFitMode = ContentScale.CROP
        val original = playerViewModel.uiState.value

        listener.captured.onVideoSizeChanged(androidx.media3.common.VideoSize(1920, 1080))
        playerViewModel.maxContentRatio = 1.5f

        assertEquals(
            VideoUiState(contentRatio = 16f / 9f, embeddedUiRatio = 1.5f, contentFitMode = ContentScale.CROP),
            playerViewModel.uiState.value.video,
        )
        assertEquals(ContentScale.CROP, playerViewModel.contentFitMode)
        assertEquals(original.playback, playerViewModel.uiState.value.playback)
        assertEquals(original.progress, playerViewModel.uiState.value.progress)
        assertEquals(original.seeking, playerViewModel.uiState.value.seeking)
        assertEquals(original.playlist, playerViewModel.uiState.value.playlist)
        assertEquals(original.mediaDetails, playerViewModel.uiState.value.mediaDetails)
    }

    @Test
    fun playbackSettingsActions_preserveAttachedPitchAndSilenceSkipping() {
        val original = playerViewModel.uiState.value
        playerViewModel.onSkipSilenceToggle(true)
        playerViewModel.onSpeedPitchChanged(1.5f, 0.75f)

        assertEquals(
            PlaybackSettingsUiState(PlaybackParameters(1.5f, 0.75f), true, true),
            playerViewModel.uiState.value.playbackSettings,
        )

        playerViewModel.onPitchDetachedToggle(false)
        assertEquals(
            PlaybackSettingsUiState(PlaybackParameters(0.75f, 0.75f), false, true),
            playerViewModel.uiState.value.playbackSettings,
        )

        playerViewModel.onSpeedPitchChanged(2f, 1f)
        assertEquals(
            PlaybackSettingsUiState(PlaybackParameters(2f, 2f), false, true),
            playerViewModel.uiState.value.playbackSettings,
        )
        verify { mockNewPlayer.skipSilence = true }
        verify { mockExoPlayer.value?.playbackParameters = PlaybackParameters(2f, 2f) }
        assertEquals(original.playback, playerViewModel.uiState.value.playback)
        assertEquals(original.video, playerViewModel.uiState.value.video)
        assertEquals(original.progress, playerViewModel.uiState.value.progress)
    }

    @Test
    fun playbackSettingsCallbacks_preservePitchPreference() {
        val player = mockk<Player>(relaxed = true)
        val listener = slot<Player.Listener>()
        every { player.addListener(capture(listener)) } returns Unit
        every { mockNewPlayer.exoPlayer } returns MutableStateFlow<Player?>(player)
        playerViewModel = NewPlayerViewModelImpl(mockApp, mockNewPlayer)
        playerViewModel.onPitchDetachedToggle(false)
        val parameters = PlaybackParameters(1.25f)
        every { player.playbackParameters } returns parameters

        listener.captured.onPlaybackParametersChanged(parameters)
        listener.captured.onSkipSilenceEnabledChanged(true)

        assertEquals(
            PlaybackSettingsUiState(parameters, pitchDetached = false, skipSilence = true),
            playerViewModel.uiState.value.playbackSettings,
        )
    }

    @Test
    fun presentationUpdates_preserveConfigurationAndOtherUiState() {
        val config = EmbeddedUiConfig(true, 0.2f, 1)
        playerViewModel.captureInitialEmbeddedUiConfig(config)
        playerViewModel.showPlaylistInAudioPlayer = true
        playerViewModel.changeUiMode(UIModeState.FULLSCREEN_VIDEO, null)
        val original = playerViewModel.uiState.value

        playerViewModel.changeUiMode(UIModeState.PIP, null)
        assertTrue(playerViewModel.uiState.value.presentation.enteringPip)
        playerViewModel.onPictureInPictureModeChanged(true)
        playerViewModel.doneEnteringPip()

        assertEquals(
            PresentationUiState(
                uiMode = UIModeState.PIP,
                embeddedUiConfig = config,
                showPlaylistInAudioPlayer = true,
            ),
            playerViewModel.uiState.value.presentation,
        )
        assertEquals(original.playback, playerViewModel.uiState.value.playback)
        assertEquals(original.video, playerViewModel.uiState.value.video)
        assertEquals(original.deviceControls, playerViewModel.uiState.value.deviceControls)
        assertEquals(original.playbackSettings, playerViewModel.uiState.value.playbackSettings)
    }

    @Test
    fun play() {
        playerViewModel.play()
        verify (exactly = 1) { mockNewPlayer.play() }
    }

    @Test
    fun pause() {
        playerViewModel.pause()
        verify (exactly = 1) { mockNewPlayer.pause() }
    }

    @Test
    fun prevStream_decreasesCurrentlyPlayingPlaylistItemValue() {
        every { mockNewPlayer.currentlyPlayingPlaylistItem } returns 4
        playerViewModel.prevStream()
        verify (exactly = 1) { mockNewPlayer.currentlyPlayingPlaylistItem = 3 }
    }

    @Test
    fun prevStream_keepsSameCurrentlyPlayingPlaylistItemValue() {
        every { mockNewPlayer.currentlyPlayingPlaylistItem } returns 0
        playerViewModel.prevStream()
        verify (exactly = 0) { mockNewPlayer.currentlyPlayingPlaylistItem = any() }
    }

    @Test
    fun nextStream_increasesCurrentlyPlayingPlaylistItemValue() {
        every { mockNewPlayer.currentlyPlayingPlaylistItem } returns 4
        every { mockExoPlayer.value?.mediaItemCount } returns 6
        playerViewModel.nextStream()
        verify (exactly = 1) { mockNewPlayer.currentlyPlayingPlaylistItem = 5 }
    }

    @Test
    fun nextStream_keepsSameCurrentlyPlayingPlaylistItemValue() {
        every { mockNewPlayer.currentlyPlayingPlaylistItem } returns 5
        every { mockExoPlayer.value?.mediaItemCount } returns 6
        playerViewModel.nextStream()
        verify (exactly = 0) { mockNewPlayer.currentlyPlayingPlaylistItem = any() }
    }

    @Test
    fun changeUiMode_pipFromAudioMode() {
        playerViewModel.changeUiMode(UIModeState.EMBEDDED_AUDIO, null)
        playerViewModel.changeUiMode(UIModeState.PIP, null)
        assertEquals(UIModeState.EMBEDDED_VIDEO, playerViewModel.uiState.value.presentation.uiMode)
        assertTrue(playerViewModel.uiState.value.presentation.enteringPip)
    }

    @Test
    fun changeUiMode_pipFromVideoControllerUiVisible() {
        playerViewModel.changeUiMode(UIModeState.FULLSCREEN_VIDEO_CONTROLLER_UI, null)
        playerViewModel.changeUiMode(UIModeState.PIP, null)
        assertEquals(UIModeState.FULLSCREEN_VIDEO, playerViewModel.uiState.value.presentation.uiMode)
        assertTrue(playerViewModel.uiState.value.presentation.enteringPip)
    }

    @Test
    fun changeUiMode_pip() {
        playerViewModel.changeUiMode(UIModeState.EMBEDDED_VIDEO, null)
        playerViewModel.changeUiMode(UIModeState.PIP, null)
        assertEquals(UIModeState.EMBEDDED_VIDEO, playerViewModel.uiState.value.presentation.uiMode)
        assertTrue(playerViewModel.uiState.value.presentation.enteringPip)
    }

    @Test
    fun changeUiMode_notFullscreenFromFullscreen() {
        val embeddedUiConfig = EmbeddedUiConfig(true, 0.2f, 1)
        playerViewModel.changeUiMode(UIModeState.FULLSCREEN_VIDEO, embeddedUiConfig)
        playerViewModel.changeUiMode(UIModeState.EMBEDDED_VIDEO, null)
        assertEquals(UIModeState.EMBEDDED_VIDEO, playerViewModel.uiState.value.presentation.uiMode)
        assertEquals(embeddedUiConfig, playerViewModel.uiState.value.presentation.embeddedUiConfig)
    }

    @Test
    fun captureInitialEmbeddedUiConfig_restoresWhenStartedInFullscreen() {
        val initialUiConfig = EmbeddedUiConfig(true, 0.2f, 1)

        // Simulate NewPlayer being launched directly into fullscreen, as the standalone app does.
        playerViewModel.captureInitialEmbeddedUiConfig(initialUiConfig)
        playerViewModel.changeUiMode(UIModeState.FULLSCREEN_VIDEO, null)
        assertEquals(initialUiConfig, playerViewModel.uiState.value.presentation.embeddedUiConfig)

        playerViewModel.changeUiMode(UIModeState.EMBEDDED_VIDEO, null)
        assertEquals(initialUiConfig, playerViewModel.uiState.value.presentation.embeddedUiConfig)
    }

    @Test
    fun captureInitialEmbeddedUiConfig_onlyCapturesTheFirstConfig() {
        val initialUiConfig = EmbeddedUiConfig(true, 0.2f, 1)
        playerViewModel.captureInitialEmbeddedUiConfig(initialUiConfig)
        // this happens when NewPlayerUI re-enters composition while NewPlayer already altered the
        // activity configuration. It must not overwrite the original configuration.
        playerViewModel.captureInitialEmbeddedUiConfig(EmbeddedUiConfig(false, 0.9f, 6))

        assertEquals(initialUiConfig, playerViewModel.uiState.value.presentation.embeddedUiConfig)
    }

    @Test
    fun changeUiMode_fromPipToFullscreenVideo() {
        playerViewModel.changeUiMode(UIModeState.PIP, null)
        playerViewModel.changeUiMode(UIModeState.FULLSCREEN_VIDEO, null)
        assertEquals(UIModeState.FULLSCREEN_VIDEO, playerViewModel.uiState.value.presentation.uiMode)
    }

    @Test
    fun changeUiMode_keepsSamePlayBackModeValue() {
        mockNewPlayer.playBackMode.value = PlayMode.EMBEDDED_VIDEO
        playerViewModel.changeUiMode(UIModeState.EMBEDDED_VIDEO, null)
        assertEquals(PlayMode.EMBEDDED_VIDEO, mockNewPlayer.playBackMode.value)
    }

    @Test
    fun changeUiMode_updatesPlayBackModeValue() {
        mockNewPlayer.playBackMode.value = PlayMode.IDLE
        playerViewModel.changeUiMode(UIModeState.FULLSCREEN_VIDEO, null)
        assertEquals(PlayMode.FULLSCREEN_VIDEO, mockNewPlayer.playBackMode.value)
    }

    @Test
    fun progressUpdate_populatesProgressState() {
        every { mockNewPlayer.fastSeekAmountSec } returns 10
        playerViewModel.fastSeek(-1)
        every { mockNewPlayer.currentPosition } returns 25L
        every { mockNewPlayer.duration } returns 100L
        every { mockNewPlayer.bufferedPercentage } returns 50

        playerViewModel.changeUiMode(UIModeState.FULLSCREEN_VIDEO_CONTROLLER_UI, null)

        assertEquals(
            PlaybackProgressUiState(
                playbackPositionInMs = 25L,
                durationInMs = 100L,
                bufferedPercentage = 0.5f,
            ),
            playerViewModel.uiState.value.progress,
        )
        assertEquals(0.25f, playerViewModel.uiState.value.seeking.seekerPosition)
        assertEquals(-10, playerViewModel.uiState.value.seeking.fastSeekSeconds)
    }

    @Test
    fun seekPositionChanged() {
        val initialProgress = playerViewModel.uiState.value.progress
        //set an initial value for seekerPosition
        playerViewModel.seekPositionChanged(12f)
        every { mockNewPlayer.duration } returns 56L

        playerViewModel.seekPositionChanged(28f)

        //currentPosition = old seekerPosition * duration
        verify (exactly = 1) { mockNewPlayer.currentPosition = 672L }
        assertEquals(28f, playerViewModel.uiState.value.seeking.seekerPosition)
        assertEquals(672L, playerViewModel.uiState.value.progress.playbackPositionInMs)
        assertEquals(initialProgress.durationInMs, playerViewModel.uiState.value.progress.durationInMs)
        assertEquals(
            initialProgress.bufferedPercentage,
            playerViewModel.uiState.value.progress.bufferedPercentage,
        )
        assertTrue(playerViewModel.uiState.value.seeking.seekPreviewVisible)
    }

    @Test
    fun seekingFinished() {
        playerViewModel.seekPositionChanged(56f)
        every { mockNewPlayer.duration } returns 56L

        playerViewModel.seekingFinished()

        verify (exactly = 1) { mockNewPlayer.currentPosition = 3136L }
        assertFalse(playerViewModel.uiState.value.seeking.seekPreviewVisible)
    }

    @Test
    fun fastSeek() {
        every { mockNewPlayer.fastSeekAmountSec } returns 24
        every { mockNewPlayer.currentPosition } returns 10

        playerViewModel.fastSeek(1)

        assertEquals(24, playerViewModel.uiState.value.seeking.fastSeekSeconds)
        verify (exactly = 1) { mockNewPlayer.currentPosition = 24010 }
    }

    @Test
    fun finishFastSeek() {
        every { mockNewPlayer.fastSeekAmountSec } returns 24
        //set an initial value for fastSeekSeconds
        playerViewModel.fastSeek(1)

        playerViewModel.finishFastSeek()

        assertEquals(0, playerViewModel.uiState.value.seeking.fastSeekSeconds)
    }

    @Test
    fun deviceControlUpdates_preserveOtherControlAndUiState() {
        playerViewModel.changeUiMode(UIModeState.FULLSCREEN_VIDEO, null)
        val original = playerViewModel.uiState.value

        playerViewModel.brightnessChange(0.5f, 0.1f)
        playerViewModel.volumeChange(0.1f)

        assertEquals(
            DeviceControlsUiState(soundVolume = 0.13f, brightness = 0.75f),
            playerViewModel.uiState.value.deviceControls,
        )
        assertEquals(original.playback, playerViewModel.uiState.value.playback)
        assertEquals(original.video, playerViewModel.uiState.value.video)
        assertEquals(original.progress, playerViewModel.uiState.value.progress)
        assertEquals(original.playbackSettings, playerViewModel.uiState.value.playbackSettings)
    }

    @Test
    fun brightnessChange_updatesBrightnessValueOnFullscreen() {
        playerViewModel.changeUiMode(UIModeState.FULLSCREEN_VIDEO, null)
        playerViewModel.brightnessChange(0.5f, 0.1f)
        assertEquals(0.75f, playerViewModel.uiState.value.deviceControls.brightness)
    }

    @Test
    fun brightnessChange_keepsSameBrightnessValueIfNotOnFullscreen() {
        playerViewModel.changeUiMode(UIModeState.FULLSCREEN_VIDEO, null)
        playerViewModel.brightnessChange(0.3f, 0.1f)
        val initialBrightness = playerViewModel.uiState.value.deviceControls.brightness
        playerViewModel.changeUiMode(UIModeState.EMBEDDED_VIDEO, null)

        playerViewModel.brightnessChange(0.1f, 0.1f)

        assertEquals(initialBrightness, playerViewModel.uiState.value.deviceControls.brightness)
    }

    @Test
    fun volumeChange() {
        playerViewModel.volumeChange(0.1f)
        assertEquals(0.13f, playerViewModel.uiState.value.deviceControls.soundVolume)
    }

    @Test
    fun onBackPressed() {
        playerViewModel.changeUiMode(UIModeState.FULLSCREEN_VIDEO, null)
        playerViewModel.onBackPressed()
        assertEquals(UIModeState.EMBEDDED_VIDEO, playerViewModel.uiState.value.presentation.uiMode)
        assertEquals(PlayMode.EMBEDDED_VIDEO, mockNewPlayer.playBackMode.value)
    }

    @Test
    fun onBackPressed_emitsOnBackPressedEventWhenNotHandledInternally() {
        val events = collectUiEventsDuring { playerViewModel.onBackPressed() }
        assertTrue(events.single() is NewPlayerUIEvent.OnBackPressed)
    }

    @Test
    fun embeddedDraggedDown_emitsDragDownByEvent() {
        val events = collectUiEventsDuring { playerViewModel.embeddedDraggedDown(0.5f) }
        assertEquals(listOf(NewPlayerUIEvent.DragDownBy(0.5f)), events)
    }

    @Test
    fun openInBrowser_emitsOpenInBrowserEvent() {
        val mockRepository = mockCurrentlyPlayingItem("item")
        coEvery { mockRepository.getLink("item") } returns URL("https://example.com/item")

        val events = collectUiEventsDuring { playerViewModel.openInBrowser() }
        assertTrue(events.single() is NewPlayerUIEvent.OpenInBrowser)
    }

    @Test
    fun shareTimestamp_emitsShareThisLinkEventWithTimestampInSeconds() {
        val mockRepository = mockCurrentlyPlayingItem("item")
        every { mockNewPlayer.currentPosition } returns 42_500
        coEvery { mockRepository.getTimestampLink("item", 42) } returns URL("https://example.com/item#t=42")

        val events = collectUiEventsDuring { playerViewModel.shareTimestamp() }
        assertTrue(events.single() is NewPlayerUIEvent.ShareThisLink)
        coVerify(exactly = 1) { mockRepository.getTimestampLink("item", 42) }
    }

    @Test
    fun mediaDetailsUpdates_preserveOtherDetailsAndUiState() {
        val chapters = MutableStateFlow<List<Chapter>>(emptyList())
        val available = MutableStateFlow<List<Format>>(emptyList())
        val playing = MutableStateFlow<List<Format>>(emptyList())
        val pinned = MutableStateFlow<Format?>(null)
        every { mockNewPlayer.currentChapters } returns chapters
        every { mockNewPlayer.currentlyAvailableTracks } returns available
        every { mockNewPlayer.currentlyPlayingTracks } returns playing
        every { mockNewPlayer.pinnedVideoTrack } returns pinned
        playerViewModel = NewPlayerViewModelImpl(mockApp, mockNewPlayer)
        val original = playerViewModel.uiState.value
        val track = mockk<Format>()
        val chapter = Chapter(0, "Intro", null)

        chapters.value = listOf(chapter)
        available.value = listOf(track)
        playing.value = listOf(track)
        pinned.value = track

        assertEquals(
            MediaDetailsUiState(
                chapters = listOf(chapter),
                currentlyAvailableTracks = listOf(track),
                currentlyPlayingTracks = listOf(track),
                pinnedVideoTrack = track,
            ),
            playerViewModel.uiState.value.mediaDetails,
        )
        assertEquals(original.playlist, playerViewModel.uiState.value.playlist)
        assertEquals(original.progress, playerViewModel.uiState.value.progress)
        assertEquals(original.seeking, playerViewModel.uiState.value.seeking)

        pinned.value = null
        assertEquals(
            MediaDetailsUiState(
                chapters = listOf(chapter),
                currentlyAvailableTracks = listOf(track),
                currentlyPlayingTracks = listOf(track),
            ),
            playerViewModel.uiState.value.mediaDetails,
        )
    }

    @Test
    fun newItem_probesLinksAndMarksThemAvailable() {
        val mockRepository = mockCurrentlyPlayingItem("item")
        coEvery { mockRepository.getLink("item") } returns URL("https://example.com/item")
        coEvery { mockRepository.getTimestampLink("item", 0) } returns URL("https://example.com/item#t=0")

        // a new view model picks up the mocked currently playing item
        playerViewModel = NewPlayerViewModelImpl(mockApp, mockNewPlayer)

        assertTrue(playerViewModel.uiState.value.mediaDetails.linkAvailable)
        assertTrue(playerViewModel.uiState.value.mediaDetails.timestampLinkAvailable)
    }

    @Test
    fun newItem_probesLinksAndMarksThemUnavailable() {
        val mockRepository = mockCurrentlyPlayingItem("item")
        coEvery { mockRepository.getLink("item") } returns null
        coEvery { mockRepository.getTimestampLink("item", 0) } returns null

        playerViewModel = NewPlayerViewModelImpl(mockApp, mockNewPlayer)

        assertFalse(playerViewModel.uiState.value.mediaDetails.linkAvailable)
        assertFalse(playerViewModel.uiState.value.mediaDetails.timestampLinkAvailable)
    }

    @Test
    fun chapterSelected() {
        playerViewModel.chapterSelected(12)
        verify (exactly = 1) { mockNewPlayer.selectChapter(12) }
    }

    @Test
    fun streamSelected() {
        playerViewModel.streamSelected(24)
        verify (exactly = 1) { mockNewPlayer.currentlyPlayingPlaylistItem = 24 }
    }

    @Test
    fun cycleRepeatMode_fromDoNotRepeat() {
        every { mockNewPlayer.repeatMode } returns RepeatMode.DO_NOT_REPEAT
        playerViewModel.cycleRepeatMode()
        verify { mockNewPlayer.repeatMode = RepeatMode.REPEAT_ALL }
    }

    @Test
    fun cycleRepeatMode_fromRepeatAll() {
        every { mockNewPlayer.repeatMode } returns RepeatMode.REPEAT_ALL
        playerViewModel.cycleRepeatMode()
        verify { mockNewPlayer.repeatMode = RepeatMode.REPEAT_ONE }
    }

    @Test
    fun cycleRepeatMode_fromRepeatOne() {
        every { mockNewPlayer.repeatMode } returns RepeatMode.REPEAT_ONE
        playerViewModel.cycleRepeatMode()
        verify { mockNewPlayer.repeatMode = RepeatMode.DO_NOT_REPEAT }
    }

    @Test
    fun cycleContentFitMode() {
        playerViewModel.cycleContentFitMode()
        assertEquals(ContentScale.CROP, playerViewModel.uiState.value.video.contentFitMode)
        playerViewModel.cycleContentFitMode()
        assertEquals(ContentScale.STRETCHED, playerViewModel.uiState.value.video.contentFitMode)
        playerViewModel.cycleContentFitMode()
        assertEquals(ContentScale.FIT_INSIDE, playerViewModel.uiState.value.video.contentFitMode)
        playerViewModel.cycleContentFitMode()
        assertEquals(ContentScale.CROP, playerViewModel.uiState.value.video.contentFitMode)
    }

    @Test
    fun toggleShuffle() {
        every { mockNewPlayer.shuffle } returns false
        playerViewModel.toggleShuffle()
        verify (exactly = 1) { mockNewPlayer.shuffle = true }
        every { mockNewPlayer.shuffle } returns true
        playerViewModel.toggleShuffle()
        verify (exactly = 1) { mockNewPlayer.shuffle = false }
    }

    @Test
    fun playlistUpdates_preserveCurrentItemAndOtherUiState() {
        val first = playlistItem("0")
        val second = playlistItem("1")
        val items = MutableStateFlow(listOf(first))
        val currentItem = MutableStateFlow<MediaItem?>(first)
        every { mockNewPlayer.playlist } returns items
        every { mockNewPlayer.currentlyPlaying } returns currentItem
        every { mockNewPlayer.currentlyPlayingPlaylistItem } returns 0
        playerViewModel = NewPlayerViewModelImpl(mockApp, mockNewPlayer)
        val originalProgress = playerViewModel.uiState.value.progress
        val originalSeeking = playerViewModel.uiState.value.seeking

        items.value = listOf(first, second)

        assertEquals(listOf(first, second), playerViewModel.uiState.value.playlist.playList)
        assertEquals(first, playerViewModel.uiState.value.playlist.currentlyPlaying)

        every { mockNewPlayer.currentlyPlayingPlaylistItem } returns 1
        currentItem.value = second

        assertEquals(listOf(first, second), playerViewModel.uiState.value.playlist.playList)
        assertEquals(second, playerViewModel.uiState.value.playlist.currentlyPlaying)
        assertEquals(1, playerViewModel.uiState.value.playlist.currentPlaylistItemIndex)
        assertEquals(originalProgress, playerViewModel.uiState.value.progress)
        assertEquals(originalSeeking, playerViewModel.uiState.value.seeking)
    }

    @Test
    fun movePlaylistItem() {
        val originalPlaylist = playerViewModel.uiState.value.playlist
        assertEquals(3, playerViewModel.uiState.value.playlist.playList.size)
        val firstPlaylistItem = playerViewModel.uiState.value.playlist.playList.get(0)
        val secondPlaylistitem = playerViewModel.uiState.value.playlist.playList.get(1)
        val thirdPlaylistItem = playerViewModel.uiState.value.playlist.playList.get(2)

        playerViewModel.movePlaylistItem(1, 2)

        assertEquals(firstPlaylistItem, playerViewModel.uiState.value.playlist.playList.get(0))
        assertEquals(thirdPlaylistItem, playerViewModel.uiState.value.playlist.playList.get(1))
        assertEquals(secondPlaylistitem, playerViewModel.uiState.value.playlist.playList.get(2))
        assertEquals(3, playerViewModel.uiState.value.playlist.playList.size)
        assertEquals(
            originalPlaylist.copy(playList = listOf(firstPlaylistItem, thirdPlaylistItem, secondPlaylistitem)),
            playerViewModel.uiState.value.playlist,
        )
    }

    @Test
    fun onStreamItemDragFinished() {
        playerViewModel.movePlaylistItem(1, 2)
        playerViewModel.onStreamItemDragFinished()
        verify (exactly = 1) { mockNewPlayer.movePlaylistItem(1, 2) }
    }

    @Test
    fun dialogVisible_updatesUiMode() {
        playerViewModel.dialogVisible(true)
        assertEquals(UIModeState.PLACEHOLDER, playerViewModel.uiState.value.presentation.uiMode)
    }

    @Test
    fun doneEnteringPip() {
        playerViewModel.changeUiMode(UIModeState.PIP, null)
        assertTrue(playerViewModel.uiState.value.presentation.enteringPip)
        playerViewModel.doneEnteringPip()
        assertFalse(playerViewModel.uiState.value.presentation.enteringPip)
    }

    @Test
    fun onPictureInPictureModeChanged_pipActivated() {
        playerViewModel.onPictureInPictureModeChanged(true)
        assertEquals(UIModeState.PIP, playerViewModel.uiState.value.presentation.uiMode)
    }

    @Test
    fun onPictureInPictureModeChanged_pipDeactivated() {
        playerViewModel.onPictureInPictureModeChanged(false)
        assertEquals(UIModeState.FULLSCREEN_VIDEO, playerViewModel.uiState.value.presentation.uiMode)
    }

    @Test
    fun removePlaylistItem() {
        playerViewModel.removePlaylistItem(123L)
        verify (exactly = 1) { mockNewPlayer.removePlaylistItem(123L) }
    }

    @Test
    fun onPlaybackError_notTakeOverUnrelatedError() {
        attachVideoSurface()
        assertEquals(NOT_RESOLVED, onPlaybackError(Exception("test")))
        assertEquals(0, playerViewModel.uiState.value.video.videoSurfaceGeneration)
    }

    @Test
    fun onPlaybackError_recreateSurfaceOnDecoderInitFailure() {
        attachVideoSurface()
        assertEquals(RESOLVED, onPlaybackError(decoderInitFailure()))
        assertEquals(1, playerViewModel.uiState.value.video.videoSurfaceGeneration)
    }

    @Test
    fun onPlaybackError_notTakeOverWithoutVideoSurface() {
        attachVideoSurface(surfaceWidth = 0)
        assertEquals(NOT_RESOLVED, onPlaybackError(decoderInitFailure()))
        assertEquals(0, playerViewModel.uiState.value.video.videoSurfaceGeneration)
    }

    @Test
    fun onPlaybackError_notRecreateSurfaceTwiceForTheSameItem() {
        attachVideoSurface()
        assertEquals(RESOLVED, onPlaybackError(decoderInitFailure()))
        assertEquals(NOT_RESOLVED, onPlaybackError(decoderInitFailure()))
        assertEquals(1, playerViewModel.uiState.value.video.videoSurfaceGeneration)
    }

    private fun onPlaybackError(exception: Exception): PlaybackErrorHandleResult {
        val handler = slot<PlaybackErrorHandler>()
        verify { mockNewPlayer.registerPlaybackErrorCallback(capture(handler)) }
        return handler.captured.onError(exception)
    }

    private fun attachVideoSurface(surfaceWidth: Int = 1920) {
        // Size is created up front: mockk can not record a block that initializes a class on the fly.
        val surfaceSize = Size(surfaceWidth, 1080)
        val mockPlayer = mockk<Player>(relaxed = true)
        every { mockPlayer.surfaceSize } returns surfaceSize
        every { mockPlayer.currentMediaItemIndex } returns 0
        every { mockExoPlayer.value } returns mockPlayer
    }

    // The playlist progress updater reads the id and duration of every item.
    private fun playlistItem(mediaId: String) = MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(MediaMetadata.Builder().setDurationMs(1000L).build())
        .build()

    private fun collectUiEventsDuring(action: () -> Unit): List<NewPlayerUIEvent> {
        val events = mutableListOf<NewPlayerUIEvent>()
        val collector = CoroutineScope(UnconfinedTestDispatcher()).launch {
            playerViewModel.uiEvent.toList(events)
        }
        action()
        collector.cancel()
        return events
    }

    private fun mockCurrentlyPlayingItem(item: String): MediaRepository {
        val mediaItem = mockk<MediaItem>()
        val mockRepository = mockk<MediaRepository>()
        every { mockNewPlayer.currentlyPlaying } returns MutableStateFlow(mediaItem)
        every { mockNewPlayer.getItemFromMediaItem(mediaItem) } returns item
        every { mockNewPlayer.repository } returns mockRepository
        return mockRepository
    }

    private fun decoderInitFailure() = PlaybackException(
        "test", null, PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
    )
}