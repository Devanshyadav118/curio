package net.newpipe.newplayer.exoplayer

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

class ExoPlayerController(
    val context: Context,
    private val exoPlayerFactory: ExoPlayerFactory = DefaultExoPlayerFactory
) {

    sealed class ExoPlayerEvent {
        class Error(val error: PlaybackException) : ExoPlayerEvent()

        class Events(val events: Player.Events) : ExoPlayerEvent()

        class TimelineChanged(val timeline: Timeline, val reason: Int) : ExoPlayerEvent()

        class MediaItemTransition(val mediaItem: MediaItem?, val reason: Int) : ExoPlayerEvent()

        class TracksChanged(val tracks: Tracks) : ExoPlayerEvent()
    }

    private val _currentPlayer = MutableStateFlow<ExoPlayer?>(null)
    val currentPlayer = _currentPlayer.asStateFlow()

    // Buffered, because we use tryEmit, which drops events if the collector is busy.
    private val _playerEvents = MutableSharedFlow<ExoPlayerEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val playerEvents = _playerEvents.asSharedFlow()

    fun createExoPlayer() {
        updatePlayer(exoPlayerFactory.create(context).also(::registerListener))
    }

    private fun updatePlayer(player: ExoPlayer) {
        release()

        _currentPlayer.value = player
    }

    fun release() {
        currentPlayer.value?.let {
            _currentPlayer.value = null
            it.release()
        }
    }

    private fun registerListener(player: ExoPlayer) {
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                _playerEvents.tryEmit(ExoPlayerEvent.Error(error))
            }

            override fun onEvents(player: Player, events: Player.Events) {
                super.onEvents(player, events)

                if (currentPlayer.value == player) {
                    _playerEvents.tryEmit(ExoPlayerEvent.Events(events))
                }
            }

            override fun onTimelineChanged(
                timeline: Timeline,
                reason: Int
            ) {
                _playerEvents.tryEmit(ExoPlayerEvent.TimelineChanged(timeline, reason))
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int
            ) {
                super.onMediaItemTransition(mediaItem, reason)

                _playerEvents.tryEmit(ExoPlayerEvent.MediaItemTransition(mediaItem, reason))
            }

            override fun onTracksChanged(tracks: Tracks) {
                super.onTracksChanged(tracks)

                _playerEvents.tryEmit(ExoPlayerEvent.TracksChanged(tracks))
            }
        })
    }
}
