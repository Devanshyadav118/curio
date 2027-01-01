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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.devanshyadav118.curio.R
import io.github.devanshyadav118.curio.model.HackerTubeFilterState

/**
 * Filter and sort sheet matching `https://hackertube.org`'s filter bar:
 * Upload date, Type, Duration, Hidden gems, Evergreen only, and Sort order.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HackerTubeFilterSheet(
    filters: HackerTubeFilterState,
    onFiltersChange: (HackerTubeFilterState) -> Unit,
    onDismiss: () -> Unit,
    showSort: Boolean = true,
    isSearchContext: Boolean = false,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.filters_sheet_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (filters.hasActiveFilters) {
                    TextButton(
                        onClick = { onFiltersChange(HackerTubeFilterState()) },
                        modifier = Modifier.testTag("filters_reset_button"),
                    ) {
                        Text(stringResource(R.string.action_clear_filters))
                    }
                }
            }

            if (showSort) {
                FilterGroupSection(
                    title = stringResource(R.string.filters_sort_by),
                    options = if (isSearchContext) {
                        HackerTubeFilterState.SEARCH_SORT_OPTIONS
                    } else {
                        HackerTubeFilterState.SORT_OPTIONS
                    },
                    selectedValue = filters.sort,
                    onSelect = { v -> onFiltersChange(filters.copy(sort = if (filters.sort == v) "" else v)) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            FilterGroupSection(
                title = stringResource(R.string.filters_duration),
                options = HackerTubeFilterState.DURATION_OPTIONS,
                selectedValue = filters.duration,
                onSelect = { v -> onFiltersChange(filters.copy(duration = if (filters.duration == v) "" else v)) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            FilterGroupSection(
                title = stringResource(R.string.filters_upload_date),
                options = HackerTubeFilterState.DATE_OPTIONS,
                selectedValue = filters.date,
                onSelect = { v -> onFiltersChange(filters.copy(date = if (filters.date == v) "" else v)) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            FilterGroupSection(
                title = stringResource(R.string.filters_type),
                options = HackerTubeFilterState.TYPE_OPTIONS,
                selectedValue = filters.type,
                onSelect = { v -> onFiltersChange(filters.copy(type = if (filters.type == v) "" else v)) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.filters_features),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = filters.gemsOnly,
                        onClick = { onFiltersChange(filters.copy(gemsOnly = !filters.gemsOnly)) },
                        label = { Text(stringResource(R.string.filters_hidden_gems)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        border = null,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("filter_gems_chip"),
                    )
                    FilterChip(
                        selected = filters.evergreenOnly,
                        onClick = { onFiltersChange(filters.copy(evergreenOnly = !filters.evergreenOnly)) },
                        label = { Text(stringResource(R.string.filters_evergreen)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        border = null,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("filter_evergreen_chip"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("filters_apply_button"),
            ) {
                Text(stringResource(R.string.action_done))
            }
        }
    }
}

/**
 * Horizontal row of removable active filter chips shown on Home, Area/Category lists, and Search.
 */
@Composable
fun ActiveFilterChipsRow(
    filters: HackerTubeFilterState,
    onFiltersChange: (HackerTubeFilterState) -> Unit,
    isSearchContext: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (!filters.hasActiveFilters) return
    val sortOpts = if (isSearchContext) {
        HackerTubeFilterState.SEARCH_SORT_OPTIONS
    } else {
        HackerTubeFilterState.SORT_OPTIONS
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (filters.sort.isNotBlank()) {
            val label = sortOpts.firstOrNull { it.first == filters.sort }?.second ?: filters.sort
            RemovableFilterChip(
                label = label,
                onRemove = { onFiltersChange(filters.copy(sort = "")) },
            )
        }
        if (filters.duration.isNotBlank()) {
            val label = HackerTubeFilterState.DURATION_OPTIONS.firstOrNull { it.first == filters.duration }?.second
                ?: filters.duration
            RemovableFilterChip(
                label = label,
                onRemove = { onFiltersChange(filters.copy(duration = "")) },
            )
        }
        if (filters.date.isNotBlank()) {
            val label = HackerTubeFilterState.DATE_OPTIONS.firstOrNull { it.first == filters.date }?.second
                ?: filters.date
            RemovableFilterChip(
                label = label,
                onRemove = { onFiltersChange(filters.copy(date = "")) },
            )
        }
        if (filters.type.isNotBlank()) {
            val label = HackerTubeFilterState.TYPE_OPTIONS.firstOrNull { it.first == filters.type }?.second
                ?: filters.type
            RemovableFilterChip(
                label = label,
                onRemove = { onFiltersChange(filters.copy(type = "")) },
            )
        }
        if (filters.gemsOnly) {
            RemovableFilterChip(
                label = stringResource(R.string.filters_hidden_gems),
                onRemove = { onFiltersChange(filters.copy(gemsOnly = false)) },
            )
        }
        if (filters.evergreenOnly) {
            RemovableFilterChip(
                label = stringResource(R.string.filters_evergreen),
                onRemove = { onFiltersChange(filters.copy(evergreenOnly = false)) },
            )
        }
        TextButton(
            onClick = { onFiltersChange(HackerTubeFilterState()) },
            modifier = Modifier.testTag("active_filters_clear_all"),
        ) {
            Text(stringResource(R.string.action_clear_filters))
        }
    }
}

@Composable
private fun RemovableFilterChip(
    label: String,
    onRemove: () -> Unit,
) {
    InputChip(
        selected = true,
        onClick = onRemove,
        label = { Text(label) },
        trailingIcon = {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.action_remove),
                modifier = Modifier.size(16.dp),
            )
        },
        colors = InputChipDefaults.inputChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        border = null,
        shape = RoundedCornerShape(8.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroupSection(
    title: String,
    options: List<Pair<String, String>>,
    selectedValue: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { (value, label) ->
                val selected = selectedValue == value
                FilterChip(
                    selected = selected,
                    onClick = { onSelect(value) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    border = null,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("filter_opt_${value.ifBlank { "default" }}"),
                )
            }
        }
    }
}
