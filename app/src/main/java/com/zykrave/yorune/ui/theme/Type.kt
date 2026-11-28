package com.zykrave.yorune.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.zykrave.yorune.R

val ManropeFontFamily = FontFamily(
    Font(R.font.manrope_light, FontWeight.Light),
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold)
)

val PlusJakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans_light, FontWeight.Light),
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans_extrabold, FontWeight.ExtraBold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono_light, FontWeight.Light),
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
    Font(R.font.jetbrains_mono_extrabold, FontWeight.ExtraBold)
)

fun fontFamilyFor(choice: FontChoice): FontFamily = when (choice) {
    FontChoice.MANROPE -> ManropeFontFamily
    FontChoice.PLUS_JAKARTA -> PlusJakartaFontFamily
    FontChoice.JETBRAINS_MONO -> JetBrainsMonoFontFamily
}

private val NoFontPaddingStyle = PlatformTextStyle(includeFontPadding = false)

/**
 * Cream Ink Type Scale (strictly real static weights with FontSynthesis.None, min 12sp everywhere):
 * - Display: 44/48 ExtraBold (displayLarge)
 * - Numeral: 40/44 Light tnum (displayMedium)
 * - Headline: 28/34 ExtraBold (headlineLarge / headlineMedium — page titles)
 * - Title: 20/26 Bold (titleLarge — section headers)
 * - Row title: 16/24 SemiBold (titleMedium / titleSmall — song & video titles, list rows)
 * - Body: 16/24 Regular (bodyLarge)
 * - Secondary: 14/20 Regular (bodyMedium)
 * - Label: 12/16 Medium (labelMedium / labelSmall / bodySmall — chips, badges, captions)
 */
fun createYoruneTypography(fontChoice: FontChoice = FontChoice.MANROPE): Typography {
    val family = fontFamilyFor(fontChoice)
    return Typography(
        displayLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 44.sp,
            lineHeight = 48.sp,
            letterSpacing = (-1.0).sp,
            fontSynthesis = FontSynthesis.None,
            platformStyle = NoFontPaddingStyle
        ),
        displayMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Light,
            fontSize = 40.sp,
            lineHeight = 44.sp,
            letterSpacing = (-0.5).sp,
            fontFeatureSettings = "tnum",
            fontSynthesis = FontSynthesis.None,
            platformStyle = NoFontPaddingStyle
        ),
        displaySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.5).sp,
            fontSynthesis = FontSynthesis.None,
            platformStyle = NoFontPaddingStyle
        ),
        headlineLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.5).sp,
            fontSynthesis = FontSynthesis.None,
            platformStyle = NoFontPaddingStyle
        ),
        headlineMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            letterSpacing = (-0.5).sp,
            fontSynthesis = FontSynthesis.None,
            platformStyle = NoFontPaddingStyle
        ),
        headlineSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = (-0.2).sp,
            fontSynthesis = FontSynthesis.None,
            platformStyle = NoFontPaddingStyle
        ),
        titleLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = (-0.2).sp,
            fontSynthesis = FontSynthesis.None,
            platformStyle = NoFontPaddingStyle
        ),
        titleMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            fontSynthesis = FontSynthesis.None,
            platformStyle = NoFontPaddingStyle
        ),
        titleSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            fontSynthesis = FontSynthesis.None,
            platformStyle = NoFontPaddingStyle
        ),
        bodyLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            fontSynthesis = FontSynthesis.None,
            platformStyle = NoFontPaddingStyle
        ),
        bodyMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontSynthesis = FontSynthesis.None,
            platformStyle = NoFontPaddingStyle
        ),
        bodySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontSynthesis = FontSynthesis.None,
            platformStyle = NoFontPaddingStyle
        ),
        labelLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontSynthesis = FontSynthesis.None,
            platformStyle = NoFontPaddingStyle
        ),
        labelMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
            fontSynthesis = FontSynthesis.None,
            platformStyle = NoFontPaddingStyle
        ),
        labelSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontFeatureSettings = "tnum",
            fontSynthesis = FontSynthesis.None,
            platformStyle = NoFontPaddingStyle
        )
    )
}
