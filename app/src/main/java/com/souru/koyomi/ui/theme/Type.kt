package com.souru.koyomi.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Monochrome editorial type: confident, tightly tracked headlines (the month
 * name is the hero), calm body text, and small labels with a touch of
 * tracking so they read as crisp captions rather than shrunken body copy.
 */
/**
 * Tabular (fixed-width) digits for everything that shows times and dates, so
 * "10:00" and "11:11" line up in lists and numbers don't shift width as they
 * change. Headlines keep proportional digits for their display look.
 */
private const val TABULAR = "tnum"

val KoyomiTypography = Typography().let { base ->
    base.copy(
        headlineLarge = base.headlineLarge.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
        ),
        headlineMedium = base.headlineMedium.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
        ),
        titleLarge = base.titleLarge.copy(
            fontWeight = FontWeight.SemiBold,
            fontSize = 20.sp,
            letterSpacing = (-0.2).sp,
        ),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = TABULAR),
        titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = TABULAR),
        bodyLarge = base.bodyLarge.copy(fontFeatureSettings = TABULAR),
        bodyMedium = base.bodyMedium.copy(fontFeatureSettings = TABULAR),
        bodySmall = base.bodySmall.copy(fontFeatureSettings = TABULAR),
        labelLarge = base.labelLarge.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            fontFeatureSettings = TABULAR,
        ),
        labelMedium = base.labelMedium.copy(letterSpacing = 0.3.sp, fontFeatureSettings = TABULAR),
        labelSmall = base.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.4.sp, fontFeatureSettings = TABULAR),
    )
}
