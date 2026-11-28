package com.zykrave.yorune.ui.theme

import androidx.compose.ui.graphics.Color

// Official Cream Ink Palette — Cream Light
val CreamLightBg = Color(0xFFF2EBDD)
val CreamLightSurface = Color(0xFFF9F4EA)
val CreamLightCardSurface = Color(0xFFFBF8F1)
val CreamLightCard = CreamLightCardSurface
val CreamLightInk = Color(0xFF1A1714)
val CreamLightMuted = Color(0xFF6E665B)
val CreamLightOutlineSubtle = Color(0xFFE2D8C6)
val CreamLightOutlineStrong = Color(0xFFC5B8A0)
val CreamLightOutline = CreamLightOutlineSubtle
val CreamLightError = Color(0xFFB3261E)
val CreamLightOnError = Color(0xFFFFFFFF)
val CreamLightScrim = Color(0x8A1A1714)
val CreamLightOverlay = Color(0xCC171512)
val CreamLightOnOverlay = Color(0xFFF2EBDD)
val CreamLightOverlayBorder = Color(0x3DF2EBDD)
val CreamLightShadow = Color(0x2E1A1714)

// Official Cream Ink Palette — Charcoal Dark (warm, never cold gray)
val CreamDarkBg = Color(0xFF171512)
val CreamDarkSurface = Color(0xFF1F1C18)
val CreamDarkCardSurface = Color(0xFF26221D)
val CreamDarkCard = CreamDarkCardSurface
val CreamDarkInk = Color(0xFFF2EBDD)
val CreamDarkMuted = Color(0xFFA39A8B)
val CreamDarkOutlineSubtle = Color(0xFF36312B)
val CreamDarkOutlineStrong = Color(0xFF544C42)
val CreamDarkOutline = CreamDarkOutlineSubtle
val CreamDarkError = Color(0xFFF28B82)
val CreamDarkOnError = Color(0xFF171512)
val CreamDarkScrim = Color(0xB80B0A09)
val CreamDarkOverlay = Color(0xCC171512)
val CreamDarkOnOverlay = Color(0xFFF2EBDD)
val CreamDarkOverlayBorder = Color(0x38F2EBDD)
val CreamDarkShadow = Color(0x660B0A09)

// Official Cream Ink Palette — AMOLED Black
val CreamAmoledBg = Color(0xFF000000)
val CreamAmoledSurface = Color(0xFF0B0A09)
val CreamAmoledCardSurface = Color(0xFF121110)
val CreamAmoledCard = CreamAmoledCardSurface
val CreamAmoledInk = Color(0xFFF2EBDD)
val CreamAmoledMuted = Color(0xFFA39A8B)
val CreamAmoledOutlineSubtle = Color(0xFF2A2622)
val CreamAmoledOutlineStrong = Color(0xFF474038)
val CreamAmoledOutline = CreamAmoledOutlineSubtle
val CreamAmoledError = Color(0xFFF28B82)
val CreamAmoledOnError = Color(0xFF000000)
val CreamAmoledScrim = Color(0xCC000000)
val CreamAmoledOverlay = Color(0xCC0B0A09)
val CreamAmoledOnOverlay = Color(0xFFF2EBDD)
val CreamAmoledOverlayBorder = Color(0x38F2EBDD)
val CreamAmoledShadow = Color(0x80000000)

// Red Spark — used strictly for NEW / LIVE badges and the active favorite heart (< 5% of screen)
val CreamRedSpark = Color(0xFFE5383B)

// Shared Accent On-Colors
val AccentOnLight = Color(0xFFFFFFFF)
val AccentOnDark = Color(0xFF171512)
val AccentOnAmoled = Color(0xFF0B0A09)

// Video Player Canvas (true black for letterbox / video surface)
val VideoPlayerCanvas = Color(0xFF000000)

// Surface Container Highest warm elevations (no white in Light)
val CreamLightSurfaceHighest = CreamLightCard
val CreamDarkSurfaceHighest = Color(0xFF2F2A24)
val CreamAmoledSurfaceHighest = Color(0xFF1C1915)

enum class ThemeMode(val label: String) {
    LIGHT("Cream Light"),
    DARK("Charcoal Dark"),
    AMOLED("AMOLED Black"),
    SYSTEM("Follow System")
}

/**
 * Selectable accent presets.
 * Light mode uses deep, rich inks paired with white text (WCAG AA >= 4.5:1).
 * Dark and AMOLED modes use lighter tints paired with warm dark ink (WCAG AA >= 4.5:1 on both
 * dark text on accent AND accent on dark surfaces/cards).
 */
enum class AccentPreset(
    val label: String,
    val lightColor: Color,
    val darkColor: Color,
    val onLightColor: Color = AccentOnLight,
    val onDarkColor: Color = AccentOnDark
) {
    CRIMSON("Warm Ink Crimson", Color(0xFFD1243B), Color(0xFFFF8A96)),
    INDIGO("Indigo Ink", Color(0xFF4F33E0), Color(0xFFB3A6FF)),
    TEAL("Muted Teal", Color(0xFF096E61), Color(0xFF5AD9C6)),
    COBALT("Cobalt Ink", Color(0xFF2952CC), Color(0xFF8FB3FF)),
    OCHRE("Amber Ochre", Color(0xFF945210), Color(0xFFF0B06A)),
    SAGE("Sage Moss", Color(0xFF2C6B46), Color(0xFF84D1A1)),
    CHARCOAL("Monochrome Ink", Color(0xFF2D2926), Color(0xFFE2DACB))
}

enum class FontChoice(val label: String) {
    MANROPE("Manrope (Cream Ink)"),
    PLUS_JAKARTA("Plus Jakarta Sans"),
    JETBRAINS_MONO("JetBrains Mono")
}
