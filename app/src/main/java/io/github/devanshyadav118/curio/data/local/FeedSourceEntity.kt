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

package io.github.devanshyadav118.curio.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "feed_sources")
data class FeedSourceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val feedUrl: String,
    val sourceType: String,
    val defaultCategory: String,
    val addedAtEpochMs: Long,
    val lastSyncedAtEpochMs: Long?,
    val lastItemCount: Int?,
    val isBuiltIn: Boolean = false,
    val isEnabled: Boolean = true,
    val etag: String? = null,
    val lastModified: String? = null,
    val lastSyncError: String? = null,
)
