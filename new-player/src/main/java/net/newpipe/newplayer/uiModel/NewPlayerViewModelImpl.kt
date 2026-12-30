/* NewPlayer
 *
 * @author Christian Schabesberger
 *
 * Copyright (C) NewPipe e.V. 2024 <code(at)newpipe-ev.de>
 *
 * NewPlayer is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * NewPlayer is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with NewPlayer.  If not, see <http://www.gnu.org/licenses/>.
 */

package net.newpipe.newplayer.uiModel

import android.app.Application
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat.getSystemService
import androidx.core.os.BundleCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import net.newpipe.newplayer.InternalNewPlayer
import net.newpipe.newplayer.NewPlayer
import net.newpipe.newplayer.PlaybackErrorHandleResult
import net.newpipe.newplayer.PlaybackErrorHandler
import net.newpipe.newplayer.data.NewPlayerException
import net.newpipe.newplayer.data.RepeatMode
import net.newpipe.newplayer.ui.ContentScale
import kotlin.math.abs
import kotlin.math.min
import kotlin.time.Duration.Companion.milliseconds
import net.newpipe.newplayer.uiModel.uiState.NewPlayerUIState
import net.newpipe.newplayer.uiModel.uiState.PlaybackProgressUiState
import net.newpipe.newplayer.uiModel.uiState.PlaybackUiState

val VIDEOPLAYER_UI_STATE = "video_player_ui_state"

private const val TAG = "VideoPlayerViewModel"

private const val GESTURE_SCROLL_RATE_MULTIPLIER = 1.3f

// How long to wait for the UI to swap the video surface before retrying playback regardless.
private const val FRESH_SURFACE_TIMEOUT_MS = 500L

@UnstableApi
class NewPlayerViewModelImpl(
    application: Application, override val newPlayer: NewPlayer
) : AndroidViewModel(application), InternalNewPlayerViewModel {

    companion object {
        fun factory(newPlayer: NewPlayer) = viewModelFactory {
            initializer {
                NewPlayerViewModelImpl(this[APPLICATION_KEY]!!, newPlayer)
            }
        }
    }

    // private
    // must be declared before mutableUiState, which reads it during initialization
    private val audioManager =
        getSystemService(application.applicationContext, AudioManager::class.java)!!

    private val mutableUiState = MutableStateFlow(
        NewPlayerUIState.DEFAULT.copy(
            deviceControls = NewPlayerUIState.DEFAULT.deviceControls.copy(
                soundVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    .toFloat() / audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat(),
            ),
        )
    )

    private var currentContentRatio = 1F

    private var playlistItemToBeMoved: Int? = null
    private var playlistItemNewPosition: Int = 0

    private var hideUiDelayedJob: Job? = null
    private var progressUpdaterJob: Job? = null
    private var playlistProgressUpdaterJob: Job? = null
    private var updatePreviewThumbnailJob: Job? = null
    private var probeLinksJob: Job? = null

    // this is necessary to restore the embedded view UI configuration when returning from fullscreen
    private var embeddedUiConfig: EmbeddedUiConfig? = null

    private var playbackPositionWhenFastSeekStarted = 0L

    private var dialogIsVisible = false

    // The width of the video surface currently attached to the player, or 0 if there is none.
    private val videoSurfaceWidth = MutableStateFlow(0)

    // The playlist position a fresh surface was already handed to, so a stream that simply can not
    // be decoded does not end up in a retry loop.
    private var decoderInitRetriedFor: Int? = null


    override val uiState = mutableUiState.asStateFlow()

    private var mutableUiEvent = MutableSharedFlow<NewPlayerUIEvent>()
    override val uiEvent = mutableUiEvent.asSharedFlow()


    override var minContentRatio: Float = 4F / 3F
        set(value) {
            if (value <= 0 || maxContentRatio < value) Log.e(
                TAG,
                "Ignoring maxContentRatio: It must not be 0 or less and it may not be bigger then mmaxContentRatio. It was Set to: $value"
            )
            else {
                field = value
                mutableUiState.update { it.copy(video = it.video.copy(embeddedUiRatio = getEmbeddedUiRatio())) }
            }
        }


    override var maxContentRatio: Float = 3F / 1F
        set(value) {
            if (value <= 0 || value < minContentRatio) Log.e(
                TAG,
                "Ignoring maxContentRatio: It must not be 0 or less and it may not be smaller then minContentRatio. It was Set to: $value"
            )
            else {
                field = value
                mutableUiState.update { it.copy(video = it.video.copy(embeddedUiRatio = getEmbeddedUiRatio())) }
            }
        }

    override var contentFitMode: ContentScale
        get() = mutableUiState.value.video.contentFitMode
        set(value) {
            mutableUiState.update {
                it.copy(video = it.video.copy(contentFitMode = value))
            }
        }

    override var showPlaylistInAudioPlayer: Boolean
        get() = mutableUiState.value.presentation.showPlaylistInAudioPlayer
        set(value) {
            mutableUiState.update {
                it.copy(presentation = it.presentation.copy(showPlaylistInAudioPlayer = value))
            }
        }

    override var deviceInPowerSaveMode: Boolean = false
        set(value) {
            field = value
            if (progressUpdaterJob?.isActive == true) {
                startProgressUpdatePeriodicallyJob()
            }
        }

    private fun probeLinks(mediaItem: MediaItem?) {
        probeLinksJob?.cancel()
        mutableUiState.update {
            it.copy(
                mediaDetails = it.mediaDetails.copy(linkAvailable = false, timestampLinkAvailable = false),
            )
        }

        val item = mediaItem?.let { newPlayer.getItemFromMediaItem(it) } ?: return
        val repository = newPlayer.repository

        probeLinksJob = viewModelScope.launch {
            val linkAvailable = repository.getLink(item) != null
            val timestampLinkAvailable = repository.getTimestampLink(item, 0) != null
            mutableUiState.update {
                it.copy(
                    mediaDetails = it.mediaDetails.copy(
                        linkAvailable = linkAvailable,
                        timestampLinkAvailable = timestampLinkAvailable,
                    ),
                )
            }
        }
    }

    private fun updateIsLoading(player: Player?) {
        val loading = player.isBuffering
        mutableUiState.update {
            if (it.playback.isLoading == loading) it else
                it.copy(playback = it.playback.copy(isLoading = loading))
        }
    }

    private fun updatePlaybackActive(player: Player?) {
        val active = player.isPlaybackActive
        mutableUiState.update {
            if (it.playback.playbackActive == active) it else
                it.copy(playback = it.playback.copy(playbackActive = active))
        }
    }


    // Not Player.isLoading: that stays true while ExoPlayer keeps caching ahead during a pause.
    private val Player?.isBuffering get() = this?.playbackState == Player.STATE_BUFFERING

    private val Player?.isPlaybackActive
        get() = this != null && playWhenReady && playbackState != Player.STATE_IDLE && playbackState != Player.STATE_ENDED

    private fun updateContentRatio(videoSize: VideoSize) {
        val newRatio = videoSize.ratio
        val ratio = if (newRatio.isNaN()) currentContentRatio else newRatio
        currentContentRatio = ratio
        Log.d(TAG, "Update Content ratio: $ratio")
        mutableUiState.update {
            it.copy(
                video = it.video.copy(
                    contentRatio = currentContentRatio,
                    embeddedUiRatio = getEmbeddedUiRatio(),
                ),
            )
        }
    }

    private val playbackErrorHandler = object : PlaybackErrorHandler {
        override fun onError(exception: Exception): PlaybackErrorHandleResult {
            if (exception !is PlaybackException || exception.errorCode != PlaybackException.ERROR_CODE_DECODER_INIT_FAILED) {
                return PlaybackErrorHandleResult.NOT_RESOLVED
            }

            val player = newPlayer.exoPlayer.value ?: return PlaybackErrorHandleResult.NOT_RESOLVED

            // Without a surface there is nobody who could recreate one, so this is not our error.
            if (player.surfaceSize.width <= 0) {
                return PlaybackErrorHandleResult.NOT_RESOLVED
            }

            if (player.currentMediaItemIndex == decoderInitRetriedFor) {
                return PlaybackErrorHandleResult.NOT_RESOLVED
            }
            decoderInitRetriedFor = player.currentMediaItemIndex

            Log.d(TAG, "Decoder init failed. Retrying with a fresh video surface.")

            // A software renderer holds on to the surface it renders into as a CPU producer, which is
            // what makes MediaCodec fail to connect once a stream needs a hardware decoder. Only
            // destroying the surface hands that connection back.
            mutableUiState.update {
                it.copy(video = it.video.copy(videoSurfaceGeneration = it.video.videoSurfaceGeneration + 1))
            }

            viewModelScope.launch {
                // Preparing again while the old surface is still alive would run into the same decoder
                // init failure, so wait until the UI took it down and put up a new one.
                val freshSurfaceWidth = withTimeoutOrNull(FRESH_SURFACE_TIMEOUT_MS.milliseconds) {
                    videoSurfaceWidth.first { it <= 0 }
                    videoSurfaceWidth.first { it > 0 }
                }
                if (freshSurfaceWidth == null) {
                    Log.d(TAG, "Timed out waiting for a fresh video surface. Retrying anyway.")
                }
                newPlayer.play()
            }

            return PlaybackErrorHandleResult.RESOLVED
        }
    }.also {
        if (newPlayer is InternalNewPlayer) {
            newPlayer.registerPlaybackErrorCallback(it)
        }
    }

    init {
        newPlayer.exoPlayer.onEach(::onExoPlayerChanged).launchIn(viewModelScope)
        newPlayer.playBackMode.onEach { newMode ->
            if (mutableUiState.value.presentation.uiMode.toPlayMode() != newMode) {
                changeUiMode(UIModeState.fromPlayMode(newMode), embeddedUiConfig)
            }
        }.launchIn(viewModelScope)
        newPlayer.playlist.onEach { playlist ->
            mutableUiState.update {
                it.copy(
                    playlist = it.playlist.copy(
                        playList = playlist,
                        currentPlaylistItemIndex = newPlayer.currentlyPlayingPlaylistItem,
                    ),
                )
            }
        }.launchIn(viewModelScope)
        newPlayer.currentlyPlaying.onEach { playlistItem ->
            mutableUiState.update {
                it.copy(
                    playlist = it.playlist.copy(
                        currentlyPlaying = playlistItem,
                        currentPlaylistItemIndex = newPlayer.currentlyPlayingPlaylistItem,
                    ),
                )
            }
            probeLinks(playlistItem)
        }.launchIn(viewModelScope)
        newPlayer.currentChapters.onEach { chapters ->
            mutableUiState.update { it.copy(mediaDetails = it.mediaDetails.copy(chapters = chapters)) }
        }.launchIn(viewModelScope)
        newPlayer.currentlyAvailableTracks.onEach { tracks ->
            mutableUiState.update {
                it.copy(mediaDetails = it.mediaDetails.copy(currentlyAvailableTracks = tracks))
            }
        }.launchIn(viewModelScope)
        newPlayer.currentlyPlayingTracks.onEach { tracks ->
            mutableUiState.update {
                it.copy(mediaDetails = it.mediaDetails.copy(currentlyPlayingTracks = tracks))
            }
        }.launchIn(viewModelScope)
        newPlayer.pinnedVideoTrack.onEach { pinned ->
            mutableUiState.update { it.copy(mediaDetails = it.mediaDetails.copy(pinnedVideoTrack = pinned)) }
        }.launchIn(viewModelScope)
    }

    private fun onExoPlayerChanged(player: Player?) {
        Log.d(TAG, "Install player: ${player?.videoSize?.width}")

        player?.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                super.onIsPlayingChanged(isPlaying)
                Log.d(TAG, "Playing state changed. Is Playing: $isPlaying")
                mutableUiState.update {
                    it.copy(playback = it.playback.copy(playing = isPlaying, isLoading = player.isBuffering))
                }
                if (isPlaying && uiState.value.presentation.uiMode.videoControllerUiVisible) {
                    resetHideDelayTimer()
                } else {
                    hideUiDelayedJob?.cancel()
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                super.onVideoSizeChanged(videoSize)
                updateContentRatio(videoSize)
            }

            override fun onSurfaceSizeChanged(width: Int, height: Int) {
                super.onSurfaceSizeChanged(width, height)
                videoSurfaceWidth.value = width
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                super.onPlaybackStateChanged(playbackState)
                if (playbackState == Player.STATE_READY) {
                    decoderInitRetriedFor = null
                }
                updatePlaybackActive(player)
                updateIsLoading(player)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                super.onPlayWhenReadyChanged(playWhenReady, reason)
                updatePlaybackActive(player)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                super.onRepeatModeChanged(repeatMode)
                mutableUiState.update {
                    it.copy(playlist = it.playlist.copy(repeatMode = newPlayer.repeatMode))
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                super.onShuffleModeEnabledChanged(shuffleModeEnabled)
                mutableUiState.update {
                    it.copy(playlist = it.playlist.copy(shuffleEnabled = newPlayer.shuffle))
                }
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                super.onPlaybackParametersChanged(playbackParameters)
                mutableUiState.update {
                    it.copy(
                        playbackSettings = it.playbackSettings.copy(playbackParameters = player.playbackParameters),
                    )
                }
            }

            override fun onSkipSilenceEnabledChanged(skipSilenceEnabled: Boolean) {
                super.onSkipSilenceEnabledChanged(skipSilenceEnabled)
                mutableUiState.update {
                    it.copy(playbackSettings = it.playbackSettings.copy(skipSilence = skipSilenceEnabled))
                }
            }
        })

        mutableUiState.update {
            it.copy(
                playback = PlaybackUiState(
                    playing = player?.isPlaying ?: false,
                    playbackActive = player.isPlaybackActive,
                    isLoading = player.isBuffering,
                ),
            )
        }

        // Nothing replays the size of an already attached surface.
        videoSurfaceWidth.value = player?.surfaceSize?.width ?: 0
    }

    override fun onCleared() {
        if (newPlayer is InternalNewPlayer) {
            newPlayer.unregisterPlaybackErrorCallback(playbackErrorHandler)
        }
        Log.d(TAG, "viewmodel cleared")
    }

    @OptIn(UnstableApi::class)
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun initUIState(instanceState: Bundle) {
        BundleCompat.getParcelable(
            instanceState, VIDEOPLAYER_UI_STATE, NewPlayerUIState::class.java,
        )?.let { recoveredUiState ->
            mutableUiState.value = recoveredUiState
        }
    }

    override fun play() {
        changeUiMode(uiState.value.presentation.uiMode.getUiHiddenState(), null)
        newPlayer.play()
    }

    override fun pause() {
        hideUiDelayedJob?.cancel()
        newPlayer.pause()

    }

    override fun prevStream() {
        resetHideDelayTimer()
        if (0 <= newPlayer.currentlyPlayingPlaylistItem - 1) {
            newPlayer.currentlyPlayingPlaylistItem -= 1
        }
    }

    override fun nextStream() {
        resetHideDelayTimer()
        if (newPlayer.currentlyPlayingPlaylistItem + 1 < (newPlayer.exoPlayer.value?.mediaItemCount
                ?: 0)
        ) {
            newPlayer.currentlyPlayingPlaylistItem += 1
        }
    }

    private fun requiresPlaylistProgressUpdate(uiModeState: UIModeState) =
        uiModeState.isVideoStreamSelect || (uiModeState.inAudioMode && uiState.value.presentation.showPlaylistInAudioPlayer)

    override fun captureInitialEmbeddedUiConfig(embeddedUiConfig: EmbeddedUiConfig) {
        if (this.embeddedUiConfig != null) {
            return
        }
        this.embeddedUiConfig = embeddedUiConfig
        // Publish it right away, so the UI is able to restore the Activity configuration even if
        // NewPlayer was launched directly into a fullscreen mode and therefore never performed an
        // embedded -> fullscreen transition.
        mutableUiState.update {
            it.copy(presentation = it.presentation.copy(embeddedUiConfig = embeddedUiConfig))
        }
    }

    override fun changeUiMode(
        newUiModeState: UIModeState, embeddedUiConfig: EmbeddedUiConfig?
    ) {
        if (newUiModeState == uiState.value.presentation.uiMode) {
            return
        }

        if (!uiState.value.presentation.uiMode.fullscreen && newUiModeState.fullscreen && embeddedUiConfig != null) {
            this.embeddedUiConfig = embeddedUiConfig
        }

        if ((newUiModeState == UIModeState.EMBEDDED_VIDEO_CONTROLLER_UI || newUiModeState == UIModeState.FULLSCREEN_VIDEO_CONTROLLER_UI) && (newPlayer.exoPlayer.value?.isPlaying == true)) {
            resetHideDelayTimer()
        } else {
            hideUiDelayedJob?.cancel()
        }

        if (requiresPlaylistProgressUpdate(newUiModeState)) {
            startPlaylistProgressUpdaterJob()
        } else {
            playlistProgressUpdaterJob?.cancel()
        }

        if (newUiModeState.requiresProgressUpdate) {
            startProgressUpdatePeriodicallyJob()
        } else {
            progressUpdaterJob?.cancel()
        }

        // notify the UI itself about the change of the UIMode
        mutableUiState.update {
            if (newUiModeState == UIModeState.PIP) {
                if (it.presentation.uiMode.inAudioMode) {
                    it.copy(presentation = it.presentation.copy(uiMode = it.presentation.uiMode.getVideoEquivalent(), enteringPip = true))
                } else if (it.presentation.uiMode.videoControllerUiVisible) {
                    it.copy(presentation = it.presentation.copy(uiMode = it.presentation.uiMode.getUiHiddenState(), enteringPip = true))
                } else {
                    it.copy(presentation = it.presentation.copy(enteringPip = true))
                }
            } else {
                if (it.presentation.uiMode.fullscreen && !newUiModeState.fullscreen) {
                    it.copy(presentation = it.presentation.copy(uiMode = newUiModeState, embeddedUiConfig = this.embeddedUiConfig))
                } else {
                    it.copy(presentation = it.presentation.copy(uiMode = newUiModeState))
                }
            }
        }


        // update play mode in NewPlayer if that value was not updated through the newPlayer object
        val newPlayMode = newUiModeState.toPlayMode()
        // take the next value from the player because changeUiMode is called when the playBackMode
        // of the player changes. If this value was taken from the viewModel instead
        // this would lead to an endless loop. of changeMode state calling itself over and over again
        // through the callback of the newPlayer.playBackMode change
        val currentPlayMode = newPlayer.playBackMode.value
        if (newPlayMode != currentPlayMode) {
            newPlayer.playBackMode.update {
                newPlayMode
            }
        }
    }

    override fun resetHideDelayTimer() {
        hideUiDelayedJob?.cancel()
        if (!dialogIsVisible) {
            hideUiDelayedJob = viewModelScope.launch {
                delay(2000.milliseconds)
                if (!dialogIsVisible) changeUiMode(
                    uiState.value.presentation.uiMode.getUiHiddenState(), null
                )
            }
        }
    }

    override fun onShowPlaylistInAudioPlayerToggle() {
        showPlaylistInAudioPlayer = !showPlaylistInAudioPlayer
        if (requiresPlaylistProgressUpdate(uiState.value.presentation.uiMode)) {
            startPlaylistProgressUpdaterJob()
        } else {
            playlistProgressUpdaterJob?.cancel()
        }
    }

    private fun startProgressUpdatePeriodicallyJob() {
        // TODO this function should check whether the UI state every time deviceInPowerSaveMode or
        //  mutableUiState.value.presentation.uiMode.requiresProgressUpdate changes, and either start or stop the
        //  job. The condition checks should not be left to the callers.

        progressUpdaterJob?.cancel()
        progressUpdaterJob = viewModelScope.launch {
            while (true) {
                updateProgressOnce()
                delay((if (deviceInPowerSaveMode) 1000 else 1000 / 30).milliseconds/*fps*/)
            }
        }
    }

    private fun updateProgressOnce() {
        mutableUiState.update {
            val progress = newPlayer.currentPosition
            val duration = newPlayer.duration
            val bufferedPercentage = newPlayer.bufferedPercentage.toFloat() / 100f
            val progressPercentage =
                if (0L < duration) progress.toFloat() / duration.toFloat() else 0f

            it.copy(
                seeking = it.seeking.copy(seekerPosition = progressPercentage),
                progress = PlaybackProgressUiState(
                    durationInMs = duration,
                    playbackPositionInMs = progress,
                    bufferedPercentage = bufferedPercentage,
                ),
            )
        }
    }

    private fun startPlaylistProgressUpdaterJob() {
        playlistProgressUpdaterJob?.cancel()
        playlistProgressUpdaterJob = viewModelScope.launch {
            while (true) {
                updateProgressInPlaylistOnce()
                delay(1000.milliseconds)
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun updateProgressInPlaylistOnce() {
        mutableUiState.update {
            var progress = 0L
            val currentlyPlaying = it.playlist.currentlyPlaying?.mediaId?.toLong() ?: 0L
            for (item in it.playlist.playList) {
                if (item.mediaId.toLong() == currentlyPlaying) break
                progress += item.mediaMetadata.durationMs
                    ?: throw NewPlayerException("Media Item not containing duration. Media Item in question: ${item.mediaMetadata.title}")
            }
            progress += newPlayer.currentPosition

            it.copy(
                playlist = it.playlist.copy(playbackPositionInPlaylistMs = progress)
            )
        }
    }

    private fun getSeekerPositionInMs(uiState: NewPlayerUIState) =
        (newPlayer.duration.toFloat() * uiState.seeking.seekerPosition).toLong()

    override fun seekPositionChanged(newValue: Float) {
        if (uiState.value.presentation.uiMode.videoControllerUiVisible) {
            changeUiMode(uiState.value.presentation.uiMode.getControllerUiVisibleState(), null)
        }
        hideUiDelayedJob?.cancel()
        progressUpdaterJob?.cancel()

        val seekPositionInMs = getSeekerPositionInMs(uiState.value)
        newPlayer.currentPosition = seekPositionInMs
        Log.i(TAG, "Seek to Ms: $seekPositionInMs")

        updateSeekPreview(seekPositionInMs)
        mutableUiState.update {
            it.copy(
                seeking = it.seeking.copy(
                    seekerPosition = newValue,
                    seekPreviewVisible = true,
                ),
                progress = it.progress.copy(playbackPositionInMs = getSeekerPositionInMs(it)),
            )
        }
    }

    private fun updateSeekPreview(seekPositionInMs: Long) {
        updatePreviewThumbnailJob?.cancel()

        updatePreviewThumbnailJob = viewModelScope.launch {

            val item = newPlayer.currentlyPlaying.value?.let {
                newPlayer.getItemFromMediaItem(it)
            }

            val chapters = mutableUiState.value.mediaDetails.chapters
            val chapter = chapters.lastOrNull {
                it.chapterStartInMs < seekPositionInMs
            }

            item?.let {
                val bitmap = newPlayer.repository.getPreviewThumbnail(item, seekPositionInMs)

                mutableUiState.update {
                    it.copy(
                        seeking = it.seeking.copy(
                            currentSeekPreviewText = chapter?.chapterTitle,
                            currentSeekPreviewThumbnail = bitmap?.asImageBitmap(),
                            seekPreviewVisible = true,
                        ),
                    )
                }
            }
        }
    }

    override fun seekingFinished() {
        newPlayer.currentPosition = getSeekerPositionInMs(mutableUiState.value)

        mutableUiState.update {
            it.copy(seeking = it.seeking.copy(seekPreviewVisible = false))
        }

        resetHideDelayTimer()
        startProgressUpdatePeriodicallyJob()
    }

    override fun embeddedDraggedDown(offset: Float) {
        safeTryEmit(mutableUiEvent, NewPlayerUIEvent.DragDownBy(offset))
    }

    override fun fastSeek(count: Int) {
        if (abs(count) == 1) {
            playbackPositionWhenFastSeekStarted = newPlayer.currentPosition
        }

        val fastSeekAmountInS = count * newPlayer.fastSeekAmountSec
        mutableUiState.update {
            it.copy(
                seeking = it.seeking.copy(fastSeekSeconds = fastSeekAmountInS)
            )
        }

        if (fastSeekAmountInS != 0) {
            Log.d(TAG, "fast seeking seeking by $fastSeekAmountInS seconds")

            newPlayer.currentPosition =
                playbackPositionWhenFastSeekStarted + (fastSeekAmountInS * 1000)

        }

        if (mutableUiState.value.presentation.uiMode.videoControllerUiVisible) {
            resetHideDelayTimer()
        }
    }

    override fun finishFastSeek() {
        if (mutableUiState.value.presentation.uiMode.videoControllerUiVisible) {
            resetHideDelayTimer()
        }
        mutableUiState.update {
            it.copy(seeking = it.seeking.copy(fastSeekSeconds = 0))
        }
    }

    override fun brightnessChange(changeRate: Float, systemBrightness: Float) {
        mutableUiState.update {
            if (it.presentation.uiMode.fullscreen) {
                val currentBrightness = when (val brightness = it.deviceControls.brightness) {
                    -1f -> systemBrightness
                    else -> brightness
                }
                Log.d(
                    TAG,
                    "currentBrightnes: $currentBrightness, sytemBrightness: $systemBrightness, changeRate: $changeRate"
                )

                val newBrightness =
                    (currentBrightness + changeRate * GESTURE_SCROLL_RATE_MULTIPLIER).coerceIn(
                        0f, 1f
                    )
                it.copy(deviceControls = it.deviceControls.copy(brightness = newBrightness))
            } else {
                it
            }
        }
    }

    override fun volumeChange(changeRate: Float) {
        val currentVolume = mutableUiState.value.deviceControls.soundVolume
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
        // we multiply changeRate by 1.5 so your finger only has to swipe a portion of the whole
        // screen in order to fully enable or disable the volume
        val newVolume = (currentVolume + changeRate * 1.3f).coerceIn(0f, 1f)
        audioManager.setStreamVolume(
            AudioManager.STREAM_MUSIC, (newVolume * maxVolume).toInt(), 0
        )
        mutableUiState.update {
            it.copy(deviceControls = it.deviceControls.copy(soundVolume = newVolume))
        }
    }

    override fun openInBrowser() {
        val item = newPlayer.currentlyPlaying.value?.let {
            newPlayer.getItemFromMediaItem(it)
        }

        if (item == null) return

        viewModelScope.launch {
            val link = newPlayer.repository.getLink(item)
            if (link == null) {
                Log.w(TAG, "No link to open in browser for item: $item")
                return@launch
            }
            safeTryEmit(
                mutableUiEvent, NewPlayerUIEvent.OpenInBrowser(Uri.parse(link.toString()))
            )
        }
    }

    override fun shareTimestamp() {
        val item = newPlayer.currentlyPlaying.value?.let {
            newPlayer.getItemFromMediaItem(it)
        }

        if (item == null) return

        viewModelScope.launch {
            val timestampInSeconds = newPlayer.currentPosition / 1000
            val link = newPlayer.repository.getTimestampLink(item, timestampInSeconds)
            if (link == null) {
                Log.w(TAG, "No timestamp link to share for item: $item")
                return@launch
            }
            safeTryEmit(
                mutableUiEvent, NewPlayerUIEvent.ShareThisLink(Uri.parse(link.toString()))
            )
        }
    }

    override fun onBackPressed() {
        val nextMode = uiState.value.presentation.uiMode.getNextModeWhenBackPressed()
        if (nextMode != null) {
            changeUiMode(nextMode, null)
        } else {
            safeTryEmit(mutableUiEvent, NewPlayerUIEvent.OnBackPressed())
        }
    }

    override fun chapterSelected(chapterId: Int) {
        newPlayer.selectChapter(chapterId)
    }

    override fun streamSelected(streamId: Int) {
        if (newPlayer.currentlyPlayingPlaylistItem != streamId) {
            newPlayer.currentlyPlayingPlaylistItem = streamId
        }
    }

    override fun cycleRepeatMode() {
        newPlayer.repeatMode = when (newPlayer.repeatMode) {
            RepeatMode.DO_NOT_REPEAT -> RepeatMode.REPEAT_ALL
            RepeatMode.REPEAT_ALL -> RepeatMode.REPEAT_ONE
            RepeatMode.REPEAT_ONE -> RepeatMode.DO_NOT_REPEAT
        }
    }

    override fun cycleContentFitMode() {
        mutableUiState.update {
            it.copy(
                video = it.video.copy(
                    contentFitMode = when (it.video.contentFitMode) {
                        ContentScale.STRETCHED -> ContentScale.FIT_INSIDE
                        ContentScale.FIT_INSIDE -> ContentScale.CROP
                        ContentScale.CROP -> ContentScale.STRETCHED
                    },
                ),
            )
        }
    }

    override fun toggleShuffle() {
        newPlayer.shuffle = !newPlayer.shuffle
    }

    override fun onStorePlaylist() {

    }

    override fun movePlaylistItem(from: Int, to: Int) {
        if (playlistItemToBeMoved == null) {
            playlistItemToBeMoved = from
        }
        playlistItemNewPosition = to

        // TODO: add a comment explaining that if there are performance problems, this can be
        //  reduced to O(|to-from|) using a mutable list.
        mutableUiState.update {
            val tempList = ArrayList(it.playlist.playList)
            val item = it.playlist.playList[from]
            tempList.removeAt(from)
            tempList.add(to, item)

            it.copy(
                playlist = it.playlist.copy(playList = tempList)
            )
        }
        startPlaylistProgressUpdaterJob()
    }

    override fun onStreamItemDragFinished() {
        playlistItemToBeMoved?.let {
            newPlayer.movePlaylistItem(it, playlistItemNewPosition)
        }
        playlistItemToBeMoved = null
    }

    override fun selectVideoTrack(format: Format?) {
        newPlayer.selectVideoTrack(format)
        dialogVisible(false)
    }

    override fun selectAudioLanguage(language: String) {
        newPlayer.currentStreamLanguageConstraint = language
        dialogVisible(false)
    }

    override fun selectSubtitleLanguage(language: String?) {
        newPlayer.selectSubtitleLanguage(language)
        dialogVisible(false)
    }

    override fun dialogVisible(visible: Boolean) {
        dialogIsVisible = visible
        if (visible) {
            hideUiDelayedJob?.cancel()
            if (!uiState.value.presentation.uiMode.videoControllerUiVisible) {
                changeUiMode(uiState.value.presentation.uiMode.getControllerUiVisibleState(), null)
                hideUiDelayedJob?.cancel()
            }
        } else {
            resetHideDelayTimer()
        }
    }

    override fun doneEnteringPip() {
        mutableUiState.update {
            it.copy(presentation = it.presentation.copy(enteringPip = false))
        }
    }

    override fun onPictureInPictureModeChanged(isPictureInPictureMode: Boolean) {
        if (isPictureInPictureMode) {
            mutableUiState.update {
                it.copy(presentation = it.presentation.copy(uiMode = UIModeState.PIP))
            }
        } else {
            changeUiMode(UIModeState.FULLSCREEN_VIDEO, null)
        }
    }

    override fun onSpeedPitchChanged(speed: Float, pitch: Float) {
        Log.d(TAG, "speed: $speed, pitch: $pitch")
        val effectivePitch = if (mutableUiState.value.playbackSettings.pitchDetached) pitch else speed
        applyPlaybackParameters(PlaybackParameters(speed, effectivePitch))
    }

    override fun onPitchDetachedToggle(detached: Boolean) {
        Log.d(TAG, "pitch detached: $detached")
        mutableUiState.update {
            it.copy(playbackSettings = it.playbackSettings.copy(pitchDetached = detached))
        }
        if (!detached) {
            val parameters = mutableUiState.value.playbackSettings.playbackParameters
            val attached = min(parameters.speed, parameters.pitch)
            applyPlaybackParameters(PlaybackParameters(attached, attached))
        }
    }

    override fun onSkipSilenceToggle(enabled: Boolean) {
        Log.d(TAG, "skip silence: $enabled")
        newPlayer.skipSilence = enabled
        mutableUiState.update {
            it.copy(playbackSettings = it.playbackSettings.copy(skipSilence = enabled))
        }
    }

    private fun applyPlaybackParameters(parameters: PlaybackParameters) {
        newPlayer.exoPlayer.value?.playbackParameters = parameters
        mutableUiState.update {
            it.copy(playbackSettings = it.playbackSettings.copy(playbackParameters = parameters))
        }
    }

    override fun removePlaylistItem(uniqueId: Long) {
        newPlayer.removePlaylistItem(uniqueId)
    }

    private fun getEmbeddedUiRatio() = newPlayer.exoPlayer.value?.let { player ->
        val videoRatio = player.videoSize.ratio
        (if (videoRatio.isNaN()) currentContentRatio
        else videoRatio).coerceIn(minContentRatio, maxContentRatio)
    } ?: minContentRatio

    private fun <T> safeTryEmit(sharedFlow: MutableSharedFlow<T>, value: T) {
        if (!sharedFlow.tryEmit(value)) {
            viewModelScope.launch {
                sharedFlow.emit(value)
            }
        }
    }
}


private val VideoSize.ratio get() = (width * pixelWidthHeightRatio) / height