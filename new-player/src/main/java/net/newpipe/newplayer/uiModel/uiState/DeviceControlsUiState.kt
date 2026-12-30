/*
 * SPDX-FileCopyrightText: 2026 NewPipe e.V. <https://newpipe-ev.de>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package net.newpipe.newplayer.uiModel.uiState

/**
 * The sound volume and screen brightness the player controls.
 */
data class DeviceControlsUiState(
    /**
     * The current sound volume.
     */
    val soundVolume: Float = 0f,

    /**
     * The brightness volume. Might be negative if the system is in control of the brightness.
     */
    val brightness: Float = -1f,
)
