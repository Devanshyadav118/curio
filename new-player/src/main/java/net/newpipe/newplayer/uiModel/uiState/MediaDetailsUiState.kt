/*
 * SPDX-FileCopyrightText: 2026 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package net.newpipe.newplayer.uiModel.uiState

import androidx.media3.common.Format
import net.newpipe.newplayer.data.Chapter

/**
 * Chapters, tracks and links available for the currently playing item.
 */
data class MediaDetailsUiState(
    /**
     * The chapters provided by the currently playing item. Might be empty if the item does not have
     * chapters or when the chapter didn't load up yet.
     */
    val chapters: List<Chapter> = emptyList(),

    /**
     * The [Format]s of all tracks available for the currently playing item.
     */
    val currentlyAvailableTracks: List<Format> = emptyList(),

    /**
     * The [Format]s of the tracks that are currently playing.
     * in other words these tracks are actively playing back and are getting muxed together by
     * ExoPlayer.
     */
    val currentlyPlayingTracks: List<Format> = emptyList(),

    /**
     * The video track the user picked, or null if ExoPlayer picks the quality on its own.
     */
    val pinnedVideoTrack: Format? = null,

    /**
     * Depicts whether the repository can provide a link to the currently playing item.
     */
    val linkAvailable: Boolean = false,

    /**
     * Depicts whether the repository can provide a timestamped link to the currently playing item.
     */
    val timestampLinkAvailable: Boolean = false,
)
