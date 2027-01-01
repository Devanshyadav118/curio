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

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ContentItemEntity::class,
        FeedSourceEntity::class,
        PlaylistEntity::class,
        PlaylistItemCrossRef::class,
        DownloadTaskEntity::class,
        HackerTubeTopicEntity::class,
        HackerTubePlaylistEntity::class,
        HackerTubePlaylistVideoEntity::class,
        HackerTubeMentionEntity::class,
        HackerTubeRelatedEntity::class,
        VideoTopicCrossRef::class,
        DatasetImportStateEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun contentDao(): ContentDao
    abstract fun feedSourceDao(): FeedSourceDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun downloadDao(): DownloadDao
    abstract fun hackerTubeDao(): HackerTubeDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE content_items ADD COLUMN resolverKey TEXT")
                db.execSQL("ALTER TABLE content_items ADD COLUMN streamResolvedAtEpochMs INTEGER")
                db.execSQL("ALTER TABLE content_items ADD COLUMN streamExpiresAtEpochMs INTEGER")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE download_tasks ADD COLUMN downloadKind TEXT NOT NULL DEFAULT 'progressive_http'",
                )
                db.execSQL(
                    "ALTER TABLE download_tasks ADD COLUMN progressPercent REAL",
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE feed_sources ADD COLUMN isBuiltIn INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "ALTER TABLE feed_sources ADD COLUMN isEnabled INTEGER NOT NULL DEFAULT 1",
                )
                db.execSQL("ALTER TABLE feed_sources ADD COLUMN etag TEXT")
                db.execSQL("ALTER TABLE feed_sources ADD COLUMN lastModified TEXT")
                db.execSQL("ALTER TABLE feed_sources ADD COLUMN lastSyncError TEXT")
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE content_items ADD COLUMN isDismissed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE content_items ADD COLUMN recommendationScore REAL")
                db.execSQL("ALTER TABLE content_items ADD COLUMN mentionCount INTEGER")
                db.execSQL("ALTER TABLE content_items ADD COLUMN lastMentionedAtEpochMs INTEGER")
                db.execSQL("ALTER TABLE content_items ADD COLUMN whyHnLikesIt TEXT")
                db.execSQL("ALTER TABLE content_items ADD COLUMN topicsCsv TEXT")
                db.execSQL("ALTER TABLE content_items ADD COLUMN areaName TEXT")
                db.execSQL("ALTER TABLE content_items ADD COLUMN isLongForm INTEGER NOT NULL DEFAULT 0")

                db.execSQL("CREATE INDEX IF NOT EXISTS index_content_items_sourceId ON content_items(sourceId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_content_items_isDismissed ON content_items(isDismissed)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_content_items_isFavorite ON content_items(isFavorite)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_content_items_recommendationScore ON content_items(recommendationScore)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_content_items_lastMentionedAtEpochMs ON content_items(lastMentionedAtEpochMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_content_items_isLongForm ON content_items(isLongForm)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_content_items_resolverKey ON content_items(resolverKey)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS hackertube_topics (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        areaId TEXT NOT NULL,
                        areaName TEXT NOT NULL,
                        description TEXT,
                        videoCount INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_hackertube_topics_areaId ON hackertube_topics(areaId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_hackertube_topics_areaName ON hackertube_topics(areaName)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS hackertube_mentions (
                        id TEXT NOT NULL PRIMARY KEY,
                        videoId TEXT NOT NULL,
                        stance TEXT,
                        quote TEXT,
                        commentText TEXT,
                        author TEXT,
                        hnUrl TEXT,
                        mentionedAtEpochMs INTEGER
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_hackertube_mentions_videoId ON hackertube_mentions(videoId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_hackertube_mentions_mentionedAtEpochMs ON hackertube_mentions(mentionedAtEpochMs)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS hackertube_related (
                        videoId TEXT NOT NULL,
                        relatedVideoId TEXT NOT NULL,
                        score REAL,
                        rankOrder INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(videoId, relatedVideoId)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_hackertube_related_videoId ON hackertube_related(videoId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_hackertube_related_relatedVideoId ON hackertube_related(relatedVideoId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS video_topics (
                        videoId TEXT NOT NULL,
                        topicId TEXT NOT NULL,
                        PRIMARY KEY(videoId, topicId)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_video_topics_topicId ON video_topics(topicId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS dataset_import_state (
                        sourceId TEXT NOT NULL PRIMARY KEY,
                        status TEXT NOT NULL,
                        phase TEXT,
                        progressPercent INTEGER NOT NULL,
                        bytesDownloaded INTEGER NOT NULL,
                        totalBytes INTEGER,
                        videosImported INTEGER NOT NULL,
                        mentionsImported INTEGER NOT NULL,
                        topicsImported INTEGER NOT NULL,
                        relatedImported INTEGER NOT NULL,
                        lastEtag TEXT,
                        lastModified TEXT,
                        lastCompletedAtEpochMs INTEGER,
                        lastError TEXT,
                        activeBackend TEXT
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE content_items ADD COLUMN reason TEXT")
                db.execSQL("ALTER TABLE content_items ADD COLUMN contentTypeLabel TEXT")
                db.execSQL("ALTER TABLE content_items ADD COLUMN level TEXT")
                db.execSQL("ALTER TABLE content_items ADD COLUMN shelfLife TEXT")
                db.execSQL("ALTER TABLE content_items ADD COLUMN likesCount INTEGER")
                db.execSQL("ALTER TABLE content_items ADD COLUMN recommendersCount INTEGER")
                db.execSQL("ALTER TABLE content_items ADD COLUMN recMonths INTEGER")
                db.execSQL("ALTER TABLE content_items ADD COLUMN firstRecYear TEXT")
                db.execSQL("ALTER TABLE content_items ADD COLUMN lastRecYear TEXT")
                db.execSQL("ALTER TABLE content_items ADD COLUMN quoteText TEXT")

                db.execSQL("ALTER TABLE hackertube_topics ADD COLUMN areaCount INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE dataset_import_state ADD COLUMN manifestGenerated TEXT")
                db.execSQL("ALTER TABLE dataset_import_state ADD COLUMN manifestVideos INTEGER")
                db.execSQL("ALTER TABLE dataset_import_state ADD COLUMN manifestMentions INTEGER")
                db.execSQL("ALTER TABLE dataset_import_state ADD COLUMN manifestZipBytes INTEGER")
                db.execSQL("ALTER TABLE dataset_import_state ADD COLUMN newlyAddedVideos INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS hackertube_playlists (
                        slug TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        pitch TEXT NOT NULL,
                        intro TEXT NOT NULL DEFAULT '',
                        tier TEXT NOT NULL DEFAULT 'deep',
                        kind TEXT,
                        minutes INTEGER NOT NULL DEFAULT 0,
                        videoCount INTEGER NOT NULL DEFAULT 0,
                        coverVideoIdsCsv TEXT NOT NULL DEFAULT '',
                        sortOrder INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_hackertube_playlists_tier ON hackertube_playlists(tier)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_hackertube_playlists_sortOrder ON hackertube_playlists(sortOrder)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS hackertube_playlist_videos (
                        playlistSlug TEXT NOT NULL,
                        videoId TEXT NOT NULL,
                        position INTEGER NOT NULL,
                        note TEXT,
                        PRIMARY KEY(playlistSlug, videoId)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_hackertube_playlist_videos_playlistSlug ON hackertube_playlist_videos(playlistSlug)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_hackertube_playlist_videos_position ON hackertube_playlist_videos(position)")
            }
        }
    }
}

