package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import com.example.R
import com.example.model.HackerTubeFilterState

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
                    options = HackerTubeFilterState.SORT_OPTIONS,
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
