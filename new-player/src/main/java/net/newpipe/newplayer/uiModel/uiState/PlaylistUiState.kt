/*
 * SPDX-FileCopyrightText: 2026 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package net.newpipe.newplayer.uiModel.uiState

import androidx.media3.common.MediaItem
import net.newpipe.newplayer.NewPlayer
import net.newpipe.newplayer.data.RepeatMode

/**
 * The currently playing playlist and how it is played back.
 */
data class PlaylistUiState(
    /**
     * The currently playing playlist as provided by ExoPlayer. However, it might sometimes
     * drift from the playlist provided by exoplayer. This can happen when the user reorders
     * items. The playlist will then immediately reflect the new state of the list, even though
     * that state was not yet confirmed by exoplayer. If this list could not drift you would expect
     * the UI to be jittery upon item reordering.
     */
    val playList: List<MediaItem> = emptyList(),

    /**
     * The media item that is currently playing.
     */
    val currentlyPlaying: MediaItem? = null,

    /**
     * The index into the [playList], that depicts the currently playing item.
     */
    val currentPlaylistItemIndex: Int = 0,

    /**
     * The playback position within the whole currently playing playlist.
     */
    val playbackPositionInPlaylistMs: Long = 0L,

    /**
     * Same as [NewPlayer.shuffle].
     */
    val shuffleEnabled: Boolean = false,

    /**
     * Same as [NewPlayer.repeatMode]
     */
    val repeatMode: RepeatMode = RepeatMode.DO_NOT_REPEAT,
)
