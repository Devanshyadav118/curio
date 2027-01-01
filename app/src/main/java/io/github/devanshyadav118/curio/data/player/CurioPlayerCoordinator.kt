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

package io.github.devanshyadav118.curio.data.player

import android.content.Context
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import io.github.devanshyadav118.curio.data.auth.YouTubeCookieParser
import io.github.devanshyadav118.curio.data.repository.CurioRepository
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.PlaybackErrorCategory
import io.github.devanshyadav118.curio.model.PlaybackErrorClassifier
import io.github.devanshyadav118.curio.model.PlaybackErrorUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import net.newpipe.newplayer.NewPlayer
import net.newpipe.newplayer.data.PlayMode
import net.newpipe.newplayer.logic.NoResponse
import net.newpipe.newplayer.logic.ReplaceItemResponse
import net.newpipe.newplayer.logic.StreamExceptionResponse
import net.newpipe.newplayer.repository.MediaRepository

private const val TAG = "CurioPlayerCoordinator"
private const val RESUME_THRESHOLD_MS = 5_000L
private const val POSITION_SAVE_INTERVAL_MS = 5_000L
private const val MAX_RECOVERY_ATTEMPTS = 2

enum class PlayerOverlayMode {
    HIDDEN,
    MINI,
    EXPANDED,
}

data class CurioPlayerUiState(
    val overlayMode: PlayerOverlayMode = PlayerOverlayMode.HIDDEN,
    val activeItemId: String? = null,
    val queueIds: List<String> = emptyList(),
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null,
    val playbackError: PlaybackErrorUiState? = null,
    val isRecovering: Boolean = false,
    val usingMuxedFallback: Boolean = false,
)

/**
 * Application-scoped coordinator owning Curio's overlay state machine (`HIDDEN | MINI | EXPANDED`),
 * strict single-instance tap-same-item guard, Room playback position persistence, and
 * strictly **non-skipping** `rescueStreamFault` recovery wiring for the singleton [NewPlayer].
 *
 * Invariants:
 * - Playback errors NEVER automatically advance or skip to another queued track.
 * - Normal completion (`STATE_ENDED`) in queued playback remains governed by the player timeline.
 */
class CurioPlayerCoordinator(
    @Suppress("unused") private val appContext: Context,
    private val curioRepository: CurioRepository,
    private val curioMediaRepository: CurioMediaRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val isSignedInProvider: () -> Boolean = { false },
) {

    private val _state = MutableStateFlow(CurioPlayerUiState())
    val state: StateFlow<CurioPlayerUiState> = _state.asStateFlow()

    @Volatile
    private var attachedPlayer: NewPlayer? = null

    private var positionTickerJob: Job? = null
    private var pendingResume: Pair<String, Long>? = null
    private val recoveryAttempts = mutableMapOf<String, Int>()
    private var lastPersistedPositionMs: Long = -1L
    private var lastPersistedItemId: String? = null

    fun attach(newPlayer: NewPlayer) {
        if (attachedPlayer === newPlayer) return
        attachedPlayer = newPlayer

        scope.launch {
            newPlayer.currentlyPlaying.collect { mediaItem ->
                val itemId = resolveItemId(newPlayer, mediaItem)
                if (itemId != null && itemId != _state.value.activeItemId) {
                    val previousId = lastPersistedItemId
                    if (previousId != null && previousId != itemId) {
                        persistCurrentPosition(previousId, newPlayer)
                    }
                    val existingDetail = curioMediaRepository.lastErrorDetailFor(itemId)
                    val isSignedIn = isSignedInProvider()
                    _state.update {
                        it.copy(
                            activeItemId = itemId,
                            errorMessage = existingDetail?.message,
                            playbackError = existingDetail?.let { detail ->
                                PlaybackErrorUiState(
                                    itemId = itemId,
                                    category = detail.category,
                                    message = detail.message,
                                    technicalDetails = detail.technicalDetails,
                                    canonicalUrl = detail.canonicalUrl,
                                    isSignedInWhenFailed = isSignedIn,
                                )
                            },
                            isRecovering = false,
                            usingMuxedFallback = curioMediaRepository.isUsingMuxedFallback(itemId),
                        )
                    }
                    curioRepository.recordPlayStart(itemId)
                }
            }
        }

        scope.launch {
            newPlayer.onPlayerEvent.collect {
                syncSnapshotFromPlayer(newPlayer)
            }
        }

        scope.launch {
            newPlayer.errorFlow.collect { error ->
                val activeId = _state.value.activeItemId
                val existingError = _state.value.playbackError
                if (existingError != null && existingError.itemId == activeId) {
                    newPlayer.playWhenReady = false
                    newPlayer.exoPlayer.value?.pause()
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            isBuffering = false,
                            isRecovering = false,
                        )
                    }
                    return@collect
                }
                val isSignedIn = isSignedInProvider()
                val knownDetail = activeId?.let { curioMediaRepository.lastErrorDetailFor(it) }
                val (category, friendly) = if (knownDetail != null) {
                    knownDetail.category to knownDetail.message
                } else {
                    PlaybackErrorClassifier.classifyThrowable(error, isSignedIn = isSignedIn)
                }
                val safeTech = knownDetail?.technicalDetails
                    ?: YouTubeCookieParser.redactSensitiveText(
                        "${error::class.java.simpleName}: ${error.message.orEmpty()}",
                    )
                Log.w(TAG, "Playback error (non-skipping) item=$activeId category=$category: $friendly")
                newPlayer.playWhenReady = false
                newPlayer.exoPlayer.value?.pause()
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        isRecovering = false,
                        errorMessage = friendly,
                        playbackError = PlaybackErrorUiState(
                            itemId = activeId.orEmpty(),
                            category = category,
                            message = friendly,
                            technicalDetails = safeTech,
                            canonicalUrl = knownDetail?.canonicalUrl,
                            isSignedInWhenFailed = isSignedIn,
                            isDismissed = false,
                        ),
                    )
                }
            }
        }

        startPositionTicker(newPlayer)
    }

    /**
     * Wired directly into `NewPlayerImpl.rescueStreamFault`.
     *
     * - Permanent/non-transient faults (Unavailable/Deleted, Region, Bot/CAPTCHA, Auth/Session,
     *   Unsupported Media) pause immediately on the current track with NO retry loop.
     * - Transient faults (Network, Temporary Server, Stream Extraction) may attempt up to
     *   [MAX_RECOVERY_ATTEMPTS] in-place refreshes on the SAME track (including muxed MP4 fallback).
     * - **NEVER** skips or advances to another track in the queue on any playback error.
     */
    suspend fun handleStreamFault(
        item: String?,
        @Suppress("UNUSED_PARAMETER") mediaItem: MediaItem?,
        exception: Exception,
        @Suppress("UNUSED_PARAMETER") repository: MediaRepository,
    ): StreamExceptionResponse {
        val itemId = item ?: _state.value.activeItemId ?: return NoResponse()
        val isSignedIn = isSignedInProvider()
        val knownDetail = curioMediaRepository.lastErrorDetailFor(itemId)
        val (classifiedCategory, classifiedMessage) = if (knownDetail != null) {
            knownDetail.category to knownDetail.message
        } else {
            PlaybackErrorClassifier.classifyThrowable(exception, isSignedIn = isSignedIn)
        }

        val isNonTransient = classifiedCategory in setOf(
            PlaybackErrorCategory.UNAVAILABLE_DELETED,
            PlaybackErrorCategory.REGION_RESTRICTED,
            PlaybackErrorCategory.BOT_VERIFICATION,
            PlaybackErrorCategory.AUTH_SESSION,
            PlaybackErrorCategory.UNSUPPORTED_MEDIA,
        )

        if (!isNonTransient) {
            val attempts = (recoveryAttempts[itemId] ?: 0) + 1
            recoveryAttempts[itemId] = attempts
            if (attempts <= MAX_RECOVERY_ATTEMPTS) {
                val useMuxedFallback = attempts >= 2
                Log.i(TAG, "Attempting in-track recovery #$attempts for $itemId (muxedFallback=$useMuxedFallback)")
                curioMediaRepository.invalidate(itemId, forceMuxedFallback = useMuxedFallback)
                _state.update {
                    it.copy(
                        isRecovering = true,
                        errorMessage = null,
                        playbackError = null,
                        usingMuxedFallback = useMuxedFallback,
                    )
                }
                return ReplaceItemResponse(itemId)
            }
        }

        // Strict non-skipping policy: pause on the failed track, keep queue order & position untouched.
        attachedPlayer?.let { player ->
            player.playWhenReady = false
            player.exoPlayer.value?.pause()
        }

        val safeTech = knownDetail?.technicalDetails
            ?: YouTubeCookieParser.redactSensitiveText(
                "${exception::class.java.simpleName}: ${exception.message.orEmpty()}",
            )

        _state.update {
            it.copy(
                activeItemId = itemId,
                isPlaying = false,
                isBuffering = false,
                isRecovering = false,
                errorMessage = classifiedMessage,
                playbackError = PlaybackErrorUiState(
                    itemId = itemId,
                    category = classifiedCategory,
                    message = classifiedMessage,
                    technicalDetails = safeTech,
                    canonicalUrl = knownDetail?.canonicalUrl,
                    isSignedInWhenFailed = isSignedIn,
                    isDismissed = false,
                ),
            )
        }
        return NoResponse()
    }

    /**
     * Dismisses the visible error banner without changing the queue or advancing playback.
     * The current track remains selected and paused in its queue position.
     */
    fun dismissPlaybackError() {
        attachedPlayer?.let { player ->
            player.playWhenReady = false
            player.exoPlayer.value?.pause()
        }
        _state.update { current ->
            current.copy(
                isPlaying = false,
                isBuffering = false,
                isRecovering = false,
                errorMessage = null,
                playbackError = current.playbackError?.copy(isDismissed = true),
            )
        }
    }

    /**
     * Opens a video (or queue) on the singleton [NewPlayer].
     * Preserves exact playlist sequence starting from [item] onward with no item cap.
     */
    fun openOrExpand(
        item: ContentItem,
        queue: List<ContentItem> = listOf(item),
    ) {
        val player = attachedPlayer ?: return
        val currentState = _state.value
        val alreadyActive = currentState.activeItemId == item.id &&
            player.playBackMode.value != PlayMode.IDLE &&
            currentState.errorMessage == null &&
            currentState.playbackError == null

        if (alreadyActive) {
            _state.update { it.copy(overlayMode = PlayerOverlayMode.EXPANDED) }
            return
        }

        recoveryAttempts.remove(item.id)
        curioMediaRepository.clearError(item.id)

        pendingResume = if (!item.isCompleted && item.lastPositionMs >= RESUME_THRESHOLD_MS) {
            item.id to item.lastPositionMs
        } else {
            null
        }

        val startIndex = queue.indexOfFirst { it.id == item.id }
        val orderedQueue = if (startIndex >= 0) {
            queue.drop(startIndex).distinctBy { it.id }
        } else {
            (listOf(item) + queue.filter { it.id != item.id }).distinctBy { it.id }
        }
        val queueIds = orderedQueue.map { it.id }.ifEmpty { listOf(item.id) }
        _state.update {
            it.copy(
                overlayMode = PlayerOverlayMode.EXPANDED,
                activeItemId = item.id,
                queueIds = queueIds,
                errorMessage = null,
                playbackError = null,
                isBuffering = true,
                isRecovering = false,
                positionMs = pendingResume?.second ?: 0L,
                durationMs = item.durationMs ?: 0L,
                usingMuxedFallback = curioMediaRepository.isUsingMuxedFallback(item.id),
            )
        }

        scope.launch {
            curioRepository.recordPlayStart(item.id)
        }

        player.playWhenReady = true
        player.playStream(item.id, PlayMode.EMBEDDED_VIDEO)
        orderedQueue.drop(1).forEach { queued ->
            player.addToPlaylist(queued.id)
        }
    }

    /**
     * Explicit user-initiated Next track navigation. Never invoked automatically on errors.
     */
    fun skipToNext(): Boolean {
        val currentQueue = _state.value.queueIds
        val activeId = _state.value.activeItemId ?: return false
        val idx = currentQueue.indexOf(activeId)
        if (idx < 0 || idx + 1 >= currentQueue.size) return false
        val nextId = currentQueue[idx + 1]
        val remaining = currentQueue.drop(idx + 1)
        val player = attachedPlayer ?: return false
        recoveryAttempts.remove(nextId)
        curioMediaRepository.clearError(nextId)
        _state.update {
            it.copy(
                activeItemId = nextId,
                queueIds = remaining,
                errorMessage = null,
                playbackError = null,
                isBuffering = true,
                isRecovering = false,
            )
        }
        val exo = player.exoPlayer.value
        if (exo != null && exo.hasNextMediaItem()) {
            exo.seekToNextMediaItem()
            exo.prepare()
            exo.playWhenReady = true
            exo.play()
        } else {
            player.playWhenReady = true
            player.playStream(nextId, PlayMode.EMBEDDED_VIDEO)
            remaining.drop(1).forEach { player.addToPlaylist(it) }
        }
        return true
    }

    /**
     * Retries the currently active item with fresh extraction (preserving queue tail).
     */
    fun retryCurrent(forceMuxedFallback: Boolean = false) {
        val player = attachedPlayer ?: return
        val itemId = _state.value.activeItemId ?: return
        val remaining = _state.value.queueIds
        recoveryAttempts.remove(itemId)
        curioMediaRepository.invalidate(itemId, forceMuxedFallback = forceMuxedFallback)
        curioMediaRepository.clearError(itemId)
        _state.update {
            it.copy(
                errorMessage = null,
                playbackError = null,
                isBuffering = true,
                isRecovering = true,
                usingMuxedFallback = forceMuxedFallback,
            )
        }
        player.playWhenReady = true
        player.playStream(itemId, PlayMode.EMBEDDED_VIDEO)
        val tailStart = remaining.indexOf(itemId).let { idx -> if (idx >= 0) idx + 1 else 0 }
        remaining.drop(tailStart).forEach { player.addToPlaylist(it) }
    }

    fun collapseToMini() {
        if (_state.value.activeItemId == null) {
            _state.update { it.copy(overlayMode = PlayerOverlayMode.HIDDEN) }
            return
        }
        attachedPlayer?.let { player ->
            val currentId = _state.value.activeItemId
            if (currentId != null) {
                scope.launch { persistCurrentPosition(currentId, player) }
            }
            if (player.playBackMode.value == PlayMode.FULLSCREEN_VIDEO) {
                player.playBackMode.value = PlayMode.EMBEDDED_VIDEO
            }
        }
        _state.update { it.copy(overlayMode = PlayerOverlayMode.MINI) }
    }

    fun expandFromMini() {
        if (_state.value.activeItemId == null) return
        _state.update { it.copy(overlayMode = PlayerOverlayMode.EXPANDED) }
    }

    fun togglePlayPause() {
        val player = attachedPlayer ?: return
        if (player.playWhenReady) {
            player.pause()
        } else {
            player.play()
        }
        syncSnapshotFromPlayer(player)
    }

    fun closeAndStop() {
        val player = attachedPlayer
        val activeId = _state.value.activeItemId
        if (player != null) {
            if (activeId != null) {
                scope.launch { persistCurrentPosition(activeId, player) }
            }
            player.release()
        }
        pendingResume = null
        lastPersistedItemId = null
        lastPersistedPositionMs = -1L
        _state.value = CurioPlayerUiState()
    }

    private fun syncSnapshotFromPlayer(player: NewPlayer) {
        val exo = player.exoPlayer.value
        val playbackState = exo?.playbackState ?: Player.STATE_IDLE
        val isReady = playbackState == Player.STATE_READY
        val isBuffering = playbackState == Player.STATE_BUFFERING
        val isPlaying = exo?.isPlaying == true || (player.playWhenReady && isBuffering)
        val duration = exo?.duration?.takeIf { it > 0L } ?: _state.value.durationMs
        val position = exo?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs

        val activeId = _state.value.activeItemId
        if (isReady && activeId != null) {
            recoveryAttempts.remove(activeId)
            val resume = pendingResume
            if (resume != null && resume.first == activeId && position < RESUME_THRESHOLD_MS) {
                val target = if (duration > 0L) resume.second.coerceAtMost((duration - 2_000L).coerceAtLeast(0L)) else resume.second
                if (target > RESUME_THRESHOLD_MS) {
                    player.currentPosition = target
                }
                pendingResume = null
            }
            _state.update {
                it.copy(
                    isPlaying = isPlaying,
                    isBuffering = false,
                    isRecovering = false,
                    positionMs = position,
                    durationMs = duration,
                    errorMessage = null,
                    playbackError = null,
                )
            }
        } else {
            _state.update {
                it.copy(
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    positionMs = position,
                    durationMs = duration,
                )
            }
        }
    }

    private fun startPositionTicker(player: NewPlayer) {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            while (isActive) {
                delay(POSITION_SAVE_INTERVAL_MS)
                val activeId = _state.value.activeItemId ?: continue
                val exo = player.exoPlayer.value ?: continue
                val pos = exo.currentPosition.coerceAtLeast(0L)
                val dur = exo.duration.takeIf { it > 0L }
                _state.update {
                    it.copy(
                        positionMs = pos,
                        durationMs = dur ?: it.durationMs,
                        isPlaying = exo.isPlaying,
                    )
                }
                if (exo.isPlaying || playbackEnded(exo)) {
                    persistCurrentPosition(activeId, player)
                }
            }
        }
    }

    private suspend fun persistCurrentPosition(itemId: String, player: NewPlayer) {
        val exo = player.exoPlayer.value ?: return
        val pos = exo.currentPosition.coerceAtLeast(0L)
        val dur = exo.duration.takeIf { it > 0L }
        if (itemId == lastPersistedItemId && pos == lastPersistedPositionMs) return
        lastPersistedItemId = itemId
        lastPersistedPositionMs = pos
        try {
            curioRepository.savePlaybackProgress(
                id = itemId,
                positionMs = pos,
                durationMs = dur,
            )
        } catch (_: Exception) {
            // Best-effort persistence
        }
    }

    private fun playbackEnded(exo: Player): Boolean = exo.playbackState == Player.STATE_ENDED

    private fun resolveItemId(player: NewPlayer, mediaItem: MediaItem?): String? {
        if (mediaItem == null) return null
        return try {
            player.getItemFromMediaItem(mediaItem)
        } catch (_: Exception) {
            mediaItem.mediaId.takeIf { it.isNotBlank() }
        }
    }
}
