/*
 * SPDX-FileCopyrightText: 2026 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package net.newpipe.newplayer.uiModel.uiState

import androidx.media3.common.C
import net.newpipe.newplayer.uiModel.NewPlayerViewModel

/**
 * The playback progress of the currently playing stream.
 */
data class PlaybackProgressUiState(
    /**
     * The playback position of the currently playing stream in milliseconds.
     * This only updates if the progress updater job runs within [NewPlayerViewModel], or while
     * the user drags the seeker thumb.
     */
    val playbackPositionInMs: Long = 0L,

    /**
     * The duration of the currently playing stream in milliseconds,
     * or [androidx.media3.common.C.TIME_UNSET] while it is not known yet.
     */
    val durationInMs: Long = C.TIME_UNSET,

    /**
     * The amount of buffered video/audio material, where bufferedPercentage ∈ [0; 1].
     */
    val bufferedPercentage: Float = 0f,
)
