package com.example.ui.screens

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
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ContentItem
import com.example.model.CurioCategories
import com.example.model.DatasetImportState
import com.example.model.HackerTubeFilterState
import com.example.ui.components.ActiveSessionBar
import com.example.ui.components.CurioWordmark
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorBanner
import com.example.ui.components.Formatters
import com.example.ui.components.HackerTubeFilterSheet
import com.example.ui.components.VideoFeedRow
import com.example.ui.viewmodel.CurioMainUiState
import java.text.NumberFormat
import java.util.Locale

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
    onOpenInbox: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSessionSetup: () -> Unit,
    onTogglePauseSession: () -> Unit,
    onEndSession: () -> Unit,
    onHomeFiltersChange: (HackerTubeFilterState) -> Unit = {},
    onImportFullDataset: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    val ranked = uiState.homeRankedItems
    val visibleItems = ranked.take(uiState.homePageLimit)
    val hasMore = ranked.size > visibleItems.size
    val inboxCount = uiState.inboxItems.size
    val importState = uiState.importState
    val isImporting = uiState.isSyncingBuiltIn || (importState?.isInProgress == true)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
        ) {
            // Top bar: Curio logo + Refresh + Session Timer + Add + Inbox + Settings
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CurioWordmark(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onRetrySync,
                    enabled = !isImporting,
                    modifier = Modifier.testTag("home_refresh_button"),
                ) {
                    if (isImporting) {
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
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("home_settings_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccountCircle,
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

            // Filter pill + dynamic active chip + For You | Recent | Longs | real categories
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

            if (uiState.isLoadingHomeFilter) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            when {
                uiState.isLoading || (isImporting && uiState.allItems.isEmpty()) -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp),
                        ) {
                            if (importState != null && importState.progressPercent > 0) {
                                LinearProgressIndicator(
                                    progress = { importState.progressPercent / 100f },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            } else {
                                CircularProgressIndicator()
                            }
                            Text(
                                text = stringResource(R.string.home_syncing_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = importProgressSubtitle(importState),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
                    ) {
                        // Live background import progress bar while user already browses initial API items
                        if (importState?.isInProgress == true && uiState.allItems.isNotEmpty()) {
                            item(key = "home_import_progress") {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 12.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = importProgressSubtitle(importState),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                        LinearProgressIndicator(
                                            progress = { (importState.progressPercent / 100f).coerceIn(0.05f, 1f) },
                                            modifier = Modifier.fillMaxWidth(),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        } else if (uiState.allItems.isNotEmpty() &&
                            !isImporting &&
                            uiState.siteStats != null &&
                            uiState.allItems.size < (uiState.siteStats.videos * 0.8).toInt()
                        ) {
                            item(key = "home_partial_catalog_banner") {
                                val fmtTotal = NumberFormat.getNumberInstance(Locale.US).format(uiState.siteStats.videos)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 12.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.discover_partial_catalog_banner,
                                                uiState.allItems.size,
                                                fmtTotal,
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            onClick = onImportFullDataset,
                                            modifier = Modifier.testTag("home_load_full_catalog_button"),
                                        ) {
                                            Text(stringResource(R.string.discover_load_full_catalog))
                                        }
                                    }
                                }
                            }
                        }

                        // Non-blocking error/retry banner when cached Room items are already visible
                        val builtInError = uiState.builtInSyncError
                        if (uiState.allItems.isNotEmpty() && !builtInError.isNullOrBlank()) {
                            item(key = "home_sync_error_banner") {
                                ErrorBanner(
                                    message = builtInError,
                                    onRetry = onRetrySync,
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 12.dp),
                                )
                            }
                        }

                        // Active Session Bar shown only while a timed session is running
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

                        if (uiState.allItems.isEmpty()) {
                            item(key = "home_empty") {
                                EmptyStateView(
                                    title = if (!builtInError.isNullOrBlank()) {
                                        stringResource(R.string.home_empty_error_title)
                                    } else {
                                        stringResource(R.string.home_empty_title)
                                    },
                                    body = builtInError ?: stringResource(R.string.home_empty_body),
                                    icon = Icons.Rounded.VideoLibrary,
                                    primaryActionLabel = stringResource(R.string.action_retry),
                                    onPrimaryAction = onRetrySync,
                                    primaryTestTag = "home_empty_retry_button",
                                    secondaryActionLabel = stringResource(R.string.discover_manage_sources),
                                    onSecondaryAction = onOpenDiscover,
                                    secondaryTestTag = "home_empty_discover_button",
                                )
                            }
                        } else if (visibleItems.isEmpty() && uiState.selectedCategory == CurioCategories.LONGS) {
                            item(key = "home_longs_empty") {
                                EmptyStateView(
                                    title = stringResource(R.string.home_longs_empty_title),
                                    body = stringResource(R.string.home_longs_empty_body),
                                    icon = Icons.Rounded.Schedule,
                                    primaryActionLabel = stringResource(R.string.action_refresh),
                                    onPrimaryAction = onRetrySync,
                                    secondaryActionLabel = stringResource(R.string.action_clear_search),
                                    onSecondaryAction = { onCategorySelected(CurioCategories.FOR_YOU) },
                                )
                            }
                        } else if (visibleItems.isEmpty()) {
                            item(key = "home_filter_empty") {
                                EmptyStateView(
                                    title = stringResource(R.string.home_filter_empty_title),
                                    body = stringResource(R.string.home_filter_empty_body),
                                    icon = Icons.Rounded.Search,
                                    primaryActionLabel = stringResource(R.string.action_clear_search),
                                    onPrimaryAction = {
                                        onSearchChange("")
                                        onCategorySelected(CurioCategories.FOR_YOU)
                                    },
                                )
                            }
                        } else {
                            items(
                                items = visibleItems,
                                key = { it.id },
                            ) { item ->
                                val isFeatured = item.id == visibleItems.first().id && uiState.homeSearchQuery.isBlank()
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
                                )
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                            }

                            if (hasMore) {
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
                                            Text("${stringResource(R.string.action_load_more)} (${ranked.size - visibleItems.size} remaining)")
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
        )
    }
}

@Composable
private fun importProgressSubtitle(state: DatasetImportState?): String {
    if (state == null) return stringResource(R.string.home_syncing_body)
    return when (state.status) {
        DatasetImportState.STATUS_DOWNLOADING -> {
            val sizeText = Formatters.formatBytes(state.bytesDownloaded)
            val totalText = Formatters.formatBytes(state.totalBytes)
            val summary = if (sizeText != null && totalText != null) "$sizeText / $totalText" else "${state.progressPercent}%"
            stringResource(R.string.home_importing_downloading, summary)
        }
        DatasetImportState.STATUS_IMPORTING -> stringResource(
            R.string.home_importing_phase,
            state.phase ?: "catalogue",
            state.videosImported,
            state.topicsImported,
            state.mentionsImported,
        )
        else -> stringResource(R.string.home_syncing_body)
    }
}
