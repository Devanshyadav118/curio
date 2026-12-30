/*
 * SPDX-FileCopyrightText: 2026 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package net.newpipe.newplayer.uiModel.uiState

import androidx.media3.common.PlaybackParameters

/**
 * The speed, pitch and skip silence settings of the playback.
 */
data class PlaybackSettingsUiState(
    /**
     * Depicts the current speed and pitch of the played media.
     */
    val playbackParameters: PlaybackParameters = PlaybackParameters(1f),

    /**
     * Depicts whether the pitch may be set independently of the playback speed.
     * If it is not detached the pitch follows the speed, the way an analog tape would.
     */
    val pitchDetached: Boolean = true,

    /**
     * Depicts whether silent sections of the audio track are skipped over during playback.
     */
    val skipSilence: Boolean = false,
)
