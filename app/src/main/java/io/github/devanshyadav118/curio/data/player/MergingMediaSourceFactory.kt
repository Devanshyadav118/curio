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

package io.github.devanshyadav118.curio.data.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.text.SubtitleParser
import net.newpipe.newplayer.exoplayer.ExoPlayerFactory
import okhttp3.OkHttpClient

/**
 * Builds a [MergingMediaSource] for [MediaItem]s tagged with [MergedStreams] (e.g., separate
 * adaptive video-only + audio-only tracks), delegating every other [MediaItem] (DASH, HLS,
 * muxed MP4/WebM, local file) directly to [delegate].
 *
 * Keeps outer mediaId/MediaMetadata on every child and places subtitle configurations
 * exclusively on child index 0 to prevent duplicate text tracks.
 */
@OptIn(UnstableApi::class)
class MergingMediaSourceFactory(
    private val delegate: MediaSource.Factory,
) : MediaSource.Factory {

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val merged = (mediaItem.localConfiguration?.tag as? MergedStreams)?.streams
        if (merged.isNullOrEmpty()) {
            return delegate.createMediaSource(mediaItem)
        }
        val children = merged.mapIndexed { index, stream ->
            val streamConfig = stream.localConfiguration
            mediaItem.buildUpon()
                .setUri(streamConfig?.uri)
                .setMimeType(streamConfig?.mimeType)
                .setTag(null)
                .apply {
                    if (index != 0) {
                        setSubtitleConfigurations(emptyList())
                    }
                }
                .build()
        }
        return MergingMediaSource(
            /* adjustPeriodTimeOffsets = */ true,
            /* clipDurations = */ true,
            *children.map(delegate::createMediaSource).toTypedArray(),
        )
    }

    override fun getSupportedTypes(): IntArray = delegate.supportedTypes

    override fun setDrmSessionManagerProvider(
        provider: DrmSessionManagerProvider,
    ): MediaSource.Factory = apply {
        delegate.setDrmSessionManagerProvider(provider)
    }

    override fun setLoadErrorHandlingPolicy(
        policy: LoadErrorHandlingPolicy,
    ): MediaSource.Factory = apply {
        delegate.setLoadErrorHandlingPolicy(policy)
    }

    override fun setSubtitleParserFactory(
        factory: SubtitleParser.Factory,
    ): MediaSource.Factory = apply {
        delegate.setSubtitleParserFactory(factory)
    }

    override fun experimentalParseSubtitlesDuringExtraction(
        parseSubtitlesDuringExtraction: Boolean,
    ): MediaSource.Factory = apply {
        delegate.experimentalParseSubtitlesDuringExtraction(parseSubtitlesDuringExtraction)
    }
}

/**
 * Custom [ExoPlayerFactory] supplied to NewPlayer's [net.newpipe.newplayer.exoplayer.ExoPlayerController].
 *
 * - Routes HTTP(S) through Curio's [OkHttpClient] wrapped inside Media3's offline [CacheDataSource.Factory]
 *   so cached adaptive segments play offline inside NewPlayer directly.
 * - Routes local file:// and content:// URIs through [DefaultDataSource.Factory] without OkHttp.
 * - Wraps [DefaultMediaSourceFactory] in [MergingMediaSourceFactory] for separate video+audio pairs.
 */
@OptIn(UnstableApi::class)
class CurioExoPlayerFactory(
    private val okHttpClient: OkHttpClient,
    private val cacheDataSourceFactory: CacheDataSource.Factory,
) : ExoPlayerFactory {

    override fun create(context: Context): ExoPlayer {
        val appContext = context.applicationContext
        // Ensure network upstream carries an explicit User-Agent and follows cross-protocol redirects
        val httpFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent(CURIO_USER_AGENT)
        val cachedHttpFactory = cacheDataSourceFactory
            .setUpstreamDataSourceFactory(httpFactory)
        val dataSourceFactory = DefaultDataSource.Factory(appContext, cachedHttpFactory)
        val baseMediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        val mediaSourceFactory = MergingMediaSourceFactory(baseMediaSourceFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
    }

    companion object {
        const val CURIO_USER_AGENT = "Curio/1.0 (Android; Media3)"
    }
}
