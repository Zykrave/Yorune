package com.zykrave.yorune.ui.settings

import androidx.compose.ui.graphics.vector.ImageVector
import com.zykrave.yorune.BuildConfig
import com.zykrave.yorune.data.local.HomeSection
import com.zykrave.yorune.data.local.PlaybackProfileEntity
import com.zykrave.yorune.data.local.ScanFolderEntity
import com.zykrave.yorune.data.local.YoruneSettings
import com.zykrave.yorune.data.media.GitHubUpdateChecker
import com.zykrave.yorune.domain.EffectivePerformanceTier
import com.zykrave.yorune.playback.EqualizerState
import com.zykrave.yorune.playback.PlaybackUiState
import com.zykrave.yorune.ui.common.formatFileSize
import com.zykrave.yorune.ui.theme.YoruneIcons

enum class SettingsGroup(val label: String) {
    LOOK_AND_FEEL("Look and feel"),
    PLAYBACK("Playback"),
    LIBRARY("Library"),
    DATA("Data"),
    SYSTEM("System"),
    ABOUT("About")
}

enum class SettingsSection(
    val id: String,
    val title: String,
    val group: SettingsGroup,
    val icon: ImageVector
) {
    // Look and feel
    APPEARANCE("appearance", "Appearance", SettingsGroup.LOOK_AND_FEEL, YoruneIcons.Palette),
    HOME_SCREEN("home_screen", "Home Screen", SettingsGroup.LOOK_AND_FEEL, YoruneIcons.Home),
    NAVIGATION("navigation", "Navigation", SettingsGroup.LOOK_AND_FEEL, YoruneIcons.Explore),

    // Playback
    MUSIC_PLAYBACK("music_playback", "Music Playback", SettingsGroup.PLAYBACK, YoruneIcons.MusicNote),
    EQUALIZER_AUDIO("equalizer_audio", "Equalizer and Audio Output", SettingsGroup.PLAYBACK, YoruneIcons.Equalizer),
    PLAYBACK_PROFILES("playback_profiles", "Playback Profiles", SettingsGroup.PLAYBACK, YoruneIcons.Tune),
    VIDEO_PLAYBACK("video_playback", "Video Playback", SettingsGroup.PLAYBACK, YoruneIcons.Movie),
    GESTURES("gestures", "Gestures", SettingsGroup.PLAYBACK, YoruneIcons.TouchApp),
    LYRICS("lyrics", "Lyrics", SettingsGroup.PLAYBACK, YoruneIcons.Lyrics),

    // Library
    LIBRARY_SCANNING("library_scanning", "Library and Folder Scanning", SettingsGroup.LIBRARY, YoruneIcons.LibraryMusic),
    FILE_MANAGER("file_manager", "File Manager", SettingsGroup.LIBRARY, YoruneIcons.Folder),
    STORAGE_CACHE("storage_cache", "Storage and Cache", SettingsGroup.LIBRARY, YoruneIcons.Storage),

    // Data
    BACKUP_RESTORE("backup_restore", "Backup and Restore", SettingsGroup.DATA, YoruneIcons.Archive),
    STATS_ACHIEVEMENTS("stats_achievements", "Statistics and Achievements", SettingsGroup.DATA, YoruneIcons.BarChart),

    // System
    NOTIFICATIONS("notifications", "Notifications", SettingsGroup.SYSTEM, YoruneIcons.Notifications),
    PERFORMANCE_BATTERY("performance_battery", "Performance and Battery", SettingsGroup.SYSTEM, YoruneIcons.Speed),
    ACCESSIBILITY("accessibility", "Accessibility", SettingsGroup.SYSTEM, YoruneIcons.AccessibilityNew),
    LANGUAGE("language", "Language", SettingsGroup.SYSTEM, YoruneIcons.Language),

    // About
    ABOUT("about", "About", SettingsGroup.ABOUT, YoruneIcons.Info),
    GITHUB_UPDATES("github_updates", "GitHub Updates", SettingsGroup.ABOUT, YoruneIcons.SystemUpdate)
}

data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val section: SettingsSection,
    val anchorId: String,
    val keywords: List<String>
)

data class SettingsHubContext(
    val settings: YoruneSettings,
    val isDark: Boolean,
    val eqState: EqualizerState,
    val playbackState: PlaybackUiState,
    val profiles: List<PlaybackProfileEntity>,
    val scanFolders: List<ScanFolderEntity>,
    val perfTier: EffectivePerformanceTier,
    val trackCount: Int,
    val videoCount: Int,
    val cacheSizeBytes: Long,
    val unlockedAchievements: Int,
    val totalAchievements: Int,
    val updateStatus: String,
    val notificationsGranted: Boolean
)

fun buildSectionSubtitle(section: SettingsSection, ctx: SettingsHubContext): String {
    val s = ctx.settings
    return when (section) {
        SettingsSection.APPEARANCE -> {
            val accent = if (s.activeCustomAccentFor(ctx.isDark) != null) {
                "Custom"
            } else {
                s.activeAccentFor(ctx.isDark).label
            }
            "${s.themeMode.label} · $accent · ${s.fontChoice.label}"
        }
        SettingsSection.HOME_SCREEN -> {
            val visibleCount = s.orderedHomeSections.size
            val totalCount = HomeSection.entries.size
            val layout = if (s.homeCompactGrid) "Compact grid" else "Standard cards"
            "$visibleCount of $totalCount sections · $layout"
        }
        SettingsSection.NAVIGATION -> {
            val miniLabel = if (s.miniPlayerMusicOnly) "Music tabs only" else "All tabs"
            val autoHideLabel = if (s.hideNavBarOnScroll) "Auto-hide on" else "Always visible"
            "${s.orderedNavTabs.size} tabs · $autoHideLabel · $miniLabel"
        }
        SettingsSection.MUSIC_PLAYBACK -> {
            val zv = if (s.zeroVolumeAutoPause) "Zero-vol pause on" else "Zero-vol pause off"
            val transition = if (s.crossfadeEnabled) "Crossfade ${s.crossfadeSeconds}s" else "Gapless"
            "$zv · $transition"
        }
        SettingsSection.EQUALIZER_AUDIO -> {
            val eqText = if (ctx.eqState.enabled) "EQ ${ctx.eqState.activePresetName}" else "EQ Off"
            "$eqText · ${ctx.playbackState.activeAudioOutput}"
        }
        SettingsSection.PLAYBACK_PROFILES -> {
            val active = ctx.profiles.firstOrNull { it.id == s.activeProfileId }?.name
            if (active != null) "Active: $active · ${ctx.profiles.size} profiles"
            else "${ctx.profiles.size} profiles available"
        }
        SettingsSection.VIDEO_PLAYBACK -> {
            val dec = if (s.videoDefaultHwDecode) "HW decode" else "SW decode"
            val autoNext = if (s.videoAutoPlayNext) "Auto-play next on" else "Auto-play next off"
            "$dec · $autoNext · Subtitles ${s.subtitleFontSizeSp}sp"
        }
        SettingsSection.GESTURES -> {
            val pinch = if (s.videoPinchZoom) "Pinch zoom on" else "Pinch zoom off"
            "$pinch · Double-tap & swipes"
        }
        SettingsSection.LYRICS -> {
            "Display: ${s.lyricsDisplayMode.label} · Offline LRC sync"
        }
        SettingsSection.LIBRARY_SCANNING -> {
            val excluded = ctx.scanFolders.count { it.isExcluded }
            val saf = ctx.scanFolders.count { !it.isExcluded }
            when {
                excluded > 0 && saf > 0 -> "$saf custom · $excluded excluded"
                excluded > 0 -> "$excluded excluded folder(s)"
                saf > 0 -> "$saf custom folder(s) linked"
                else -> "${ctx.trackCount} tracks · ${ctx.videoCount} videos"
            }
        }
        SettingsSection.FILE_MANAGER -> {
            val safCount = ctx.scanFolders.count { it.storageType == "SAF" }
            if (safCount > 0) "$safCount SAF storage root(s) linked"
            else "Browse internal, SD card & USB folders"
        }
        SettingsSection.STORAGE_CACHE -> {
            "${formatFileSize(ctx.cacheSizeBytes)} cache · ${ctx.trackCount + ctx.videoCount} media items"
        }
        SettingsSection.BACKUP_RESTORE -> {
            "Plain ZIP or AES-256 encrypted archives"
        }
        SettingsSection.STATS_ACHIEVEMENTS -> {
            if (ctx.totalAchievements > 0) "${ctx.unlockedAchievements}/${ctx.totalAchievements} achievements unlocked"
            else "Listening & watching activity"
        }
        SettingsSection.NOTIFICATIONS -> {
            val perm = if (ctx.notificationsGranted) "Allowed" else "Permission off"
            val close = if (s.stopPlaybackOnAppClose) "Stops on close" else "Keeps playing"
            "$perm · $close"
        }
        SettingsSection.PERFORMANCE_BATTERY -> {
            val ram = if (s.lowRamMode) "Low-RAM forced" else ctx.perfTier.tier.label
            "${s.performanceMode.label} · $ram"
        }
        SettingsSection.ACCESSIBILITY -> {
            val motion = if (s.reducedMotion) "Reduced motion on" else "Standard motion"
            val haptics = if (s.hapticFeedback) "Haptics on" else "Haptics off"
            "$haptics · $motion · Subtitles ${s.subtitleFontSizeSp}sp"
        }
        SettingsSection.LANGUAGE -> {
            "English (Default)"
        }
        SettingsSection.ABOUT -> {
            "Yorune v${BuildConfig.VERSION_NAME} · Offline-first"
        }
        SettingsSection.GITHUB_UPDATES -> {
            if (ctx.updateStatus.isNotBlank()) ctx.updateStatus
            else "Installed v${BuildConfig.VERSION_NAME} · ${GitHubUpdateChecker.REPO_SLUG}"
        }
    }
}

val ALL_SETTINGS_SEARCH_ENTRIES: List<SettingsSearchEntry> = listOf(
    // Appearance
    SettingsSearchEntry(
        id = "theme_mode",
        title = "Theme Mode",
        subtitle = "Cream Light, Charcoal Dark, AMOLED Black, Follow System",
        section = SettingsSection.APPEARANCE,
        anchorId = "theme_mode",
        keywords = listOf("theme", "light", "dark", "amoled", "black", "system", "cream ink", "appearance")
    ),
    SettingsSearchEntry(
        id = "accent_color",
        title = "Accent Color & Per-Theme Accents",
        subtitle = "Accent swatches, separate light/dark accents, dynamic artwork accent",
        section = SettingsSection.APPEARANCE,
        anchorId = "theme_mode",
        keywords = listOf("accent", "color", "crimson", "indigo", "teal", "cobalt", "ochre", "sage", "dynamic", "artwork", "separate")
    ),
    SettingsSearchEntry(
        id = "font_family",
        title = "Font Family",
        subtitle = "Manrope, Plus Jakarta Sans, JetBrains Mono",
        section = SettingsSection.APPEARANCE,
        anchorId = "font_family",
        keywords = listOf("font", "typography", "manrope", "jakarta", "jetbrains", "mono", "text")
    ),
    SettingsSearchEntry(
        id = "corner_radius_motion",
        title = "Corner Radius & Animation Speed",
        subtitle = "Corner scale, animation speed, reduced motion",
        section = SettingsSection.APPEARANCE,
        anchorId = "shape_motion",
        keywords = listOf("corner", "radius", "animation", "speed", "motion", "reduced")
    ),
    SettingsSearchEntry(
        id = "motion_effects",
        title = "Motion effects",
        subtitle = "Screen transitions, player motion, list item entrance, top bar, album art scale",
        section = SettingsSection.APPEARANCE,
        anchorId = "motion_effects",
        keywords = listOf("animation", "motion", "transition", "scroll", "parallax", "player", "top bar", "album art")
    ),
    SettingsSearchEntry(
        id = "motion_screen_transitions",
        title = "Screen transitions",
        subtitle = "Smooth transitions when switching tabs or screens",
        section = SettingsSection.APPEARANCE,
        anchorId = "motion_effects",
        keywords = listOf("screen", "transition", "animation", "motion")
    ),
    SettingsSearchEntry(
        id = "motion_player",
        title = "Player open and close motion",
        subtitle = "Animate opening and closing the Now Playing sheet",
        section = SettingsSection.APPEARANCE,
        anchorId = "motion_effects",
        keywords = listOf("player", "sheet", "open", "close", "motion", "animation")
    ),
    SettingsSearchEntry(
        id = "motion_item_entrance",
        title = "List items animate in",
        subtitle = "Animate list and grid items on open and scroll",
        section = SettingsSection.APPEARANCE,
        anchorId = "motion_effects",
        keywords = listOf("list", "item", "entrance", "scroll", "motion", "animation")
    ),
    SettingsSearchEntry(
        id = "motion_top_bar",
        title = "Top bar effects",
        subtitle = "Collapsing top bar motion effects",
        section = SettingsSection.APPEARANCE,
        anchorId = "motion_effects",
        keywords = listOf("top bar", "collapse", "motion", "animation")
    ),
    SettingsSearchEntry(
        id = "motion_art_scale",
        title = "Album art scale on scroll",
        subtitle = "Scale or parallax header artwork while scrolling",
        section = SettingsSection.APPEARANCE,
        anchorId = "motion_effects",
        keywords = listOf("album", "art", "scale", "parallax", "scroll", "motion")
    ),
    SettingsSearchEntry(
        id = "motion_edge_fade",
        title = "Edge fade while scrolling",
        subtitle = "Items fade and float smoothly at the top and bottom edges",
        section = SettingsSection.APPEARANCE,
        anchorId = "motion_effects",
        keywords = listOf("fade", "edge", "scroll", "float", "water", "animation", "strength")
    ),
    SettingsSearchEntry(
        id = "song_view_style",
        title = "Song view style",
        subtitle = "Choose how songs are displayed in the Music tab",
        section = SettingsSection.APPEARANCE,
        anchorId = "song_view_style",
        keywords = listOf("song", "view", "style", "list", "grid", "music", "layout")
    ),
    SettingsSearchEntry(
        id = "follow_playing_song",
        title = "Follow playing song",
        subtitle = "Scroll the list to the song that is playing",
        section = SettingsSection.APPEARANCE,
        anchorId = "song_view_style",
        keywords = listOf("follow", "playing", "scroll", "locate", "current song")
    ),
    SettingsSearchEntry(
        id = "reset_appearance",
        title = "Reset all appearance settings",
        subtitle = "Restore theme, accents, font, and visual styling to defaults",
        section = SettingsSection.APPEARANCE,
        anchorId = "reset_appearance",
        keywords = listOf("reset", "appearance", "default", "restore")
    ),

    // Home Screen
    SettingsSearchEntry(
        id = "customize_home",
        title = "Customize Home screen",
        subtitle = "Reorder or show and hide Home dashboard sections",
        section = SettingsSection.HOME_SCREEN,
        anchorId = "customize_home",
        keywords = listOf("home", "customize", "sections", "dashboard", "reorder", "hide", "compact", "grid")
    ),

    // Navigation
    SettingsSearchEntry(
        id = "mini_player",
        title = "Mini-Player Behavior & Liquid Fill",
        subtitle = "Show on music screens only, animated liquid-fill progress",
        section = SettingsSection.NAVIGATION,
        anchorId = "mini_player",
        keywords = listOf("mini", "player", "liquid", "wave", "progress", "music only")
    ),
    SettingsSearchEntry(
        id = "hide_nav_on_scroll",
        title = "Hide navigation bar when scrolling",
        subtitle = "Automatically hides the floating bar while scrolling down",
        section = SettingsSection.NAVIGATION,
        anchorId = "bottom_bar",
        keywords = listOf("hide", "navigation", "nav", "bar", "scroll", "scrolling", "auto-hide", "floating", "bottom")
    ),
    SettingsSearchEntry(
        id = "bottom_bar_tabs",
        title = "Bottom Bar Destinations",
        subtitle = "Reorder bottom navigation tabs and restore defaults",
        section = SettingsSection.NAVIGATION,
        anchorId = "bottom_bar",
        keywords = listOf("navigation", "bottom", "bar", "tabs", "destinations", "reorder")
    ),

    // Music Playback
    SettingsSearchEntry(
        id = "music_zero_volume",
        title = "Zero-Volume Auto-Pause & Resume (Music)",
        subtitle = "Auto-pause at volume 0 and resume when volume returns",
        section = SettingsSection.MUSIC_PLAYBACK,
        anchorId = "zero_volume_pause",
        keywords = listOf("zero", "volume", "auto", "pause", "resume", "mute", "silent", "music")
    ),
    SettingsSearchEntry(
        id = "crossfade_gapless",
        title = "Crossfade, Gapless & Volume Normalization",
        subtitle = "Smooth transitions, gapless playback, loudness normalization, default speed",
        section = SettingsSection.MUSIC_PLAYBACK,
        anchorId = "transitions_audio",
        keywords = listOf("crossfade", "gapless", "fade", "normalization", "loudness", "speed", "tempo", "music")
    ),
    SettingsSearchEntry(
        id = "queue_sleep_timer",
        title = "Persistent Queue & Sleep Timer",
        subtitle = "Restore queue across restarts and schedule playback sleep timer",
        section = SettingsSection.MUSIC_PLAYBACK,
        anchorId = "queue_sleep",
        keywords = listOf("queue", "persistent", "sleep", "timer", "countdown", "restore")
    ),
    SettingsSearchEntry(
        id = "headphone_close_behavior",
        title = "Headphones, Bluetooth & Close Behavior",
        subtitle = "Pause on headphone/BT disconnect, stop playback when app closed",
        section = SettingsSection.MUSIC_PLAYBACK,
        anchorId = "close_devices",
        keywords = listOf("headphone", "bluetooth", "bt", "disconnect", "close", "recents", "background", "stop")
    ),
    SettingsSearchEntry(
        id = "now_playing_visuals",
        title = "Now Playing Layout & Artwork",
        subtitle = "Artwork rotation, parallax, and Now Playing layout style",
        section = SettingsSection.MUSIC_PLAYBACK,
        anchorId = "now_playing_visuals",
        keywords = listOf("now playing", "artwork", "rotation", "vinyl", "parallax", "layout")
    ),

    // Equalizer & Audio Output
    SettingsSearchEntry(
        id = "equalizer_bands",
        title = "10-Band Equalizer & Presets",
        subtitle = "Enable EQ, choose built-in presets, adjust frequency bands",
        section = SettingsSection.EQUALIZER_AUDIO,
        anchorId = "eq_controls",
        keywords = listOf("equalizer", "eq", "preset", "band", "frequency", "audio", "flat", "warmth", "vocal")
    ),
    SettingsSearchEntry(
        id = "bass_treble",
        title = "Bass Boost, Treble & Loudness",
        subtitle = "Fine-tune low-end punch, treble clarity, and volume normalization",
        section = SettingsSection.EQUALIZER_AUDIO,
        anchorId = "eq_tone",
        keywords = listOf("bass", "treble", "boost", "loudness", "normalization", "tone")
    ),
    SettingsSearchEntry(
        id = "audio_output",
        title = "Audio Output Devices",
        subtitle = "Inspect active speaker, wired, Bluetooth, or USB DAC outputs",
        section = SettingsSection.EQUALIZER_AUDIO,
        anchorId = "audio_output",
        keywords = listOf("output", "speaker", "dac", "usb", "bluetooth", "wired", "audio device")
    ),

    // Playback Profiles
    SettingsSearchEntry(
        id = "playback_profiles",
        title = "Playback Profiles",
        subtitle = "Switch, create, or delete saved EQ, speed, and crossfade profiles",
        section = SettingsSection.PLAYBACK_PROFILES,
        anchorId = "profiles_list",
        keywords = listOf("profile", "profiles", "preset", "save profile", "playback profile")
    ),

    // Video Playback
    SettingsSearchEntry(
        id = "video_zero_volume",
        title = "Zero-Volume Auto-Pause & Resume (Video)",
        subtitle = "Auto-pause video at volume 0 and resume when volume returns",
        section = SettingsSection.VIDEO_PLAYBACK,
        anchorId = "zero_volume_pause",
        keywords = listOf("zero", "volume", "auto", "pause", "video", "mute")
    ),
    SettingsSearchEntry(
        id = "video_auto_play_next",
        title = "Play next video automatically",
        subtitle = "Automatically start the next video in the folder or playlist on completion",
        section = SettingsSection.VIDEO_PLAYBACK,
        anchorId = "video_decoder",
        keywords = listOf("video", "next", "auto", "autoplay", "queue", "folder", "playlist", "continue")
    ),
    SettingsSearchEntry(
        id = "video_decoder",
        title = "Hardware Decoding (HW) & Defaults",
        subtitle = "Default hardware decoder with automatic software fallback",
        section = SettingsSection.VIDEO_PLAYBACK,
        anchorId = "video_decoder",
        keywords = listOf("video", "decoder", "hardware", "software", "hw", "sw", "fallback", "default")
    ),
    SettingsSearchEntry(
        id = "video_chapter_skip",
        title = "Skip Opening, Ending & Preview",
        subtitle = "Show button, auto skip, or turn off chapter skipping",
        section = SettingsSection.VIDEO_PLAYBACK,
        anchorId = "video_chapter_skip",
        keywords = listOf("skip", "opening", "ending", "preview", "op", "ed", "intro", "outro", "auto skip", "chapters", "anime", "video")
    ),
    SettingsSearchEntry(
        id = "video_orientation",
        title = "Video Orientation & Gyro Auto-Rotation",
        subtitle = "Aspect-ratio-aware orientation and sensor rotation hysteresis",
        section = SettingsSection.VIDEO_PLAYBACK,
        anchorId = "video_orientation",
        keywords = listOf("orientation", "rotation", "gyro", "sensor", "portrait", "landscape", "aspect")
    ),
    SettingsSearchEntry(
        id = "video_subtitles",
        title = "Subtitle Font Size, Color & Opacity",
        subtitle = "Customize video subtitle size, text color, and background opacity",
        section = SettingsSection.VIDEO_PLAYBACK,
        anchorId = "video_subtitles",
        keywords = listOf("subtitle", "subtitles", "caption", "font size", "opacity", "color")
    ),

    // Gestures
    SettingsSearchEntry(
        id = "gesture_pinch_hold",
        title = "Pinch-to-Zoom & Long-Press Gestures",
        subtitle = "Two-finger zoom and long-press 2x speed hold",
        section = SettingsSection.GESTURES,
        anchorId = "gesture_zoom",
        keywords = listOf("gesture", "gestures", "pinch", "zoom", "long press", "speed", "hold")
    ),
    SettingsSearchEntry(
        id = "gesture_double_tap",
        title = "Double-Tap Left & Right Actions",
        subtitle = "Customize double-tap seek and play/pause behavior",
        section = SettingsSection.GESTURES,
        anchorId = "gesture_taps",
        keywords = listOf("double tap", "tap", "seek", "left", "right", "gesture")
    ),
    SettingsSearchEntry(
        id = "gesture_swipes",
        title = "Vertical & Horizontal Swipe Gestures",
        subtitle = "Brightness, volume, and horizontal seek scrub controls",
        section = SettingsSection.GESTURES,
        anchorId = "gesture_swipes",
        keywords = listOf("swipe", "brightness", "volume", "scrub", "horizontal", "vertical", "gesture")
    ),

    // Lyrics
    SettingsSearchEntry(
        id = "lyrics_display",
        title = "Lyrics Display Mode",
        subtitle = "Separate View, Below Artwork, or Full Screen synced lyrics",
        section = SettingsSection.LYRICS,
        anchorId = "lyrics_display",
        keywords = listOf("lyrics", "lrc", "synced", "timestamp", "below artwork", "full screen")
    ),

    // Library & Folder Scanning
    SettingsSearchEntry(
        id = "library_scan",
        title = "Rescan Library & Add SAF Folders",
        subtitle = "Scan internal storage, SD card, and USB folders",
        section = SettingsSection.LIBRARY_SCANNING,
        anchorId = "library_scan_actions",
        keywords = listOf("library", "scan", "rescan", "folder", "saf", "sd", "usb", "storage")
    ),
    SettingsSearchEntry(
        id = "folder_exclusions",
        title = "Managed & Excluded Folders",
        subtitle = "Include or exclude specific folders from media scanning",
        section = SettingsSection.LIBRARY_SCANNING,
        anchorId = "folder_exclusions",
        keywords = listOf("exclude", "excluded", "folder", "hide folder", "restore folder")
    ),
    SettingsSearchEntry(
        id = "hide_short_songs",
        title = "Hide short songs",
        subtitle = "Songs shorter than the set duration will not show in the app",
        section = SettingsSection.LIBRARY_SCANNING,
        anchorId = "hide_short_songs",
        keywords = listOf("hide", "short", "songs", "duration", "minutes", "filter", "library")
    ),
    SettingsSearchEntry(
        id = "hide_short_videos",
        title = "Hide short videos",
        subtitle = "Videos shorter than the set duration will not show in the app",
        section = SettingsSection.LIBRARY_SCANNING,
        anchorId = "hide_short_songs",
        keywords = listOf("hide", "short", "videos", "duration", "minutes", "seconds", "filter", "library")
    ),
    SettingsSearchEntry(
        id = "hide_call_recordings",
        title = "Hide call recordings",
        subtitle = "Phone call recordings will not show in the app",
        section = SettingsSection.LIBRARY_SCANNING,
        anchorId = "hide_short_songs",
        keywords = listOf("hide", "call", "recordings", "phone", "filter", "library")
    ),
    SettingsSearchEntry(
        id = "show_open_file_location",
        title = "Show Open file location",
        subtitle = "Adds an option to the song menu that opens the folder in your file manager",
        section = SettingsSection.LIBRARY_SCANNING,
        anchorId = "hide_short_songs",
        keywords = listOf("open", "file", "location", "folder", "manager", "menu")
    ),

    // File Manager
    SettingsSearchEntry(
        id = "file_manager",
        title = "File Manager & Storage Roots",
        subtitle = "Browse offline files and manage SAF folder access",
        section = SettingsSection.FILE_MANAGER,
        anchorId = "file_manager_launch",
        keywords = listOf("file", "files", "manager", "browser", "saf", "sd card", "usb")
    ),

    // Storage & Cache
    SettingsSearchEntry(
        id = "storage_cache",
        title = "Storage, App Cache & Search History",
        subtitle = "View indexed library totals, clear cache, or clear search history",
        section = SettingsSection.STORAGE_CACHE,
        anchorId = "cache_actions",
        keywords = listOf("storage", "cache", "clear cache", "search history", "disk", "space")
    ),

    // Backup & Restore
    SettingsSearchEntry(
        id = "backup_restore",
        title = "Create & Restore Backup",
        subtitle = "Export or import plain ZIP and AES-256-GCM encrypted backups",
        section = SettingsSection.BACKUP_RESTORE,
        anchorId = "backup_actions",
        keywords = listOf("backup", "restore", "export", "import", "encrypt", "password", "zip", "aes", "merge", "replace")
    ),

    // Statistics & Achievements
    SettingsSearchEntry(
        id = "stats_achievements",
        title = "Statistics & Achievements",
        subtitle = "View listening totals, watch time, and unlocked milestones",
        section = SettingsSection.STATS_ACHIEVEMENTS,
        anchorId = "stats_overview",
        keywords = listOf("stats", "statistics", "achievements", "history", "listening", "milestones")
    ),

    // Notifications
    SettingsSearchEntry(
        id = "notifications",
        title = "Media Notifications & Lock-Screen Controls",
        subtitle = "System notification permission and close-app playback rule",
        section = SettingsSection.NOTIFICATIONS,
        anchorId = "notif_status",
        keywords = listOf("notification", "notifications", "lock screen", "media controls", "permission")
    ),

    // Performance & Battery
    SettingsSearchEntry(
        id = "performance_battery",
        title = "Performance Tier & Force Low-RAM Mode",
        subtitle = "Automatic, Low-RAM, Balanced, or High Quality artwork & effects",
        section = SettingsSection.PERFORMANCE_BATTERY,
        anchorId = "perf_mode",
        keywords = listOf("performance", "battery", "low ram", "ram", "blur", "smooth", "tier")
    ),

    // Accessibility
    SettingsSearchEntry(
        id = "haptic_feedback",
        title = "Haptic feedback",
        subtitle = "Light tactile feedback on play/pause, tab change, favorite toggle, and seek commit",
        section = SettingsSection.ACCESSIBILITY,
        anchorId = "a11y_motion",
        keywords = listOf("haptic", "haptics", "vibration", "tactile", "feedback", "accessibility")
    ),
    SettingsSearchEntry(
        id = "accessibility",
        title = "Reduced Motion & Readability",
        subtitle = "Simple fades only, animation speed, haptic feedback, and subtitle text scale",
        section = SettingsSection.ACCESSIBILITY,
        anchorId = "a11y_motion",
        keywords = listOf("accessibility", "reduced motion", "contrast", "wcag", "readable", "subtitle size", "haptic")
    ),

    // Language
    SettingsSearchEntry(
        id = "language",
        title = "App Language",
        subtitle = "English (Default)",
        section = SettingsSection.LANGUAGE,
        anchorId = "language_choice",
        keywords = listOf("language", "locale", "english", "translation")
    ),

    SettingsSearchEntry(
        id = "about_yorune",
        title = "About Yorune, GitHub, Reset All & Exit",
        subtitle = "Version info, GitHub releases, offline privacy guarantee, global reset, exit app",
        section = SettingsSection.ABOUT,
        anchorId = "about_brand",
        keywords = listOf("about", "version", "yorune", "github", "releases", "privacy", "offline", "exit", "reset all")
    ),

    SettingsSearchEntry(
        id = "github_updates",
        title = "GitHub Release Updates",
        subtitle = "Silent startup check, manual update check, and GitHub releases page",
        section = SettingsSection.GITHUB_UPDATES,
        anchorId = "github_config",
        keywords = listOf("github", "update", "updates", "release", "releases", "apk", "check now")
    )
)

fun searchSettingsEntries(query: String): List<SettingsSearchEntry> {
    val clean = query.trim().lowercase()
    if (clean.isBlank()) return emptyList()
    val tokens = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
    return ALL_SETTINGS_SEARCH_ENTRIES.filter { entry ->
        val haystack = buildString {
            append(entry.title.lowercase()).append(' ')
            append(entry.subtitle.lowercase()).append(' ')
            append(entry.section.title.lowercase()).append(' ')
            append(entry.section.group.label.lowercase()).append(' ')
            append(entry.keywords.joinToString(" ").lowercase())
        }
        tokens.all { token -> haystack.contains(token) }
    }
}

/**
 * Registry entry for a newly introduced setting that should show a subtle "New" badge
 * after an app update until the user visits its section.
 */
data class SettingHighlight(
    val id: String,
    val section: SettingsSection,
    val addedInVersionCode: Int
)

/**
 * Add new setting highlights here when shipping a new release.
 * Current BuildConfig.VERSION_CODE is 7; bump these to match the release versionCode (8).
 */
val SETTINGS_HIGHLIGHTS: List<SettingHighlight> = listOf(
    SettingHighlight(id = "start_tab", section = SettingsSection.NAVIGATION, addedInVersionCode = 8),
    SettingHighlight(id = "swipe_artwork_to_skip", section = SettingsSection.MUSIC_PLAYBACK, addedInVersionCode = 8),
    SettingHighlight(id = "show_now_playing_audio_specs", section = SettingsSection.MUSIC_PLAYBACK, addedInVersionCode = 8),
    SettingHighlight(id = "show_track_duration", section = SettingsSection.APPEARANCE, addedInVersionCode = 8),
    SettingHighlight(id = "show_audio_specs", section = SettingsSection.APPEARANCE, addedInVersionCode = 8),
    SettingHighlight(id = "show_hd_audio_badge", section = SettingsSection.APPEARANCE, addedInVersionCode = 8),
    SettingHighlight(id = "show_play_count", section = SettingsSection.APPEARANCE, addedInVersionCode = 8)
)

/**
 * Returns the set of highlight IDs that should currently show a "New" badge.
 * On fresh installs (`lastSeenSettingsVersionCode == -1`), returns empty so new users aren't flooded.
 */
fun unseenHighlightIds(settings: YoruneSettings): Set<String> {
    val lastSeen = settings.lastSeenSettingsVersionCode
    if (lastSeen < 0) return emptySet()
    val seen = settings.seenNewSettingsIds
    return SETTINGS_HIGHLIGHTS
        .filter { it.addedInVersionCode > lastSeen && it.id !in seen }
        .mapTo(linkedSetOf()) { it.id }
}
