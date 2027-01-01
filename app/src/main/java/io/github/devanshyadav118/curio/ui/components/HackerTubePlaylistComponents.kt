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

package io.github.devanshyadav118.curio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.devanshyadav118.curio.R
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.HackerTubePlaylistDetail
import io.github.devanshyadav118.curio.model.HackerTubePlaylistSummary

@Composable
fun HackerTubePlaylistCard(
    playlist: HackerTubePlaylistSummary,
    onClick: () -> Unit,
    preferVideoFrames: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .width(240.dp)
            .testTag("ht_playlist_card_${playlist.slug}"),
    ) {
        Column {
            PlaylistMosaicCover(
                coverVideoIds = playlist.coverVideoIds,
                badgeText = "${playlist.count} videos • ${formatMinutes(playlist.minutes)}",
                preferVideoFrames = preferVideoFrames,
            )
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (playlist.pitch.isNotBlank()) {
                    Text(
                        text = playlist.pitch,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun CuratedPlaylistGridCard(
    playlist: HackerTubePlaylistSummary,
    onClick: () -> Unit,
    preferVideoFrames: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("ht_playlist_grid_${playlist.slug}"),
    ) {
        Column {
            PlaylistMosaicCover(
                coverVideoIds = playlist.coverVideoIds,
                badgeText = "${playlist.count} videos • ${formatMinutes(playlist.minutes)}",
                preferVideoFrames = preferVideoFrames,
            )
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (playlist.pitch.isNotBlank()) {
                    Text(
                        text = playlist.pitch,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistMosaicCover(
    coverVideoIds: List<String>,
    badgeText: String?,
    preferVideoFrames: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        val covers = coverVideoIds.take(4)
        if (covers.size >= 4) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.weight(1f)) {
                    PlaylistCoverThumb(covers[0], preferVideoFrames, Modifier.weight(1f).fillMaxSize())
                    PlaylistCoverThumb(covers[1], preferVideoFrames, Modifier.weight(1f).fillMaxSize())
                }
                Row(modifier = Modifier.weight(1f)) {
                    PlaylistCoverThumb(covers[2], preferVideoFrames, Modifier.weight(1f).fillMaxSize())
                    PlaylistCoverThumb(covers[3], preferVideoFrames, Modifier.weight(1f).fillMaxSize())
                }
            }
        } else if (covers.isNotEmpty()) {
            PlaylistCoverThumb(covers.first(), preferVideoFrames, Modifier.fillMaxSize())
        }
        if (!badgeText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun PlaylistCoverThumb(
    videoId: String,
    preferVideoFrames: Boolean,
    modifier: Modifier = Modifier,
) {
    val primary = if (preferVideoFrames) {
        "https://i.ytimg.com/vi/$videoId/hq2.jpg"
    } else {
        "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"
    }
    var modelUrl by remember(videoId, primary) { mutableStateOf(primary) }
    AsyncImage(
        model = modelUrl,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onError = {
            val fallback = "https://i.ytimg.com/vi/$videoId/mqdefault.jpg"
            if (modelUrl != fallback) modelUrl = fallback
        },
        modifier = modifier,
    )
}

/**
 * Full-screen curated playlist detail view embedded in Discover navigation, showing the
 * 4-thumbnail mosaic, editorial intro, Play all button, and every ordered talk + note.
 */
@Composable
fun CuratedPlaylistDetailView(
    detail: HackerTubePlaylistDetail?,
    isLoading: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onPlayAll: (List<ContentItem>) -> Unit,
    onOpenItem: (ContentItem, List<ContentItem>) -> Unit,
    preferVideoFrames: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("playlist_detail_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                    )
                }
                Text(
                    text = detail?.title ?: stringResource(R.string.discover_playlists_start),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
                !errorMessage.isNullOrBlank() && detail == null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                detail != null -> {
                    val queue = detail.videos.map { it.item }
                    val covers = detail.videos.mapNotNull { it.item.resolverKey ?: it.item.id.takeIf { id -> id.length == 11 } }.take(4)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "pl_detail_header") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (covers.isNotEmpty()) {
                                    PlaylistMosaicCover(
                                        coverVideoIds = covers,
                                        badgeText = stringResource(
                                            R.string.playlist_meta_line,
                                            detail.videos.size,
                                            formatMinutes(detail.minutes),
                                        ),
                                        preferVideoFrames = preferVideoFrames,
                                        modifier = Modifier.clip(RoundedCornerShape(12.dp)),
                                    )
                                }
                                Text(
                                    text = detail.title,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = stringResource(
                                        R.string.playlist_meta_line,
                                        detail.videos.size,
                                        formatMinutes(detail.minutes),
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (detail.intro.isNotBlank()) {
                                    Text(
                                        text = detail.intro,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (queue.isNotEmpty()) {
                                    Button(
                                        onClick = { onPlayAll(queue) },
                                        modifier = Modifier.testTag("ht_playlist_play_all_button"),
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text(stringResource(R.string.action_play_all))
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }

                        itemsIndexed(
                            items = detail.videos,
                            key = { idx, entry -> "${idx}_${entry.item.id}" },
                        ) { idx, entry ->
                            PlaylistTrackRow(
                                index = idx,
                                item = entry.item,
                                note = entry.note,
                                preferVideoFrames = preferVideoFrames,
                                onClick = { onOpenItem(entry.item, queue) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistTrackRow(
    index: Int,
    item: ContentItem,
    note: String?,
    preferVideoFrames: Boolean,
    onClick: () -> Unit,
) {
    val preferredThumb = item.effectiveThumbnailUrl(preferVideoFrames)
    var modelUrl by remember(item.id, preferredThumb, item.thumbnailUrl) {
        mutableStateOf(preferredThumb)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag("ht_playlist_track_${item.id}"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "${index + 1}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .width(24.dp)
                .padding(top = 4.dp),
        )
        AsyncImage(
            model = modelUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            onError = {
                val fallback = item.thumbnailUrl
                if (!fallback.isNullOrBlank() && modelUrl != fallback) {
                    modelUrl = fallback
                }
            },
            modifier = Modifier
                .size(width = 104.dp, height = 58.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    item.creator,
                    Formatters.formatDuration(item.durationMs),
                ).joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!note.isNullOrBlank()) {
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HackerTubePlaylistDetailSheet(
    detail: HackerTubePlaylistDetail?,
    isLoading: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onPlayAll: (List<ContentItem>) -> Unit,
    onOpenItem: (ContentItem, List<ContentItem>) -> Unit,
    preferVideoFrames: Boolean = false,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
            !errorMessage.isNullOrBlank() && detail == null -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            detail != null -> {
                val queue = detail.videos.map { it.item }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "pl_header") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = detail.title,
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(
                                    R.string.playlist_meta_line,
                                    detail.videos.size,
                                    formatMinutes(detail.minutes),
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (detail.intro.isNotBlank()) {
                                Text(
                                    text = detail.intro,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (queue.isNotEmpty()) {
                                Button(
                                    onClick = {
                                        onPlayAll(queue)
                                        onDismiss()
                                    },
                                    modifier = Modifier.testTag("ht_playlist_play_all_button"),
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(stringResource(R.string.action_play_all))
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }

                    itemsIndexed(
                        items = detail.videos,
                        key = { idx, entry -> "${idx}_${entry.item.id}" },
                    ) { idx, entry ->
                        PlaylistTrackRow(
                            index = idx,
                            item = entry.item,
                            note = entry.note,
                            preferVideoFrames = preferVideoFrames,
                            onClick = {
                                onOpenItem(entry.item, queue)
                                onDismiss()
                            },
                        )
                    }

                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }
        }
    }
}

private fun formatMinutes(minutes: Int): String {
    if (minutes <= 0) return "0 min"
    return if (minutes >= 60) {
        val h = minutes / 60
        val m = minutes % 60
        if (m == 0) "$h hr" else "$h hr $m min"
    } else {
        "$minutes min"
    }
}
