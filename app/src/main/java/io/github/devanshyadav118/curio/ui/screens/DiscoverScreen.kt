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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.devanshyadav118.curio.R
import io.github.devanshyadav118.curio.data.remote.MediaProbeResult
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.ContentSourceType
import io.github.devanshyadav118.curio.model.CurioCategories
import io.github.devanshyadav118.curio.model.DatasetImportState
import io.github.devanshyadav118.curio.model.FeedSource
import io.github.devanshyadav118.curio.model.HackerTubeFilterState
import io.github.devanshyadav118.curio.model.HackerTubeTopic
import io.github.devanshyadav118.curio.model.ResourceState
import io.github.devanshyadav118.curio.ui.components.ActiveFilterChipsRow
import io.github.devanshyadav118.curio.ui.components.AddSourceFeedDialog
import io.github.devanshyadav118.curio.ui.components.CarouselVideoCard
import io.github.devanshyadav118.curio.ui.components.CuratedPlaylistDetailView
import io.github.devanshyadav118.curio.ui.components.CuratedPlaylistGridCard
import io.github.devanshyadav118.curio.ui.components.CurioWordmark
import io.github.devanshyadav118.curio.ui.components.ErrorBanner
import io.github.devanshyadav118.curio.ui.components.Formatters
import io.github.devanshyadav118.curio.ui.components.HackerTubeFilterSheet
import io.github.devanshyadav118.curio.ui.components.HackerTubePlaylistCard
import io.github.devanshyadav118.curio.ui.components.VideoFeedRow
import io.github.devanshyadav118.curio.ui.viewmodel.CurioMainUiState
import io.github.devanshyadav118.curio.ui.viewmodel.DiscoverRoute
import kotlinx.coroutines.flow.distinctUntilChanged
import java.text.NumberFormat
import java.util.Locale

@Composable
fun DiscoverScreen(
    uiState: CurioMainUiState,
    onSourceFilterSelected: (ContentSourceType?) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectArea: (String?) -> Unit,
    onSelectTopic: (HackerTubeTopic?) -> Unit,
    onOpenCategories: () -> Unit = {},
    onOpenPlaylists: () -> Unit = {},
    onOpenAreaDetail: (String, String) -> Unit = { _, name -> onSelectArea(name) },
    onLoadMoreDiscover: () -> Unit = {},
    onNavigateBack: () -> Unit = {},
    onOpenHomeCollection: (String) -> Unit = {},
    onProbeUrlChange: (String) -> Unit,
    onInspectUrl: () -> Unit,
    onSaveProbedStream: (MediaProbeResult) -> Unit,
    onOpenItem: (ContentItem) -> Unit,
    onPlayAll: (List<ContentItem>) -> Unit,
    onAddFeedSource: (name: String, url: String, type: ContentSourceType, category: String) -> Unit,
    onSyncFeed: (FeedSource) -> Unit,
    onDeleteFeed: (String) -> Unit,
    onToggleFeedEnabled: (String, Boolean) -> Unit,
    onConfigureHackerTubeUrl: (String) -> Unit,
    onRefreshBuiltIn: () -> Unit,
    onCheckCatalogUpdates: () -> Unit = onRefreshBuiltIn,
    onToggleFavorite: (ContentItem) -> Unit = {},
    onToggleWatchLater: (ContentItem) -> Unit = {},
    onToggleCompleted: (ContentItem) -> Unit = {},
    onDismissItem: (ContentItem) -> Unit = {},
    onDownload: (ContentItem) -> Unit = {},
    onAddToPlaylist: (String, ContentItem) -> Unit = { _, _ -> },
    onDeleteItem: (ContentItem) -> Unit = {},
    onOpenExternal: (ContentItem) -> Unit = {},
    onDiscoverFiltersChange: (HackerTubeFilterState) -> Unit = {},
    onOpenCuratedPlaylist: (String) -> Unit = {},
    onOpenQueue: (ContentItem, List<ContentItem>) -> Unit = { item, _ -> onOpenItem(item) },
    modifier: Modifier = Modifier,
) {
    var showAddFeedDialog by rememberSaveable { mutableStateOf(false) }
    var showConfigureHackerTubeDialog by rememberSaveable { mutableStateOf(false) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }

    val route = uiState.discoverRoute
    val preferVideoFrames = uiState.preferences.preferVideoFrames

    BackHandler(enabled = route != DiscoverRoute.Overview) {
        onNavigateBack()
    }

    when (route) {
        is DiscoverRoute.Categories -> {
            DiscoverCategoriesView(
                topics = uiState.topics,
                onBack = onNavigateBack,
                onOpenArea = onOpenAreaDetail,
                onOpenCategory = { topic -> onSelectTopic(topic) },
                modifier = modifier,
            )
        }

        is DiscoverRoute.AreaDetail -> {
            DiscoverPagedCollectionView(
                title = route.areaName,
                subtitle = null,
                breadcrumbArea = null,
                siblingTopics = uiState.topics.filter { it.areaName == route.areaName },
                selectedTopic = null,
                items = uiState.selectedTopicItems,
                hasMore = uiState.discoverHasMore,
                isLoadingInitial = uiState.isLoadingTopicItems,
                isLoadingMore = uiState.isLoadingDiscoverMore,
                filters = uiState.discoverFilters,
                uiState = uiState,
                onBack = onNavigateBack,
                onBreadcrumbAreaClick = {},
                onSelectTopic = { topic -> onSelectTopic(topic) },
                onOpenFilters = { showFilterSheet = true },
                onFiltersChange = onDiscoverFiltersChange,
                onLoadMore = onLoadMoreDiscover,
                onPlayAll = { list -> list.firstOrNull()?.let { onOpenQueue(it, list) } },
                onOpenItem = { item -> onOpenQueue(item, uiState.selectedTopicItems) },
                onOpenExternal = onOpenExternal,
                onToggleFavorite = onToggleFavorite,
                onToggleWatchLater = onToggleWatchLater,
                onToggleCompleted = onToggleCompleted,
                onDismissItem = onDismissItem,
                onDownload = onDownload,
                onAddToPlaylist = onAddToPlaylist,
                onDeleteItem = onDeleteItem,
                modifier = modifier,
            )
        }

        is DiscoverRoute.CategoryDetail -> {
            val siblings = uiState.topics.filter { it.areaName == route.topic.areaName }
            DiscoverPagedCollectionView(
                title = route.topic.name,
                subtitle = route.topic.description,
                breadcrumbArea = route.topic.areaName,
                siblingTopics = siblings,
                selectedTopic = route.topic,
                items = uiState.selectedTopicItems,
                hasMore = uiState.discoverHasMore,
                isLoadingInitial = uiState.isLoadingTopicItems,
                isLoadingMore = uiState.isLoadingDiscoverMore,
                filters = uiState.discoverFilters,
                uiState = uiState,
                onBack = onNavigateBack,
                onBreadcrumbAreaClick = {
                    onOpenAreaDetail(route.topic.areaId, route.topic.areaName)
                },
                onSelectTopic = { topic -> onSelectTopic(topic) },
                onOpenFilters = { showFilterSheet = true },
                onFiltersChange = onDiscoverFiltersChange,
                onLoadMore = onLoadMoreDiscover,
                onPlayAll = { list -> list.firstOrNull()?.let { onOpenQueue(it, list) } },
                onOpenItem = { item -> onOpenQueue(item, uiState.selectedTopicItems) },
                onOpenExternal = onOpenExternal,
                onToggleFavorite = onToggleFavorite,
                onToggleWatchLater = onToggleWatchLater,
                onToggleCompleted = onToggleCompleted,
                onDismissItem = onDismissItem,
                onDownload = onDownload,
                onAddToPlaylist = onAddToPlaylist,
                onDeleteItem = onDeleteItem,
                modifier = modifier,
            )
        }

        is DiscoverRoute.Playlists -> {
            DiscoverPlaylistsView(
                playlists = uiState.curatedPlaylists,
                preferVideoFrames = preferVideoFrames,
                onBack = onNavigateBack,
                onOpenPlaylist = onOpenCuratedPlaylist,
                modifier = modifier,
            )
        }

        is DiscoverRoute.PlaylistDetail -> {
            CuratedPlaylistDetailView(
                detail = uiState.selectedPlaylistDetail,
                isLoading = uiState.isLoadingPlaylistDetail,
                errorMessage = uiState.playlistDetailError,
                onBack = onNavigateBack,
                onPlayAll = onPlayAll,
                onOpenItem = onOpenQueue,
                preferVideoFrames = preferVideoFrames,
                modifier = modifier,
            )
        }

        is DiscoverRoute.Overview -> {
            DiscoverOverviewContent(
                uiState = uiState,
                preferVideoFrames = preferVideoFrames,
                onSourceFilterSelected = onSourceFilterSelected,
                onSearchChange = onSearchChange,
                onOpenFilters = { showFilterSheet = true },
                onFiltersChange = onDiscoverFiltersChange,
                onOpenCategories = onOpenCategories,
                onOpenPlaylists = onOpenPlaylists,
                onOpenAreaDetail = onOpenAreaDetail,
                onSelectTopic = { topic -> onSelectTopic(topic) },
                onOpenHomeCollection = onOpenHomeCollection,
                onOpenCuratedPlaylist = onOpenCuratedPlaylist,
                onOpenItem = onOpenItem,
                onProbeUrlChange = onProbeUrlChange,
                onInspectUrl = onInspectUrl,
                onSaveProbedStream = onSaveProbedStream,
                onAddFeedSource = { showAddFeedDialog = true },
                onSyncFeed = onSyncFeed,
                onDeleteFeed = onDeleteFeed,
                onToggleFeedEnabled = onToggleFeedEnabled,
                onConfigureHackerTube = { showConfigureHackerTubeDialog = true },
                onRefreshBuiltIn = onRefreshBuiltIn,
                onCheckCatalogUpdates = onCheckCatalogUpdates,
                modifier = modifier,
            )
        }
    }

    if (showAddFeedDialog) {
        AddSourceFeedDialog(
            onDismiss = { showAddFeedDialog = false },
            onAddFeed = { name, url, type, category ->
                showAddFeedDialog = false
                onAddFeedSource(name, url, type, category)
            },
        )
    }

    if (showConfigureHackerTubeDialog) {
        var datasetUrl by rememberSaveable {
            mutableStateOf(uiState.builtInHackerTubeSource?.feedUrl.orEmpty())
        }
        AlertDialog(
            onDismissRequest = { showConfigureHackerTubeDialog = false },
            title = { Text(stringResource(R.string.discover_builtin_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.discover_hackertube_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = datasetUrl,
                        onValueChange = { datasetUrl = it },
                        label = { Text(stringResource(R.string.discover_builtin_dialog_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hackertube_dataset_url_input"),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfigureHackerTubeDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfigureHackerTubeDialog = false
                        onConfigureHackerTubeUrl(datasetUrl.trim())
                    },
                    enabled = datasetUrl.isNotBlank(),
                    modifier = Modifier.testTag("hackertube_dataset_url_confirm"),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
        )
    }

    if (showFilterSheet) {
        HackerTubeFilterSheet(
            filters = uiState.discoverFilters,
            onFiltersChange = onDiscoverFiltersChange,
            onDismiss = { showFilterSheet = false },
            showSort = true,
            isSearchContext = uiState.discoverRoute == DiscoverRoute.Overview && uiState.discoverSearchQuery.trim().length >= 2,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoverOverviewContent(
    uiState: CurioMainUiState,
    preferVideoFrames: Boolean,
    onSourceFilterSelected: (ContentSourceType?) -> Unit,
    onSearchChange: (String) -> Unit,
    onOpenFilters: () -> Unit,
    onFiltersChange: (HackerTubeFilterState) -> Unit,
    onOpenCategories: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onOpenAreaDetail: (String, String) -> Unit,
    onSelectTopic: (HackerTubeTopic) -> Unit,
    onOpenHomeCollection: (String) -> Unit,
    onOpenCuratedPlaylist: (String) -> Unit,
    onOpenItem: (ContentItem) -> Unit,
    onProbeUrlChange: (String) -> Unit,
    onInspectUrl: () -> Unit,
    onSaveProbedStream: (MediaProbeResult) -> Unit,
    onAddFeedSource: () -> Unit,
    onSyncFeed: (FeedSource) -> Unit,
    onDeleteFeed: (String) -> Unit,
    onToggleFeedEnabled: (String, Boolean) -> Unit,
    onConfigureHackerTube: () -> Unit,
    onRefreshBuiltIn: () -> Unit,
    onCheckCatalogUpdates: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val trimmedQuery = uiState.discoverSearchQuery.trim()
    val hasActiveCatalogSearch = trimmedQuery.length >= 2
    val filteredCatalogResults = uiState.discoverSearchResults.filter { item ->
        uiState.discoverSourceFilter == null || item.sourceType == uiState.discoverSourceFilter
    }

    val areasSummary = uiState.topics
        .groupBy { it.areaId to it.areaName }
        .map { (key, list) ->
            val count = list.maxOfOrNull { it.areaCount }?.takeIf { it > 0 }
                ?: list.sumOf { it.videoCount }
            Triple(key.first, key.second, count)
        }
        .sortedByDescending { it.third }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        CurioWordmark()
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.discover_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = uiState.discoverSearchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text(stringResource(R.string.discover_search_hint)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                        trailingIcon = {
                            if (uiState.discoverSearchQuery.isNotEmpty()) {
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
                            unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("discover_search_input"),
                    )
                }
            }

            // Quick HackerTube navigation pills + Filters
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val activeFilterCount = uiState.discoverFilters.activeCount
                        FilterChip(
                            selected = activeFilterCount > 0,
                            onClick = onOpenFilters,
                            leadingIcon = {
                                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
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
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            border = null,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("discover_filters_button"),
                        )
                        FilterChip(
                            selected = false,
                            onClick = onOpenCategories,
                            leadingIcon = {
                                Icon(Icons.Outlined.Category, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(stringResource(R.string.discover_topics_title, uiState.topics.size)) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                            border = null,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("discover_open_categories_chip"),
                        )
                        FilterChip(
                            selected = false,
                            onClick = onOpenPlaylists,
                            leadingIcon = {
                                Icon(Icons.Outlined.PlaylistPlay, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(stringResource(R.string.discover_playlists_title, uiState.curatedPlaylists.size)) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                            border = null,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.testTag("discover_open_playlists_chip"),
                        )
                        listOf(
                            CurioCategories.RECENT to "Recently recommended",
                            CurioCategories.LONGS to "Longs (1h+)",
                            CurioCategories.HIDDEN_GEMS to "Hidden gems",
                            CurioCategories.ALL_VIDEOS to "All videos",
                        ).forEach { (cat, label) ->
                            FilterChip(
                                selected = false,
                                onClick = { onOpenHomeCollection(cat) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                ),
                                border = null,
                                shape = RoundedCornerShape(8.dp),
                            )
                        }
                    }

                    ActiveFilterChipsRow(
                        filters = uiState.discoverFilters,
                        onFiltersChange = onFiltersChange,
                        isSearchContext = hasActiveCatalogSearch,
                    )

                    if (hasActiveCatalogSearch) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(
                                null to "All",
                                ContentSourceType.HACKERTUBE to "HackerTube",
                                ContentSourceType.RSS to "RSS",
                                ContentSourceType.DIRECT_URL to "Direct",
                                ContentSourceType.LOCAL to "Local",
                                ContentSourceType.YOUTUBE_LINK to "YouTube",
                                ContentSourceType.SHARED_LINK to "Web",
                            ).forEach { (type, label) ->
                                FilterChip(
                                    selected = uiState.discoverSourceFilter == type,
                                    onClick = { onSourceFilterSelected(type) },
                                    label = { Text(label) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                    border = null,
                                    shape = RoundedCornerShape(8.dp),
                                )
                            }
                        }
                    }
                }
            }

            // /api/search results (max 30 results, no fake offset pagination)
            if (hasActiveCatalogSearch) {
                item(key = "discover_catalog_search_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.discover_search_results, filteredCatalogResults.size),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        if (uiState.isSearchingCatalog) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        }
                    }
                }
                if (uiState.discoverSearchWeak && filteredCatalogResults.isNotEmpty()) {
                    item(key = "discover_catalog_search_weak") {
                        Text(
                            text = stringResource(R.string.discover_weak_search_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                if (!uiState.isSearchingCatalog && filteredCatalogResults.isEmpty()) {
                    item(key = "discover_catalog_search_empty") {
                        Text(
                            text = stringResource(R.string.home_filter_empty_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                } else {
                    items(
                        items = filteredCatalogResults,
                        key = { "ds_${it.id}" },
                    ) { result ->
                        CompactCatalogRow(
                            item = result,
                            preferVideoFrames = preferVideoFrames,
                            onClick = { onOpenItem(result) },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            }

            // Official HackerTube Curated Playlists ("Start here" & "Deep dives")
            if (uiState.curatedPlaylists.isNotEmpty()) {
                val startHere = uiState.curatedPlaylists.filter { it.tier == "start" }
                val deepDives = uiState.curatedPlaylists.filter { it.tier != "start" }
                if (startHere.isNotEmpty()) {
                    item(key = "discover_playlists_start") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.discover_playlists_start),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    Text(
                                        text = stringResource(R.string.discover_playlists_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(onClick = onOpenPlaylists) {
                                    Text(stringResource(R.string.action_see_all))
                                }
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(items = startHere, key = { "pls_${it.slug}" }) { pl ->
                                    HackerTubePlaylistCard(
                                        playlist = pl,
                                        preferVideoFrames = preferVideoFrames,
                                        onClick = { onOpenCuratedPlaylist(pl.slug) },
                                    )
                                }
                            }
                        }
                    }
                }
                if (deepDives.isNotEmpty()) {
                    item(key = "discover_playlists_deep") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.discover_playlists_deep),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                TextButton(onClick = onOpenPlaylists) {
                                    Text(stringResource(R.string.action_see_all))
                                }
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(items = deepDives, key = { "pld_${it.slug}" }) { pl ->
                                    HackerTubePlaylistCard(
                                        playlist = pl,
                                        preferVideoFrames = preferVideoFrames,
                                        onClick = { onOpenCuratedPlaylist(pl.slug) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Areas & Top Categories (16 Areas & 150 Categories bundled instantaneously)
            if (uiState.topics.isNotEmpty()) {
                item(key = "discover_areas_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.discover_topics_title, uiState.topics.size),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        TextButton(
                            onClick = onOpenCategories,
                            modifier = Modifier.testTag("discover_see_all_categories_button"),
                        ) {
                            Text(stringResource(R.string.action_see_all))
                        }
                    }
                }
                item(key = "discover_areas_row") {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        areasSummary.forEach { (areaId, areaName, count) ->
                            val label = if (count > 0) "$areaName ($count)" else areaName
                            AssistChip(
                                onClick = { onOpenAreaDetail(areaId, areaName) },
                                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag("discover_area_$areaId"),
                            )
                        }
                    }
                }
                item(key = "discover_top_categories_row") {
                    val topCategories = uiState.topics
                        .sortedWith(compareByDescending<HackerTubeTopic> { it.videoCount }.thenBy { it.name })
                        .take(18)
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        topCategories.forEach { topic ->
                            val label = if (topic.videoCount > 0) "${topic.name} (${topic.videoCount})" else topic.name
                            FilterChip(
                                selected = false,
                                onClick = { onSelectTopic(topic) },
                                label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    labelColor = MaterialTheme.colorScheme.onSurface,
                                ),
                                border = null,
                                shape = RoundedCornerShape(8.dp),
                            )
                        }
                    }
                }
            }

            if (uiState.continueWatchingItems.isNotEmpty()) {
                item {
                    CarouselSection(
                        title = stringResource(R.string.discover_section_continue),
                        items = uiState.continueWatchingItems,
                        preferVideoFrames = preferVideoFrames,
                        onOpenItem = onOpenItem,
                    )
                }
            }

            item { HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant) }

            // Direct Stream URL Inspector (OkHttp)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.discover_inspect_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = uiState.probeUrlInput,
                            onValueChange = onProbeUrlChange,
                            placeholder = { Text(stringResource(R.string.discover_inspect_hint)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.weight(1f).testTag("discover_probe_input"),
                        )
                        Button(
                            onClick = onInspectUrl,
                            enabled = uiState.probeState !is ResourceState.Loading && uiState.probeUrlInput.isNotBlank(),
                            modifier = Modifier.testTag("discover_probe_button"),
                        ) {
                            if (uiState.probeState is ResourceState.Loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(Icons.Rounded.TravelExplore, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    when (val probeState = uiState.probeState) {
                        is ResourceState.Error -> ErrorBanner(probeState.message, onRetry = onInspectUrl)
                        is ResourceState.Success -> {
                            val p = probeState.data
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
                                        text = "HTTP ${p.httpStatusCode} • ${p.mimeType ?: "Unknown"} • ${Formatters.formatBytes(p.contentLengthBytes) ?: "Unknown size"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (p.isSuccessful) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                                    )
                                    Text(
                                        text = p.resolvedUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (p.isSuccessful) {
                                        OutlinedButton(onClick = { onSaveProbedStream(p) }) {
                                            Text(stringResource(R.string.action_save))
                                        }
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }

            // Built-in HackerTube Catalogue & Manifest Updates
            uiState.builtInHackerTubeSource?.let { builtIn ->
                item(key = "builtin_hackertube_header") {
                    Text(
                        text = stringResource(R.string.discover_builtin_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                item(key = "builtin_hackertube_card") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = builtIn.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.discover_builtin_badge),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.discover_builtin_hackertube_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = builtIn.isEnabled,
                                    onCheckedChange = { onToggleFeedEnabled(builtIn.id, it) },
                                    modifier = Modifier.testTag("discover_hackertube_switch"),
                                )
                            }

                            val importState = uiState.importState
                            val manifestSummary = buildList {
                                importState?.videosImported?.takeIf { it > 0 }?.let { add("$it cached") }
                                importState?.manifestVideos?.takeIf { it > 0 }?.let { add("Manifest: $it") }
                                importState?.newlyAddedVideos?.takeIf { it > 0 }?.let { add("+$it new") }
                            }.joinToString(" • ")
                            if (manifestSummary.isNotBlank()) {
                                Text(
                                    text = manifestSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }

                            if (importState?.isInProgress == true) {
                                LinearProgressIndicator(
                                    progress = { (importState.progressPercent / 100f).coerceIn(0.05f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }

                            val err = builtIn.lastSyncError ?: importState?.lastError
                            if (!err.isNullOrBlank()) {
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val busy = uiState.isSyncingBuiltIn || (importState?.isInProgress == true)
                                OutlinedButton(
                                    onClick = onCheckCatalogUpdates,
                                    enabled = !busy,
                                    modifier = Modifier.testTag("discover_hackertube_check_updates_button"),
                                ) {
                                    if (busy) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(stringResource(R.string.discover_builtin_import_full))
                                }
                                TextButton(
                                    onClick = onConfigureHackerTube,
                                    modifier = Modifier.testTag("discover_hackertube_config_button"),
                                ) {
                                    Text(stringResource(R.string.discover_builtin_configure_url))
                                }
                            }
                        }
                    }
                }
            }

            // Custom RSS / JSON Sources
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.discover_feeds_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    OutlinedButton(onClick = onAddFeedSource) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(stringResource(R.string.action_add))
                    }
                }
            }

            if (uiState.customFeedSources.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.discover_feeds_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            } else {
                items(items = uiState.customFeedSources, key = { it.id }) { feed ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RssFeed,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp),
                            ) {
                                Text(
                                    text = "${feed.name} (${feed.sourceType.displayLabel})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val syncedText = Formatters.formatTimestamp(feed.lastSyncedAtEpochMs)
                                    ?.let { stringResource(R.string.discover_last_synced, it) }
                                    ?: stringResource(R.string.discover_never_synced)
                                val countPart = feed.lastItemCount?.let {
                                    " • ${stringResource(R.string.discover_items_count, it)}"
                                }.orEmpty()
                                Text(
                                    text = syncedText + countPart,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (uiState.isSyncingFeedId == feed.id) {
                                CircularProgressIndicator(
                                    modifier = Modifier.padding(12.dp).size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                IconButton(onClick = { onSyncFeed(feed) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Sync,
                                        contentDescription = stringResource(R.string.action_refresh),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            IconButton(onClick = { onDeleteFeed(feed.id) }) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.action_remove),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoverCategoriesView(
    topics: List<HackerTubeTopic>,
    onBack: () -> Unit,
    onOpenArea: (areaId: String, areaName: String) -> Unit,
    onOpenCategory: (HackerTubeTopic) -> Unit,
    modifier: Modifier = Modifier,
) {
    var filterQuery by rememberSaveable { mutableStateOf("") }
    val q = filterQuery.trim().lowercase()
    val grouped = topics
        .filter { topic ->
            q.isEmpty() ||
                topic.name.lowercase().contains(q) ||
                topic.areaName.lowercase().contains(q)
        }
        .groupBy { it.areaId to it.areaName }
        .entries
        .sortedByDescending { (_, list) ->
            list.maxOfOrNull { it.areaCount }?.takeIf { it > 0 } ?: list.sumOf { it.videoCount }
        }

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
                    modifier = Modifier.testTag("categories_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.discover_topics_title, topics.size),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = stringResource(R.string.discover_categories_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = { Text("Filter areas or categories") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (filterQuery.isNotEmpty()) {
                        IconButton(onClick = { filterQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_clear_search))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("categories_filter_input"),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                grouped.forEach { (areaPair, areaTopics) ->
                    val (areaId, areaName) = areaPair
                    val areaCount = areaTopics.maxOfOrNull { it.areaCount }?.takeIf { it > 0 }
                        ?: areaTopics.sumOf { it.videoCount }
                    item(key = "cat_area_$areaId") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onOpenArea(areaId, areaName) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = areaName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.weight(1f),
                                )
                                if (areaCount > 0) {
                                    Text(
                                        text = areaCount.toString(),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                areaTopics
                                    .sortedByDescending { it.videoCount }
                                    .forEach { topic ->
                                        val label = if (topic.videoCount > 0) {
                                            "${topic.name} (${topic.videoCount})"
                                        } else {
                                            topic.name
                                        }
                                        FilterChip(
                                            selected = false,
                                            onClick = { onOpenCategory(topic) },
                                            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                                labelColor = MaterialTheme.colorScheme.onSurface,
                                            ),
                                            border = null,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.testTag("cat_pill_${topic.id}"),
                                        )
                                    }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(top = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverPagedCollectionView(
    title: String,
    subtitle: String?,
    breadcrumbArea: String?,
    siblingTopics: List<HackerTubeTopic>,
    selectedTopic: HackerTubeTopic?,
    items: List<ContentItem>,
    hasMore: Boolean,
    isLoadingInitial: Boolean,
    isLoadingMore: Boolean,
    filters: HackerTubeFilterState,
    uiState: CurioMainUiState,
    onBack: () -> Unit,
    onBreadcrumbAreaClick: () -> Unit,
    onSelectTopic: (HackerTubeTopic) -> Unit,
    onOpenFilters: () -> Unit,
    onFiltersChange: (HackerTubeFilterState) -> Unit,
    onLoadMore: () -> Unit,
    onPlayAll: (List<ContentItem>) -> Unit,
    onOpenItem: (ContentItem) -> Unit,
    onOpenExternal: (ContentItem) -> Unit,
    onToggleFavorite: (ContentItem) -> Unit,
    onToggleWatchLater: (ContentItem) -> Unit,
    onToggleCompleted: (ContentItem) -> Unit,
    onDismissItem: (ContentItem) -> Unit,
    onDownload: (ContentItem) -> Unit,
    onAddToPlaylist: (String, ContentItem) -> Unit,
    onDeleteItem: (ContentItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val currentHasMore by rememberUpdatedState(hasMore)
    val currentIsLoadingMore by rememberUpdatedState(isLoadingMore)
    val currentIsLoadingInitial by rememberUpdatedState(isLoadingInitial)

    LaunchedEffect(title, filters) {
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
                    modifier = Modifier.testTag("discover_detail_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
                Column(modifier = Modifier.weight(1f)) {
                    if (!breadcrumbArea.isNullOrBlank()) {
                        Text(
                            text = breadcrumbArea,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable(onClick = onBreadcrumbAreaClick),
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (items.isNotEmpty()) {
                    TextButton(
                        onClick = { onPlayAll(items) },
                        modifier = Modifier.testTag("discover_collection_play_all"),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(stringResource(R.string.action_play_all))
                    }
                }
            }

            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val activeCount = filters.activeCount
                FilterChip(
                    selected = activeCount > 0,
                    onClick = onOpenFilters,
                    leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = {
                        Text(
                            if (activeCount > 0) "${stringResource(R.string.filters_button)} ($activeCount)"
                            else stringResource(R.string.filters_button),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    border = null,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("discover_detail_filters_button"),
                )
                siblingTopics.sortedByDescending { it.videoCount }.forEach { sibling ->
                    val selected = selectedTopic?.id == sibling.id
                    FilterChip(
                        selected = selected,
                        onClick = { if (!selected) onSelectTopic(sibling) },
                        label = { Text(sibling.name) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        border = null,
                        shape = RoundedCornerShape(8.dp),
                    )
                }
            }

            ActiveFilterChipsRow(
                filters = filters,
                onFiltersChange = onFiltersChange,
                isSearchContext = false,
            )

            if (isLoadingInitial) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (isLoadingInitial && items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.home_filter_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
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
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    if (isLoadingMore) {
                        item(key = "discover_loading_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            }
                        }
                    } else if (hasMore) {
                        item(key = "discover_load_more_btn") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = onLoadMore,
                                    modifier = Modifier.fillMaxWidth(),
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

@Composable
private fun DiscoverPlaylistsView(
    playlists: List<io.github.devanshyadav118.curio.model.HackerTubePlaylistSummary>,
    preferVideoFrames: Boolean,
    onBack: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val startHere = playlists.filter { it.tier == "start" }
    val deepDives = playlists.filter { it.tier != "start" }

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
                    modifier = Modifier.testTag("playlists_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.discover_playlists_title, playlists.size),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        text = stringResource(R.string.discover_playlists_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (startHere.isNotEmpty()) {
                    item(key = "pl_dir_start_header") {
                        Text(
                            text = "${stringResource(R.string.discover_playlists_start)} (${startHere.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    items(items = startHere, key = { "plg_s_${it.slug}" }) { pl ->
                        CuratedPlaylistGridCard(
                            playlist = pl,
                            preferVideoFrames = preferVideoFrames,
                            onClick = { onOpenPlaylist(pl.slug) },
                        )
                    }
                }
                if (deepDives.isNotEmpty()) {
                    item(key = "pl_dir_deep_header") {
                        Text(
                            text = "${stringResource(R.string.discover_playlists_deep)} (${deepDives.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    items(items = deepDives, key = { "plg_d_${it.slug}" }) { pl ->
                        CuratedPlaylistGridCard(
                            playlist = pl,
                            preferVideoFrames = preferVideoFrames,
                            onClick = { onOpenPlaylist(pl.slug) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactCatalogRow(
    item: ContentItem,
    preferVideoFrames: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val preferredThumb = item.effectiveThumbnailUrl(preferVideoFrames)
    var activeThumbUrl by rememberSaveable(item.id, preferredThumb) { mutableStateOf(preferredThumb) }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                    modifier = Modifier
                        .size(width = 88.dp, height = 50.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildList {
                    add(item.creator)
                    item.viaTopic?.takeIf { it.isNotBlank() }?.let { add("Topic: $it") }
                    item.mentionCount?.takeIf { it > 0 }?.let { count ->
                        add(
                            if (count == 1) {
                                stringResource(R.string.label_hn_mentions_single, count)
                            } else {
                                stringResource(R.string.label_hn_mentions_plural, count)
                            },
                        )
                    }
                    item.topicList.firstOrNull()?.let(::add)
                }
                Text(
                    text = meta.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CarouselSection(
    title: String,
    items: List<ContentItem>,
    preferVideoFrames: Boolean,
    onOpenItem: (ContentItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items = items, key = { "c_${title}_${it.id}" }) { item ->
                CarouselVideoCard(
                    item = item,
                    preferVideoFrames = preferVideoFrames,
                    onOpen = onOpenItem,
                )
            }
        }
    }
}
