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

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.devanshyadav118.curio.model.CurioPreferences
import io.github.devanshyadav118.curio.model.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.curioDataStore: DataStore<Preferences> by preferencesDataStore(name = "curio_prefs")

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme_preference")
        val DEFAULT_SPEED = floatPreferencesKey("default_playback_speed")
        val AUTOPLAY_NEXT = booleanPreferencesKey("autoplay_next")
        val HIDE_SHORT_FORM = booleanPreferencesKey("hide_short_form")
        val GESTURES_ENABLED = booleanPreferencesKey("gestures_enabled")
        val DEFAULT_SESSION_MINUTES = intPreferencesKey("default_session_minutes")
        val PREFER_VIDEO_FRAMES = booleanPreferencesKey("prefer_video_frames")
    }

    val preferences: Flow<CurioPreferences> = context.curioDataStore.data.map { prefs ->
        CurioPreferences(
            themePreference = ThemePreference.fromStorageKey(prefs[Keys.THEME]),
            defaultPlaybackSpeed = prefs[Keys.DEFAULT_SPEED] ?: 1.0f,
            autoplayNext = prefs[Keys.AUTOPLAY_NEXT] ?: false,
            hideShortForm = prefs[Keys.HIDE_SHORT_FORM] ?: true,
            gesturesEnabled = prefs[Keys.GESTURES_ENABLED] ?: true,
            defaultSessionMinutes = prefs[Keys.DEFAULT_SESSION_MINUTES] ?: 20,
            preferVideoFrames = prefs[Keys.PREFER_VIDEO_FRAMES] ?: false,
        )
    }

    suspend fun setTheme(theme: ThemePreference) {
        context.curioDataStore.edit { it[Keys.THEME] = theme.storageKey }
    }

    suspend fun setDefaultSpeed(speed: Float) {
        context.curioDataStore.edit { it[Keys.DEFAULT_SPEED] = speed }
    }

    suspend fun setAutoplayNext(enabled: Boolean) {
        context.curioDataStore.edit { it[Keys.AUTOPLAY_NEXT] = enabled }
    }

    suspend fun setHideShortForm(enabled: Boolean) {
        context.curioDataStore.edit { it[Keys.HIDE_SHORT_FORM] = enabled }
    }

    suspend fun setGesturesEnabled(enabled: Boolean) {
        context.curioDataStore.edit { it[Keys.GESTURES_ENABLED] = enabled }
    }

    suspend fun setDefaultSessionMinutes(minutes: Int) {
        context.curioDataStore.edit { it[Keys.DEFAULT_SESSION_MINUTES] = minutes }
    }

    suspend fun setPreferVideoFrames(enabled: Boolean) {
        context.curioDataStore.edit { it[Keys.PREFER_VIDEO_FRAMES] = enabled }
    }
}
