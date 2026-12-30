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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ContentItem
import com.example.model.CurioCategories
import com.example.ui.components.ActiveSessionBar
import com.example.ui.components.CurioWordmark
import com.example.ui.components.EmptyStateView
import com.example.ui.components.VideoFeedRow
import com.example.ui.viewmodel.CurioMainUiState

@Composable
fun HomeScreen(
    uiState: CurioMainUiState,
    onSearchChange: (String) -> Unit,
    onCategorySelected: (String) -> Unit,
    onLoadMore: () -> Unit,
    onOpenItem: (ContentItem) -> Unit,
    onOpenExternal: (ContentItem) -> Unit,
    onToggleWatchLater: (ContentItem) -> Unit,
    onToggleCompleted: (ContentItem) -> Unit,
    onDownload: (ContentItem) -> Unit,
    onAddToPlaylist: (String, ContentItem) -> Unit,
    onDeleteItem: (ContentItem) -> Unit,
    onOpenAddSheet: () -> Unit,
    onOpenDiscover: () -> Unit,
    onOpenInbox: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSessionSetup: () -> Unit,
    onTogglePauseSession: () -> Unit,
    onEndSession: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val query = uiState.homeSearchQuery.trim().lowercase()
    val filtered = uiState.allItems.filter { item ->
        val matchesCategory = uiState.selectedCategory == CurioCategories.FOR_YOU ||
            item.category.equals(uiState.selectedCategory, ignoreCase = true)
        val matchesQuery = query.isEmpty() ||
            item.title.lowercase().contains(query) ||
            item.creator.lowercase().contains(query) ||
            item.sourceName.lowercase().contains(query)
        matchesCategory && matchesQuery
    }
    val visibleItems = filtered.take(uiState.homePageLimit)
    val hasMore = filtered.size > visibleItems.size
    val inboxCount = uiState.inboxItems.size

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
        ) {
            // Top bar: Curio logo + Inbox notifications + Settings/Profile
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CurioWordmark(modifier = Modifier.weight(1f))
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

            // Search bar (neutral light grey)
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

            // Horizontally scrollable topic filter chips (Red accent when selected)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CurioCategories.ALL_TOPICS.forEach { topic ->
                    val selected = uiState.selectedCategory == topic
                    FilterChip(
                        selected = selected,
                        onClick = { onCategorySelected(topic) },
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            when {
                uiState.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
                    ) {
                        // Active Session Bar OR compact Intentional Session launcher
                        item(key = "session_banner") {
                            if (uiState.activeSession != null) {
                                ActiveSessionBar(
                                    session = uiState.activeSession,
                                    onTogglePause = onTogglePauseSession,
                                    onEndSession = onEndSession,
                                    modifier = Modifier
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 12.dp),
                                )
                            } else if (uiState.allItems.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 14.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Timer,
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
                                                text = stringResource(R.string.home_session_prompt),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = stringResource(R.string.home_session_sub),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        TextButton(
                                            onClick = onOpenSessionSetup,
                                            modifier = Modifier.testTag("home_start_session_button"),
                                        ) {
                                            Text(stringResource(R.string.action_start_session))
                                        }
                                    }
                                }
                            }
                        }

                        if (uiState.allItems.isEmpty()) {
                            item(key = "home_empty") {
                                EmptyStateView(
                                    title = stringResource(R.string.home_empty_title),
                                    body = stringResource(R.string.home_empty_body),
                                    icon = Icons.Rounded.VideoLibrary,
                                    primaryActionLabel = stringResource(R.string.action_add_stream),
                                    onPrimaryAction = onOpenAddSheet,
                                    primaryTestTag = "home_empty_add_button",
                                    secondaryActionLabel = stringResource(R.string.nav_discover),
                                    onSecondaryAction = onOpenDiscover,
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
                            // First item rendered prominently as Featured
                            items(
                                items = visibleItems,
                                key = { it.id },
                            ) { item ->
                                val isFeatured = item.id == visibleItems.first().id && query.isEmpty()
                                VideoFeedRow(
                                    item = item,
                                    playlists = uiState.playlists,
                                    onOpen = onOpenItem,
                                    onOpenExternal = onOpenExternal,
                                    onToggleWatchLater = onToggleWatchLater,
                                    onToggleCompleted = onToggleCompleted,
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

                            // Finite feed: explicit Load More button (no infinite scrolling)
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
}
