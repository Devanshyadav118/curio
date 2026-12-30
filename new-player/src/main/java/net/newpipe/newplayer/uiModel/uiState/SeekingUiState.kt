/*
 * SPDX-FileCopyrightText: 2026 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package net.newpipe.newplayer.uiModel.uiState

import androidx.compose.ui.graphics.ImageBitmap

/**
 * The seeker thumb, the seek preview and the fast seek feedback.
 */
data class SeekingUiState(
    /**
     * The position of the seeker thumb, where seekerPosition ∈ [0; 1].
     */
    val seekerPosition: Float = 0f,

    /**
     * Amount of seconds the current fast seek jumps in total. Negative when seeking backward,
     * 0 while no fast seek is going on.
     */
    val fastSeekSeconds: Int = 0,

    /**
     * The seeker preview thumbnail that should be visible. This updates if the user uses
     * the seeker thumb to seek through a stream. If null no thumbnail is available.
     */
    val currentSeekPreviewThumbnail: ImageBitmap? = null,

    /**
     * The seeker preview text that should be visible when the playback position is changed through
     * the seek bar. If null no text will be rendered.
     */
    val currentSeekPreviewText: String? = null,

    /**
     * Depicts whether the seeker preview thumbnail should be visible or not.
     */
    val seekPreviewVisible: Boolean = false,
)
