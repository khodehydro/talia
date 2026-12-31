package com.talia.voice.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.FontVariation
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.talia.voice.R

/**
 * Studio typography: Inter (Latin, iOS-like) + Estedad (Persian).
 * Both are variable fonts, instantiated per weight via FontVariation.
 * The family lists Inter first so Latin glyphs come from Inter and
 * Persian/Arabic glyphs fall back to Estedad.
 */
@OptIn(ExperimentalTextApi::class)
private fun studioFamily(weight: FontWeight): FontFamily {
    val settings = FontVariation.Settings(FontVariation.weight(weight.weight))
    val inter = Font(R.font.inter_vf, weight = weight, variationSettings = settings)
    val estedad = Font(R.font.estedad_vf, weight = weight, variationSettings = settings)
    return FontFamily(inter, estedad)
}

@OptIn(ExperimentalTextApi::class)
private fun style(weight: FontWeight, size: Float, line: Float, spacing: Float = 0f) = TextStyle(
    fontFamily = studioFamily(weight),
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
