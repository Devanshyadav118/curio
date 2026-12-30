package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.ContentItem
import com.example.model.CurioCategories
import com.example.model.ThemePreference
import com.example.ui.components.AddVideoSheet
import com.example.ui.components.SessionSetupSheet
import com.example.ui.components.SessionSummaryDialog
import com.example.ui.components.SettingsSheet
import com.example.ui.navigation.TopLevelTab
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LibrarySection
import com.example.ui.screens.NewPlayerHostScreen
import com.example.ui.theme.CurioTheme
import com.example.ui.viewmodel.CurioMainViewModel

private data class ActivePlaybackRequest(
    val item: ContentItem,
    val queue: List<ContentItem>,
    val offlinePath: String?,
)

@Composable
fun CurioApp(
    pendingSharedText: String?,
    onSharedTextConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val mainViewModel: CurioMainViewModel = viewModel()

    val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()

    val isDark = when (uiState.preferences.themePreference) {
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    var currentTab by rememberSaveable { mutableStateOf(TopLevelTab.HOME) }
    var libraryInitialSection by rememberSaveable { mutableStateOf(LibrarySection.WATCH_LATER) }
    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var showSessionSetup by rememberSaveable { mutableStateOf(false) }
    var activePlayback by remember { mutableStateOf<ActivePlaybackRequest?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    // Capture incoming Android ACTION_SEND shared link into Library Inbox
    LaunchedEffect(pendingSharedText) {
        val text = pendingSharedText ?: return@LaunchedEffect
        mainViewModel.captureSharedText(text)
        libraryInitialSection = LibrarySection.INBOX
        currentTab = TopLevelTab.LIBRARY
        onSharedTextConsumed()
    }

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        mainViewModel.clearStatusMessage()
    }
    LaunchedEffect(uiState.errorMessage) {
        val msg = uiState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        mainViewModel.clearErrorMessage()
    }

    // Zero-permission Photo Picker for local device videos
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: SecurityException) {
                // Temporary read grant remains valid for current session
            }
            var displayName = uri.lastPathSegment ?: "Device Video"
            var sizeBytes: Long? = null
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) displayName = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx).takeIf { it > 0L }
                }
            }
            showAddSheet = false
            mainViewModel.addLocalVideo(uri.toString(), displayName, context.contentResolver.getType(uri), sizeBytes)
        }
    }

    val openExternal: (ContentItem) -> Unit = { item ->
        mainViewModel.recordExternalOpen(item)
        try {
            val intent = Intent(Intent.ACTION_VIEW, item.canonicalUrl.toUri())
            context.startActivity(intent)
        } catch (_: Exception) {
            // Safe no-op if no browser/app handles URL
        }
    }

    val openExternalWithTarget: (ContentItem, String?, String?) -> Unit = { item, overrideUrl, mimeType ->
        mainViewModel.recordExternalOpen(item)
        val rawTarget = overrideUrl?.takeIf { it.isNotBlank() && !it.startsWith("/") } ?: item.canonicalUrl
        try {
            val intent = if (!mimeType.isNullOrBlank() && (rawTarget.startsWith("content://") || rawTarget == overrideUrl)) {
                Intent(Intent.ACTION_VIEW).setDataAndType(rawTarget.toUri(), mimeType)
            } else {
                Intent(Intent.ACTION_VIEW, rawTarget.toUri())
            }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(intent)
        } catch (_: Exception) {
            // Safe no-op if no browser/player app handles URI
        }
    }

    var pendingDownloadItem by remember { mutableStateOf<ContentItem?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        val pending = pendingDownloadItem
        pendingDownloadItem = null
        if (pending != null) {
            mainViewModel.enqueueDownload(pending)
        }
    }

    val requestDownload: (ContentItem) -> Unit = { item ->
        val needsNotificationPrompt = item.isAdaptiveStream &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        if (needsNotificationPrompt) {
            pendingDownloadItem = item
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            mainViewModel.enqueueDownload(item)
        }
    }

    val openItem: (ContentItem) -> Unit = { item ->
        val offline = uiState.completedDownloadsMap[item.id]
        activePlayback = ActivePlaybackRequest(
            item = item,
            queue = listOf(item),
            offlinePath = offline,
        )
    }

    CurioTheme(darkTheme = isDark) {
        if (activePlayback != null) {
            val req = activePlayback!!
            val latestItem = uiState.allItems.firstOrNull { it.id == req.item.id } ?: req.item
            val videoKey = remember(latestItem.id, latestItem.resolverKey, latestItem.canonicalUrl) {
                latestItem.resolverKey
                    ?: latestItem.canonicalUrl.substringAfter("v=", "").substringBefore("&").ifBlank { latestItem.id }
            }
            val mentions by remember(videoKey) {
                mainViewModel.observeMentionsForVideo(videoKey)
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            val relatedItems by remember(latestItem.id, videoKey) {
                mainViewModel.observeRelatedForVideo(latestItem.id, videoKey)
            }.collectAsStateWithLifecycle(initialValue = emptyList())

            LaunchedEffect(latestItem.id) {
                mainViewModel.refreshVideoDetail(latestItem)
            }

            NewPlayerHostScreen(
                item = latestItem,
                offlineLocalPath = req.offlinePath,
                queue = req.queue,
                mentions = mentions,
                relatedItems = relatedItems,
                onResolveStream = { item, force -> mainViewModel.resolveStreamForItem(item, force) },
                onOpenExternal = openExternalWithTarget,
                onToggleFavorite = mainViewModel::toggleFavorite,
                onToggleWatchLater = mainViewModel::toggleWatchLater,
                onToggleCompleted = mainViewModel::toggleCompleted,
                onDismiss = mainViewModel::dismissRecommendation,
                onDownload = requestDownload,
                onSelectQueueItem = { next ->
                    activePlayback = ActivePlaybackRequest(
                        item = next,
                        queue = req.queue,
                        offlinePath = uiState.completedDownloadsMap[next.id],
                    )
                },
                onOpenRelated = { related ->
                    activePlayback = ActivePlaybackRequest(
                        item = related,
                        queue = listOf(related),
                        offlinePath = uiState.completedDownloadsMap[related.id],
                    )
                },
                onBack = { activePlayback = null },
            )
            return@CurioTheme
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                        ) {
                            TopLevelTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag(tab.testTag),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            TopLevelTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    ),
                                    modifier = Modifier.testTag(tab.testTag),
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (currentTab) {
                            TopLevelTab.HOME -> HomeScreen(
                                uiState = uiState,
                                onSearchChange = mainViewModel::onHomeSearchChange,
                                onCategorySelected = mainViewModel::selectCategory,
                                onLoadMore = mainViewModel::loadMoreHomeItems,
                                onOpenItem = openItem,
                                onOpenExternal = openExternal,
                                onToggleFavorite = mainViewModel::toggleFavorite,
                                onToggleWatchLater = mainViewModel::toggleWatchLater,
                                onToggleCompleted = mainViewModel::toggleCompleted,
                                onDismissItem = mainViewModel::dismissRecommendation,
                                onDownload = requestDownload,
                                onAddToPlaylist = mainViewModel::addItemToPlaylist,
                                onDeleteItem = mainViewModel::deleteItem,
                                onOpenAddSheet = { showAddSheet = true },
                                onOpenDiscover = { currentTab = TopLevelTab.DISCOVER },
                                onRetrySync = mainViewModel::retryBuiltInSync,
                                onOpenInbox = {
                                    libraryInitialSection = LibrarySection.INBOX
                                    currentTab = TopLevelTab.LIBRARY
                                },
                                onOpenSettings = { showSettingsSheet = true },
                                onOpenSessionSetup = { showSessionSetup = true },
                                onTogglePauseSession = mainViewModel::togglePauseSession,
                                onEndSession = mainViewModel::endSession,
                            )

                            TopLevelTab.DISCOVER -> DiscoverScreen(
                                uiState = uiState,
                                onSourceFilterSelected = mainViewModel::selectDiscoverSource,
                                onSearchChange = mainViewModel::onDiscoverSearchChange,
                                onSelectArea = mainViewModel::selectDiscoverArea,
                                onSelectTopic = mainViewModel::selectDiscoverTopic,
                                onProbeUrlChange = mainViewModel::onProbeUrlChange,
                                onInspectUrl = mainViewModel::inspectUrl,
                                onSaveProbedStream = { probe ->
                                    mainViewModel.addDirectStream(
                                        url = probe.resolvedUrl,
                                        title = null,
                                        creator = null,
                                        category = CurioCategories.FOR_YOU,
                                    )
                                },
                                onOpenItem = openItem,
                                onPlayAll = { queue ->
                                    val first = queue.firstOrNull() ?: return@DiscoverScreen
                                    activePlayback = ActivePlaybackRequest(
                                        item = first,
                                        queue = queue,
                                        offlinePath = uiState.completedDownloadsMap[first.id],
                                    )
                                },
                                onAddFeedSource = mainViewModel::addFeedSource,
                                onSyncFeed = mainViewModel::syncFeed,
                                onDeleteFeed = mainViewModel::removeFeedSource,
                                onToggleFeedEnabled = mainViewModel::toggleFeedEnabled,
                                onConfigureHackerTubeUrl = mainViewModel::configureBuiltInHackerTubeUrl,
                                onRefreshBuiltIn = mainViewModel::retryBuiltInSync,
                                onImportFullDataset = mainViewModel::importFullDataset,
                            )

                            TopLevelTab.LIBRARY -> LibraryScreen(
                                uiState = uiState,
                                initialSection = libraryInitialSection,
                                onOpenItem = openItem,
                                onOpenExternal = openExternal,
                                onToggleFavorite = mainViewModel::toggleFavorite,
                                onToggleWatchLater = mainViewModel::toggleWatchLater,
                                onToggleCompleted = mainViewModel::toggleCompleted,
                                onDismissItem = mainViewModel::dismissRecommendation,
                                onDownload = requestDownload,
                                onAddToPlaylist = mainViewModel::addItemToPlaylist,
                                onDeleteItem = mainViewModel::deleteItem,
                                onDismissInbox = mainViewModel::dismissInbox,
                                onUpdateNote = mainViewModel::updateNote,
                                onCreatePlaylist = mainViewModel::createPlaylist,
                                onDeletePlaylist = mainViewModel::deletePlaylist,
                                onClearHistory = mainViewModel::clearHistory,
                            )

                            TopLevelTab.DOWNLOADS -> DownloadsScreen(
                                downloads = uiState.downloads,
                                availableStorageBytes = uiState.availableStorageBytes,
                                onPause = mainViewModel::pauseDownload,
                                onResume = mainViewModel::resumeDownload,
                                onDelete = mainViewModel::deleteDownload,
                                onPlayOffline = { task ->
                                    val item = uiState.allItems.firstOrNull { it.id == task.contentId }
                                    if (item != null) {
                                        activePlayback = ActivePlaybackRequest(
                                            item = item,
                                            queue = listOf(item),
                                            offlinePath = task.localFilePath,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        if (showAddSheet) {
            AddVideoSheet(
                isAddingStream = uiState.isAddingStream,
                errorMessage = uiState.errorMessage,
                onDismiss = { showAddSheet = false },
                onPickLocalVideo = {
                    videoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly),
                    )
                },
                onAddStreamUrl = { url, title, creator ->
                    mainViewModel.addDirectStream(
                        url = url,
                        title = title,
                        creator = creator,
                        category = CurioCategories.FOR_YOU,
                        onDone = { showAddSheet = false },
                    )
                },
            )
        }

        if (showSettingsSheet) {
            SettingsSheet(
                preferences = uiState.preferences,
                recommendationSignals = uiState.recommendationSignals,
                onDismiss = { showSettingsSheet = false },
                onThemeChange = mainViewModel::setThemePreference,
                onSpeedChange = mainViewModel::setDefaultSpeed,
                onAutoplayChange = mainViewModel::setAutoplayNext,
                onHideShortFormChange = mainViewModel::setHideShortForm,
                onGesturesChange = mainViewModel::setGesturesEnabled,
                onSessionMinutesChange = mainViewModel::setDefaultSessionMinutes,
                onResetPersonalization = mainViewModel::resetPersonalization,
            )
        }

        if (showSessionSetup) {
            SessionSetupSheet(
                defaultMinutes = uiState.preferences.defaultSessionMinutes,
                onDismiss = { showSessionSetup = false },
                onStart = { goal, topic, minutes ->
                    showSessionSetup = false
                    mainViewModel.startSession(goal, topic, minutes)
                },
            )
        }

        uiState.lastSessionSummary?.let { summary ->
            SessionSummaryDialog(
                summary = summary,
                onDismiss = mainViewModel::dismissSessionSummary,
            )
        }
    }
}
