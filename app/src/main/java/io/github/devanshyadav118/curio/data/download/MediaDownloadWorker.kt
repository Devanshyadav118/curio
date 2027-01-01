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
import android.os.StatFs
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import io.github.devanshyadav118.curio.di.DownloadWorkerEntryPoint
import io.github.devanshyadav118.curio.model.DownloadStatus
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

/**
 * WorkManager worker downloading permitted direct media streams / RSS enclosures
 * into app-private external files storage (zero broad storage permissions required).
 * Supports HTTP Range resume when the server advertises partial content.
 */
class MediaDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val contentId = inputData.getString(KEY_CONTENT_ID) ?: return@withContext Result.failure()
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            DownloadWorkerEntryPoint::class.java,
        )
        val downloadDao = entryPoint.database().downloadDao()
        val task = downloadDao.getByContentId(contentId) ?: return@withContext Result.failure()

        if (io.github.devanshyadav118.curio.model.isAdaptiveStreamMedia(task.streamUrl, task.mimeType)) {
            downloadDao.updateStatus(
                contentId = contentId,
                status = DownloadStatus.FAILED.storageKey,
                bytesDownloaded = task.bytesDownloaded,
                totalBytes = task.totalBytes,
                localFilePath = task.localFilePath,
                errorMessage = "Adaptive HLS/DASH streams are handled by Curio's Media3 DownloadService.",
                updatedAt = System.currentTimeMillis(),
            )
            return@withContext Result.failure()
        }

        val downloadDir = File(
            applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: applicationContext.filesDir,
            "curio_media",
        ).apply { mkdirs() }

        val ext = guessExtension(task.mimeType, task.streamUrl)
        val outputFile = File(downloadDir, "${contentId}.$ext")
        val existingBytes = if (outputFile.exists()) outputFile.length() else 0L

        downloadDao.updateStatus(
            contentId = contentId,
            status = DownloadStatus.RUNNING.storageKey,
            bytesDownloaded = existingBytes,
            totalBytes = task.totalBytes,
            localFilePath = outputFile.absolutePath,
            errorMessage = null,
            updatedAt = System.currentTimeMillis(),
        )

        val requestBuilder = Request.Builder().url(task.streamUrl).get()
        if (existingBytes > 0L) {
            requestBuilder.header("Range", "bytes=$existingBytes-")
        }

        try {
            entryPoint.okHttpClient().newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful && response.code != 416) {
                    downloadDao.updateStatus(
                        contentId = contentId,
                        status = DownloadStatus.FAILED.storageKey,
                        bytesDownloaded = existingBytes,
                        totalBytes = task.totalBytes,
                        localFilePath = outputFile.absolutePath,
                        errorMessage = "Server returned HTTP ${response.code}",
                        updatedAt = System.currentTimeMillis(),
                    )
                    return@withContext Result.failure()
                }

                if (response.code == 416) {
                    downloadDao.updateStatus(
                        contentId = contentId,
                        status = DownloadStatus.COMPLETED.storageKey,
                        bytesDownloaded = existingBytes,
                        totalBytes = existingBytes,
                        localFilePath = outputFile.absolutePath,
                        errorMessage = null,
                        updatedAt = System.currentTimeMillis(),
                    )
                    return@withContext Result.success()
                }

                val body = response.body ?: return@withContext Result.failure()
                val isResumed = response.code == 206 && existingBytes > 0L
                val totalBytes = if (isResumed) {
                    response.header("Content-Range")?.substringAfter('/', "")?.toLongOrNull()
                        ?: (existingBytes + body.contentLength().coerceAtLeast(0L)).takeIf { it > 0L }
                } else {
                    body.contentLength().takeIf { it > 0L }
                }

                var downloaded = if (isResumed) existingBytes else 0L
                var lastReportMs = 0L

                FileOutputStream(outputFile, isResumed).use { fos ->
                    body.byteStream().use { input ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            if (isStopped) {
                                downloadDao.updateStatus(
                                    contentId = contentId,
                                    status = DownloadStatus.PAUSED.storageKey,
                                    bytesDownloaded = downloaded,
                                    totalBytes = totalBytes,
                                    localFilePath = outputFile.absolutePath,
                                    errorMessage = null,
                                    updatedAt = System.currentTimeMillis(),
                                )
                                return@withContext Result.retry()
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            fos.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs > 400L) {
                                lastReportMs = now
                                downloadDao.updateStatus(
                                    contentId = contentId,
                                    status = DownloadStatus.RUNNING.storageKey,
                                    bytesDownloaded = downloaded,
                                    totalBytes = totalBytes,
                                    localFilePath = outputFile.absolutePath,
                                    errorMessage = null,
                                    updatedAt = now,
                                )
                            }
                        }
                    }
                }

                downloadDao.updateStatus(
                    contentId = contentId,
                    status = DownloadStatus.COMPLETED.storageKey,
                    bytesDownloaded = downloaded,
                    totalBytes = totalBytes ?: downloaded,
                    localFilePath = outputFile.absolutePath,
                    errorMessage = null,
                    updatedAt = System.currentTimeMillis(),
                )
                Result.success()
            }
        } catch (e: Exception) {
            downloadDao.updateStatus(
                contentId = contentId,
                status = if (isStopped) DownloadStatus.PAUSED.storageKey else DownloadStatus.FAILED.storageKey,
                bytesDownloaded = if (outputFile.exists()) outputFile.length() else existingBytes,
                totalBytes = task.totalBytes,
                localFilePath = outputFile.absolutePath,
                errorMessage = if (isStopped) null else (e.localizedMessage ?: "Download failed"),
                updatedAt = System.currentTimeMillis(),
            )
            Result.failure()
        }
    }

    companion object {
        const val KEY_CONTENT_ID = "content_id"

        fun workNameFor(contentId: String): String = "curio_download_$contentId"

        fun availableStorageBytes(context: Context): Long? {
            return try {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                val stat = StatFs(dir.absolutePath)
                stat.availableBytes
            } catch (_: Exception) {
                null
            }
        }

        private fun guessExtension(mimeType: String?, url: String): String {
            val cleanUrl = url.substringBefore('?').substringBefore('#').lowercase()
            return when {
                cleanUrl.endsWith(".mp4") || mimeType?.contains("mp4") == true -> "mp4"
                cleanUrl.endsWith(".webm") || mimeType?.contains("webm") == true -> "webm"
                cleanUrl.endsWith(".mp3") || mimeType?.contains("mpeg") == true -> "mp3"
                cleanUrl.endsWith(".m4a") || mimeType?.contains("mp4a") == true -> "m4a"
                cleanUrl.endsWith(".ogg") || mimeType?.contains("ogg") == true -> "ogg"
                else -> "bin"
            }
        }
    }
}
