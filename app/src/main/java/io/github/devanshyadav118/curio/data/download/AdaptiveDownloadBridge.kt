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

package io.github.devanshyadav118.curio.data.download

import android.content.Context
import android.os.Environment
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.DatabaseProvider
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import io.github.devanshyadav118.curio.data.local.DownloadDao
import io.github.devanshyadav118.curio.model.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.Executors

/**
 * Singleton owner of Media3's offline download infrastructure (StandaloneDatabaseProvider,
 * SimpleCache, CacheDataSource.Factory, and DownloadManager) strictly for adaptive HLS/DASH
 * offline downloads — NOT a parallel player UI.
 *
 * When TeamNewPipe NewPlayer is linked via composite build, it can reuse [cacheDataSourceFactory]
 * so cached adaptive segments play offline inside NewPlayer directly.
 */
@OptIn(UnstableApi::class)
class AdaptiveDownloadBridge(
    context: Context,
    okHttpClient: OkHttpClient,
    private val downloadDao: DownloadDao,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var progressPollJob: Job? = null

    val databaseProvider: DatabaseProvider = StandaloneDatabaseProvider(context.applicationContext)

    val downloadCache: Cache = run {
        val baseDir = context.applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: context.applicationContext.filesDir
        val cacheDir = File(baseDir, CACHE_DIR_NAME).apply { mkdirs() }
        SimpleCache(cacheDir, NoOpCacheEvictor(), databaseProvider)
    }

    val cacheDataSourceFactory: CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(downloadCache)
        .setUpstreamDataSourceFactory(OkHttpDataSource.Factory(okHttpClient))
        .setCacheWriteDataSinkFactory(null)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    val downloadManager: DownloadManager = DownloadManager(
        context.applicationContext,
        databaseProvider,
        downloadCache,
        OkHttpDataSource.Factory(okHttpClient),
        Executors.newFixedThreadPool(MAX_PARALLEL_DOWNLOADS),
    ).apply {
        maxParallelDownloads = MAX_PARALLEL_DOWNLOADS
        addListener(object : DownloadManager.Listener {
            override fun onDownloadChanged(
                downloadManager: DownloadManager,
                download: Download,
                finalException: Exception?,
            ) {
                syncDownloadSnapshot(download, finalException)
                ensurePollingIfActive(downloadManager)
            }

            override fun onDownloadRemoved(
                downloadManager: DownloadManager,
                download: Download,
            ) {
                scope.launch {
                    downloadDao.deleteByContentId(download.request.id)
                }
                ensurePollingIfActive(downloadManager)
            }
        })
    }

    val notificationHelper: DownloadNotificationHelper =
        DownloadNotificationHelper(context.applicationContext, NOTIFICATION_CHANNEL_ID)

    private fun ensurePollingIfActive(manager: DownloadManager) {
        val hasActive = manager.currentDownloads.any { it.state == Download.STATE_DOWNLOADING }
        if (hasActive && progressPollJob?.isActive != true) {
            progressPollJob = scope.launch {
                while (isActive) {
                    val active = manager.currentDownloads.filter {
                        it.state == Download.STATE_DOWNLOADING
                    }
                    if (active.isEmpty()) break
                    active.forEach { syncDownloadSnapshot(it, null) }
                    delay(PROGRESS_POLL_INTERVAL_MS)
                }
            }
        }
    }

    private fun syncDownloadSnapshot(download: Download, finalException: Exception?) {
        val status = mapMedia3State(download.state)
        val error = when {
            status != DownloadStatus.FAILED -> null
            finalException != null -> finalException.localizedMessage ?: "Adaptive download failed"
            else -> failureReasonMessage(download.failureReason)
        }
        val totalBytes = download.contentLength.takeIf { it != C.LENGTH_UNSET.toLong() && it > 0L }
        val percent = when {
            status == DownloadStatus.COMPLETED -> 100f
            download.percentDownloaded != C.PERCENTAGE_UNSET.toFloat() && download.percentDownloaded >= 0f ->
                download.percentDownloaded.coerceIn(0f, 100f)
            else -> null
        }

        scope.launch {
            if (download.state == Download.STATE_REMOVING) {
                downloadDao.deleteByContentId(download.request.id)
                return@launch
            }
            downloadDao.updateStatus(
                contentId = download.request.id,
                status = status.storageKey,
                bytesDownloaded = download.bytesDownloaded.coerceAtLeast(0L),
                totalBytes = totalBytes,
                localFilePath = null,
                errorMessage = error,
                updatedAt = System.currentTimeMillis(),
                progressPercent = percent,
            )
        }
    }

    companion object {
        const val NOTIFICATION_CHANNEL_ID = "curio_adaptive_downloads"
        const val FOREGROUND_NOTIFICATION_ID = 4102
        const val PROGRESS_POLL_INTERVAL_MS = 750L
        const val MAX_PARALLEL_DOWNLOADS = 2
        const val CACHE_DIR_NAME = "curio_media3_cache"

        fun mapMedia3State(state: Int): DownloadStatus = when (state) {
            Download.STATE_COMPLETED -> DownloadStatus.COMPLETED
            Download.STATE_DOWNLOADING -> DownloadStatus.RUNNING
            Download.STATE_STOPPED -> DownloadStatus.PAUSED
            Download.STATE_FAILED -> DownloadStatus.FAILED
            Download.STATE_QUEUED,
            Download.STATE_RESTARTING,
            Download.STATE_REMOVING,
            -> DownloadStatus.QUEUED
            else -> DownloadStatus.QUEUED
        }

        fun failureReasonMessage(reason: Int): String = when (reason) {
            Download.FAILURE_REASON_UNKNOWN -> "Adaptive stream download failed."
            Download.FAILURE_REASON_NONE -> "Adaptive stream download failed."
            else -> "Adaptive stream download failed (code $reason)."
        }
    }
}
