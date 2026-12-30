/*
 * SPDX-FileCopyrightText: 2026 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package net.newpipe.newplayer.uiModel.uiState

import net.newpipe.newplayer.ui.ContentScale

/**
 * How the video of the currently playing stream is laid out and rendered.
 */
data class VideoUiState(
    /**
     * The content ratio of the currently playing video.
     */
    val contentRatio: Float = 16f / 9f,

    /**
     * The ratio of the embedded UI. This might differ from the content ratio.
     */
    val embeddedUiRatio: Float = 16f / 9f,

    /**
     * Depicts whether the video should fit inside, be cropped or stretched.
     */
    val contentFitMode: ContentScale = ContentScale.FIT_INSIDE,

    /**
     * Counts how often the video surface had to be thrown away. The video player UI keys its
     * surface on this value, so incrementing it makes the UI destroy the surface it currently
     * shows and hand the player a pristine one.
     */
    val videoSurfaceGeneration: Int = 0,
)
