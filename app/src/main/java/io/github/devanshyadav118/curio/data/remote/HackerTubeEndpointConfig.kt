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

/**
 * Runtime/build-time endpoint configuration for HackerTube.
 * Defaults point to the real official website and published ODC-By 1.0 archive;
 * users never need to paste a URL to populate the app.
 */
data class HackerTubeEndpointConfig(
    val apiBaseUrl: String = BuiltInSources.DEFAULT_API_BASE_URL,
    val datasetUrl: String? = BuiltInSources.DEFAULT_DATASET_ZIP_URL,
) {
    val normalizedApiBaseUrl: String
        get() = apiBaseUrl.trim().trimEnd('/').ifBlank { BuiltInSources.DEFAULT_API_BASE_URL }

    val normalizedUrl: String?
        get() = datasetUrl?.trim()?.takeIf { it.isNotEmpty() }
}
