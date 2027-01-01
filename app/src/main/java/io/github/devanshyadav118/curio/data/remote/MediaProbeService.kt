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

package io.github.devanshyadav118.curio.data.remote

data class MediaProbeResult(
    val resolvedUrl: String,
    val httpStatusCode: Int,
    val mimeType: String?,
    val contentLengthBytes: Long?,
    val isSuccessful: Boolean,
)

/**
 * Replaceable service interface for inspecting a remote stream URL off the main thread.
 */
interface MediaProbeService {
    suspend fun probe(url: String): Result<MediaProbeResult>
}
