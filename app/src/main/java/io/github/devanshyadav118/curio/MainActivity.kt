/*
 * Copyright (C) 2026 Devansh Yadav
 *
 * This file is part of Curio.
 *
 * Curio is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.devanshyadav118.curio

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.OptIn
import androidx.compose.runtime.mutableStateOf
import androidx.media3.common.util.UnstableApi
import io.github.devanshyadav118.curio.data.player.CurioPlayerCoordinator
import io.github.devanshyadav118.curio.data.player.PlayerOverlayMode
import io.github.devanshyadav118.curio.ui.CurioApp
import dagger.hilt.android.AndroidEntryPoint
import net.newpipe.newplayer.NewPlayer
import net.newpipe.newplayer.data.PlayMode
import net.newpipe.newplayer.uiModel.NewPlayerViewModelImpl
import javax.inject.Inject

@UnstableApi
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var newPlayer: NewPlayer

    @Inject
    lateinit var playerCoordinator: CurioPlayerCoordinator

    // Owned at Activity scope so the exact same NewPlayerViewModelImpl instance survives
    // tab switches, mini-player collapse/expand, and configuration changes.
    private val newPlayerViewModel: NewPlayerViewModelImpl by viewModels {
        NewPlayerViewModelImpl.factory(newPlayer)
    }

    private val pendingSharedText = mutableStateOf<String?>(null)

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Required by TeamNewPipe NewPlayer so PiP enter/exit transitions update UIModeState.
        addOnPictureInPictureModeChangedListener { mode ->
            newPlayerViewModel.onPictureInPictureModeChanged(mode.isInPictureInPictureMode)
        }

        captureShareIntent(intent)
        setContent {
            CurioApp(
                newPlayerViewModel = newPlayerViewModel,
                playerCoordinator = playerCoordinator,
                pendingSharedText = pendingSharedText.value,
                onSharedTextConsumed = { pendingSharedText.value = null },
            )
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            val state = playerCoordinator.state.value
            val uiMode = newPlayerViewModel.uiState.value.presentation.uiMode
            val shouldEnterPip = state.activeItemId != null &&
                state.overlayMode == PlayerOverlayMode.EXPANDED &&
                !uiMode.inAudioMode &&
                newPlayer.playWhenReady
            if (shouldEnterPip) {
                newPlayer.playBackMode.value = PlayMode.PIP
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureShareIntent(intent)
    }

    private fun captureShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            if (!shared.isNullOrEmpty()) {
                pendingSharedText.value = shared
            }
        }
    }
}
