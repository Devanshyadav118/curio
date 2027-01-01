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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.devanshyadav118.curio.R
import io.github.devanshyadav118.curio.data.auth.YouTubeSessionStatus
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.CurioCategories
import io.github.devanshyadav118.curio.model.HackerTubeFilterState
import io.github.devanshyadav118.curio.ui.components.ActiveFilterChipsRow
import io.github.devanshyadav118.curio.ui.components.ActiveSessionBar
import io.github.devanshyadav118.curio.ui.components.CurioWordmark
import io.github.devanshyadav118.curio.ui.components.EmptyStateView
import io.github.devanshyadav118.curio.ui.components.ErrorBanner
import io.github.devanshyadav118.curio.ui.components.HackerTubeFilterSheet
import io.github.devanshyadav118.curio.ui.components.VideoFeedRow
import io.github.devanshyadav118.curio.ui.viewmodel.CurioMainUiState
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun HomeScreen(
    uiState: CurioMainUiState,
    onSearchChange: (String) -> Unit,
    onCategorySelected: (String) -> Unit,
    onLoadMore: () -> Unit,
    onOpenItem: (ContentItem) -> Unit,
    onOpenExternal: (ContentItem) -> Unit,
    onToggleFavorite: (ContentItem) -> Unit,
    onToggleWatchLater: (ContentItem) -> Unit,
    onToggleCompleted: (ContentItem) -> Unit,
    onDismissItem: (ContentItem) -> Unit,
    onDownload: (ContentItem) -> Unit,
    onAddToPlaylist: (String, ContentItem) -> Unit,
    onDeleteItem: (ContentItem) -> Unit,
    onOpenAddSheet: () -> Unit,
    onOpenDiscover: () -> Unit,
    onRetrySync: () -> Unit,
    onRefreshHome: () -> Unit = onRetrySync,
    onOpenInbox: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenYouTubeAccount: () -> Unit = {},
    onOpenSessionSetup: () -> Unit,
    onTogglePauseSession: () -> Unit,
    onEndSession: () -> Unit,
    onHomeFiltersChange: (HackerTubeFilterState) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    val feedItems = uiState.homeRankedItems
    val inboxCount = uiState.inboxItems.size
    val isSearchActive = uiState.homeSearchQuery.trim().length >= 2
    val preferVideoFrames = uiState.preferences.preferVideoFrames
    val listState = rememberLazyListState()

    val currentHasMore by rememberUpdatedState(uiState.homeHasMore)
    val currentIsLoadingMore by rememberUpdatedState(uiState.isLoadingHomeMore)
    val currentIsLoadingInitial by rememberUpdatedState(uiState.isLoadingHomeFilter)

    LaunchedEffect(uiState.selectedCategory, uiState.homeFilters) {
        if (listState.firstVisibleItemIndex > 0) {
            listState.scrollToItem(0)
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to layout.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { (lastVisible, total) ->
                if (total > 0 &&
                    lastVisible >= total - 6 &&
                    currentHasMore &&
                    !currentIsLoadingMore &&
                    !currentIsLoadingInitial
                ) {
                    onLoadMore()
                }
            }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
        ) {
            // Top bar: Curio logo + Refresh (new seed) + Session Timer + Add + Inbox + Settings
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CurioWordmark(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onRefreshHome,
                    enabled = !uiState.isLoadingHomeFilter,
                    modifier = Modifier.testTag("home_refresh_button"),
                ) {
                    if (uiState.isLoadingHomeFilter && feedItems.isNotEmpty()) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.action_refresh),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
                IconButton(
                    onClick = onOpenSessionSetup,
                    modifier = Modifier.testTag("home_start_session_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = stringResource(R.string.action_start_session),
                        tint = if (uiState.activeSession != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onBackground
                        },
                    )
                }
                IconButton(
                    onClick = onOpenAddSheet,
                    modifier = Modifier.testTag("home_add_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.add_sheet_title),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                IconButton(
                    onClick = onOpenInbox,
                    modifier = Modifier.testTag("home_inbox_button"),
                ) {
                    BadgedBox(
                        badge = {
                            if (inboxCount > 0) {
                                Badge { Text(inboxCount.toString()) }
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = stringResource(R.string.action_inbox),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
                IconButton(
                    onClick = onOpenYouTubeAccount,
                    modifier = Modifier.testTag("home_profile_button"),
                ) {
                    val ytStatus = uiState.youTubeAccount.status
                    BadgedBox(
                        badge = {
                            when (ytStatus) {
                                YouTubeSessionStatus.SIGNED_IN -> Badge(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                )
                                YouTubeSessionStatus.NEEDS_REAUTH,
                                YouTubeSessionStatus.INVALID_COOKIES,
                                -> Badge(
                                    containerColor = MaterialTheme.colorScheme.error,
                                )
                                YouTubeSessionStatus.SIGNED_OUT -> Unit
                            }
                        },
                    ) {
                        Icon(
                            imageVector = if (ytStatus == YouTubeSessionStatus.SIGNED_IN) {
                                Icons.Filled.AccountCircle
                            } else {
                                Icons.Outlined.AccountCircle
                            },
                            contentDescription = stringResource(R.string.action_youtube_account),
                            tint = if (ytStatus == YouTubeSessionStatus.SIGNED_IN) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onBackground
                            },
                        )
                    }
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("home_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.action_settings),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }

            // Search bar
            OutlinedTextField(
                value = uiState.homeSearchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(stringResource(R.string.home_search_hint)) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                },
                trailingIcon = {
                    if (uiState.homeSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.action_clear_search),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("home_search_input"),
            )

            // Filter pill + For You | Recent | Longs | Hidden gems | All videos | real categories
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val activeFilterCount = uiState.homeFilters.activeCount
                FilterChip(
                    selected = activeFilterCount > 0,
                    onClick = { showFilterSheet = true },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = {
                        Text(
                            if (activeFilterCount > 0) {
                                "${stringResource(R.string.filters_button)} ($activeFilterCount)"
                            } else {
                                stringResource(R.string.filters_button)
                            },
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    border = null,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("home_filters_button"),
                )
                val baseChips = uiState.availableCategories
                val chipList = if (uiState.selectedCategory != CurioCategories.FOR_YOU &&
                    baseChips.none { it.equals(uiState.selectedCategory, ignoreCase = true) }
                ) {
                    CurioCategories.COLLECTION_CHIPS + uiState.selectedCategory +
                        baseChips.filterNot { it in CurioCategories.COLLECTION_CHIPS }
                } else {
                    baseChips
                }
                chipList.forEach { topic ->
                    val selected = uiState.selectedCategory.equals(topic, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onCategorySelected(
                                if (selected && topic != CurioCategories.FOR_YOU) CurioCategories.FOR_YOU else topic,
                            )
                        },
                        label = { Text(topic) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        border = null,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("home_chip_${topic.lowercase().replace(' ', '_')}"),
                    )
                }
            }

            ActiveFilterChipsRow(
                filters = uiState.homeFilters,
                onFiltersChange = onHomeFiltersChange,
                isSearchContext = isSearchActive,
            )

            if (uiState.isLoadingHomeFilter) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            when {
                uiState.isLoading || (uiState.isLoadingHomeFilter && feedItems.isEmpty()) -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = stringResource(R.string.home_syncing_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = stringResource(R.string.home_syncing_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
                    ) {
                        val feedError = uiState.homeFeedError ?: uiState.builtInSyncError
                        if (feedItems.isNotEmpty() && !feedError.isNullOrBlank()) {
                            item(key = "home_sync_error_banner") {
                                ErrorBanner(
                                    message = feedError,
                                    onRetry = onRefreshHome,
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 12.dp),
                                )
                            }
                        }

                        val activeSession = uiState.activeSession
                        if (activeSession != null) {
                            item(key = "session_banner") {
                                ActiveSessionBar(
                                    session = activeSession,
                                    onTogglePause = onTogglePauseSession,
                                    onEndSession = onEndSession,
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 12.dp),
                                )
                            }
                        }

                        if (feedItems.isEmpty()) {
                            if (!feedError.isNullOrBlank() && uiState.selectedCategory == CurioCategories.FOR_YOU && !uiState.homeFilters.hasActiveFilters && !isSearchActive) {
                                item(key = "home_empty") {
                                    EmptyStateView(
                                        title = stringResource(R.string.home_empty_error_title),
                                        body = feedError,
                                        icon = Icons.Rounded.VideoLibrary,
                                        primaryActionLabel = stringResource(R.string.action_retry),
                                        onPrimaryAction = onRefreshHome,
                                        primaryTestTag = "home_empty_retry_button",
                                        secondaryActionLabel = stringResource(R.string.discover_manage_sources),
                                        onSecondaryAction = onOpenDiscover,
                                        secondaryTestTag = "home_empty_discover_button",
                                    )
                                }
                            } else if (uiState.selectedCategory == CurioCategories.LONGS) {
                                item(key = "home_longs_empty") {
                                    EmptyStateView(
                                        title = stringResource(R.string.home_longs_empty_title),
                                        body = stringResource(R.string.home_longs_empty_body),
                                        icon = Icons.Rounded.Schedule,
                                        primaryActionLabel = stringResource(R.string.action_refresh),
                                        onPrimaryAction = onRefreshHome,
                                        secondaryActionLabel = stringResource(R.string.action_clear_search),
                                        onSecondaryAction = { onCategorySelected(CurioCategories.FOR_YOU) },
                                    )
                                }
                            } else {
                                item(key = "home_filter_empty") {
                                    EmptyStateView(
                                        title = stringResource(R.string.home_filter_empty_title),
                                        body = stringResource(R.string.home_filter_empty_body),
                                        icon = Icons.Rounded.Search,
                                        primaryActionLabel = stringResource(R.string.action_clear_search),
                                        onPrimaryAction = {
                                            onSearchChange("")
                                            onHomeFiltersChange(HackerTubeFilterState())
                                            onCategorySelected(CurioCategories.FOR_YOU)
                                        },
                                    )
                                }
                            }
                        } else {
                            items(
                                items = feedItems,
                                key = { it.id },
                            ) { item ->
                                val isFeatured = item.id == feedItems.first().id && uiState.homeSearchQuery.isBlank()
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
                                    isFeatured = isFeatured,
                                    preferVideoFrames = preferVideoFrames,
                                )
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                            }

                            if (uiState.isLoadingHomeMore) {
                                item(key = "home_loading_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                    }
                                }
                            } else if (uiState.homeHasMore) {
                                item(key = "load_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        OutlinedButton(
                                            onClick = onLoadMore,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("home_load_more_button"),
                                        ) {
                                            Text(stringResource(R.string.action_load_more))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        HackerTubeFilterSheet(
            filters = uiState.homeFilters,
            onFiltersChange = onHomeFiltersChange,
            onDismiss = { showFilterSheet = false },
            showSort = true,
            isSearchContext = isSearchActive,
        )
    }
}
