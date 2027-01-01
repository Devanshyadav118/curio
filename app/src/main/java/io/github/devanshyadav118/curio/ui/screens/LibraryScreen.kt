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

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.devanshyadav118.curio.R
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.ui.components.EmptyStateView
import io.github.devanshyadav118.curio.ui.components.VideoFeedRow
import io.github.devanshyadav118.curio.ui.viewmodel.CurioMainUiState

enum class LibrarySection(val labelRes: Int) {
    LIKED(R.string.library_tab_liked),
    WATCH_LATER(R.string.library_tab_watch_later),
    CONTINUE(R.string.library_tab_continue),
    HISTORY(R.string.library_tab_history),
    PLAYLISTS(R.string.library_tab_playlists),
    INBOX(R.string.library_tab_inbox),
    ALL_SAVED(R.string.library_tab_saved),
}

@Composable
fun LibraryScreen(
    uiState: CurioMainUiState,
    initialSection: LibrarySection,
    onOpenItem: (ContentItem) -> Unit,
    onOpenExternal: (ContentItem) -> Unit,
    onToggleFavorite: (ContentItem) -> Unit,
    onToggleWatchLater: (ContentItem) -> Unit,
    onToggleCompleted: (ContentItem) -> Unit,
    onDismissItem: (ContentItem) -> Unit,
    onDownload: (ContentItem) -> Unit,
    onAddToPlaylist: (String, ContentItem) -> Unit,
    onDeleteItem: (ContentItem) -> Unit,
    onDismissInbox: (ContentItem) -> Unit,
    onUpdateNote: (ContentItem, String) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onClearHistory: () -> Unit,
    onPlayAll: (List<ContentItem>) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedSection by rememberSaveable(initialSection) { mutableStateOf(initialSection) }
    var showCreatePlaylist by rememberSaveable { mutableStateOf(false) }
    var playlistNameInput by rememberSaveable { mutableStateOf("") }
    var noteEditingItem by remember { mutableStateOf<ContentItem?>(null) }
    var noteDraft by rememberSaveable { mutableStateOf("") }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp, bottom = 6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.library_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.library_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val activeList = when (selectedSection) {
                        LibrarySection.LIKED -> uiState.likedItems
                        LibrarySection.WATCH_LATER -> uiState.watchLaterItems
                        LibrarySection.CONTINUE -> uiState.continueWatchingItems
                        LibrarySection.HISTORY -> uiState.historyItems
                        else -> emptyList()
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (activeList.isNotEmpty()) {
                            TextButton(
                                onClick = { onPlayAll(activeList) },
                                modifier = Modifier.testTag("library_play_all_button"),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text(stringResource(R.string.action_play_all))
                            }
                        }
                        if (selectedSection == LibrarySection.HISTORY && uiState.historyItems.isNotEmpty()) {
                            TextButton(onClick = onClearHistory) {
                                Text(stringResource(R.string.library_clear_history))
                            }
                        } else if (selectedSection == LibrarySection.PLAYLISTS) {
                            OutlinedButton(onClick = { showCreatePlaylist = true }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(4.dp))
                                Text(stringResource(R.string.library_create_playlist))
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LibrarySection.entries.forEach { section ->
                    val countSuffix = when (section) {
                        LibrarySection.LIKED -> uiState.likedItems.size.takeIf { it > 0 }?.let { " ($it)" }.orEmpty()
                        LibrarySection.INBOX -> uiState.inboxItems.size.takeIf { it > 0 }?.let { " ($it)" }.orEmpty()
                        LibrarySection.WATCH_LATER -> uiState.watchLaterItems.size.takeIf { it > 0 }?.let { " ($it)" }.orEmpty()
                        else -> ""
                    }
                    FilterChip(
                        selected = selectedSection == section,
                        onClick = { selectedSection = section },
                        label = { Text(stringResource(section.labelRes) + countSuffix) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        border = null,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("library_tab_${section.name.lowercase()}"),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            when (selectedSection) {
                LibrarySection.LIKED -> ContentListSection(
                    items = uiState.likedItems,
                    emptyTitle = stringResource(R.string.library_tab_liked),
                    emptyBody = stringResource(R.string.library_empty_liked),
                    emptyIcon = Icons.Rounded.ThumbUp,
                    uiState = uiState,
                    onOpenItem = onOpenItem,
                    onOpenExternal = onOpenExternal,
                    onToggleFavorite = onToggleFavorite,
                    onToggleWatchLater = onToggleWatchLater,
                    onToggleCompleted = onToggleCompleted,
                    onDismissItem = onDismissItem,
                    onDownload = onDownload,
                    onAddToPlaylist = onAddToPlaylist,
                    onDeleteItem = onDeleteItem,
                )

                LibrarySection.WATCH_LATER -> ContentListSection(
                    items = uiState.watchLaterItems,
                    emptyTitle = stringResource(R.string.library_tab_watch_later),
                    emptyBody = stringResource(R.string.library_empty_watch_later),
                    emptyIcon = Icons.Rounded.Bookmark,
                    uiState = uiState,
                    onOpenItem = onOpenItem,
                    onOpenExternal = onOpenExternal,
                    onToggleFavorite = onToggleFavorite,
                    onToggleWatchLater = onToggleWatchLater,
                    onToggleCompleted = onToggleCompleted,
                    onDismissItem = onDismissItem,
                    onDownload = onDownload,
                    onAddToPlaylist = onAddToPlaylist,
                    onDeleteItem = onDeleteItem,
                )

                LibrarySection.INBOX -> {
                    val inbox = uiState.inboxItems
                    if (inbox.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            EmptyStateView(
                                title = stringResource(R.string.library_tab_inbox),
                                body = stringResource(R.string.library_empty_inbox),
                                icon = Icons.Rounded.Inbox,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(items = inbox, key = { it.id }) { item ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${item.sourceName} • ${item.canonicalUrl}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (!item.userNote.isNullOrBlank()) {
                                            Text(
                                                text = "Note: ${item.userNote}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.secondary,
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                        ) {
                                            IconButton(onClick = {
                                                noteEditingItem = item
                                                noteDraft = item.userNote.orEmpty()
                                            }) {
                                                Icon(Icons.Outlined.EditNote, contentDescription = stringResource(R.string.library_add_note))
                                            }
                                            IconButton(onClick = { onToggleWatchLater(item) }) {
                                                Icon(Icons.Rounded.Bookmark, contentDescription = stringResource(R.string.action_watch_later))
                                            }
                                            IconButton(onClick = { onOpenExternal(item) }) {
                                                Icon(Icons.Outlined.OpenInNew, contentDescription = stringResource(R.string.action_open_external))
                                            }
                                            TextButton(onClick = { onDismissInbox(item) }) {
                                                Text(stringResource(R.string.action_done))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                LibrarySection.PLAYLISTS -> {
                    if (uiState.playlists.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            EmptyStateView(
                                title = stringResource(R.string.library_tab_playlists),
                                body = stringResource(R.string.library_empty_playlists),
                                icon = Icons.Rounded.PlaylistPlay,
                                primaryActionLabel = stringResource(R.string.library_create_playlist),
                                onPrimaryAction = { showCreatePlaylist = true },
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(items = uiState.playlists, key = { it.id }) { playlist ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            Icons.Rounded.PlaylistPlay,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 12.dp),
                                        ) {
                                            Text(playlist.name, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                text = if (playlist.itemCount == 1) {
                                                    stringResource(R.string.library_playlist_count_single, playlist.itemCount)
                                                } else {
                                                    stringResource(R.string.library_playlist_count_plural, playlist.itemCount)
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        IconButton(onClick = { onDeletePlaylist(playlist.id) }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.action_delete))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                LibrarySection.CONTINUE -> ContentListSection(
                    items = uiState.continueWatchingItems,
                    emptyTitle = stringResource(R.string.library_tab_continue),
                    emptyBody = stringResource(R.string.library_empty_continue),
                    emptyIcon = Icons.Rounded.VideoLibrary,
                    uiState = uiState,
                    onOpenItem = onOpenItem,
                    onOpenExternal = onOpenExternal,
                    onToggleFavorite = onToggleFavorite,
                    onToggleWatchLater = onToggleWatchLater,
                    onToggleCompleted = onToggleCompleted,
                    onDismissItem = onDismissItem,
                    onDownload = onDownload,
                    onAddToPlaylist = onAddToPlaylist,
                    onDeleteItem = onDeleteItem,
                )

                LibrarySection.HISTORY -> ContentListSection(
                    items = uiState.historyItems,
                    emptyTitle = stringResource(R.string.library_tab_history),
                    emptyBody = stringResource(R.string.library_empty_history),
                    emptyIcon = Icons.Rounded.History,
                    uiState = uiState,
                    onOpenItem = onOpenItem,
                    onOpenExternal = onOpenExternal,
                    onToggleFavorite = onToggleFavorite,
                    onToggleWatchLater = onToggleWatchLater,
                    onToggleCompleted = onToggleCompleted,
                    onDismissItem = onDismissItem,
                    onDownload = onDownload,
                    onAddToPlaylist = onAddToPlaylist,
                    onDeleteItem = onDeleteItem,
                )

                LibrarySection.ALL_SAVED -> ContentListSection(
                    items = uiState.allItems,
                    emptyTitle = stringResource(R.string.library_tab_saved),
                    emptyBody = stringResource(R.string.library_empty_saved),
                    emptyIcon = Icons.Rounded.VideoLibrary,
                    uiState = uiState,
                    onOpenItem = onOpenItem,
                    onOpenExternal = onOpenExternal,
                    onToggleFavorite = onToggleFavorite,
                    onToggleWatchLater = onToggleWatchLater,
                    onToggleCompleted = onToggleCompleted,
                    onDismissItem = onDismissItem,
                    onDownload = onDownload,
                    onAddToPlaylist = onAddToPlaylist,
                    onDeleteItem = onDeleteItem,
                )
            }
        }
    }

    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text(stringResource(R.string.library_create_playlist)) },
            text = {
                OutlinedTextField(
                    value = playlistNameInput,
                    onValueChange = { playlistNameInput = it },
                    label = { Text(stringResource(R.string.library_playlist_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylist = false }) { Text(stringResource(R.string.action_cancel)) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreatePlaylist(playlistNameInput)
                        playlistNameInput = ""
                        showCreatePlaylist = false
                    },
                    enabled = playlistNameInput.isNotBlank(),
                ) { Text(stringResource(R.string.action_save)) }
            },
        )
    }

    if (noteEditingItem != null) {
        AlertDialog(
            onDismissRequest = { noteEditingItem = null },
            title = { Text(stringResource(R.string.library_add_note)) },
            text = {
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    placeholder = { Text(stringResource(R.string.library_note_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            dismissButton = {
                TextButton(onClick = { noteEditingItem = null }) { Text(stringResource(R.string.action_cancel)) }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateNote(noteEditingItem!!, noteDraft)
                    noteEditingItem = null
                }) { Text(stringResource(R.string.action_save)) }
            },
        )
    }
}

@Composable
private fun ContentListSection(
    items: List<ContentItem>,
    emptyTitle: String,
    emptyBody: String,
    emptyIcon: androidx.compose.ui.graphics.vector.ImageVector,
    uiState: CurioMainUiState,
    onOpenItem: (ContentItem) -> Unit,
    onOpenExternal: (ContentItem) -> Unit,
    onToggleFavorite: (ContentItem) -> Unit,
    onToggleWatchLater: (ContentItem) -> Unit,
    onToggleCompleted: (ContentItem) -> Unit,
    onDismissItem: (ContentItem) -> Unit,
    onDownload: (ContentItem) -> Unit,
    onAddToPlaylist: (String, ContentItem) -> Unit,
    onDeleteItem: (ContentItem) -> Unit,
) {
    if (items.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyStateView(title = emptyTitle, body = emptyBody, icon = emptyIcon)
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        ) {
            items(items = items, key = { it.id }) { item ->
                VideoFeedRow(
                    item = item,
                    playlists = uiState.playlists,
                    onOpen = onOpenItem,
                    onOpenExternal = onOpenExternal,
                    onToggleFavorite = onToggleFavorite,
                    onToggleWatchLater = onToggleWatchLater,
                    onToggleCompleted = onToggleCompleted,
                    onDismiss = onDismissItem,
                    onDownload = onDownload,
                    onAddToPlaylist = onAddToPlaylist,
                    onDelete = onDeleteItem,
                    preferVideoFrames = uiState.preferences.preferVideoFrames,
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}
