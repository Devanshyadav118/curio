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

package io.github.devanshyadav118.curio.model

enum class DownloadStatus(val storageKey: String) {
    QUEUED("queued"),
    RUNNING("running"),
    PAUSED("paused"),
    COMPLETED("completed"),
    FAILED("failed");

    companion object {
        fun fromStorageKey(key: String): DownloadStatus =
            entries.firstOrNull { it.storageKey == key } ?: QUEUED
    }
}

enum class DownloadKind(val storageKey: String) {
    PROGRESSIVE_HTTP("progressive_http"),
    ADAPTIVE_MEDIA3("adaptive_media3");

    companion object {
        fun fromStorageKey(key: String?): DownloadKind =
            entries.firstOrNull { it.storageKey == key } ?: PROGRESSIVE_HTTP
    }
}

data class DownloadTask(
    val contentId: String,
    val title: String,
    val sourceName: String,
    val streamUrl: String,
    val mimeType: String? = null,
    val localFilePath: String? = null,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long? = null,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val errorMessage: String? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val downloadKind: DownloadKind = DownloadKind.PROGRESSIVE_HTTP,
    val progressPercent: Float? = null,
) {
    val progressFraction: Float?
        get() {
            val pct = progressPercent
            if (pct != null && pct >= 0f) {
                return (pct / 100f).coerceIn(0f, 1f)
            }
            val total = totalBytes ?: return null
            if (total <= 0L) return null
            return (bytesDownloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
}

data class Playlist(
    val id: String,
    val name: String,
    val description: String? = null,
    val createdAtEpochMs: Long,
    val itemCount: Int = 0,
)

enum class SessionGoal(val label: String) {
    LEARN_NEW("Learn something new"),
    TECH_CATCHUP("Catch up on technology"),
    EXPLORE_SCIENCE("Explore a topic"),
    WATCH_SAVED("Watch saved content"),
    READ_SAVED("Review inbox links"),
}

data class ActiveSession(
    val goal: SessionGoal,
    val topic: String,
    val targetDurationMinutes: Int,
    val queueIds: List<String>,
    val elapsedSeconds: Int = 0,
    val isPaused: Boolean = false,
    val startedAtEpochMs: Long,
    val completedIds: Set<String> = emptySet(),
    val savedIds: Set<String> = emptySet(),
) {
    val remainingSeconds: Int
        get() = (targetDurationMinutes * 60 - elapsedSeconds).coerceAtLeast(0)
}

data class SessionSummary(
    val goal: SessionGoal,
    val topic: String,
    val elapsedSeconds: Int,
    val completedCount: Int,
    val savedCount: Int,
    val remainingCount: Int,
)

enum class ThemePreference(val storageKey: String) {
    LIGHT("light"),
    DARK("dark"),
    SYSTEM("system");

    companion object {
        fun fromStorageKey(key: String?): ThemePreference =
            entries.firstOrNull { it.storageKey == key } ?: LIGHT
    }
}

data class CurioPreferences(
    val themePreference: ThemePreference = ThemePreference.LIGHT,
    val defaultPlaybackSpeed: Float = 1.0f,
    val autoplayNext: Boolean = false,
    val hideShortForm: Boolean = true,
    val gesturesEnabled: Boolean = true,
    val defaultSessionMinutes: Int = 20,
    val preferVideoFrames: Boolean = false,
)
