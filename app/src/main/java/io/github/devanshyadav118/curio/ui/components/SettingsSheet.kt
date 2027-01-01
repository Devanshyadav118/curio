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

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.devanshyadav118.curio.R
import io.github.devanshyadav118.curio.data.auth.YouTubeAccountState
import io.github.devanshyadav118.curio.data.auth.YouTubeSessionStatus
import io.github.devanshyadav118.curio.model.CurioPreferences
import io.github.devanshyadav118.curio.model.DatasetImportState
import io.github.devanshyadav118.curio.model.RecommendationSignalsSummary
import io.github.devanshyadav118.curio.model.ThemePreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    preferences: CurioPreferences,
    recommendationSignals: RecommendationSignalsSummary,
    onDismiss: () -> Unit,
    onThemeChange: (ThemePreference) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onAutoplayChange: (Boolean) -> Unit,
    onHideShortFormChange: (Boolean) -> Unit,
    onGesturesChange: (Boolean) -> Unit,
    onSessionMinutesChange: (Int) -> Unit,
    onResetPersonalization: () -> Unit,
    importState: DatasetImportState? = null,
    isSyncingCatalog: Boolean = false,
    onPreferVideoFramesChange: (Boolean) -> Unit = {},
    onCheckCatalogUpdates: () -> Unit = {},
    youTubeAccount: YouTubeAccountState = YouTubeAccountState(),
    onStartYouTubeWebViewLogin: () -> Unit = {},
    onOpenYouTubeCookieOverride: () -> Unit = {},
    onSignOutYouTube: () -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // YouTube Account
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_youtube_account_section"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.yt_account_title), style = MaterialTheme.typography.labelLarge)
                YouTubeAccountStatusCard(accountState = youTubeAccount)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onStartYouTubeWebViewLogin,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_yt_signin_button"),
                    ) {
                        Text(
                            text = stringResource(
                                if (youTubeAccount.needsAttention) {
                                    R.string.yt_account_reauth
                                } else if (youTubeAccount.isSignedIn) {
                                    R.string.yt_account_reauth
                                } else {
                                    R.string.yt_account_sign_in_webview
                                },
                            ),
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenYouTubeCookieOverride,
                        modifier = Modifier.testTag("settings_yt_override_button"),
                    ) {
                        Text(stringResource(R.string.yt_account_override_cookies), maxLines = 1)
                    }
                }
                if (youTubeAccount.status != YouTubeSessionStatus.SIGNED_OUT) {
                    OutlinedButton(
                        onClick = onSignOutYouTube,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_yt_logout_button"),
                    ) {
                        Text(stringResource(R.string.yt_account_logout_clear))
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Appearance
            Text(stringResource(R.string.settings_appearance), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val themes = listOf(
                    ThemePreference.LIGHT to R.string.settings_theme_light,
                    ThemePreference.DARK to R.string.settings_theme_dark,
                    ThemePreference.SYSTEM to R.string.settings_theme_system,
                )
                themes.forEach { (pref, labelRes) ->
                    FilterChip(
                        selected = preferences.themePreference == pref,
                        onClick = { onThemeChange(pref) },
                        label = { Text(stringResource(labelRes)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }

            ToggleRow(
                title = stringResource(R.string.settings_video_frames),
                subtitle = stringResource(R.string.settings_video_frames_desc),
                checked = preferences.preferVideoFrames,
                onCheckedChange = onPreferVideoFramesChange,
                switchModifier = Modifier.testTag("settings_video_frames_toggle"),
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Playback preferences
            Text(stringResource(R.string.settings_playback), style = MaterialTheme.typography.labelLarge)
            Text(
                stringResource(R.string.settings_default_speed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                    FilterChip(
                        selected = kotlin.math.abs(preferences.defaultPlaybackSpeed - speed) < 0.01f,
                        onClick = { onSpeedChange(speed) },
                        label = { Text("${speed}x") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }

            ToggleRow(
                title = stringResource(R.string.settings_autoplay),
                subtitle = stringResource(R.string.settings_autoplay_desc),
                checked = preferences.autoplayNext,
                onCheckedChange = onAutoplayChange,
            )
            ToggleRow(
                title = stringResource(R.string.settings_hide_shorts),
                subtitle = stringResource(R.string.settings_hide_shorts_desc),
                checked = preferences.hideShortForm,
                onCheckedChange = onHideShortFormChange,
            )
            ToggleRow(
                title = stringResource(R.string.settings_gestures),
                subtitle = "Double-tap left/right to seek 10 seconds inside the player.",
                checked = preferences.gesturesEnabled,
                onCheckedChange = onGesturesChange,
            )

            Text(
                stringResource(R.string.settings_default_session),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 20, 30, 45).forEach { mins ->
                    FilterChip(
                        selected = preferences.defaultSessionMinutes == mins,
                        onClick = { onSessionMinutesChange(mins) },
                        label = { Text("$mins min") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Catalogue manifest updates
            Text(stringResource(R.string.settings_catalogue_title), style = MaterialTheme.typography.labelLarge)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val busy = isSyncingCatalog || (importState?.isInProgress == true)
                    val summaryParts = buildList {
                        importState?.videosImported?.takeIf { it > 0 }?.let { add("$it cached videos") }
                        importState?.manifestVideos?.takeIf { it > 0 }?.let { add("Manifest: $it videos") }
                        importState?.newlyAddedVideos?.takeIf { it > 0 }?.let { add("+$it new") }
                        importState?.manifestGenerated?.takeIf { it.isNotBlank() }?.let { add(it) }
                    }
                    Text(
                        text = summaryParts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
                            ?: stringResource(R.string.discover_builtin_hackertube_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (importState?.isInProgress == true) {
                        LinearProgressIndicator(
                            progress = { (importState.progressPercent / 100f).coerceIn(0.05f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    OutlinedButton(
                        onClick = onCheckCatalogUpdates,
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_check_updates_button"),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                        }
                        Text(stringResource(R.string.settings_catalogue_check))
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(stringResource(R.string.settings_recommendations_title), style = MaterialTheme.typography.labelLarge)
            Text(
                text = stringResource(
                    R.string.settings_recommendations_signals,
                    recommendationSignals.likedCount,
                    recommendationSignals.watchedCount,
                    recommendationSignals.dismissedCount,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.settings_recommendations_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onResetPersonalization,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_reset_recommendations_button"),
            ) {
                Text(stringResource(R.string.settings_reset_recommendations))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(stringResource(R.string.settings_about), style = MaterialTheme.typography.labelLarge)
            Text(
                text = stringResource(R.string.settings_about_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchModifier: Modifier = Modifier,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = switchModifier)
    }
}
