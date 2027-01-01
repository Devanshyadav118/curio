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

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Scheduler
import io.github.devanshyadav118.curio.MainActivity
import io.github.devanshyadav118.curio.R
import io.github.devanshyadav118.curio.di.MediaDownloadServiceEntryPoint
import dagger.hilt.android.EntryPointAccessors

/**
 * Foreground dataSync service hosting Media3's DownloadManager for permitted adaptive
 * HLS/DASH offline downloads. Uses no boot-completed permission (returns null scheduler).
 *
 * Strictly download infrastructure — Curio retains NO parallel Media3 player UI.
 */
@OptIn(UnstableApi::class)
class CurioMediaDownloadService : DownloadService(
    AdaptiveDownloadBridge.FOREGROUND_NOTIFICATION_ID,
    DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    AdaptiveDownloadBridge.NOTIFICATION_CHANNEL_ID,
    R.string.downloads_notification_channel_name,
    R.string.downloads_notification_channel_desc,
) {
    private val entryPoint: MediaDownloadServiceEntryPoint
        get() = EntryPointAccessors.fromApplication(
            applicationContext,
            MediaDownloadServiceEntryPoint::class.java,
        )

    override fun getDownloadManager(): DownloadManager =
        entryPoint.adaptiveDownloadBridge().downloadManager

    override fun getScheduler(): Scheduler? = null

    override fun getForegroundNotification(
        downloads: MutableList<Download>,
        notMetRequirements: Int,
    ): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return entryPoint.adaptiveDownloadBridge().notificationHelper.buildProgressNotification(
            /* context = */ this,
            /* smallIcon = */ R.drawable.ic_stat_download,
            /* contentIntent = */ pendingIntent,
            /* message = */ getString(R.string.downloads_notification_progress_message),
            /* downloads = */ downloads,
            /* notMetRequirements = */ notMetRequirements,
        )
    }
}
