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

package io.github.devanshyadav118.curio.ui.components

import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    fun formatDuration(durationMs: Long?): String? {
        if (durationMs == null || durationMs <= 0L) return null
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatTimerSeconds(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val m = safe / 60
        val s = safe % 60
        return String.format(Locale.US, "%02d:%02d", m, s)
    }

    fun formatViews(views: Long?): String? {
        if (views == null || views < 0L) return null
        return when {
            views >= 1_000_000L -> "${DecimalFormat("#.#").format(views / 1_000_000.0)}M views"
            views >= 1_000L -> "${DecimalFormat("#.#").format(views / 1_000.0)}K views"
            else -> "$views views"
        }
    }

    fun formatBytes(bytes: Long?): String? {
        if (bytes == null || bytes <= 0L) return null
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        val df = DecimalFormat("#.#")
        return when {
            bytes >= gb -> "${df.format(bytes / gb)} GB"
            bytes >= mb -> "${df.format(bytes / mb)} MB"
            bytes >= kb -> "${df.format(bytes / kb)} KB"
            else -> "$bytes B"
        }
    }

    fun formatTimestamp(epochMs: Long?): String? {
        if (epochMs == null || epochMs <= 0L) return null
        val now = System.currentTimeMillis()
        val diff = (now - epochMs).coerceAtLeast(0L)
        return when {
            diff < 60_000L -> "just now"
            diff < 3_600_000L -> "${diff / 60_000L}m ago"
            diff < 86_400_000L -> "${diff / 3_600_000L}h ago"
            diff < 604_800_000L -> "${diff / 86_400_000L}d ago"
            else -> SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(epochMs))
        }
    }

    fun shortFormatLabel(mimeType: String?, url: String?): String? {
        val mime = mimeType?.lowercase().orEmpty()
        val cleanUrl = url?.substringBefore('?')?.lowercase().orEmpty()
        return when {
            mime.contains("mpegurl") || cleanUrl.endsWith(".m3u8") -> "HLS"
            mime.contains("dash") || cleanUrl.endsWith(".mpd") -> "DASH"
            mime.contains("mp4") || cleanUrl.endsWith(".mp4") -> "MP4"
            mime.contains("webm") || cleanUrl.endsWith(".webm") -> "WebM"
            mime.contains("mpeg") || cleanUrl.endsWith(".mp3") -> "MP3"
            mime.contains("mp4a") || cleanUrl.endsWith(".m4a") -> "M4A"
            mime.startsWith("video/") -> mime.substringAfter('/').uppercase(Locale.US)
            mime.startsWith("audio/") -> mime.substringAfter('/').uppercase(Locale.US)
            else -> null
        }
    }
}
