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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.devanshyadav118.curio.R
import io.github.devanshyadav118.curio.model.DownloadStatus
import io.github.devanshyadav118.curio.model.DownloadTask
import io.github.devanshyadav118.curio.ui.components.EmptyStateView
import io.github.devanshyadav118.curio.ui.components.Formatters

@Composable
fun DownloadsScreen(
    downloads: List<DownloadTask>,
    availableStorageBytes: Long?,
    onPause: (String) -> Unit,
    onResume: (DownloadTask) -> Unit,
    onDelete: (String) -> Unit,
    onPlayOffline: (DownloadTask) -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = downloads.filter { it.status == DownloadStatus.RUNNING }
    val queued = downloads.filter { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.PAUSED }
    val completed = downloads.filter { it.status == DownloadStatus.COMPLETED }
    val failed = downloads.filter { it.status == DownloadStatus.FAILED }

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
                    .padding(top = 12.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.downloads_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                // Real free device storage via StatFs
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        val freeLabel = Formatters.formatBytes(availableStorageBytes)
                        Text(
                            text = if (freeLabel != null) {
                                stringResource(R.string.downloads_storage_free, freeLabel)
                            } else {
                                stringResource(R.string.downloads_storage_unknown)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            if (downloads.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyStateView(
                        title = stringResource(R.string.downloads_empty_title),
                        body = null,
                        icon = Icons.Rounded.Download,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (active.isNotEmpty()) {
                        item { SectionHeader(stringResource(R.string.downloads_section_active)) }
                        items(active, key = { it.contentId }) { task ->
                            DownloadTaskRow(task, onPause, onResume, onDelete, onPlayOffline)
                        }
                    }
                    if (queued.isNotEmpty()) {
                        item { SectionHeader(stringResource(R.string.downloads_section_queued)) }
                        items(queued, key = { it.contentId }) { task ->
                            DownloadTaskRow(task, onPause, onResume, onDelete, onPlayOffline)
                        }
                    }
                    if (completed.isNotEmpty()) {
                        item { SectionHeader(stringResource(R.string.downloads_section_completed)) }
                        items(completed, key = { it.contentId }) { task ->
                            DownloadTaskRow(task, onPause, onResume, onDelete, onPlayOffline)
                        }
                    }
                    if (failed.isNotEmpty()) {
                        item { SectionHeader(stringResource(R.string.downloads_section_failed)) }
                        items(failed, key = { it.contentId }) { task ->
                            DownloadTaskRow(task, onPause, onResume, onDelete, onPlayOffline)
                        }
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp),
    )
}

@Composable
private fun DownloadTaskRow(
    task: DownloadTask,
    onPause: (String) -> Unit,
    onResume: (DownloadTask) -> Unit,
    onDelete: (String) -> Unit,
    onPlayOffline: (DownloadTask) -> Unit,
) {
    val downloadedText = Formatters.formatBytes(task.bytesDownloaded) ?: "0 B"
    val totalText = Formatters.formatBytes(task.totalBytes)
    val isAdaptive = task.downloadKind == io.github.devanshyadav118.curio.model.DownloadKind.ADAPTIVE_MEDIA3
    val formatLabel = Formatters.shortFormatLabel(task.mimeType, task.streamUrl)
        ?: if (isAdaptive) stringResource(R.string.downloads_kind_adaptive) else null
    val statusText = when (task.status) {
        DownloadStatus.QUEUED -> stringResource(R.string.downloads_status_queued)
        DownloadStatus.RUNNING -> {
            val pct = task.progressPercent
            if (pct != null && pct >= 0f) {
                "${stringResource(R.string.downloads_status_running)} ${pct.toInt()}%"
            } else {
                stringResource(R.string.downloads_status_running)
            }
        }
        DownloadStatus.PAUSED -> stringResource(R.string.downloads_status_paused)
        DownloadStatus.COMPLETED -> if (isAdaptive) {
            stringResource(R.string.downloads_status_completed_adaptive)
        } else {
            stringResource(R.string.downloads_status_completed)
        }
        DownloadStatus.FAILED -> task.errorMessage ?: stringResource(R.string.downloads_status_failed)
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 10.dp, end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = buildList {
                        add(task.sourceName)
                        if (formatLabel != null) add(formatLabel)
                        if (totalText != null) add("$downloadedText / $totalText") else add(downloadedText)
                    }.joinToString(" • ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (task.status == DownloadStatus.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else if (task.status == DownloadStatus.COMPLETED) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                when (task.status) {
                    DownloadStatus.RUNNING -> IconButton(
                        onClick = { onPause(task.contentId) },
                        modifier = Modifier.testTag("download_pause_${task.contentId}"),
                    ) {
                        Icon(Icons.Rounded.Pause, contentDescription = stringResource(R.string.action_pause))
                    }
                    DownloadStatus.PAUSED, DownloadStatus.FAILED -> IconButton(
                        onClick = { onResume(task) },
                        modifier = Modifier.testTag("download_resume_${task.contentId}"),
                    ) {
                        Icon(
                            if (task.status == DownloadStatus.FAILED) Icons.Rounded.Refresh else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.action_resume),
                        )
                    }
                    DownloadStatus.COMPLETED -> IconButton(
                        onClick = { onPlayOffline(task) },
                        modifier = Modifier.testTag("download_play_${task.contentId}"),
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.action_play),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    DownloadStatus.QUEUED -> Unit
                }
                IconButton(
                    onClick = { onDelete(task.contentId) },
                    modifier = Modifier.testTag("download_delete_${task.contentId}"),
                ) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (task.status == DownloadStatus.RUNNING || task.status == DownloadStatus.PAUSED) {
                val p = task.progressFraction
                if (p != null) {
                    LinearProgressIndicator(
                        progress = { p },
                        modifier = Modifier.fillMaxWidth().padding(end = 10.dp),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(end = 10.dp))
                }
            }
        }
    }
}
