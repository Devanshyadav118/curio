package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.example.R
import com.example.data.remote.MediaProbeResult
import com.example.model.ContentItem
import com.example.model.ContentSourceType
import com.example.model.DatasetImportState
import com.example.model.FeedSource
import com.example.model.HackerTubeFilterState
import com.example.model.HackerTubeTopic
import com.example.model.ResourceState
import com.example.ui.components.AddSourceFeedDialog
import com.example.ui.components.CarouselVideoCard
import com.example.ui.components.CurioWordmark
import com.example.ui.components.ErrorBanner
import com.example.ui.components.Formatters
import com.example.ui.components.HackerTubeFilterSheet
import com.example.ui.components.HackerTubePlaylistCard
import com.example.ui.components.HackerTubePlaylistDetailSheet
import com.example.ui.viewmodel.CurioMainUiState
import java.text.NumberFormat
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscoverScreen(
    uiState: CurioMainUiState,
    onSourceFilterSelected: (ContentSourceType?) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectArea: (String?) -> Unit,
    onSelectTopic: (HackerTubeTopic?) -> Unit,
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
    onImportFullDataset: () -> Unit,
    onDiscoverFiltersChange: (HackerTubeFilterState) -> Unit = {},
    onOpenCuratedPlaylist: (String) -> Unit = {},
    onCloseCuratedPlaylist: () -> Unit = {},
    onOpenQueue: (ContentItem, List<ContentItem>) -> Unit = { item, _ -> onOpenItem(item) },
    modifier: Modifier = Modifier,
) {
    var showAddFeedDialog by rememberSaveable { mutableStateOf(false) }
    var showConfigureHackerTubeDialog by rememberSaveable { mutableStateOf(false) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }

    val trimmedQuery = uiState.discoverSearchQuery.trim()
    val hasActiveCatalogSearch = trimmedQuery.length >= 2

    val sourceScopedItems = uiState.allItems.filter { item ->
        val matchesSource = uiState.discoverSourceFilter == null || item.sourceType == uiState.discoverSourceFilter
        val q = trimmedQuery.lowercase()
        val matchesQuery = q.isEmpty() ||
            item.title.lowercase().contains(q) ||
            item.creator.lowercase().contains(q) ||
            item.sourceName.lowercase().contains(q) ||
            item.topicsCsv?.lowercase()?.contains(q) == true ||
            item.whyHnLikesIt?.lowercase()?.contains(q) == true
        matchesSource && matchesQuery
    }

    val filteredCatalogResults = uiState.discoverSearchResults.filter { item ->
        uiState.discoverSourceFilter == null || item.sourceType == uiState.discoverSourceFilter
    }

    val visibleTopics = if (uiState.selectedDiscoverArea.isNullOrBlank()) {
        uiState.topics.take(36)
    } else {
        uiState.topics.filter { it.areaName == uiState.selectedDiscoverArea }
    }

    val curatedItems = sourceScopedItems.take(10)
    val playableCurated = curatedItems.filter { it.canPlayDirectly }
    val techItems = sourceScopedItems.filter {
        it.category.equals("Technology", true) ||
            it.category.equals("AI", true) ||
            it.areaName?.contains("AI", true) == true ||
            it.areaName?.contains("Engineering", true) == true
    }
    val scienceItems = sourceScopedItems.filter {
        it.category.equals("Science", true) ||
            it.category.equals("History", true) ||
            it.areaName?.contains("Science", true) == true ||
            it.areaName?.contains("History", true) == true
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
                    uiState.siteStats?.let { stats ->
                        val fmt = NumberFormat.getNumberInstance(Locale.US)
                        Text(
                            text = stringResource(
                                R.string.discover_site_stats,
                                fmt.format(stats.videos),
                                fmt.format(stats.comments),
                                stats.categories,
                                stats.areas,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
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

            // Filter pill + Source filter chips
            item {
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
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        border = null,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("discover_filters_button"),
                    )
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

            // Full-catalogue search results (titles, channels, descriptions, why HN likes it, topics, HN mentions)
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
                        items = filteredCatalogResults.take(30),
                        key = { "ds_${it.id}" },
                    ) { result ->
                        CompactCatalogRow(
                            item = result,
                            onClick = { onOpenItem(result) },
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
            }

            // Areas & Topics Taxonomy Browser (real taxonomy.json areas and topics)
            if (uiState.topics.isNotEmpty()) {
                item(key = "discover_topics_header") {
                    Text(
                        text = stringResource(R.string.discover_topics_title, uiState.topics.size),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                if (uiState.availableAreas.isNotEmpty()) {
                    item(key = "discover_area_chips") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = uiState.selectedDiscoverArea == null,
                                onClick = { onSelectArea(null) },
                                label = { Text(stringResource(R.string.discover_all_areas)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                border = null,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.testTag("discover_area_all"),
                            )
                            uiState.availableAreas.forEach { area ->
                                FilterChip(
                                    selected = uiState.selectedDiscoverArea == area,
                                    onClick = { onSelectArea(area) },
                                    label = { Text(area) },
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
                item(key = "discover_topic_chips") {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        visibleTopics.forEach { topic ->
                            val selected = uiState.selectedDiscoverTopic?.id == topic.id
                            val label = if (topic.videoCount > 0) "${topic.name} (${topic.videoCount})" else topic.name
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectTopic(if (selected) null else topic) },
                                label = {
                                    Text(
                                        text = label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                                border = null,
                                shape = RoundedCornerShape(8.dp),
                            )
                        }
                    }
                }
                val activeFilterTitle = uiState.selectedDiscoverTopic?.name ?: uiState.selectedDiscoverArea
                if (activeFilterTitle != null) {
                    item(key = "discover_selected_topic_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "$activeFilterTitle (${uiState.selectedTopicItems.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (uiState.isLoadingTopicItems) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            }
                            TextButton(
                                onClick = {
                                    if (uiState.selectedDiscoverTopic != null) onSelectTopic(null) else onSelectArea(null)
                                },
                            ) {
                                Text(stringResource(R.string.action_clear_search))
                            }
                        }
                    }
                    items(
                        items = uiState.selectedTopicItems.take(30),
                        key = { "dt_${activeFilterTitle}_${it.id}" },
                    ) { topicItem ->
                        CompactCatalogRow(
                            item = topicItem,
                            onClick = { onOpenItem(topicItem) },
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
                            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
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
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(items = startHere, key = { "pls_${it.slug}" }) { pl ->
                                    HackerTubePlaylistCard(
                                        playlist = pl,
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
                            Text(
                                text = stringResource(R.string.discover_playlists_deep),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(items = deepDives, key = { "pld_${it.slug}" }) { pl ->
                                    HackerTubePlaylistCard(
                                        playlist = pl,
                                        onClick = { onOpenCuratedPlaylist(pl.slug) },
                                    )
                                }
                            }
                        }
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

            // Built-in Hacker's Tube Source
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
                            val backendLabel = when (importState?.activeBackend) {
                                DatasetImportState.BACKEND_LIVE_API -> stringResource(R.string.discover_builtin_backend_api)
                                DatasetImportState.BACKEND_OFFICIAL_DATASET -> stringResource(R.string.discover_builtin_backend_dataset)
                                else -> null
                            }
                            val syncedText = Formatters.formatTimestamp(builtIn.lastSyncedAtEpochMs)
                                ?.let { stringResource(R.string.discover_last_synced, it) }
                                ?: stringResource(R.string.discover_never_synced)
                            val countPart = builtIn.lastItemCount?.let {
                                " • ${stringResource(R.string.discover_items_count, it)}"
                            }.orEmpty()
                            Text(
                                text = listOfNotNull(backendLabel, syncedText + countPart).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )

                            val hasCatalogueStats = importState != null && (
                                importState.videosImported > 0 ||
                                    importState.topicsImported > 0 ||
                                    importState.mentionsImported > 0 ||
                                    importState.relatedImported > 0
                                )
                            if (hasCatalogueStats && importState != null) {
                                Text(
                                    text = stringResource(
                                        R.string.discover_builtin_stats,
                                        importState.videosImported,
                                        importState.topicsImported,
                                        importState.mentionsImported,
                                        importState.relatedImported,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }

                            if (importState?.isInProgress == true) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LinearProgressIndicator(
                                        progress = { (importState.progressPercent / 100f).coerceIn(0.05f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        text = when (importState.status) {
                                            DatasetImportState.STATUS_DOWNLOADING -> {
                                                val got = Formatters.formatBytes(importState.bytesDownloaded)
                                                val tot = Formatters.formatBytes(importState.totalBytes)
                                                val summary = if (got != null && tot != null) "$got / $tot" else "${importState.progressPercent}%"
                                                stringResource(R.string.home_importing_downloading, summary)
                                            }
                                            else -> stringResource(
                                                R.string.home_importing_phase,
                                                importState.phase ?: "catalogue",
                                                importState.videosImported,
                                                importState.topicsImported,
                                                importState.mentionsImported,
                                            )
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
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
                                    onClick = onRefreshBuiltIn,
                                    enabled = !busy,
                                    modifier = Modifier.testTag("discover_hackertube_refresh_button"),
                                ) {
                                    if (busy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Sync,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(stringResource(R.string.action_refresh))
                                }
                                Button(
                                    onClick = onImportFullDataset,
                                    enabled = !busy,
                                    modifier = Modifier.testTag("discover_hackertube_import_full_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudDownload,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text(stringResource(R.string.discover_builtin_import_full))
                                }
                                TextButton(
                                    onClick = { showConfigureHackerTubeDialog = true },
                                    modifier = Modifier.testTag("discover_hackertube_config_button"),
                                ) {
                                    Text(stringResource(R.string.discover_builtin_configure_url))
                                }
                            }
                        }
                    }
                }
            }

            // Registered Custom RSS / Dataset Sources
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
                                feed.lastSyncError?.takeIf { it.isNotBlank() }?.let { err ->
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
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
        )
    }

    if (uiState.isLoadingPlaylistDetail || uiState.selectedPlaylistDetail != null || !uiState.playlistDetailError.isNullOrBlank()) {
        HackerTubePlaylistDetailSheet(
            detail = uiState.selectedPlaylistDetail,
            isLoading = uiState.isLoadingPlaylistDetail,
            errorMessage = uiState.playlistDetailError,
            onDismiss = onCloseCuratedPlaylist,
            onPlayAll = onPlayAll,
            onOpenItem = onOpenQueue,
        )
    }
}

@Composable
private fun CompactCatalogRow(
    item: ContentItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!item.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.thumbnailUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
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
