package com.talia.voice.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.talia.voice.R

/**
 * Studio typography — no experimental APIs, plain static font resources:
 *
 *  - Inter (iOS-like Latin) is listed first so Latin glyphs/digits render with it
 *  - Estedad (Persian) follows and covers every Persian/Arabic glyph Inter lacks
 *
 * All four weights (Regular/Medium/SemiBold/Bold) are pre-instanced static
 * files in res/font, so this compiles on every Compose version.
 */
private val StudioFamily = FontFamily(
    // Latin — Inter
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    // Persian — Estedad
    Font(R.font.estedad_regular, FontWeight.Normal),
    Font(R.font.estedad_medium, FontWeight.Medium),
    Font(R.font.estedad_semibold, FontWeight.SemiBold),
    Font(R.font.estedad_bold, FontWeight.Bold),
)

private fun style(weight: FontWeight, size: Float, line: Float, spacing: Float = 0f) = TextStyle(
    fontFamily = StudioFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing.sp,
)

val StudioTypography = Typography(
    displaySmall = style(FontWeight.Bold, 34f, 40f, -0.25f),
    headlineMedium = style(FontWeight.Bold, 26f, 32f),
    headlineSmall = style(FontWeight.Bold, 22f, 28f),
    titleLarge = style(FontWeight.SemiBold, 20f, 27f),
    titleMedium = style(FontWeight.SemiBold, 16f, 24f, 0.1f),
    titleSmall = style(FontWeight.Medium, 14f, 20f, 0.1f),
    bodyLarge = style(FontWeight.Normal, 16f, 27f, 0.1f),
    bodyMedium = style(FontWeight.Normal, 14f, 23f, 0.1f),
    bodySmall = style(FontWeight.Normal, 12f, 19f, 0.1f),
    labelLarge = style(FontWeight.Medium, 14f, 20f),
    labelMedium = style(FontWeight.Medium, 12f, 16f),
    labelSmall = style(FontWeight.Medium, 11f, 15f),
)
