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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.devanshyadav118.curio.R

/**
 * Original geometric rounded-diamond prism + play mark.
 */
@Composable
fun CurioLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    val appName = stringResource(R.string.app_name)
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "$appName logo" },
    ) {
        val w = this.size.width
        val h = this.size.height
        val side = minOf(w, h) * 0.72f
        val left = (w - side) / 2f
        val top = (h - side) / 2f
        rotate(degrees = 45f, pivot = Offset(w / 2f, h / 2f)) {
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(left, top),
                size = Size(side, side),
                cornerRadius = CornerRadius(side * 0.24f, side * 0.24f),
            )
        }
        val tri = Path().apply {
            moveTo(w * 0.42f, h * 0.34f)
            lineTo(w * 0.68f, h * 0.50f)
            lineTo(w * 0.42f, h * 0.66f)
            close()
        }
        drawPath(path = tri, color = Color.White)
    }
}

@Composable
fun CurioWordmark(
    modifier: Modifier = Modifier,
    showTagline: Boolean = false,
) {
    val appName = stringResource(R.string.app_name)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CurioLogoMark(size = 26.dp)
        Text(
            text = appName,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (showTagline) {
            Text(
                text = "• Feed your curiosity",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
