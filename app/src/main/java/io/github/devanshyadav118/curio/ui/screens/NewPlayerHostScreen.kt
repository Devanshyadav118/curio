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

package io.github.devanshyadav118.curio.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.ThumbDownOffAlt
import androidx.compose.material.icons.outlined.ThumbUpOffAlt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import io.github.devanshyadav118.curio.R
import io.github.devanshyadav118.curio.data.player.CurioPlayerUiState
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.HackerTubeMention
import io.github.devanshyadav118.curio.model.PlaybackErrorCategory
import io.github.devanshyadav118.curio.ui.components.Formatters
import io.github.devanshyadav118.curio.ui.theme.CurioDarkColorScheme
import io.github.devanshyadav118.curio.ui.theme.CurioLightColorScheme
import io.github.devanshyadav118.curio.ui.theme.CurioTypography
import kotlinx.coroutines.flow.collectLatest
import net.newpipe.newplayer.ui.NewPlayerUI
import net.newpipe.newplayer.uiModel.NewPlayerUIEvent
import net.newpipe.newplayer.uiModel.NewPlayerViewModelImpl
import net.newpipe.newplayer.uiModel.UIModeState

private const val DRAG_COLLAPSE_THRESHOLD_PX = 140f

/**
 * Persistent expanded host for the genuine vendored TeamNewPipe [NewPlayerUI] (v0.3.2-alpha).
 *
 * - Owns NO Media3 PlayerView and creates NO player instance.
 * - Yields the entire viewport to [NewPlayerUI] in fullscreen, audio-fullscreen, and PiP modes.
 * - Renders Curio's genuine HackerTube metadata, mentions, related videos, and actions below the
 *   embedded player slot.
 */
@OptIn(UnstableApi::class)
@Composable
fun NewPlayerHostScreen(
    item: ContentItem,
    playerState: CurioPlayerUiState,
    newPlayerViewModel: NewPlayerViewModelImpl,
    queue: List<ContentItem>,
    mentions: List<HackerTubeMention>,
    relatedItems: List<ContentItem>,
    onCollapseToMini: () -> Unit,
    onRetryStream: (Boolean) -> Unit,
    onOpenExternal: (ContentItem) -> Unit,
    onToggleFavorite: (ContentItem) -> Unit,
    onToggleWatchLater: (ContentItem) -> Unit,
    onToggleCompleted: (ContentItem) -> Unit,
    onDismiss: (ContentItem) -> Unit,
    onDownload: (ContentItem) -> Unit,
    onSelectQueueItem: (ContentItem) -> Unit,
    onOpenRelated: (ContentItem) -> Unit,
    onTopicClick: (String) -> Unit = {},
    onNextTrack: () -> Unit = {},
    onDismissError: () -> Unit = {},
    onOpenYouTubeAuth: () -> Unit = {},
    isYouTubeSignedIn: Boolean = false,
    preferVideoFrames: Boolean = false,
) {
    val npUiState by newPlayerViewModel.uiState.collectAsStateWithLifecycle()
    val uiMode = npUiState.presentation.uiMode
    val isAudioMode = uiMode == UIModeState.EMBEDDED_AUDIO ||
        uiMode == UIModeState.FULLSCREEN_AUDIO ||
        uiMode == UIModeState.AUDIO_CHAPTER_SELECT ||
        uiMode == UIModeState.AUDIO_STREAM_SELECT
    val isExclusivePlayerMode = uiMode.fullscreen ||
        uiMode == UIModeState.PIP ||
        uiMode == UIModeState.FULLSCREEN_AUDIO ||
        uiMode == UIModeState.AUDIO_CHAPTER_SELECT ||
        uiMode == UIModeState.AUDIO_STREAM_SELECT

    // Force crisp white icons & foreground text inside video player overlays regardless of Light/Dark UI theme
    val playerDarkColorScheme = remember {
        CurioDarkColorScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            onPrimary = Color.White,
            onSecondary = Color.White,
            onTertiary = Color.White,
            onBackground = Color.White,
            onSurface = Color.White,
            onSurfaceVariant = Color.White,
        )
    }

    // Collapse to mini-player when Back isn't consumed by NewPlayerUI's own fullscreen/sheet BackHandler
    BackHandler(enabled = !isExclusivePlayerMode) {
        onCollapseToMini()
    }

    var accumulatedDrag by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(newPlayerViewModel) {
        newPlayerViewModel.uiEvent.collectLatest { event ->
            when (event) {
                is NewPlayerUIEvent.OnBackPressed -> onCollapseToMini()
                is NewPlayerUIEvent.DragDownBy -> {
                    accumulatedDrag += event.value
                    if (accumulatedDrag >= DRAG_COLLAPSE_THRESHOLD_PX) {
                        accumulatedDrag = 0f
                        onCollapseToMini()
                    }
                }
                else -> Unit
            }
        }
    }

    if (isExclusivePlayerMode) {
        // Fullscreen / PiP / Audio fullscreen: NewPlayerUI owns the whole screen and system bars.
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = if (isAudioMode) MaterialTheme.colorScheme.background else Color.Black,
            contentColor = if (isAudioMode) MaterialTheme.colorScheme.onBackground else Color.White,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides if (isAudioMode) MaterialTheme.colorScheme.onBackground else Color.White,
            ) {
                NewPlayerUI(
                    viewModel = newPlayerViewModel,
                    lightColorScheme = CurioLightColorScheme,
                    darkColorScheme = playerDarkColorScheme,
                    typography = CurioTypography,
                )
            }
        }
        return
    }

    val uriHandler = LocalUriHandler.current
    var mentionsExpanded by rememberSaveable(item.id) { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Compact collapse header above embedded NewPlayerUI
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onCollapseToMini,
                    modifier = Modifier.testTag("player_host_collapse_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.action_collapse_player),
                    )
                }
                Text(
                    text = item.sourceName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            // Genuine upstream TeamNewPipe NewPlayerUI embedded surface
            val playerContainerModifier = if (uiMode == UIModeState.EMBEDDED_AUDIO) {
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            }

            Surface(
                modifier = playerContainerModifier.testTag("newplayer_embedded_surface"),
                color = if (isAudioMode) MaterialTheme.colorScheme.background else Color.Black,
                contentColor = if (isAudioMode) MaterialTheme.colorScheme.onBackground else Color.White,
            ) {
                CompositionLocalProvider(
                    LocalContentColor provides if (isAudioMode) MaterialTheme.colorScheme.onBackground else Color.White,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        NewPlayerUI(
                            viewModel = newPlayerViewModel,
                            lightColorScheme = CurioLightColorScheme,
                            darkColorScheme = playerDarkColorScheme,
                            typography = CurioTypography,
                        )
                    }
                }
            }

            // Scrollable Curio details below the embedded player
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Non-skipping categorized error / recovery state
                    val activeError = playerState.playbackError?.takeUnless { it.isDismissed }
                    val fallbackMsg = if (activeError == null && playerState.playbackError == null) {
                        playerState.errorMessage
                    } else {
                        null
                    }
                    if (activeError != null || !fallbackMsg.isNullOrBlank()) {
                        var detailsExpanded by rememberSaveable(item.id, activeError?.category, activeError?.message) {
                            mutableStateOf(false)
                        }
                        val displayTitle = activeError?.title ?: stringResource(R.string.player_error_title)
                        val displayMessage = activeError?.message ?: fallbackMsg.orEmpty()
                        val supportsRetry = activeError?.category?.supportsRetry ?: true
                        val showAuthButton = activeError?.showSignInAction ?: !isYouTubeSignedIn
                        val isReauthLabel = isYouTubeSignedIn ||
                            activeError?.category == PlaybackErrorCategory.AUTH_SESSION &&
                            activeError.isSignedInWhenFailed

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("player_error_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = displayTitle,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Text(
                                    text = displayMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Text(
                                    text = stringResource(R.string.player_error_paused_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                                )

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (supportsRetry) {
                                        Button(
                                            onClick = { onRetryStream(false) },
                                            modifier = Modifier.testTag("player_retry_button"),
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Text(stringResource(R.string.action_retry))
                                        }
                                    }
                                    if (showAuthButton) {
                                        OutlinedButton(
                                            onClick = onOpenYouTubeAuth,
                                            modifier = Modifier.testTag("player_auth_button"),
                                        ) {
                                            Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Text(
                                                stringResource(
                                                    if (isReauthLabel) {
                                                        R.string.player_error_reauthenticate
                                                    } else {
                                                        R.string.player_error_sign_in
                                                    },
                                                ),
                                            )
                                        }
                                    }
                                    if (queue.size > 1) {
                                        OutlinedButton(
                                            onClick = onNextTrack,
                                            modifier = Modifier.testTag("player_error_next_button"),
                                        ) {
                                            Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.size(4.dp))
                                            Text(stringResource(R.string.player_error_next_manual))
                                        }
                                    }
                                    TextButton(
                                        onClick = onDismissError,
                                        modifier = Modifier.testTag("player_error_dismiss_button"),
                                    ) {
                                        Text(stringResource(R.string.action_dismiss))
                                    }
                                    if (supportsRetry && !playerState.usingMuxedFallback) {
                                        OutlinedButton(
                                            onClick = { onRetryStream(true) },
                                            modifier = Modifier.testTag("player_muxed_fallback_button"),
                                        ) {
                                            Text(stringResource(R.string.action_try_mp4_fallback))
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TextButton(
                                        onClick = { detailsExpanded = !detailsExpanded },
                                        modifier = Modifier.testTag("player_error_details_toggle"),
                                    ) {
                                        Text(
                                            stringResource(
                                                if (detailsExpanded) {
                                                    R.string.player_error_hide_details
                                                } else {
                                                    R.string.player_error_view_details
                                                },
                                            ),
                                        )
                                    }
                                    TextButton(
                                        onClick = { onOpenExternal(item) },
                                        modifier = Modifier.testTag("player_host_open_external_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text(stringResource(R.string.action_open_external))
                                    }
                                }

                                if (detailsExpanded) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("player_error_details_box"),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = "Category: ${activeError?.category?.name ?: "UNKNOWN"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            activeError?.technicalDetails?.takeIf { it.isNotBlank() }?.let { tech ->
                                                Text(
                                                    text = tech,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (playerState.isRecovering) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                text = stringResource(R.string.newplayer_recovering_stream),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )

                    val metadataParts = buildList {
                        add(item.creator)
                        Formatters.formatDuration(item.durationMs)?.let(::add)
                        Formatters.formatViews(item.viewCount)?.let(::add)
                        Formatters.formatTimestamp(item.publishedAtEpochMs)?.let(::add)
                        val recCount = item.recommendersCount ?: item.mentionCount ?: mentions.size.takeIf { it > 0 }
                        if (recCount != null && recCount > 0) {
                            val span = if (!item.firstRecYear.isNullOrBlank() && !item.lastRecYear.isNullOrBlank() && item.firstRecYear != item.lastRecYear) {
                                " (${item.firstRecYear}–${item.lastRecYear})"
                            } else {
                                ""
                            }
                            val recText = if (recCount == 1) {
                                stringResource(R.string.label_hn_recommenders_single, recCount)
                            } else {
                                stringResource(R.string.label_hn_recommenders_plural, recCount)
                            }
                            add(recText + span)
                        }
                        if (playerState.usingMuxedFallback) add("MP4 fallback")
                    }
                    Text(
                        text = metadataParts.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    val badges = listOfNotNull(
                        item.contentTypeLabel?.takeIf { it.isNotBlank() }?.replaceFirstChar(Char::uppercase),
                        item.level?.takeIf { it.isNotBlank() }?.replaceFirstChar(Char::uppercase),
                        item.shelfLife?.takeIf { it.isNotBlank() }?.replaceFirstChar(Char::uppercase),
                    )
                    if (badges.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            badges.forEach { badge ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                ) {
                                    Text(
                                        text = badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }

                    val chipLabels = buildList {
                        item.areaName?.takeIf { it.isNotBlank() }?.let(::add)
                        addAll(item.topicList)
                    }.distinctBy { it.lowercase() }.take(10)
                    if (chipLabels.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            chipLabels.forEach { label ->
                                AssistChip(
                                    onClick = { onTopicClick(label) },
                                    label = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    modifier = Modifier.testTag(
                                        "detail_chip_${label.lowercase().replace(Regex("[^a-z0-9]+"), "_")}",
                                    ),
                                )
                            }
                        }
                    }

                    // Pull quote from HN discussion when present
                    item.quoteText?.takeIf { it.isNotBlank() }?.let { quote ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_hn_quote"),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.detail_hn_quote),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "“$quote”",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    // Why Hacker News likes it (only shown when genuinely present)
                    val whyHn = item.whyHnLikesIt
                    if (!whyHn.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_why_hn_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.detail_why_hn_likes),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    text = whyHn,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }

                    // Like / Not interested row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onToggleFavorite(item) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("player_host_like_button"),
                        ) {
                            Icon(
                                imageVector = if (item.isFavorite) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUpOffAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = if (item.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = stringResource(if (item.isFavorite) R.string.action_liked else R.string.action_like),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = { onDismiss(item) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("player_host_dismiss_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ThumbDownOffAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = stringResource(R.string.action_not_interested),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onToggleWatchLater(item) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("player_host_watch_later_button"),
                        ) {
                            Icon(
                                imageVector = if (item.inWatchLater) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = stringResource(R.string.action_watch_later),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = { onToggleCompleted(item) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("player_host_complete_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = stringResource(R.string.label_completed),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (item.capabilities.supportsDownload) {
                            OutlinedButton(
                                onClick = { onDownload(item) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("player_host_download_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(stringResource(R.string.action_download))
                            }
                        }
                        TextButton(
                            onClick = { onOpenExternal(item) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("player_host_secondary_external_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = stringResource(R.string.action_open_external),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (!item.description.isNullOrBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = item.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    if (mentions.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detail_hn_mentions_section"),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { mentionsExpanded = !mentionsExpanded }
                                        .padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Forum,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.detail_hn_mentions_title, mentions.size),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        imageVector = if (mentionsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                if (mentionsExpanded) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        mentions.take(25).forEach { mention ->
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                val meta = buildList {
                                                    io.github.devanshyadav118.curio.model.HackerTubeStances.displayLabel(mention.stance)?.let(::add)
                                                    mention.author?.takeIf { it.isNotBlank() }?.let { add("@$it") }
                                                    Formatters.formatTimestamp(mention.mentionedAtEpochMs)?.let(::add)
                                                }
                                                if (meta.isNotEmpty()) {
                                                    Text(
                                                        text = meta.joinToString(" • "),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                    )
                                                }
                                                val body = (mention.commentText?.takeIf { it.isNotBlank() }
                                                    ?: mention.quote?.takeIf { it.isNotBlank() })
                                                    ?.let { io.github.devanshyadav118.curio.model.HackerTubeStances.formatCommentText(it) }
                                                if (!body.isNullOrBlank()) {
                                                    Text(
                                                        text = body,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                    )
                                                }
                                                mention.hnUrl?.takeIf { it.startsWith("https://") || it.startsWith("http://") }?.let { url ->
                                                    Text(
                                                        text = "Open on Hacker News",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.secondary,
                                                        modifier = Modifier
                                                            .clickable {
                                                                try {
                                                                    uriHandler.openUri(url)
                                                                } catch (_: Exception) {
                                                                    // Safe no-op if no browser is available
                                                                }
                                                            }
                                                            .padding(vertical = 4.dp),
                                                    )
                                                }
                                            }
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (relatedItems.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = stringResource(R.string.detail_related_videos),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            relatedItems.take(12).forEach { rel ->
                                Surface(
                                    onClick = { onOpenRelated(rel) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("detail_related_${rel.id}"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        val relThumb = rel.effectiveThumbnailUrl(preferVideoFrames)
                                        var relThumbUrl by remember(rel.id, relThumb) { mutableStateOf(relThumb) }
                                        if (!relThumbUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = relThumbUrl,
                                                contentDescription = rel.title,
                                                contentScale = ContentScale.Crop,
                                                onError = {
                                                    val fallback = rel.thumbnailUrl
                                                    if (!fallback.isNullOrBlank() && relThumbUrl != fallback) {
                                                        relThumbUrl = fallback
                                                    }
                                                },
                                                modifier = Modifier
                                                    .size(width = 96.dp, height = 54.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = rel.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = rel.creator,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (queue.size > 1) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.player_queue_label, queue.size),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            TextButton(
                                onClick = onNextTrack,
                                modifier = Modifier.testTag("player_next_track_button"),
                            ) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text(stringResource(R.string.action_next_track))
                            }
                        }
                        queue.forEach { qItem ->
                            val selected = qItem.id == item.id
                            Surface(
                                onClick = { onSelectQueueItem(qItem) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = qItem.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = qItem.creator,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}
