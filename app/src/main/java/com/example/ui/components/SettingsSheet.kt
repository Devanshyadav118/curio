package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CurioPreferences
import com.example.model.RecommendationSignalsSummary
import com.example.model.ThemePreference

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
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
