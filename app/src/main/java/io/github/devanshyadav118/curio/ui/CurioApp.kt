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

package io.github.devanshyadav118.curio.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import io.github.devanshyadav118.curio.data.player.CurioPlayerCoordinator
import io.github.devanshyadav118.curio.data.player.PlayerOverlayMode
import io.github.devanshyadav118.curio.model.ContentItem
import io.github.devanshyadav118.curio.model.CurioCategories
import io.github.devanshyadav118.curio.model.ThemePreference
import io.github.devanshyadav118.curio.ui.components.AddVideoSheet
import io.github.devanshyadav118.curio.ui.components.CurioMiniPlayerBar
import io.github.devanshyadav118.curio.ui.components.ManualCookieOverrideDialog
import io.github.devanshyadav118.curio.ui.components.SessionSetupSheet
import io.github.devanshyadav118.curio.ui.components.SessionSummaryDialog
import io.github.devanshyadav118.curio.ui.components.SettingsSheet
import io.github.devanshyadav118.curio.ui.components.YouTubeAuthSheet
import io.github.devanshyadav118.curio.ui.components.YouTubeWebViewLoginDialog
import io.github.devanshyadav118.curio.ui.navigation.TopLevelTab
import io.github.devanshyadav118.curio.ui.screens.DiscoverScreen
import io.github.devanshyadav118.curio.ui.screens.DownloadsScreen
import io.github.devanshyadav118.curio.ui.screens.HomeScreen
import io.github.devanshyadav118.curio.ui.screens.LibraryScreen
import io.github.devanshyadav118.curio.ui.screens.LibrarySection
import io.github.devanshyadav118.curio.ui.screens.NewPlayerHostScreen
import io.github.devanshyadav118.curio.ui.theme.CurioTheme
import io.github.devanshyadav118.curio.ui.viewmodel.CurioMainViewModel
import net.newpipe.newplayer.uiModel.NewPlayerViewModelImpl

@OptIn(UnstableApi::class)
@Composable
fun CurioApp(
    newPlayerViewModel: NewPlayerViewModelImpl,
    playerCoordinator: CurioPlayerCoordinator,
    pendingSharedText: String?,
    onSharedTextConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val mainViewModel: CurioMainViewModel = viewModel()

    val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
    val playerState by playerCoordinator.state.collectAsStateWithLifecycle()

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
    var showYouTubeAuthSheet by rememberSaveable { mutableStateOf(false) }
    var showYouTubeWebViewDialog by rememberSaveable { mutableStateOf(false) }
    var showYouTubeOverrideDialog by rememberSaveable { mutableStateOf(false) }
    var retryActivePlaybackAfterAuth by rememberSaveable { mutableStateOf(false) }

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
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(intent)
        } catch (_: Exception) {
            // Safe no-op if no browser/app handles URL
        }
    }

    var pendingDownloadItem by remember { mutableStateOf<ContentItem?>(null) }
    var pendingPlaybackRequest by remember { mutableStateOf<Pair<ContentItem, List<ContentItem>>?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        val pendingDl = pendingDownloadItem
        pendingDownloadItem = null
        if (pendingDl != null) {
            mainViewModel.enqueueDownload(pendingDl)
        }
        val pendingPlay = pendingPlaybackRequest
        pendingPlaybackRequest = null
        if (pendingPlay != null) {
            playerCoordinator.openOrExpand(pendingPlay.first, pendingPlay.second)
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

    val openQueue: (ContentItem, List<ContentItem>) -> Unit = { item, queue ->
        val needsNotificationPrompt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        if (needsNotificationPrompt && playerState.activeItemId == null) {
            pendingPlaybackRequest = item to queue
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            playerCoordinator.openOrExpand(item, queue)
        }
    }

    val openItem: (ContentItem) -> Unit = { item ->
        openQueue(item, listOf(item))
    }

    val activeItem = remember(playerState.activeItemId, uiState.allItems) {
        val id = playerState.activeItemId ?: return@remember null
        uiState.allItems.firstOrNull { it.id == id }
    }
    val activeQueue = remember(playerState.queueIds, uiState.allItems) {
        val map = uiState.allItems.associateBy { it.id }
        playerState.queueIds.mapNotNull { map[it] }
    }

    CurioTheme(darkTheme = isDark) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Persistent four-tab shell (never torn down when player expands or collapses)
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp
                val showMiniBar = playerState.overlayMode == PlayerOverlayMode.MINI && activeItem != null

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        Column {
                            if (showMiniBar && !useRail && activeItem != null) {
                                CurioMiniPlayerBar(
                                    item = activeItem,
                                    playerState = playerState,
                                    onExpand = playerCoordinator::expandFromMini,
                                    onTogglePlayPause = playerCoordinator::togglePlayPause,
                                    onClose = playerCoordinator::closeAndStop,
                                    preferVideoFrames = uiState.preferences.preferVideoFrames,
                                )
                            }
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

                        Column(modifier = Modifier.weight(1f)) {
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
                                        onRefreshHome = mainViewModel::refreshHomeRecommendations,
                                        onOpenInbox = {
                                            libraryInitialSection = LibrarySection.INBOX
                                            currentTab = TopLevelTab.LIBRARY
                                        },
                                        onOpenSettings = { showSettingsSheet = true },
                                        onOpenYouTubeAccount = {
                                            retryActivePlaybackAfterAuth = false
                                            showYouTubeAuthSheet = true
                                        },
                                        onOpenSessionSetup = { showSessionSetup = true },
                                        onTogglePauseSession = mainViewModel::togglePauseSession,
                                        onEndSession = mainViewModel::endSession,
                                        onHomeFiltersChange = mainViewModel::updateHomeFilters,
                                    )

                                    TopLevelTab.DISCOVER -> DiscoverScreen(
                                        uiState = uiState,
                                        onSourceFilterSelected = mainViewModel::selectDiscoverSource,
                                        onSearchChange = mainViewModel::onDiscoverSearchChange,
                                        onSelectArea = mainViewModel::selectDiscoverArea,
                                        onSelectTopic = mainViewModel::selectDiscoverTopic,
                                        onOpenCategories = mainViewModel::openDiscoverCategories,
                                        onOpenPlaylists = mainViewModel::openDiscoverPlaylists,
                                        onOpenAreaDetail = mainViewModel::openDiscoverArea,
                                        onLoadMoreDiscover = mainViewModel::loadMoreDiscoverList,
                                        onNavigateBack = { mainViewModel.popDiscoverRoute() },
                                        onOpenHomeCollection = { category ->
                                            mainViewModel.selectCategory(category)
                                            currentTab = TopLevelTab.HOME
                                        },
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
                                            openQueue(first, queue)
                                        },
                                        onAddFeedSource = mainViewModel::addFeedSource,
                                        onSyncFeed = mainViewModel::syncFeed,
                                        onDeleteFeed = mainViewModel::removeFeedSource,
                                        onToggleFeedEnabled = mainViewModel::toggleFeedEnabled,
                                        onConfigureHackerTubeUrl = mainViewModel::configureBuiltInHackerTubeUrl,
                                        onRefreshBuiltIn = mainViewModel::retryBuiltInSync,
                                        onCheckCatalogUpdates = { mainViewModel.checkCatalogUpdates(forceDownload = false) },
                                        onToggleFavorite = mainViewModel::toggleFavorite,
                                        onToggleWatchLater = mainViewModel::toggleWatchLater,
                                        onToggleCompleted = mainViewModel::toggleCompleted,
                                        onDismissItem = mainViewModel::dismissRecommendation,
                                        onDownload = requestDownload,
                                        onAddToPlaylist = mainViewModel::addItemToPlaylist,
                                        onDeleteItem = mainViewModel::deleteItem,
                                        onOpenExternal = openExternal,
                                        onDiscoverFiltersChange = mainViewModel::updateDiscoverFilters,
                                        onOpenCuratedPlaylist = mainViewModel::openCuratedPlaylist,
                                        onOpenQueue = openQueue,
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
                                        onPlayAll = { queue ->
                                            queue.firstOrNull()?.let { first -> openQueue(first, queue) }
                                        },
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
                                                openItem(item)
                                            }
                                        },
                                    )
                                }
                            }
                            if (showMiniBar && useRail && activeItem != null) {
                                CurioMiniPlayerBar(
                                    item = activeItem,
                                    playerState = playerState,
                                    onExpand = playerCoordinator::expandFromMini,
                                    onTogglePlayPause = playerCoordinator::togglePlayPause,
                                    onClose = playerCoordinator::closeAndStop,
                                    preferVideoFrames = uiState.preferences.preferVideoFrames,
                                )
                            }
                        }
                    }
                }
            }

            // Single persistent NewPlayer overlay slot (mounted ONLY when EXPANDED so Activity
            // orientation/system bars remain untouched during Mini browsing; singleton NewPlayerImpl
            // and NewPlayerService stay alive continuously across collapse & tab switches).
            AnimatedVisibility(
                visible = playerState.overlayMode == PlayerOverlayMode.EXPANDED && activeItem != null,
                enter = slideInVertically(initialOffsetY = { it / 4 }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it / 4 }) + fadeOut(),
            ) {
                val item = activeItem ?: return@AnimatedVisibility
                val videoKey = remember(item.id, item.resolverKey, item.canonicalUrl) {
                    item.resolverKey
                        ?: item.canonicalUrl.substringAfter("v=", "").substringBefore("&").ifBlank { item.id }
                }
                val mentions by remember(videoKey) {
                    mainViewModel.observeMentionsForVideo(videoKey)
                }.collectAsStateWithLifecycle(initialValue = emptyList())
                val relatedItems by remember(item.id, videoKey) {
                    mainViewModel.observeRelatedForVideo(item.id, videoKey)
                }.collectAsStateWithLifecycle(initialValue = emptyList())

                LaunchedEffect(item.id) {
                    mainViewModel.refreshVideoDetail(item)
                }

                NewPlayerHostScreen(
                    item = item,
                    playerState = playerState,
                    newPlayerViewModel = newPlayerViewModel,
                    queue = activeQueue,
                    mentions = mentions,
                    relatedItems = relatedItems,
                    onCollapseToMini = playerCoordinator::collapseToMini,
                    onRetryStream = playerCoordinator::retryCurrent,
                    onOpenExternal = openExternal,
                    onToggleFavorite = mainViewModel::toggleFavorite,
                    onToggleWatchLater = mainViewModel::toggleWatchLater,
                    onToggleCompleted = mainViewModel::toggleCompleted,
                    onDismiss = { dismissed ->
                        mainViewModel.dismissRecommendation(dismissed)
                        playerCoordinator.closeAndStop()
                    },
                    onDownload = requestDownload,
                    onSelectQueueItem = { next ->
                        playerCoordinator.openOrExpand(next, activeQueue.ifEmpty { listOf(next) })
                    },
                    onOpenRelated = { related ->
                        playerCoordinator.openOrExpand(related, listOf(related))
                    },
                    onTopicClick = { label ->
                        playerCoordinator.collapseToMini()
                        currentTab = TopLevelTab.DISCOVER
                        mainViewModel.filterByChipLabel(label)
                    },
                    onNextTrack = { playerCoordinator.skipToNext() },
                    onDismissError = playerCoordinator::dismissPlaybackError,
                    onOpenYouTubeAuth = {
                        retryActivePlaybackAfterAuth = true
                        showYouTubeAuthSheet = true
                    },
                    isYouTubeSignedIn = uiState.youTubeAccount.isSignedIn,
                    preferVideoFrames = uiState.preferences.preferVideoFrames,
                )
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
                importState = uiState.importState,
                isSyncingCatalog = uiState.isSyncingBuiltIn,
                onPreferVideoFramesChange = mainViewModel::setPreferVideoFrames,
                onCheckCatalogUpdates = { mainViewModel.checkCatalogUpdates(forceDownload = false) },
                youTubeAccount = uiState.youTubeAccount,
                onStartYouTubeWebViewLogin = {
                    retryActivePlaybackAfterAuth = false
                    showSettingsSheet = false
                    showYouTubeWebViewDialog = true
                },
                onOpenYouTubeCookieOverride = {
                    retryActivePlaybackAfterAuth = false
                    showSettingsSheet = false
                    showYouTubeOverrideDialog = true
                },
                onSignOutYouTube = mainViewModel::signOutYouTubeAccount,
            )
        }

        if (showYouTubeAuthSheet) {
            YouTubeAuthSheet(
                accountState = uiState.youTubeAccount,
                onDismiss = { showYouTubeAuthSheet = false },
                onStartWebViewSignIn = {
                    showYouTubeAuthSheet = false
                    showYouTubeWebViewDialog = true
                },
                onOpenCookieOverride = {
                    showYouTubeAuthSheet = false
                    showYouTubeOverrideDialog = true
                },
                onSignOutAndClear = {
                    retryActivePlaybackAfterAuth = false
                    mainViewModel.signOutYouTubeAccount()
                },
            )
        }

        if (showYouTubeWebViewDialog) {
            YouTubeWebViewLoginDialog(
                onCookiesCaptured = { cookies ->
                    val res = mainViewModel.completeYouTubeWebViewLogin(cookies)
                    if (res.isSuccess && retryActivePlaybackAfterAuth) {
                        retryActivePlaybackAfterAuth = false
                        playerCoordinator.retryCurrent(false)
                    }
                    res
                },
                onDismiss = {
                    retryActivePlaybackAfterAuth = false
                    showYouTubeWebViewDialog = false
                },
            )
        }

        if (showYouTubeOverrideDialog) {
            ManualCookieOverrideDialog(
                onSaveCookies = { cookies ->
                    val res = mainViewModel.saveYouTubeCookieOverride(cookies)
                    if (res.isSuccess && retryActivePlaybackAfterAuth) {
                        retryActivePlaybackAfterAuth = false
                        playerCoordinator.retryCurrent(false)
                    }
                    res
                },
                onDismiss = {
                    retryActivePlaybackAfterAuth = false
                    showYouTubeOverrideDialog = false
                },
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
