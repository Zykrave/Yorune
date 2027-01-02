package com.zykrave.yorune.ui.theme

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MenuItemColors
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Shapes
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat

/**
 * Complete semantic color role set for Yorune Cream Ink across Light, Charcoal Dark, and AMOLED Black.
 */
@Immutable
data class YoruneColors(
    val background: Color,
    val surface: Color,
    val card: Color,
    val cardSurface: Color = card,
    val onBackground: Color,
    val onSurface: Color,
    val mutedText: Color,
    val hairline: Color,
    val outlineSubtle: Color = hairline,
    val outlineStrong: Color = CreamLightOutlineStrong,
    val accent: Color,
    val onAccent: Color,
    val error: Color,
    val onError: Color,
    val scrim: Color,
    val overlay: Color,
    val onOverlay: Color,
    val overlayBorder: Color,
    val playerCanvas: Color,
    val summaryGradientEnd: Color,
    val toastSurface: Color,
    val onToastSurface: Color,
    val redSpark: Color = CreamRedSpark,
    val shadowTint: Color = CreamLightShadow
)

@Immutable
data class YoruneThemeExtras(
    val isDark: Boolean = false,
    val cornerScale: Float = 1.0f,
    val animationSpeed: Float = 1.0f,
    val reducedMotion: Boolean = false,
    val hapticFeedback: Boolean = true,
    val isLowPerformance: Boolean = false,
    val enableBlur: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    val enableShadows: Boolean = true,
    val enableWaveEffects: Boolean = true,
    val enableComplexAnimations: Boolean = true,
    val maxArtworkPx: Int = 512,
    val thumbnailDecodeScale: Float = 0.85f,
    val imageCrossfadeMs: Int = 120,
    val cardRadius: Dp = 16.dp,
    val smallRadius: Dp = 12.dp,
    val modalRadius: Dp = 28.dp,
    val motionScreenTransitionsOn: Boolean = false,
    val motionPlayerOn: Boolean = false,
    val motionItemEntranceOn: Boolean = false,
    val motionItemEntranceOnScrollOn: Boolean = false,
    val motionTopBarOn: Boolean = false,
    val motionArtScaleOn: Boolean = false,
    val motionEdgeFadeOn: Boolean = false,
    val edgeFadeStrength: Int = 1
)

/**
 * Coordinates edge-to-edge dark hero scrims under the status bar so status bar icons
 * stay readable (light-on-dark) over any hero artwork in Light, Dark, and AMOLED themes,
 * and restore cleanly to theme defaults when leaving the hero screen.
 */
@Stable
class HeroStatusBarController {
    private val activeTokens = mutableStateListOf<Any>()

    val hasActiveHero: Boolean
        get() = activeTokens.isNotEmpty()

    fun acquire(token: Any) {
        if (token !in activeTokens) {
            activeTokens.add(token)
        }
    }

    fun release(token: Any) {
        activeTokens.remove(token)
    }
}

val LocalHeroStatusBarController = staticCompositionLocalOf<HeroStatusBarController?> { null }

@Composable
fun CreamInkHeroStatusBarEffect(active: Boolean) {
    val controller = LocalHeroStatusBarController.current ?: return
    val token = remember { Any() }
    DisposableEffect(controller, active) {
        if (active) {
            controller.acquire(token)
        } else {
            controller.release(token)
        }
        onDispose {
            controller.release(token)
        }
    }
}

private val DefaultYoruneColors = YoruneColors(
    background = CreamLightBg,
    surface = CreamLightSurface,
    card = CreamLightCardSurface,
    cardSurface = CreamLightCardSurface,
    onBackground = CreamLightInk,
    onSurface = CreamLightInk,
    mutedText = CreamLightMuted,
    hairline = CreamLightOutlineSubtle,
    outlineSubtle = CreamLightOutlineSubtle,
    outlineStrong = CreamLightOutlineStrong,
    accent = AccentPreset.CRIMSON.lightColor,
    onAccent = AccentOnLight,
    error = CreamLightError,
    onError = CreamLightOnError,
    scrim = CreamLightScrim,
    overlay = CreamLightOverlay,
    onOverlay = CreamLightOnOverlay,
    overlayBorder = CreamLightOverlayBorder,
    playerCanvas = VideoPlayerCanvas,
    summaryGradientEnd = CreamLightCardSurface,
    toastSurface = CreamDarkBg,
    onToastSurface = CreamDarkInk,
    redSpark = CreamRedSpark,
    shadowTint = CreamLightShadow
)

val LocalYoruneColors = compositionLocalOf { DefaultYoruneColors }
val LocalYoruneExtras = compositionLocalOf { YoruneThemeExtras() }

/**
 * Adjusts an arbitrary dynamic artwork color so it always meets WCAG AA contrast
 * with white text in Light mode or dark ink in Dark/AMOLED modes, as well as against
 * the theme's background/card surfaces.
 */
fun normalizeDynamicAccent(raw: Color, isDark: Boolean): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(raw.toArgb(), hsl)
    if (isDark) {
        hsl[1] = hsl[1].coerceIn(0.32f, 0.78f)
        hsl[2] = hsl[2].coerceIn(0.68f, 0.78f)
    } else {
        hsl[1] = hsl[1].coerceIn(0.35f, 0.85f)
        hsl[2] = hsl[2].coerceIn(0.28f, 0.40f)
    }
    return Color(ColorUtils.HSLToColor(hsl))
}

data class ResolvedCreamInkTheme(
    val colorScheme: ColorScheme,
    val semanticColors: YoruneColors,
    val effectiveMode: ThemeMode,
    val isDark: Boolean
)

fun resolveCreamInkTheme(
    mode: ThemeMode,
    systemDark: Boolean,
    accentPreset: AccentPreset,
    dynamicArtworkAccent: Color?,
    customAccentColor: Color? = null
): ResolvedCreamInkTheme {
    val effectiveMode = when (mode) {
        ThemeMode.SYSTEM -> if (systemDark) ThemeMode.DARK else ThemeMode.LIGHT
        else -> mode
    }
    val isDark = effectiveMode != ThemeMode.LIGHT
    val primary = when {
        dynamicArtworkAccent != null -> normalizeDynamicAccent(dynamicArtworkAccent, isDark)
        customAccentColor != null -> normalizeDynamicAccent(customAccentColor, isDark)
        isDark -> accentPreset.darkColor
        else -> accentPreset.lightColor
    }
    val onPrimary = when (effectiveMode) {
        ThemeMode.LIGHT -> AccentOnLight
        ThemeMode.DARK -> AccentOnDark
        ThemeMode.AMOLED, ThemeMode.SYSTEM -> AccentOnAmoled
    }

    val isDefaultAccent = dynamicArtworkAccent == null &&
        customAccentColor == null &&
        accentPreset == AccentPreset.CRIMSON

    return when (effectiveMode) {
        ThemeMode.LIGHT -> {
            val primaryContainer = if (isDefaultAccent) CreamLightTonal else lerp(CreamLightSurface, primary, 0.12f)
            val scheme = lightColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = CreamLightInk,
                secondary = CreamLightMuted,
                onSecondary = CreamLightCardSurface,
                secondaryContainer = CreamLightCardSurface,
                onSecondaryContainer = CreamLightInk,
                tertiary = primary,
                onTertiary = onPrimary,
                tertiaryContainer = primaryContainer,
                onTertiaryContainer = CreamLightInk,
                background = CreamLightBg,
                onBackground = CreamLightInk,
                surface = CreamLightSurface,
                onSurface = CreamLightInk,
                surfaceVariant = CreamLightSurface,
                onSurfaceVariant = CreamLightMuted,
                surfaceTint = primary,
                inverseSurface = CreamDarkBg,
                inverseOnSurface = CreamDarkInk,
                inversePrimary = customAccentColor?.let { normalizeDynamicAccent(it, true) } ?: accentPreset.darkColor,
                surfaceContainerLowest = CreamLightBg,
                surfaceContainerLow = CreamLightSurface,
                surfaceContainer = CreamLightSurface,
                surfaceContainerHigh = CreamLightCardSurface,
                surfaceContainerHighest = CreamLightSurfaceHighest,
                outline = CreamLightOutlineStrong,
                outlineVariant = CreamLightOutlineSubtle,
                scrim = CreamLightScrim,
                error = CreamLightError,
                onError = CreamLightOnError,
                errorContainer = lerp(CreamLightSurface, CreamLightError, 0.14f),
                onErrorContainer = CreamLightInk
            )
            val semantic = YoruneColors(
                background = CreamLightBg,
                surface = CreamLightSurface,
                card = CreamLightCardSurface,
                cardSurface = CreamLightCardSurface,
                onBackground = CreamLightInk,
                onSurface = CreamLightInk,
                mutedText = CreamLightMuted,
                hairline = CreamLightOutlineSubtle,
                outlineSubtle = CreamLightOutlineSubtle,
                outlineStrong = CreamLightOutlineStrong,
                accent = primary,
                onAccent = onPrimary,
                error = CreamLightError,
                onError = CreamLightOnError,
                scrim = CreamLightScrim,
                overlay = CreamLightOverlay,
                onOverlay = CreamLightOnOverlay,
                overlayBorder = CreamLightOverlayBorder,
                playerCanvas = VideoPlayerCanvas,
                summaryGradientEnd = CreamLightCardSurface,
                toastSurface = CreamDarkBg,
                onToastSurface = CreamDarkInk,
                redSpark = CreamRedSpark,
                shadowTint = CreamLightShadow
            )
            ResolvedCreamInkTheme(scheme, semantic, effectiveMode, isDark = false)
        }

        ThemeMode.DARK -> {
            val primaryContainer = if (isDefaultAccent) CreamDarkTonal else lerp(CreamDarkCardSurface, primary, 0.14f)
            val scheme = darkColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = CreamDarkInk,
                secondary = CreamDarkMuted,
                onSecondary = CreamDarkBg,
                secondaryContainer = CreamDarkCardSurface,
                onSecondaryContainer = CreamDarkInk,
                tertiary = primary,
                onTertiary = onPrimary,
                tertiaryContainer = primaryContainer,
                onTertiaryContainer = CreamDarkInk,
                background = CreamDarkBg,
                onBackground = CreamDarkInk,
                surface = CreamDarkSurface,
                onSurface = CreamDarkInk,
                surfaceVariant = CreamDarkSurface,
                onSurfaceVariant = CreamDarkMuted,
                surfaceTint = primary,
                inverseSurface = CreamLightCardSurface,
                inverseOnSurface = CreamLightInk,
                inversePrimary = customAccentColor?.let { normalizeDynamicAccent(it, false) } ?: accentPreset.lightColor,
                surfaceContainerLowest = CreamDarkBg,
                surfaceContainerLow = CreamDarkSurface,
                surfaceContainer = CreamDarkSurface,
                surfaceContainerHigh = CreamDarkCardSurface,
                surfaceContainerHighest = CreamDarkSurfaceHighest,
                outline = CreamDarkOutlineStrong,
                outlineVariant = CreamDarkOutlineSubtle,
                scrim = CreamDarkScrim,
                error = CreamDarkError,
                onError = CreamDarkOnError,
                errorContainer = lerp(CreamDarkCardSurface, CreamDarkError, 0.18f),
                onErrorContainer = CreamDarkInk
            )
            val semantic = YoruneColors(
                background = CreamDarkBg,
                surface = CreamDarkSurface,
                card = CreamDarkCardSurface,
                cardSurface = CreamDarkCardSurface,
                onBackground = CreamDarkInk,
                onSurface = CreamDarkInk,
                mutedText = CreamDarkMuted,
                hairline = CreamDarkOutlineSubtle,
                outlineSubtle = CreamDarkOutlineSubtle,
                outlineStrong = CreamDarkOutlineStrong,
                accent = primary,
                onAccent = onPrimary,
                error = CreamDarkError,
                onError = CreamDarkOnError,
                scrim = CreamDarkScrim,
                overlay = CreamDarkOverlay,
                onOverlay = CreamDarkOnOverlay,
                overlayBorder = CreamDarkOverlayBorder,
                playerCanvas = VideoPlayerCanvas,
                summaryGradientEnd = CreamDarkCardSurface,
                toastSurface = CreamDarkCardSurface,
                onToastSurface = CreamDarkInk,
                redSpark = CreamRedSpark,
                shadowTint = CreamDarkShadow
            )
            ResolvedCreamInkTheme(scheme, semantic, effectiveMode, isDark = true)
        }

        ThemeMode.AMOLED, ThemeMode.SYSTEM -> {
            val primaryContainer = if (isDefaultAccent) CreamAmoledTonal else lerp(CreamAmoledCardSurface, primary, 0.14f)
            val scheme = darkColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = CreamAmoledInk,
                secondary = CreamAmoledMuted,
                onSecondary = CreamAmoledBg,
                secondaryContainer = CreamAmoledCardSurface,
                onSecondaryContainer = CreamAmoledInk,
                tertiary = primary,
                onTertiary = onPrimary,
                tertiaryContainer = primaryContainer,
                onTertiaryContainer = CreamAmoledInk,
                background = CreamAmoledBg,
                onBackground = CreamAmoledInk,
                surface = CreamAmoledSurface,
                onSurface = CreamAmoledInk,
                surfaceVariant = CreamAmoledSurface,
                onSurfaceVariant = CreamAmoledMuted,
                surfaceTint = primary,
                inverseSurface = CreamLightCardSurface,
                inverseOnSurface = CreamLightInk,
                inversePrimary = customAccentColor?.let { normalizeDynamicAccent(it, false) } ?: accentPreset.lightColor,
                surfaceContainerLowest = CreamAmoledBg,
                surfaceContainerLow = CreamAmoledSurface,
                surfaceContainer = CreamAmoledSurface,
                surfaceContainerHigh = CreamAmoledCardSurface,
                surfaceContainerHighest = CreamAmoledSurfaceHighest,
                outline = CreamAmoledOutlineStrong,
                outlineVariant = CreamAmoledOutlineSubtle,
                scrim = CreamAmoledScrim,
                error = CreamAmoledError,
                onError = CreamAmoledOnError,
                errorContainer = lerp(CreamAmoledCardSurface, CreamAmoledError, 0.18f),
                onErrorContainer = CreamAmoledInk
            )
            val semantic = YoruneColors(
                background = CreamAmoledBg,
                surface = CreamAmoledSurface,
                card = CreamAmoledCardSurface,
                cardSurface = CreamAmoledCardSurface,
                onBackground = CreamAmoledInk,
                onSurface = CreamAmoledInk,
                mutedText = CreamAmoledMuted,
                hairline = CreamAmoledOutlineSubtle,
                outlineSubtle = CreamAmoledOutlineSubtle,
                outlineStrong = CreamAmoledOutlineStrong,
                accent = primary,
                onAccent = onPrimary,
                error = CreamAmoledError,
                onError = CreamAmoledOnError,
                scrim = CreamAmoledScrim,
                overlay = CreamAmoledOverlay,
                onOverlay = CreamAmoledOnOverlay,
                overlayBorder = CreamAmoledOverlayBorder,
                playerCanvas = VideoPlayerCanvas,
                summaryGradientEnd = CreamAmoledCardSurface,
                toastSurface = CreamAmoledCardSurface,
                onToastSurface = CreamAmoledInk,
                redSpark = CreamRedSpark,
                shadowTint = CreamAmoledShadow
            )
            ResolvedCreamInkTheme(scheme, semantic, effectiveMode, isDark = true)
        }
    }
}

/**
 * WCAG 2.1 contrast ratio helper used in unit tests and verification.
 */
fun contrastRatio(foreground: Color, background: Color): Double {
    val l1 = foreground.luminance().toDouble()
    val l2 = background.luminance().toDouble()
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
}

@Composable
fun YoruneTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    accentPreset: AccentPreset = AccentPreset.CRIMSON,
    fontChoice: FontChoice = FontChoice.MANROPE,
    cornerScale: Float = 1.0f,
    animationSpeed: Float = 1.0f,
    reducedMotion: Boolean = false,
    hapticFeedback: Boolean = true,
    isLowPerformance: Boolean = false,
    enableBlur: Boolean = !isLowPerformance && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    enableShadows: Boolean = !isLowPerformance,
    enableWaveEffects: Boolean = !isLowPerformance,
    enableComplexAnimations: Boolean = !isLowPerformance,
    maxArtworkPx: Int = if (isLowPerformance) 256 else 512,
    thumbnailDecodeScale: Float = if (isLowPerformance) 0.65f else 0.85f,
    imageCrossfadeMs: Int = if (isLowPerformance) 0 else 120,
    motionMaster: Boolean = false,
    motionScreenTransitions: Boolean = false,
    motionPlayer: Boolean = false,
    motionItemEntrance: Boolean = false,
    motionItemEntranceOnScroll: Boolean = false,
    motionTopBar: Boolean = false,
    motionArtScale: Boolean = false,
    motionEdgeFade: Boolean = false,
    motionEdgeFadeStrength: Int = 1,
    dynamicArtworkAccent: Color? = null,
    customAccentColor: Color? = null,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val resolved = remember(themeMode, systemDark, accentPreset, dynamicArtworkAccent, customAccentColor) {
        resolveCreamInkTheme(
            mode = themeMode,
            systemDark = systemDark,
            accentPreset = accentPreset,
            dynamicArtworkAccent = dynamicArtworkAccent,
            customAccentColor = customAccentColor
        )
    }
    val colorScheme = resolved.colorScheme
    val semanticColors = resolved.semanticColors
    val isDark = resolved.isDark

    val clampedScale = cornerScale.coerceIn(0.4f, 1.5f)
    // Cream Ink Radius Scale: 12dp (small), 16dp (cards/menus), 28dp (hero/sheets/dialogs/floating bars)
    val shapes = remember(clampedScale) {
        Shapes(
            extraSmall = RoundedCornerShape((12 * clampedScale).dp),
            small = RoundedCornerShape((12 * clampedScale).dp),
            medium = RoundedCornerShape((16 * clampedScale).dp),
            large = RoundedCornerShape((28 * clampedScale).dp),
            extraLarge = RoundedCornerShape((28 * clampedScale).dp)
        )
    }
    val clampedSpeed = animationSpeed.coerceIn(0.25f, 2.0f)
    val effectiveBlur = enableBlur && !isLowPerformance && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val extras = remember(
        isDark,
        clampedScale,
        clampedSpeed,
        reducedMotion,
        hapticFeedback,
        isLowPerformance,
        effectiveBlur,
        enableShadows,
        enableWaveEffects,
        enableComplexAnimations,
        maxArtworkPx,
        thumbnailDecodeScale,
        imageCrossfadeMs,
        motionMaster,
        motionScreenTransitions,
        motionPlayer,
        motionItemEntrance,
        motionItemEntranceOnScroll,
        motionTopBar,
        motionArtScale,
        motionEdgeFade,
        motionEdgeFadeStrength
    ) {
        val effectiveComplex = enableComplexAnimations && !isLowPerformance
        val baseMotion = motionMaster && !reducedMotion && !isLowPerformance
        YoruneThemeExtras(
            isDark = isDark,
            cornerScale = clampedScale,
            animationSpeed = clampedSpeed,
            reducedMotion = reducedMotion,
            hapticFeedback = hapticFeedback,
            isLowPerformance = isLowPerformance,
            enableBlur = effectiveBlur,
            enableShadows = enableShadows && !isLowPerformance,
            enableWaveEffects = enableWaveEffects && !isLowPerformance,
            enableComplexAnimations = effectiveComplex,
            maxArtworkPx = maxArtworkPx,
            thumbnailDecodeScale = thumbnailDecodeScale,
            imageCrossfadeMs = if (reducedMotion || isLowPerformance) 0 else imageCrossfadeMs,
            cardRadius = (16 * clampedScale).dp,
            smallRadius = (12 * clampedScale).dp,
            modalRadius = (28 * clampedScale).dp,
            motionScreenTransitionsOn = motionScreenTransitions && baseMotion,
            motionPlayerOn = motionPlayer && baseMotion,
            motionItemEntranceOn = motionItemEntrance && baseMotion,
            motionItemEntranceOnScrollOn = motionItemEntranceOnScroll && motionItemEntrance && baseMotion && effectiveComplex,
            motionTopBarOn = motionTopBar && baseMotion,
            motionArtScaleOn = motionArtScale && baseMotion && effectiveComplex,
            motionEdgeFadeOn = motionEdgeFade && baseMotion && effectiveComplex,
            edgeFadeStrength = if (motionEdgeFadeStrength in 0..2) motionEdgeFadeStrength else 1
        )
    }
    val typography = remember(fontChoice) { createYoruneTypography(fontChoice) }

    val heroStatusBarController = remember { HeroStatusBarController() }
    val heroUnderStatusBar = heroStatusBarController.hasActiveHero

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.setBackgroundDrawable(ColorDrawable(colorScheme.background.toArgb()))
                @Suppress("DEPRECATION")
                window.statusBarColor = Color.Transparent.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = Color.Transparent.toArgb()
                window.isNavigationBarContrastEnforced = false
                window.isStatusBarContrastEnforced = false
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = if (heroUnderStatusBar) false else !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = shapes
    ) {
        CompositionLocalProvider(
            LocalYoruneColors provides semanticColors,
            LocalYoruneExtras provides extras,
            LocalHeroStatusBarController provides heroStatusBarController,
            LocalContentColor provides colorScheme.onBackground,
            content = content
        )
    }
}

@Composable
fun yoruneTextFieldColors(): TextFieldColors {
    val cs = MaterialTheme.colorScheme
    val yc = LocalYoruneColors.current
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = cs.onSurface,
        unfocusedTextColor = cs.onSurface,
        disabledTextColor = cs.onSurfaceVariant.copy(alpha = 0.6f),
        focusedContainerColor = yc.cardSurface,
        unfocusedContainerColor = yc.cardSurface,
        disabledContainerColor = cs.surface.copy(alpha = 0.6f),
        cursorColor = cs.primary,
        errorCursorColor = cs.error,
        focusedBorderColor = cs.primary,
        unfocusedBorderColor = yc.outlineSubtle,
        disabledBorderColor = yc.outlineSubtle.copy(alpha = 0.5f),
        errorBorderColor = cs.error,
        focusedLeadingIconColor = cs.primary,
        unfocusedLeadingIconColor = cs.onSurfaceVariant,
        focusedTrailingIconColor = cs.onSurfaceVariant,
        unfocusedTrailingIconColor = cs.onSurfaceVariant,
        focusedLabelColor = cs.primary,
        unfocusedLabelColor = cs.onSurfaceVariant,
        focusedPlaceholderColor = cs.onSurfaceVariant,
        unfocusedPlaceholderColor = cs.onSurfaceVariant,
        focusedSupportingTextColor = cs.onSurfaceVariant,
        unfocusedSupportingTextColor = cs.onSurfaceVariant
    )
}

@Composable
fun yoruneSwitchColors(): SwitchColors {
    val cs = MaterialTheme.colorScheme
    return SwitchDefaults.colors(
        checkedThumbColor = cs.onPrimary,
        checkedTrackColor = cs.primary,
        checkedBorderColor = cs.primary,
        checkedIconColor = cs.primary,
        uncheckedThumbColor = cs.onSurfaceVariant,
        uncheckedTrackColor = cs.surfaceContainerHigh,
        uncheckedBorderColor = cs.outline,
        uncheckedIconColor = cs.surface,
        disabledCheckedThumbColor = cs.onPrimary.copy(alpha = 0.7f),
        disabledCheckedTrackColor = cs.primary.copy(alpha = 0.45f),
        disabledCheckedBorderColor = cs.primary.copy(alpha = 0.45f),
        disabledUncheckedThumbColor = cs.onSurfaceVariant.copy(alpha = 0.45f),
        disabledUncheckedTrackColor = cs.surface.copy(alpha = 0.5f),
        disabledUncheckedBorderColor = cs.outline.copy(alpha = 0.45f)
    )
}

@Composable
fun yoruneSliderColors(): SliderColors {
    val cs = MaterialTheme.colorScheme
    return SliderDefaults.colors(
        thumbColor = cs.primary,
        activeTrackColor = cs.primary,
        inactiveTrackColor = cs.outline,
        activeTickColor = cs.onPrimary,
        inactiveTickColor = cs.onSurfaceVariant,
        disabledThumbColor = cs.onSurfaceVariant.copy(alpha = 0.45f),
        disabledActiveTrackColor = cs.onSurfaceVariant.copy(alpha = 0.35f),
        disabledInactiveTrackColor = cs.outline.copy(alpha = 0.4f)
    )
}

@Composable
fun yoruneFilterChipColors(): SelectableChipColors {
    val cs = MaterialTheme.colorScheme
    val yc = LocalYoruneColors.current
    val isDark = LocalYoruneExtras.current.isDark || cs.background.luminance() < 0.5f
    return FilterChipDefaults.filterChipColors(
        containerColor = if (isDark) yc.surface else yc.cardSurface,
        labelColor = if (isDark) cs.onSurfaceVariant else cs.onSurface,
        iconColor = cs.onSurfaceVariant,
        disabledContainerColor = cs.surface.copy(alpha = 0.5f),
        disabledLabelColor = cs.onSurfaceVariant.copy(alpha = 0.5f),
        selectedContainerColor = cs.primary.copy(alpha = 0.20f),
        selectedLabelColor = cs.primary,
        selectedLeadingIconColor = cs.primary,
        selectedTrailingIconColor = cs.primary,
        disabledSelectedContainerColor = cs.primary.copy(alpha = 0.12f)
    )
}

@Composable
fun yoruneFilterChipBorder(
    enabled: Boolean = true,
    selected: Boolean
): BorderStroke {
    val cs = MaterialTheme.colorScheme
    val yc = LocalYoruneColors.current
    return FilterChipDefaults.filterChipBorder(
        enabled = enabled,
        selected = selected,
        borderColor = yc.outlineSubtle,
        selectedBorderColor = cs.primary,
        disabledBorderColor = yc.outlineSubtle.copy(alpha = 0.45f),
        disabledSelectedBorderColor = cs.primary.copy(alpha = 0.4f),
        borderWidth = 1.dp,
        selectedBorderWidth = 1.dp
    )
}

@Composable
fun yoruneButtonColors(): ButtonColors {
    val cs = MaterialTheme.colorScheme
    return ButtonDefaults.buttonColors(
        containerColor = cs.primary,
        contentColor = cs.onPrimary,
        disabledContainerColor = cs.surfaceContainerHigh,
        disabledContentColor = cs.onSurfaceVariant.copy(alpha = 0.6f)
    )
}

@Composable
fun yoruneErrorButtonColors(): ButtonColors {
    val cs = MaterialTheme.colorScheme
    return ButtonDefaults.buttonColors(
        containerColor = cs.error,
        contentColor = cs.onError,
        disabledContainerColor = cs.surfaceContainerHigh,
        disabledContentColor = cs.onSurfaceVariant.copy(alpha = 0.6f)
    )
}

@Composable
fun yoruneOutlinedButtonColors(): ButtonColors {
    val cs = MaterialTheme.colorScheme
    return ButtonDefaults.outlinedButtonColors(
        containerColor = Color.Transparent,
        contentColor = cs.onSurface,
        disabledContentColor = cs.onSurfaceVariant.copy(alpha = 0.5f)
    )
}

@Composable
fun yoruneOutlinedButtonBorder(): BorderStroke {
    return BorderStroke(1.dp, LocalYoruneColors.current.outlineStrong)
}

@Composable
fun creamInkCardBorder(): BorderStroke {
    return BorderStroke(1.dp, LocalYoruneColors.current.outlineSubtle)
}

/**
 * 1dp outlineSubtle edge border applied to modals, sheets, menus, and floating bars
 * in Dark and AMOLED themes where soft shadows are invisible against dark backgrounds.
 */
@Composable
fun creamInkModalBorder(): BorderStroke? {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    return if (extras.isDark) BorderStroke(1.dp, colors.outlineSubtle) else null
}

/**
 * Standard Cream Ink card container: cardSurface fill + 1dp outlineSubtle border, no shadow.
 */
@Composable
fun Modifier.creamInkCard(
    shape: Shape = RoundedCornerShape(LocalYoruneExtras.current.cardRadius),
    backgroundColor: Color = LocalYoruneColors.current.cardSurface
): Modifier {
    val colors = LocalYoruneColors.current
    return this
        .clip(shape)
        .background(backgroundColor)
        .border(1.dp, colors.outlineSubtle, shape)
}

/**
 * Adds a 1dp outlineSubtle border around sheets, dialogs, and menus in Dark and AMOLED themes.
 */
@Composable
fun Modifier.creamInkModalEdgeBorder(shape: Shape): Modifier {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    return if (extras.isDark) this.border(1.dp, colors.outlineSubtle, shape) else this
}

@Composable
fun yoruneTextButtonColors(): ButtonColors {
    val cs = MaterialTheme.colorScheme
    return ButtonDefaults.textButtonColors(
        contentColor = cs.primary,
        disabledContentColor = cs.onSurfaceVariant.copy(alpha = 0.5f)
    )
}

@Composable
fun yoruneCheckboxColors(): CheckboxColors {
    val cs = MaterialTheme.colorScheme
    return CheckboxDefaults.colors(
        checkedColor = cs.primary,
        uncheckedColor = cs.onSurfaceVariant,
        checkmarkColor = cs.onPrimary,
        disabledCheckedColor = cs.primary.copy(alpha = 0.4f),
        disabledUncheckedColor = cs.onSurfaceVariant.copy(alpha = 0.4f),
        disabledIndeterminateColor = cs.primary.copy(alpha = 0.4f)
    )
}

/**
 * Returns a tonal plate container fill that maintains soft contrast both on the page background
 * ([onCard] = false) and when nested inside a card or floating bar ([onCard] = true).
 */
@Composable
fun creamInkTonalPlateColor(onCard: Boolean = false): Color {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    return if (onCard) {
        if (extras.isDark) MaterialTheme.colorScheme.surfaceContainerHighest else colors.background
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
}

@Composable
fun yoruneListItemColors(
    containerColor: Color = MaterialTheme.colorScheme.background
): ListItemColors {
    val cs = MaterialTheme.colorScheme
    return ListItemDefaults.colors(
        containerColor = containerColor,
        headlineColor = cs.onSurface,
        supportingColor = cs.onSurfaceVariant,
        overlineColor = cs.onSurfaceVariant,
        leadingIconColor = cs.onSurfaceVariant,
        trailingIconColor = cs.onSurfaceVariant
    )
}

@Composable
fun yoruneMenuItemColors(): MenuItemColors {
    val cs = MaterialTheme.colorScheme
    return MenuDefaults.itemColors(
        textColor = cs.onSurface,
        leadingIconColor = cs.onSurfaceVariant,
        trailingIconColor = cs.onSurfaceVariant,
        disabledTextColor = cs.onSurfaceVariant.copy(alpha = 0.5f),
        disabledLeadingIconColor = cs.onSurfaceVariant.copy(alpha = 0.5f),
        disabledTrailingIconColor = cs.onSurfaceVariant.copy(alpha = 0.5f)
    )
}
