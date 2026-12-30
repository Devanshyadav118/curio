/*
 * SPDX-FileCopyrightText: 2026 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package net.newpipe.newplayer.uiModel.uiState

import androidx.media3.common.Player

/**
 * Whether the currently playing stream is playing, loading or active.
 */
data class PlaybackUiState(
    /**
     * Is the stream currently playing or not.
     */
    val playing: Boolean = false,

    /**
     * Is the player working through the current item, meaning playback is requested and neither
     * finished nor stopped. Unlike [playing] this stays true while the player stalls to buffer,
     * which is why it, and not [playing], decides whether the screen has to stay awake.
     */
    val playbackActive: Boolean = false,

    /**
     * Is the player buffering, meaning it has to wait for more data before playback can continue.
     * This is not the same as [Player.isLoading], which is true whenever data is being loaded.
     */
    val isLoading: Boolean = true,
)
