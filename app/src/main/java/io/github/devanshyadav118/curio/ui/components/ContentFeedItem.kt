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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.ThumbDownOffAlt
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.devanshyadav118.curio.R
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.Playlist

/**
 * Familiar video-app layout (YouTube/PipePipe-inspired): large crisp 16:9 thumbnail,
 * duration badge, creator circle, title, real metadata line, and 3-dot overflow menu.
 * No dashboard cards or fabricated stats.
 */
@Composable
fun VideoFeedRow(
    item: ContentItem,
    playlists: List<Playlist>,
    onOpen: (ContentItem) -> Unit,
    onOpenExternal: (ContentItem) -> Unit,
    onToggleWatchLater: (ContentItem) -> Unit,
    onToggleCompleted: (ContentItem) -> Unit,
    onDownload: (ContentItem) -> Unit,
    onAddToPlaylist: (String, ContentItem) -> Unit,
    onDelete: ((ContentItem) -> Unit)? = null,
    onToggleFavorite: ((ContentItem) -> Unit)? = null,
    onDismiss: ((ContentItem) -> Unit)? = null,
    isFeatured: Boolean = false,
    preferVideoFrames: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var playlistMenuExpanded by remember { mutableStateOf(false) }
    val preferredThumb = item.effectiveThumbnailUrl(preferVideoFrames)
    var activeThumbUrl by remember(item.id, preferredThumb, item.thumbnailUrl) {
        mutableStateOf(preferredThumb)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onOpen(item) }
            .testTag("content_row_${item.id}"),
    ) {
        // 16:9 Thumbnail
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isFeatured) 16.dp else 16.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (!activeThumbUrl.isNullOrBlank()) {
                AsyncImage(
                    model = activeThumbUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    onError = {
                        val fallback = item.thumbnailUrl
                        if (!fallback.isNullOrBlank() && activeThumbUrl != fallback) {
                            activeThumbUrl = fallback
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = if (item.canPlayDirectly) Icons.Rounded.PlayArrow else Icons.Rounded.RssFeed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(36.dp),
                )
            }

            // Duration badge bottom-right ONLY when real duration exists
            val duration = Formatters.formatDuration(item.durationMs)
            if (duration != null) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color.Black.copy(alpha = 0.84f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp),
                ) {
                    Text(
                        text = duration,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }

            // Real watch progress ONLY when both duration and position are recorded
            val progress = item.progressFraction
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.Black.copy(alpha = 0.35f),
                )
            }
        }

        // Metadata row below thumbnail
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // Creator initial avatar
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = item.creator.take(1).uppercase().ifBlank { "C" },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = if (isFeatured) {
                        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    } else {
                        MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    },
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                val metaParts = buildList {
                    add(item.creator)
                    item.mentionCount?.takeIf { it > 0 }?.let { count ->
                        add(
                            if (count == 1) {
                                stringResource(R.string.label_hn_mentions_single, count)
                            } else {
                                stringResource(R.string.label_hn_mentions_plural, count)
                            },
                        )
                    }
                    Formatters.formatViews(item.viewCount)?.let(this::add)
                    Formatters.formatTimestamp(item.lastMentionedAtEpochMs ?: item.publishedAtEpochMs)?.let(this::add)
                    if (item.isFavorite) add(stringResource(R.string.action_liked))
                    if (item.isCompleted) add(stringResource(R.string.label_completed))
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                item.reason?.takeIf { it.isNotBlank() }?.let { reason ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    ) {
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            IconButton(
                onClick = { onToggleWatchLater(item) },
                modifier = Modifier.testTag("watch_later_${item.id}"),
            ) {
                Icon(
                    imageVector = if (item.inWatchLater) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = stringResource(R.string.action_watch_later),
                    tint = if (item.inWatchLater) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("more_menu_${item.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.action_more),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    if (onToggleFavorite != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (item.isFavorite) stringResource(R.string.action_liked)
                                    else stringResource(R.string.action_like),
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (item.isFavorite) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                                    contentDescription = null,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleFavorite(item)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_watch_later)) },
                        leadingIcon = {
                            Icon(
                                if (item.inWatchLater) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleWatchLater(item)
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (item.isCompleted) {
                                    stringResource(R.string.action_mark_unwatched)
                                } else {
                                    stringResource(R.string.action_mark_completed)
                                },
                            )
                        },
                        leadingIcon = {
                            Icon(
                                if (item.isCompleted) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onToggleCompleted(item)
                        },
                    )
                    if (playlists.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_add_playlist)) },
                            leadingIcon = { Icon(Icons.Outlined.PlaylistAdd, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                playlistMenuExpanded = true
                            },
                        )
                    }
                    if (item.capabilities.supportsDownload) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_download)) },
                            leadingIcon = { Icon(Icons.Outlined.Download, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDownload(item)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_open_external)) },
                        leadingIcon = { Icon(Icons.Outlined.OpenInNew, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onOpenExternal(item)
                        },
                    )
                    if (onDismiss != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_not_interested)) },
                            leadingIcon = { Icon(Icons.Outlined.ThumbDownOffAlt, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDismiss(item)
                            },
                        )
                    }
                    if (onDelete != null) {
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_remove)) },
                            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDelete(item)
                            },
                        )
                    }
                }
                DropdownMenu(
                    expanded = playlistMenuExpanded,
                    onDismissRequest = { playlistMenuExpanded = false },
                ) {
                    playlists.forEach { playlist ->
                        DropdownMenuItem(
                            text = { Text(playlist.name) },
                            onClick = {
                                playlistMenuExpanded = false
                                onAddToPlaylist(playlist.id, item)
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact horizontal carousel video card for Discover sections.
 */
@Composable
fun CarouselVideoCard(
    item: ContentItem,
    onOpen: (ContentItem) -> Unit,
    preferVideoFrames: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val preferredThumb = item.effectiveThumbnailUrl(preferVideoFrames)
    var activeThumbUrl by remember(item.id, preferredThumb, item.thumbnailUrl) {
        mutableStateOf(preferredThumb)
    }

    Column(
        modifier = modifier
            .width(210.dp)
            .clickable { onOpen(item) }
            .testTag("carousel_card_${item.id}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (!activeThumbUrl.isNullOrBlank()) {
                AsyncImage(
                    model = activeThumbUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    onError = {
                        val fallback = item.thumbnailUrl
                        if (!fallback.isNullOrBlank() && activeThumbUrl != fallback) {
                            activeThumbUrl = fallback
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(28.dp),
                )
            }
            val duration = Formatters.formatDuration(item.durationMs)
            if (duration != null) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color.Black.copy(alpha = 0.82f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                ) {
                    Text(
                        text = duration,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${item.creator} • ${item.sourceType.displayLabel}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
