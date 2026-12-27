package com.zykrave.yorune.widget

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.graphics.toArgb
import com.zykrave.yorune.R
import com.zykrave.yorune.data.local.YoruneSettings
import com.zykrave.yorune.ui.common.formatCompactDuration
import com.zykrave.yorune.ui.theme.AccentPreset
import com.zykrave.yorune.ui.theme.ThemeMode
import com.zykrave.yorune.ui.theme.resolveCreamInkTheme

data class WidgetThemeState(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val accentPreset: AccentPreset = AccentPreset.CRIMSON,
    val lightAccentPreset: AccentPreset = AccentPreset.CRIMSON,
    val darkAccentPreset: AccentPreset = AccentPreset.CRIMSON,
    val customAccentArgb: Int? = null,
    val lightCustomAccentArgb: Int? = null,
    val darkCustomAccentArgb: Int? = null,
    val usePerThemeAccent: Boolean = false,
    val reducedMotion: Boolean = false
) {
    fun activeAccentFor(isDark: Boolean): AccentPreset =
        if (!usePerThemeAccent) accentPreset
        else if (isDark) darkAccentPreset else lightAccentPreset

    fun activeCustomAccentFor(isDark: Boolean): Int? =
        if (!usePerThemeAccent) customAccentArgb
        else if (isDark) darkCustomAccentArgb else lightCustomAccentArgb
}

data class ResolvedWidgetTheme(
    val effectiveMode: ThemeMode,
    val isDark: Boolean,
    val backgroundRes: Int,
    val cardRes: Int,
    val textArgb: Int,
    val mutedTextArgb: Int,
    val hairlineArgb: Int,
    val accentArgb: Int,
    val onAccentArgb: Int,
    val reducedMotion: Boolean
)

data class WidgetMusicState(
    val trackUri: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val artworkUri: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val defaultCoverKey: String? = null
) {
    val hasActiveTrack: Boolean
        get() = !trackUri.isNullOrBlank() && !title.isNullOrBlank()

    val progressPermille: Int
        get() = if (durationMs > 0L) {
            ((positionMs.coerceAtLeast(0L) * 1000L) / durationMs).toInt().coerceIn(0, 1000)
        } else {
            0
        }
}

data class WidgetVideoState(
    val videoUri: String? = null,
    val title: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
) {
    val hasVideo: Boolean
        get() = !videoUri.isNullOrBlank() && !title.isNullOrBlank()

    val progressPermille: Int
        get() = if (durationMs > 0L) {
            ((positionMs.coerceAtLeast(0L) * 1000L) / durationMs).toInt().coerceIn(0, 1000)
        } else {
            0
        }

    val progressPercent: Int
        get() = (progressPermille / 10).coerceIn(0, 100)

    fun formatMetaLabel(): String {
        if (durationMs <= 0L) {
            return if (positionMs > 0L) "${formatClock(positionMs)} watched" else "Ready to resume"
        }
        val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)
        return if (remainingMs >= 1_000L && positionMs < durationMs) {
            "${formatClock(remainingMs)} left"
        } else {
            "$progressPercent% watched"
        }
    }

    companion object {
        fun formatClock(ms: Long): String = formatCompactDuration(ms)
    }
}

/**
 * Synchronous SharedPreferences store shared across the app process, MediaSessionService,
 * BroadcastReceivers, and AppWidgetProviders so widgets survive process death and device reboot.
 */
object WidgetStateStore {
    private const val PREFS_NAME = "yorune_widget_state"

    private const val KEY_THEME_INITIALIZED = "theme_initialized"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_ACCENT_PRESET = "accent_preset"
    private const val KEY_LIGHT_ACCENT = "light_accent"
    private const val KEY_DARK_ACCENT = "dark_accent"
    private const val KEY_CUSTOM_ACCENT_ARGB = "custom_accent_argb"
    private const val KEY_LIGHT_CUSTOM_ACCENT_ARGB = "light_custom_accent_argb"
    private const val KEY_DARK_CUSTOM_ACCENT_ARGB = "dark_custom_accent_argb"
    private const val KEY_PER_THEME_ACCENT = "per_theme_accent"
    private const val KEY_REDUCED_MOTION = "reduced_motion"

    private const val KEY_MUSIC_URI = "music_uri"
    private const val KEY_MUSIC_TITLE = "music_title"
    private const val KEY_MUSIC_ARTIST = "music_artist"
    private const val KEY_MUSIC_ART_URI = "music_art_uri"
    private const val KEY_MUSIC_DEFAULT_COVER_KEY = "music_default_cover_key"
    private const val KEY_MUSIC_PLAYING = "music_playing"
    private const val KEY_MUSIC_POS_MS = "music_pos_ms"
    private const val KEY_MUSIC_DUR_MS = "music_dur_ms"

    private const val KEY_VIDEO_URI = "video_uri"
    private const val KEY_VIDEO_TITLE = "video_title"
    private const val KEY_VIDEO_POS_MS = "video_pos_ms"
    private const val KEY_VIDEO_DUR_MS = "video_dur_ms"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isSystemDark(context: Context): Boolean {
        val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return uiMode == Configuration.UI_MODE_NIGHT_YES
    }

    fun isThemeInitialized(context: Context): Boolean =
        prefs(context).getBoolean(KEY_THEME_INITIALIZED, false)

    fun saveThemeFromSettings(context: Context, settings: YoruneSettings) {
        val editor = prefs(context).edit()
            .putBoolean(KEY_THEME_INITIALIZED, true)
            .putString(KEY_THEME_MODE, settings.themeMode.name)
            .putString(KEY_ACCENT_PRESET, settings.accentPreset.name)
            .putString(KEY_LIGHT_ACCENT, settings.lightAccentPreset.name)
            .putString(KEY_DARK_ACCENT, settings.darkAccentPreset.name)
            .putBoolean(KEY_PER_THEME_ACCENT, settings.usePerThemeAccent)
            .putBoolean(KEY_REDUCED_MOTION, settings.reducedMotion)
        if (settings.customAccentArgb != null) editor.putInt(KEY_CUSTOM_ACCENT_ARGB, settings.customAccentArgb) else editor.remove(KEY_CUSTOM_ACCENT_ARGB)
        if (settings.lightCustomAccentArgb != null) editor.putInt(KEY_LIGHT_CUSTOM_ACCENT_ARGB, settings.lightCustomAccentArgb) else editor.remove(KEY_LIGHT_CUSTOM_ACCENT_ARGB)
        if (settings.darkCustomAccentArgb != null) editor.putInt(KEY_DARK_CUSTOM_ACCENT_ARGB, settings.darkCustomAccentArgb) else editor.remove(KEY_DARK_CUSTOM_ACCENT_ARGB)
        editor.apply()
    }

    fun readThemeState(context: Context): WidgetThemeState {
        val p = prefs(context)
        return WidgetThemeState(
            themeMode = parseEnum(p.getString(KEY_THEME_MODE, null), ThemeMode.LIGHT),
            accentPreset = parseEnum(p.getString(KEY_ACCENT_PRESET, null), AccentPreset.CRIMSON),
            lightAccentPreset = parseEnum(p.getString(KEY_LIGHT_ACCENT, null), AccentPreset.CRIMSON),
            darkAccentPreset = parseEnum(p.getString(KEY_DARK_ACCENT, null), AccentPreset.CRIMSON),
            customAccentArgb = if (p.contains(KEY_CUSTOM_ACCENT_ARGB)) p.getInt(KEY_CUSTOM_ACCENT_ARGB, 0) else null,
            lightCustomAccentArgb = if (p.contains(KEY_LIGHT_CUSTOM_ACCENT_ARGB)) p.getInt(KEY_LIGHT_CUSTOM_ACCENT_ARGB, 0) else null,
            darkCustomAccentArgb = if (p.contains(KEY_DARK_CUSTOM_ACCENT_ARGB)) p.getInt(KEY_DARK_CUSTOM_ACCENT_ARGB, 0) else null,
            usePerThemeAccent = p.getBoolean(KEY_PER_THEME_ACCENT, false),
            reducedMotion = p.getBoolean(KEY_REDUCED_MOTION, false)
        )
    }

    fun resolveTheme(context: Context, state: WidgetThemeState = readThemeState(context)): ResolvedWidgetTheme {
        val sysDark = isSystemDark(context)
        val isDark = when (state.themeMode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK, ThemeMode.AMOLED -> true
            ThemeMode.SYSTEM -> sysDark
        }
        val activeAccent = state.activeAccentFor(isDark)
        val activeCustomColor = state.activeCustomAccentFor(isDark)?.let { androidx.compose.ui.graphics.Color(it) }
        val resolved = resolveCreamInkTheme(
            mode = state.themeMode,
            systemDark = sysDark,
            accentPreset = activeAccent,
            dynamicArtworkAccent = null,
            customAccentColor = activeCustomColor
        )
        val colors = resolved.semanticColors
        val bgRes = when (resolved.effectiveMode) {
            ThemeMode.LIGHT -> R.drawable.widget_bg_light
            ThemeMode.DARK -> R.drawable.widget_bg_dark
            ThemeMode.AMOLED, ThemeMode.SYSTEM -> R.drawable.widget_bg_amoled
        }
        val cardRes = when (resolved.effectiveMode) {
            ThemeMode.LIGHT -> R.drawable.widget_card_light
            ThemeMode.DARK -> R.drawable.widget_card_dark
            ThemeMode.AMOLED, ThemeMode.SYSTEM -> R.drawable.widget_card_amoled
        }
        return ResolvedWidgetTheme(
            effectiveMode = resolved.effectiveMode,
            isDark = resolved.isDark,
            backgroundRes = bgRes,
            cardRes = cardRes,
            textArgb = colors.onSurface.toArgb(),
            mutedTextArgb = colors.mutedText.toArgb(),
            hairlineArgb = colors.hairline.toArgb(),
            accentArgb = colors.accent.toArgb(),
            onAccentArgb = colors.onAccent.toArgb(),
            reducedMotion = state.reducedMotion
        )
    }

    fun saveMusicState(context: Context, state: WidgetMusicState) {
        prefs(context).edit()
            .putString(KEY_MUSIC_URI, state.trackUri)
            .putString(KEY_MUSIC_TITLE, state.title)
            .putString(KEY_MUSIC_ARTIST, state.artist)
            .putString(KEY_MUSIC_ART_URI, state.artworkUri)
            .putBoolean(KEY_MUSIC_PLAYING, state.isPlaying)
            .putLong(KEY_MUSIC_POS_MS, state.positionMs.coerceAtLeast(0L))
            .putLong(KEY_MUSIC_DUR_MS, state.durationMs.coerceAtLeast(0L))
            .putString(KEY_MUSIC_DEFAULT_COVER_KEY, state.defaultCoverKey)
            .apply()
    }

    fun readMusicState(context: Context): WidgetMusicState {
        val p = prefs(context)
        return WidgetMusicState(
            trackUri = p.getString(KEY_MUSIC_URI, null),
            title = p.getString(KEY_MUSIC_TITLE, null),
            artist = p.getString(KEY_MUSIC_ARTIST, null),
            artworkUri = p.getString(KEY_MUSIC_ART_URI, null),
            isPlaying = p.getBoolean(KEY_MUSIC_PLAYING, false),
            positionMs = p.getLong(KEY_MUSIC_POS_MS, 0L),
            durationMs = p.getLong(KEY_MUSIC_DUR_MS, 0L),
            defaultCoverKey = p.getString(KEY_MUSIC_DEFAULT_COVER_KEY, null)
        )
    }

    fun markPlaybackStopped(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_MUSIC_PLAYING, false)
            .apply()
    }

    fun clearMusicState(context: Context) {
        saveMusicState(context, WidgetMusicState())
    }

    fun saveVideoState(context: Context, state: WidgetVideoState) {
        prefs(context).edit()
            .putString(KEY_VIDEO_URI, state.videoUri)
            .putString(KEY_VIDEO_TITLE, state.title)
            .putLong(KEY_VIDEO_POS_MS, state.positionMs.coerceAtLeast(0L))
            .putLong(KEY_VIDEO_DUR_MS, state.durationMs.coerceAtLeast(0L))
            .apply()
    }

    fun readVideoState(context: Context): WidgetVideoState {
        val p = prefs(context)
        return WidgetVideoState(
            videoUri = p.getString(KEY_VIDEO_URI, null),
            title = p.getString(KEY_VIDEO_TITLE, null),
            positionMs = p.getLong(KEY_VIDEO_POS_MS, 0L),
            durationMs = p.getLong(KEY_VIDEO_DUR_MS, 0L)
        )
    }

    fun clearVideoState(context: Context) {
        saveVideoState(context, WidgetVideoState())
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
        if (raw.isNullOrBlank()) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }
}
