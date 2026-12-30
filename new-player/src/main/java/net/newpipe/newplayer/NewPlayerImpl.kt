/* NewPlayer
 *
 * @author Christian Schabesberger
 *
 * Copyright (C) NewPipe e.V. 2026 <code(at)newpipe-ev.de>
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

package net.newpipe.newplayer

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.graphics.drawable.IconCompat
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.newpipe.newplayer.data.Chapter
import net.newpipe.newplayer.data.NewPlayerException
import net.newpipe.newplayer.data.PlayMode
import net.newpipe.newplayer.data.RepeatMode
import net.newpipe.newplayer.exoplayer.ExoPlayerController
import net.newpipe.newplayer.logic.ActionResponse
import net.newpipe.newplayer.logic.NoResponse
import net.newpipe.newplayer.logic.ReplaceItemResponse
import net.newpipe.newplayer.logic.ReplaceMediaItemResponse
import net.newpipe.newplayer.logic.StreamExceptionResponse
import net.newpipe.newplayer.repository.MediaRepository
import net.newpipe.newplayer.service.NewPlayerService
import kotlin.random.Random

private const val TAG = "NewPlayerImpl"

@OptIn(UnstableApi::class)
class NewPlayerImpl(
    val app: Application,
    val exoPlayerController: ExoPlayerController,
    override val playerActivityClass: Class<out Activity>,
    override val repository: MediaRepository,
    override val notificationIcon: IconCompat = IconCompat.createWithResource(
        app, R.drawable.new_player_tiny_icon
    ),
    override val rescueStreamFault: suspend (
        item: String?, mediaItem: MediaItem?, exception: Exception, repository: MediaRepository
    ) -> StreamExceptionResponse = { _, _, _, _ -> NoResponse() },
) : InternalNewPlayer {
    override val exoPlayer = exoPlayerController.currentPlayer

    private val playbackErrorHandlerCallbacks = mutableSetOf<PlaybackErrorHandler>()

    /**
     * Must be in IETF-BCP-47 format
     */
    override var preferredStreamLanguages: List<String> = emptyList()
        set(value) {
            if (field == value) return
            field = value
            applyPreferredAudioLanguages()
        }

    private var playerScope = CoroutineScope(Dispatchers.Main + Job())

    private var uniqueIdToItemLookup = HashMap<Long, String>()

    // this is used to take care of the NewPlayerService
    private var mediaController: MediaController? = null

    // Buffered, so an emitter is never blocked by a slow collector (the UI collector only exists
    // while the player screen is composed) and errors are not lost while one catches up.
    var mutableErrorFlow = MutableSharedFlow<Exception>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val errorFlow = mutableErrorFlow.asSharedFlow()

    override val bufferedPercentage: Int
        get() = exoPlayer.value?.bufferedPercentage ?: 0

    override var currentPosition: Long
        get() = exoPlayer.value?.currentPosition ?: 0
        set(value) {
            exoPlayer.value?.seekTo(value)
        }

    override var fastSeekAmountSec: Int = 10

    override var playBackMode = MutableStateFlow(PlayMode.IDLE)

    override var shuffle: Boolean
        get() = exoPlayer.value?.shuffleModeEnabled ?: false
        set(value) {
            exoPlayer.value?.shuffleModeEnabled = value
        }


    override var skipSilence: Boolean
        @OptIn(UnstableApi::class) get() = exoPlayer.value?.skipSilenceEnabled ?: false
        @OptIn(UnstableApi::class) set(value) {
            exoPlayer.value?.skipSilenceEnabled = value
        }

    override var repeatMode: RepeatMode
        get() = when (exoPlayer.value?.repeatMode) {
            Player.REPEAT_MODE_OFF -> RepeatMode.DO_NOT_REPEAT
            Player.REPEAT_MODE_ALL -> RepeatMode.REPEAT_ALL
            Player.REPEAT_MODE_ONE -> RepeatMode.REPEAT_ONE
            else -> throw NewPlayerException("Unknown Repeatmode option returned by ExoPlayer: ${exoPlayer.value?.repeatMode}")
        }
        set(value) {
            when (value) {
                RepeatMode.DO_NOT_REPEAT -> exoPlayer.value?.repeatMode = Player.REPEAT_MODE_OFF
                RepeatMode.REPEAT_ALL -> exoPlayer.value?.repeatMode = Player.REPEAT_MODE_ALL
                RepeatMode.REPEAT_ONE -> exoPlayer.value?.repeatMode = Player.REPEAT_MODE_ONE
            }
        }

    private var mutablePayerOnEvent = MutableSharedFlow<Player.Events>()
    override val onPlayerEvent = mutablePayerOnEvent.asSharedFlow()

    override var playWhenReady: Boolean
        set(value) {
            exoPlayer.value?.playWhenReady = value
        }
        get() = exoPlayer.value?.playWhenReady ?: false


    override val duration: Long
        get() = exoPlayer.value?.duration ?: C.TIME_UNSET

    private val mutablePlaylist = MutableStateFlow<List<MediaItem>>(emptyList())
    override val playlist: StateFlow<List<MediaItem>> = mutablePlaylist.asStateFlow()

    private val mutableCurrentlyPlaying = MutableStateFlow<MediaItem?>(null)
    override val currentlyPlaying: StateFlow<MediaItem?> = mutableCurrentlyPlaying.asStateFlow()

    private val mutableCurrentChapter = MutableStateFlow<List<Chapter>>(emptyList())
    override val currentChapters: StateFlow<List<Chapter>> = mutableCurrentChapter.asStateFlow()

    override var currentlyPlayingPlaylistItem: Int
        get() = exoPlayer.value?.currentMediaItemIndex ?: -1
        set(value) {
            if (value !in playlist.value.indices) {
                throw NewPlayerException("Playlist item selection out of bound: selected item index: $value, available chapters: ${playlist.value.size}")
            }
            exoPlayer.value?.seekTo(value, 0)
        }

    private var mutableCurrentlyAvailableTracks = MutableStateFlow<List<Format>>(emptyList())
    override val currentlyAvailableTracks: StateFlow<List<Format>> =
        mutableCurrentlyAvailableTracks.asStateFlow()

    private var mutableCurrentlyPlayingTracks = MutableStateFlow<List<Format>>(emptyList())
    override val currentlyPlayingTracks: StateFlow<List<Format>> =
        mutableCurrentlyPlayingTracks.asStateFlow()

    override var currentStreamLanguageConstraint: String? = null
        set(value) {
            if (field == value) return
            field = value
            applyPreferredAudioLanguages()
        }

    private val mutablePinnedVideoTrack = MutableStateFlow<Format?>(null)
    override val pinnedVideoTrack: StateFlow<Format?> = mutablePinnedVideoTrack.asStateFlow()

    // Changing the parameters makes ExoPlayer re-select tracks of the loaded media in place.
    private fun updateTrackSelectionParameters(builder: TrackSelectionParameters.Builder.() -> Unit) {
        val player = exoPlayer.value ?: return
        player.trackSelectionParameters =
            player.trackSelectionParameters.buildUpon().apply(builder).build()
    }

    private fun applyPreferredAudioLanguages() {
        val languages =
            currentStreamLanguageConstraint?.let { listOf(it) } ?: preferredStreamLanguages
        updateTrackSelectionParameters { setPreferredAudioLanguages(*languages.toTypedArray()) }
    }

    @OptIn(UnstableApi::class)
    private fun setupNewExoplayer() {
        exoPlayerController.createExoPlayer()

        if (preferredStreamLanguages.isNotEmpty()) applyPreferredAudioLanguages()
    }

    fun onPlayBackError(exception: Exception) {

        // Some errors can only be fixed by the UI, so registered handlers get the first shot.
        if (playbackErrorHandlerCallbacks.any { it.onError(exception) == PlaybackErrorHandleResult.RESOLVED }) {
            return
        }

        exoPlayer.value?.pause()

        launchJobAndCollectError {
            val item = exoPlayer.value?.currentMediaItem?.mediaId?.let {
                uniqueIdToItemLookup[it.toLong()]
            }
            val response = rescueStreamFault(
                item, exoPlayer.value?.currentMediaItem!!, exception, repository
            )
            when (response) {
                is ActionResponse -> {
                    response.action()
                }

                is ReplaceMediaItemResponse -> {
                    replaceCurrentMediaItem(response.mediaItem)
                }

                is ReplaceItemResponse -> {
                    replaceCurrentItem(response.newItem)
                }

                is NoResponse -> {
                    try {
                        throw NewPlayerException(
                            "Playback Exception happened, but no response was send by rescueStreamFault(). You may consider to implement this function.",
                            exception
                        )
                    } catch (e: Exception) {
                        mutableErrorFlow.emit(e)
                    }
                }
            }
        }
    }

    init {
        with(playerScope) {
            launch {
                exoPlayerController.playerEvents.collect {
                    when (it) {
                        is ExoPlayerController.ExoPlayerEvent.Error ->
                            onPlayBackError(it.error)

                        is ExoPlayerController.ExoPlayerEvent.Events ->
                            launchJobAndCollectError {
                                mutablePayerOnEvent.emit(it.events)
                            }

                        is ExoPlayerController.ExoPlayerEvent.MediaItemTransition -> {
                            val mediaItem = it.mediaItem
                            currentStreamLanguageConstraint = null
                            if (pinnedVideoTrack.value != null) selectVideoTrack(null)
                            mutableCurrentlyPlaying.update { mediaItem }
                            if (mediaItem == null) {
                                mutableCurrentlyAvailableTracks.update { emptyList() }
                            }
                        }

                        is ExoPlayerController.ExoPlayerEvent.TimelineChanged -> {
                            if (it.reason == TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) {
                                exoPlayer.value?.let { player ->
                                    mutablePlaylist.update {
                                        (0..<player.mediaItemCount).map { pos ->
                                            player.getMediaItemAt(pos)
                                        }
                                    }
                                }
                            }
                        }

                        is ExoPlayerController.ExoPlayerEvent.TracksChanged -> {
                            val tracks = it.tracks

                            val availableTracks =
                                formatsFromMedia3Tracks(tracks, onlySelectedTracks = false)
                            Log.d(TAG, "New available tracks: \n" + availableTracks.joinToString())
                            mutableCurrentlyAvailableTracks.update { availableTracks }
                            mutableCurrentlyPlayingTracks.update {
                                val playingTracks =
                                    formatsFromMedia3Tracks(tracks, onlySelectedTracks = true)
                                        .ifEmpty { availableTracks.filterNot { MimeTypes.isText(it.sampleMimeType) } }
                                Log.d(
                                    TAG,
                                    "currently playing tracks: \n ${playingTracks.joinToString("\n")}"
                                )

                                playingTracks
                            }
                        }
                    }
                }
            }

            launch {
                currentlyPlaying.collect { playing ->
                    playing?.let {
                        try {
                            mutableCurrentChapter.update {
                                val chapters = repository.getChapters(
                                    uniqueIdToItemLookup[playing.mediaId.toLong()]!!
                                )

                                chapters
                            }
                        } catch (e: Exception) {
                            mutableErrorFlow.emit(e)
                        }
                    }
                }
            }
        }
    }

    private fun prepare() {
        if (exoPlayer.value == null) {
            setupNewExoplayer()
        }
        exoPlayer.value?.prepare()
        if (mediaController == null) {
            NewPlayerService.newPlayer = this
            val sessionToken = SessionToken(app, ComponentName(app, NewPlayerService::class.java))
            val mediaControllerFuture = MediaController.Builder(app, sessionToken).buildAsync()
            mediaControllerFuture.addListener({
                mediaController = mediaControllerFuture.get()
            }, MoreExecutors.directExecutor())
        }
    }


    override fun play() {
        val player = exoPlayer.value ?: return
        if (player.playbackState == Player.STATE_IDLE) {
            prepare()
        }
        if (player.currentMediaItem == null) {
            Log.i(TAG, "Tried to start playing but no media Item was cued")
            return
        }

        if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(player.currentMediaItemIndex, 0L)
        }
        player.play()
    }

    override fun pause() {
        exoPlayer.value?.pause()
    }

    @OptIn(UnstableApi::class)
    override fun addToPlaylist(item: String) {
        if (exoPlayer.value == null) {
            prepare()
        }
        launchJobAndCollectError {
            exoPlayer.value?.addMediaItem(toMediaItem(item))
        }
    }

    override fun movePlaylistItem(fromIndex: Int, toIndex: Int) {
        exoPlayer.value?.moveMediaItem(fromIndex, toIndex)
    }

    override fun removePlaylistItem(uniqueId: Long) {
        for (i in 0..<(exoPlayer.value?.mediaItemCount ?: 0)) {
            val id = exoPlayer.value?.getMediaItemAt(i)?.mediaId?.toLong() ?: 0
            if (id == uniqueId) {
                exoPlayer.value?.removeMediaItem(i)
                break
            }
        }

        if (exoPlayer.value?.mediaItemCount == 0) {
            release()
        }
    }

    @OptIn(UnstableApi::class)
    override fun playStream(item: String, playMode: PlayMode) {
        launchJobAndCollectError {
            internalPlayStream(toMediaItem(item), playMode)
        }
    }

    @OptIn(UnstableApi::class)
    @Throws(IndexOutOfBoundsException::class)
    override fun selectChapter(index: Int) {
        val chapters = currentChapters.value
        if (index !in chapters.indices) {
            throw IndexOutOfBoundsException("Chapter selection out of bound: selected chapter index: $index, available chapters: ${chapters.size}")
        }
        val chapter = chapters[index]
        currentPosition = chapter.chapterStartInMs
    }

    override fun selectVideoTrack(format: Format?) {
        if (format == null) {
            updateTrackSelectionParameters { clearOverridesOfType(C.TRACK_TYPE_VIDEO) }
            mutablePinnedVideoTrack.update { null }
            return
        }
        val override = exoPlayer.value?.currentTracks?.groups
            ?.filter { it.type == C.TRACK_TYPE_VIDEO }
            ?.firstNotNullOfOrNull { group ->
                (0 until group.length).firstOrNull { group.getTrackFormat(it) == format }
                    ?.let { TrackSelectionOverride(group.mediaTrackGroup, it) }
            }
        if (override == null) {
            Log.w(TAG, "Tried to select a video track the current item does not provide: $format")
            return
        }
        updateTrackSelectionParameters { setOverrideForType(override) }
        mutablePinnedVideoTrack.update { format }
    }

    override fun selectSubtitleLanguage(language: String?) {
        updateTrackSelectionParameters {
            setTrackTypeDisabled(C.TRACK_TYPE_TEXT, language == null)
            setPreferredTextLanguage(language)
        }
    }

    override fun release() {
        mediaController?.release()
        exoPlayerController.release()
        playBackMode.update {
            PlayMode.IDLE
        }
        mediaController = null
        mutableCurrentlyAvailableTracks.update { emptyList() }
        mutableCurrentlyPlayingTracks.update { emptyList() }
        mutablePinnedVideoTrack.update { null }
        mutablePlaylist.update { emptyList() }
        mutableCurrentlyPlaying.update { null }
        uniqueIdToItemLookup = HashMap()
    }

    override fun registerPlaybackErrorCallback(handler: PlaybackErrorHandler) {
        playbackErrorHandlerCallbacks.add(handler)
    }

    override fun unregisterPlaybackErrorCallback(handler: PlaybackErrorHandler) {
        playbackErrorHandlerCallbacks.remove(handler)
    }

    override fun getItemFromMediaItem(mediaItem: MediaItem) =
        uniqueIdToItemLookup[mediaItem.mediaId.toLong()]
            ?: throw NewPlayerException("Could not find an item corresponding to a media item with uniqueid: ${mediaItem.mediaId}")


    @OptIn(UnstableApi::class)
    private fun
            /** @hide */
            internalPlayStream(mediaItem: MediaItem, playMode: PlayMode) {
        currentStreamLanguageConstraint = null
        if (exoPlayer.value?.playbackState == Player.STATE_IDLE || exoPlayer.value == null) {
            prepare()
        }
        this.playBackMode.update { playMode }

        this.exoPlayer.value?.setMediaItem(mediaItem)
        this.exoPlayer.value?.play()
    }

    /**
     * Replaces the current playlist entry with [mediaItem] and continues playing at the position
     * playback stopped. This can be used to replace faulty streams.
     */
    private suspend fun replaceCurrentMediaItem(mediaItem: MediaItem) {
        val item = uniqueIdToItemLookup[this.currentlyPlaying.value?.mediaId?.toLong()]!!
        replaceCurrentPlaylistEntry(toMediaItem(item, mediaItem))
    }

    // Removing and re-adding (instead of replaceMediaItem()) makes ExoPlayer build a fresh source.
    private fun replaceCurrentPlaylistEntry(mediaItem: MediaItem) {
        val currentPosition = this.currentPosition
        val currentlyPlayingPlaylistItem = this.currentlyPlayingPlaylistItem

        this.exoPlayer.value?.removeMediaItem(currentlyPlayingPlaylistItem)
        this.exoPlayer.value?.addMediaItem(currentlyPlayingPlaylistItem, mediaItem)
        if (this.exoPlayer.value?.playbackState == Player.STATE_IDLE) {
            prepare()
        }
        this.currentlyPlayingPlaylistItem = currentlyPlayingPlaylistItem
        this.exoPlayer.value?.seekTo(currentPosition)
        this.exoPlayer.value?.play()
    }

    private suspend fun replaceCurrentItem(item: String) {
        replaceCurrentPlaylistEntry(toMediaItem(item))
    }

    private suspend fun toMediaItem(item: String): MediaItem =
        toMediaItem(item, repository.getMediaItem(item))

    private suspend fun toMediaItem(item: String, mediaItem: MediaItem): MediaItem {
        val uniqueId = Random.nextLong()
        uniqueIdToItemLookup[uniqueId] = item

        val builder = mediaItem.buildUpon().setMediaId(uniqueId.toString())
        try {
            builder.setMediaMetadata(repository.getMetaInfo(item))
        } catch (e: Exception) {
            mutableErrorFlow.emit(e)
        }
        return builder.build()
    }

    private fun launchJobAndCollectError(task: suspend () -> Unit) = playerScope.launch {
        try {
            task()
        } catch (e: Exception) {
            mutableErrorFlow.emit(e)
        }
    }
}

/** Video, then audio, then text. Video and audio are sorted from best to worst. */
@SuppressLint("UnsafeOptInUsageError")
private val formatOrder = compareBy<Format> {
    when {
        MimeTypes.isVideo(it.sampleMimeType) -> 0
        MimeTypes.isAudio(it.sampleMimeType) -> 1
        else -> 2
    }
}
    .thenByDescending { it.width * it.height }
    .thenByDescending { it.frameRate }
    .thenByDescending { it.bitrate }

private fun formatsFromMedia3Tracks(
    media3Tracks: Tracks,
    onlySelectedTracks: Boolean
): List<Format> =
    media3Tracks.groups
        .filter { it.type in listOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_TEXT) }
        .flatMap { group ->
            (0 until group.length)
                .filter { !onlySelectedTracks || group.isTrackSelected(it) }
                .map { group.getTrackFormat(it) }
        }
        .sortedWith(formatOrder)
