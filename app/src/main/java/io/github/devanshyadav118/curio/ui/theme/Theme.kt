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

package io.github.devanshyadav118.curio.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal val CurioLightColorScheme = lightColorScheme(
    primary = CurioRed,
    onPrimary = Color.White,
    primaryContainer = CurioRedContainer,
    onPrimaryContainer = CurioOnRedContainer,
    secondary = CurioSlateBlue,
    onSecondary = Color.White,
    secondaryContainer = CurioSlateBlueContainer,
    onSecondaryContainer = Color(0xFF0D2D57),
    background = CurioCanvas,
    onBackground = CurioInk,
    surface = CurioWhite,
    onSurface = CurioInk,
    surfaceVariant = CurioChipNeutral,
    onSurfaceVariant = CurioInkMuted,
    surfaceContainerLowest = CurioWhite,
    surfaceContainerLow = CurioWhite,
    surfaceContainer = CurioChipNeutral,
    surfaceContainerHigh = CurioSurfaceHigh,
    surfaceContainerHighest = Color(0xFFDDE1E7),
    outline = CurioOutline,
    outlineVariant = CurioDivider,
    error = CurioRedPressed,
    onError = Color.White,
    errorContainer = Color(0xFFFDECEA),
    onErrorContainer = Color(0xFF601410),
)

internal val CurioDarkColorScheme = darkColorScheme(
    primary = CurioRedDark,
    onPrimary = Color(0xFF1A0000),
    primaryContainer = CurioRedContainerDark,
    onPrimaryContainer = CurioOnRedContainerDark,
    secondary = Color(0xFF8AB4F8),
    onSecondary = Color(0xFF002855),
    secondaryContainer = Color(0xFF1B3252),
    onSecondaryContainer = Color(0xFFD3E3FD),
    background = CurioDarkCanvas,
    onBackground = CurioDarkInk,
    surface = CurioDarkSurface,
    onSurface = CurioDarkInk,
    surfaceVariant = CurioDarkSurfaceHigh,
    onSurfaceVariant = CurioDarkInkMuted,
    surfaceContainerLowest = Color(0xFF0A0C0F),
    surfaceContainerLow = CurioDarkSurface,
    surfaceContainer = CurioDarkSurfaceHigh,
    surfaceContainerHigh = CurioDarkSurfaceHighest,
    surfaceContainerHighest = Color(0xFF373E4B),
    outline = CurioDarkOutline,
    outlineVariant = CurioDarkDivider,
    error = CurioErrorDark,
    onError = Color(0xFF3F0000),
    errorContainer = Color(0xFF531616),
    onErrorContainer = Color(0xFFFFD6D6),
)

val CurioShapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

@Composable
fun CurioTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) CurioDarkColorScheme else CurioLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CurioTypography,
        shapes = CurioShapes,
        content = content,
    )
}
