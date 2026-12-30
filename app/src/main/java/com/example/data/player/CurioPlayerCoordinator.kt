package com.example.data.player

import android.content.Context
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.example.data.repository.CurioRepository
import com.example.model.ContentItem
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
    val isRecovering: Boolean = false,
    val usingMuxedFallback: Boolean = false,
)

/**
 * Application-scoped coordinator owning Curio's overlay state machine (`HIDDEN | MINI | EXPANDED`),
 * strict single-instance tap-same-item guard, Room playback position persistence, and
 * `rescueStreamFault` recovery wiring for the singleton [NewPlayer].
 */
class CurioPlayerCoordinator(
    @Suppress("unused") private val appContext: Context,
    private val curioRepository: CurioRepository,
    private val curioMediaRepository: CurioMediaRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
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
                    _state.update {
                        it.copy(
                            activeItemId = itemId,
                            errorMessage = curioMediaRepository.lastErrorFor(itemId),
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
                val friendly = activeId?.let { curioMediaRepository.lastErrorFor(it) }
                    ?: error.localizedMessage
                    ?: "Playback error occurred."
                Log.w(TAG, "Unrecovered NewPlayer error for item=$activeId: $friendly", error)
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        isRecovering = false,
                        errorMessage = friendly,
                    )
                }
            }
        }

        startPositionTicker(newPlayer)
    }

    /**
     * Wired directly into `NewPlayerImpl.rescueStreamFault`.
     * Attempt 1: invalidate cached URLs and force fresh extraction via NewPipeExtractor.
     * Attempt 2: switch to progressive muxed MP4 fallback when adaptive manifest fails.
     * After max attempts, records an honest error message and yields [NoResponse].
     */
    suspend fun handleStreamFault(
        item: String?,
        @Suppress("UNUSED_PARAMETER") mediaItem: MediaItem?,
        exception: Exception,
        @Suppress("UNUSED_PARAMETER") repository: MediaRepository,
    ): StreamExceptionResponse {
        val itemId = item ?: _state.value.activeItemId ?: return NoResponse()
        // If extractor already classified this as restricted/external-only/no-stream, do not retry blindly
        val knownReason = curioMediaRepository.lastErrorFor(itemId)
        if (!knownReason.isNullOrBlank() &&
            (knownReason.contains("restricted", ignoreCase = true) ||
                knownReason.contains("private", ignoreCase = true) ||
                knownReason.contains("paid", ignoreCase = true) ||
                knownReason.contains("deleted", ignoreCase = true) ||
                knownReason.contains("not supported", ignoreCase = true) ||
                knownReason.contains("unavailable", ignoreCase = true) ||
                knownReason.contains("LOGIN_REQUIRED", ignoreCase = true) ||
                knownReason.contains("not a bot", ignoreCase = true) ||
                knownReason.contains("blocked anonymous", ignoreCase = true))
        ) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    isRecovering = false,
                    errorMessage = knownReason,
                )
            }
            return NoResponse()
        }

        val attempts = (recoveryAttempts[itemId] ?: 0) + 1
        recoveryAttempts[itemId] = attempts
        if (attempts <= MAX_RECOVERY_ATTEMPTS) {
            val useMuxedFallback = attempts >= 2
            Log.i(TAG, "Attempting stream recovery #$attempts for $itemId (muxedFallback=$useMuxedFallback)")
            curioMediaRepository.invalidate(itemId, forceMuxedFallback = useMuxedFallback)
            _state.update {
                it.copy(
                    isRecovering = true,
                    errorMessage = null,
                    usingMuxedFallback = useMuxedFallback,
                )
            }
            return ReplaceItemResponse(itemId)
        }

        val message = knownReason
            ?: exception.localizedMessage
            ?: "Could not play this video stream. Try refreshing or opening externally."
        _state.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                isRecovering = false,
                errorMessage = message,
            )
        }
        return NoResponse()
    }

    /**
     * Opens a video (or queue) on the singleton [NewPlayer].
     *
     * **Single-instance tap-same-item guard**: tapping the already-active video when playback
     * is live simply expands the overlay without restarting or re-preparing the stream.
     */
    fun openOrExpand(
        item: ContentItem,
        queue: List<ContentItem> = listOf(item),
    ) {
        val player = attachedPlayer ?: return
        val currentState = _state.value
        val alreadyActive = currentState.activeItemId == item.id &&
            player.playBackMode.value != PlayMode.IDLE &&
            currentState.errorMessage == null

        if (alreadyActive) {
            _state.update { it.copy(overlayMode = PlayerOverlayMode.EXPANDED) }
            return
        }

        recoveryAttempts.remove(item.id)
        curioMediaRepository.clearError(item.id)

        // Remember resume point if item was partially watched and not completed
        pendingResume = if (!item.isCompleted && item.lastPositionMs >= RESUME_THRESHOLD_MS) {
            item.id to item.lastPositionMs
        } else {
            null
        }

        val queueIds = queue.map { it.id }.ifEmpty { listOf(item.id) }
        _state.update {
            it.copy(
                overlayMode = PlayerOverlayMode.EXPANDED,
                activeItemId = item.id,
                queueIds = queueIds,
                errorMessage = null,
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
        queue.filter { it.id != item.id }.forEach { queued ->
            player.addToPlaylist(queued.id)
        }
    }

    /**
     * Retries the currently active item with fresh extraction.
     */
    fun retryCurrent(forceMuxedFallback: Boolean = false) {
        val player = attachedPlayer ?: return
        val itemId = _state.value.activeItemId ?: return
        recoveryAttempts.remove(itemId)
        curioMediaRepository.invalidate(itemId, forceMuxedFallback = forceMuxedFallback)
        curioMediaRepository.clearError(itemId)
        _state.update {
            it.copy(
                errorMessage = null,
                isBuffering = true,
                isRecovering = true,
                usingMuxedFallback = forceMuxedFallback,
            )
        }
        player.playWhenReady = true
        player.playStream(itemId, PlayMode.EMBEDDED_VIDEO)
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
