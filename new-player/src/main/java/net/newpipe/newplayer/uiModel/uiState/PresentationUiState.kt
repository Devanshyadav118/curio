/*
 * SPDX-FileCopyrightText: 2026 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package net.newpipe.newplayer.uiModel.uiState

import net.newpipe.newplayer.uiModel.EmbeddedUiConfig
import net.newpipe.newplayer.uiModel.UIModeState

/**
 * Which screen of NewPlayer's UI is visible and how it is presented.
 */
data class PresentationUiState(
    /**
     * Depicts which screen of NewPlayer's UI should be visible.
     */
    val uiMode: UIModeState = UIModeState.PLACEHOLDER,

    /**
     * Is the UI currently transitioning to PiP mode.
     */
    val enteringPip: Boolean = false,

    /**
     * This is used to restore several values when switching back from a fullscreen view to an
     * embedded screen view. Such values include the color scheme of the system info bar, the
     * screen brightness and the default screen orientation.
     *
     * At least within the test app restoring these values does not always correctly work.
     * One reason this might be is because the main activity layout of the test app actually hosts
     * two NewPlayerViews. Because the viewModel now switches between these two views weird things
     * happen. For the sake of better animations and this EmbeddedUiConfig stuff to work it was
     * better to only have one NewPlayerView in the whole layout. Or ... well at best directly
     * Compose.
     */
    val embeddedUiConfig: EmbeddedUiConfig? = null,

    /** Depicts whether to show the playlist or the current stream thumbnail in the audio player. */
    val showPlaylistInAudioPlayer: Boolean = false,
)
