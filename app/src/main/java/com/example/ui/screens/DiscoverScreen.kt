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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Button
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.remote.MediaProbeResult
import com.example.model.ContentItem
import com.example.model.ContentSourceType
import com.example.model.FeedSource
import com.example.model.ResourceState
import com.example.ui.components.AddSourceFeedDialog
import com.example.ui.components.CarouselVideoCard
import com.example.ui.components.CurioWordmark
import com.example.ui.components.ErrorBanner
import com.example.ui.components.Formatters
import com.example.ui.viewmodel.CurioMainUiState

@Composable
fun DiscoverScreen(
    uiState: CurioMainUiState,
    onSourceFilterSelected: (ContentSourceType?) -> Unit,
    onSearchChange: (String) -> Unit,
    onProbeUrlChange: (String) -> Unit,
    onInspectUrl: () -> Unit,
    onSaveProbedStream: (MediaProbeResult) -> Unit,
    onOpenItem: (ContentItem) -> Unit,
    onPlayAll: (List<ContentItem>) -> Unit,
    onAddFeedSource: (name: String, url: String, type: ContentSourceType, category: String) -> Unit,
    onSyncFeed: (FeedSource) -> Unit,
    onDeleteFeed: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAddFeedDialog by rememberSaveable { mutableStateOf(false) }

    val sourceScopedItems = uiState.allItems.filter { item ->
        val matchesSource = uiState.discoverSourceFilter == null || item.sourceType == uiState.discoverSourceFilter
        val q = uiState.discoverSearchQuery.trim().lowercase()
        val matchesQuery = q.isEmpty() ||
            item.title.lowercase().contains(q) ||
            item.creator.lowercase().contains(q) ||
            item.sourceName.lowercase().contains(q)
        matchesSource && matchesQuery
    }

    val curatedItems = sourceScopedItems.take(10)
    val playableCurated = curatedItems.filter { it.canPlayDirectly }
    val techItems = sourceScopedItems.filter {
        it.category.equals("Technology", true) || it.category.equals("AI", true)
    }
    val scienceItems = sourceScopedItems.filter {
        it.category.equals("Science", true) || it.category.equals("History", true)
    }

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
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        CurioWordmark()
                        OutlinedButton(
                            onClick = { showAddFeedDialog = true },
                            modifier = Modifier.testTag("discover_sources_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(stringResource(R.string.action_sources))
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.discover_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.discover_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = uiState.discoverSearchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text(stringResource(R.string.discover_search_hint)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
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

            // Source filter chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val chips = listOf(
                        null to "All",
                        ContentSourceType.HACKERTUBE to "HackerTube",
                        ContentSourceType.RSS to "RSS",
                        ContentSourceType.DIRECT_URL to "Direct",
                        ContentSourceType.LOCAL to "Local",
                        ContentSourceType.YOUTUBE_LINK to "YouTube",
                        ContentSourceType.SHARED_LINK to "Web",
                    )
                    chips.forEach { (type, label) ->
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

            // Curated Collection highlight
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.discover_curated_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (curatedItems.isEmpty()) {
                                stringResource(R.string.discover_curated_empty)
                            } else if (curatedItems.size == 1) {
                                stringResource(R.string.discover_curated_count_single, curatedItems.size)
                            } else {
                                stringResource(R.string.discover_curated_count_plural, curatedItems.size)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (playableCurated.isNotEmpty()) {
                            Button(
                                onClick = { onPlayAll(playableCurated) },
                                modifier = Modifier.testTag("discover_play_all_button"),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(stringResource(R.string.action_play_all))
                            }
                        }
                    }
                }
            }

            // Horizontal carousels for real items
            if (curatedItems.isNotEmpty()) {
                item {
                    CarouselSection(
                        title = stringResource(R.string.discover_section_recent),
                        items = curatedItems,
                        onOpenItem = onOpenItem,
                    )
                }
            }
            if (uiState.continueWatchingItems.isNotEmpty()) {
                item {
                    CarouselSection(
                        title = stringResource(R.string.discover_section_continue),
                        items = uiState.continueWatchingItems,
                        onOpenItem = onOpenItem,
                    )
                }
            }
            if (techItems.isNotEmpty()) {
                item {
                    CarouselSection(
                        title = stringResource(R.string.discover_section_tech),
                        items = techItems,
                        onOpenItem = onOpenItem,
                    )
                }
            }
            if (scienceItems.isNotEmpty()) {
                item {
                    CarouselSection(
                        title = stringResource(R.string.discover_section_science),
                        items = scienceItems,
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

            // Registered RSS / HackerTube Dataset Sources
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
                    OutlinedButton(onClick = { showAddFeedDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(stringResource(R.string.action_add))
                    }
                }
            }

            if (uiState.feedSources.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.discover_feeds_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.discover_hackertube_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(items = uiState.feedSources, key = { it.id }) { feed ->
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

    if (showAddFeedDialog) {
        AddSourceFeedDialog(
            onDismiss = { showAddFeedDialog = false },
            onAddFeed = { name, url, type, category ->
                showAddFeedDialog = false
                onAddFeedSource(name, url, type, category)
            },
        )
    }
}

@Composable
private fun CarouselSection(
    title: String,
    items: List<ContentItem>,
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
                CarouselVideoCard(item = item, onOpen = onOpenItem)
            }
        }
    }
}
