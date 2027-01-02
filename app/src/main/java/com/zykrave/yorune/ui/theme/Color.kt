package com.zykrave.yorune.ui.theme

import androidx.compose.ui.graphics.Color

// Official Cream Ink Palette — Cream Light
val CreamLightBg = Color(0xFFEEF1F7)
val CreamLightSurface = Color(0xFFF6F8FC)
val CreamLightCardSurface = Color(0xFFFFFFFF)
val CreamLightCard = CreamLightCardSurface
val CreamLightInk = Color(0xFF111827)
val CreamLightMuted = Color(0xFF56607A)
val CreamLightOutlineSubtle = Color(0xFFD8DEEA)
val CreamLightOutlineStrong = Color(0xFFB4BDD0)
val CreamLightOutline = CreamLightOutlineSubtle
val CreamLightError = Color(0xFFB3261E)
val CreamLightOnError = Color(0xFFFFFFFF)
val CreamLightScrim = Color(0x8A111827)
val CreamLightOverlay = Color(0xCC0C1020)
val CreamLightOnOverlay = Color(0xFFE8ECF6)
val CreamLightOverlayBorder = Color(0x3DE8ECF6)
val CreamLightShadow = Color(0x2E111827)

// Official Cream Ink Palette — Charcoal Dark (warm, never cold gray)
val CreamDarkBg = Color(0xFF0C1020)
val CreamDarkSurface = Color(0xFF11162A)
val CreamDarkCardSurface = Color(0xFF171D33)
val CreamDarkCard = CreamDarkCardSurface
val CreamDarkInk = Color(0xFFE8ECF6)
val CreamDarkMuted = Color(0xFF9AA3BC)
val CreamDarkOutlineSubtle = Color(0xFF2A3150)
val CreamDarkOutlineStrong = Color(0xFF434C6E)
val CreamDarkOutline = CreamDarkOutlineSubtle
val CreamDarkError = Color(0xFFF28B82)
val CreamDarkOnError = Color(0xFF0C1020)
val CreamDarkScrim = Color(0xB80C1020)
val CreamDarkOverlay = Color(0xCC0C1020)
val CreamDarkOnOverlay = Color(0xFFE8ECF6)
val CreamDarkOverlayBorder = Color(0x38E8ECF6)
val CreamDarkShadow = Color(0x660C1020)

// Official Cream Ink Palette — AMOLED Black
val CreamAmoledBg = Color(0xFF000000)
val CreamAmoledSurface = Color(0xFF080A12)
val CreamAmoledCardSurface = Color(0xFF10131F)
val CreamAmoledCard = CreamAmoledCardSurface
val CreamAmoledInk = Color(0xFFE8ECF6)
val CreamAmoledMuted = Color(0xFF9AA3BC)
val CreamAmoledOutlineSubtle = Color(0xFF1F2438)
val CreamAmoledOutlineStrong = Color(0xFF343B55)
val CreamAmoledOutline = CreamAmoledOutlineSubtle
val CreamAmoledError = Color(0xFFF28B82)
val CreamAmoledOnError = Color(0xFF000000)
val CreamAmoledScrim = Color(0xCC000000)
val CreamAmoledOverlay = Color(0xCC0C1020)
val CreamAmoledOnOverlay = Color(0xFFE8ECF6)
val CreamAmoledOverlayBorder = Color(0x38E8ECF6)
val CreamAmoledShadow = Color(0x80000000)

// Red Spark — used strictly for NEW / LIVE badges and the active favorite heart (< 5% of screen)
val CreamRedSpark = Color(0xFFE5383B)

// Shared Accent On-Colors
val AccentOnLight = Color(0xFFFFFFFF)
val AccentOnDark = Color(0xFF0C1020)
val AccentOnAmoled = Color(0xFF000000)

// Default accent (CRIMSON) tonal container tokens
val CreamLightTonal = Color(0xFFDCE3F5)
val CreamDarkTonal = Color(0xFF26305A)
val CreamAmoledTonal = Color(0xFF26305A)

// Video Player Canvas (true black for letterbox / video surface)
val VideoPlayerCanvas = Color(0xFF000000)

// Surface Container Highest warm elevations (no white in Light)
val CreamLightSurfaceHighest = CreamLightCard
val CreamDarkSurfaceHighest = Color(0xFF202742)
val CreamAmoledSurfaceHighest = Color(0xFF181C2B)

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
    CRIMSON("Warm Ink Crimson", Color(0xFF1E3A8A), Color(0xFF8EA6F8)),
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
