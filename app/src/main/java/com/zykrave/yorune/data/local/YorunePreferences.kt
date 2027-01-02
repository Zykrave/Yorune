package com.zykrave.yorune.data.local

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.zykrave.yorune.ui.theme.AccentPreset
import com.zykrave.yorune.ui.theme.FontChoice
import com.zykrave.yorune.ui.theme.ThemeMode
import com.zykrave.yorune.widget.WidgetStateStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.yoruneDataStore: DataStore<Preferences> by preferencesDataStore(name = "yorune_settings")

enum class PerformanceMode(val label: String) {
    AUTOMATIC("Automatic"),
    LOW("Low (Low-RAM)"),
    BALANCED("Balanced"),
    HIGH("High Quality")
}


enum class PlayerLayoutStyle(val label: String) {
    CREAM_BALANCED("Cream Ink Balanced"),
    ARTWORK_FOCUS("Artwork Focus"),
    COMPACT_STUDIO("Compact Studio"),
    LYRICS_FIRST("Lyrics First"),
    SIDE_PEEK("Side Peek"),
    VINYL_NIGHT("Vinyl Night"),
    FULL_BLEED("Full Bleed"),
    JAPANESE_POSTER("Japanese Poster"),
    STACKED_CARDS("Stacked Cards"),
    CURVED_PILL("Curved Pill")
}

enum class MiniPlayerFlowStyle(val label: String) {
    LIQUID_WAVE("Liquid Wave"),
    DUAL_LAYER_TIDE("Dual-Layer Tide"),
    BOTTOM_RHYTHM_BARS("Rhythm Bars"),
    GLOWING_EDGE("Glowing Edge")
}

enum class ProgressBarStyle(val label: String) {
    WAVY("Wavy"),
    DOUBLE_WAVE("Double Wave"),
    WAVEFORM_BARS("Waveform Bars"),
    GLOWING_WAVE("Glowing Wave")
}

enum class SongViewStyle(val label: String, val isAvailable: Boolean) {
    LIST("List", isAvailable = true),
    GRID("Grid", isAvailable = true),
    COVER_FLOW("Cover Flow", isAvailable = true),
    MOSAIC("Mosaic", isAvailable = true),
    THREE_COLUMN("Three Column Grid", isAvailable = true),
    STACKED_DECK("Stacked Deck", isAvailable = true),
    WHEEL("Wheel", isAvailable = true),
    ARC_RAIL("Arc Rail", isAvailable = true);

    companion object {
        val availableEntries: List<SongViewStyle>
            get() = entries.filter { it.isAvailable }

        fun fromStored(raw: String?): SongViewStyle {
            if (raw.isNullOrBlank()) return LIST
            val parsed = runCatching { enumValueOf<SongViewStyle>(raw) }.getOrNull() ?: return LIST
            return if (parsed.isAvailable) parsed else LIST
        }
    }
}

enum class LyricsDisplayMode(val label: String) {
    SEPARATE_VIEW("Separate View"),
    BELOW_ARTWORK("Below Artwork"),
    FULL_SCREEN("Full Screen")
}

enum class NavTab(val route: String, val label: String) {
    HOME("home", "Home"),
    MUSIC("music", "Music"),
    VIDEOS("videos", "Videos"),
    PLAYLISTS("playlists", "Playlists")
}

enum class HomeSection(val id: String, val title: String) {
    DAILY_SUMMARY("daily_summary", "Daily Listening Summary"),
    RECENTLY_PLAYED("recently_played", "Recently Played"),
    CONTINUE_WATCHING("continue_watching", "Continue Watching"),
    FAVORITES("favorites", "Favorites"),
    RECENTLY_ADDED("recently_added", "Recently Added"),
    RECENTLY_WATCHED("recently_watched", "Recently Watched"),
    FOLDERS("folders", "Folders"),
    VIDEOS("videos", "Videos"),
    PLAYLISTS("playlists", "Playlists"),
    MOST_PLAYED("most_played", "Most Played"),
    LISTENING_STATS("listening_stats", "Listening Statistics")
}

enum class VideoGestureAction(val label: String) {
    SEEK_BACKWARD("Seek Backward 10s"),
    SEEK_FORWARD("Seek Forward 10s"),
    PLAY_PAUSE("Play / Pause"),
    BRIGHTNESS("Adjust Brightness"),
    VOLUME("Adjust Volume"),
    SEEK_SCRUB("Horizontal Seek"),
    SPEED_BOOST("2x Speed Hold"),
    PINCH_ZOOM("Pinch to Zoom"),
    TOGGLE_CONTROLS("Show / Hide Controls"),
    NONE("Disabled")
}

enum class VideoSortOption(val label: String) {
    NAME_ASC("Name"),
    DATE_DESC("Date Added"),
    SIZE_DESC("Size"),
    DURATION_DESC("Duration")
}

enum class ChapterSkipMode(val label: String) {
    SHOW_BUTTON("Show button"),
    AUTO_SKIP("Auto skip"),
    OFF("Off")
}

@Immutable
data class YoruneSettings(
    // Appearance & Theme
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val accentPreset: AccentPreset = AccentPreset.CRIMSON,
    val lightAccentPreset: AccentPreset = AccentPreset.CRIMSON,
    val darkAccentPreset: AccentPreset = AccentPreset.CRIMSON,
    val customAccentArgb: Int? = null,
    val lightCustomAccentArgb: Int? = null,
    val darkCustomAccentArgb: Int? = null,
    val usePerThemeAccent: Boolean = false,
    val dynamicArtworkColors: Boolean = false,
    val fontChoice: FontChoice = FontChoice.MANROPE,
    val cornerScale: Float = 1.0f,
    val animationSpeed: Float = 1.0f,
    val reducedMotion: Boolean = false,
    val motionMaster: Boolean = true,
    val motionScreenTransitions: Boolean = true,
    val motionPlayer: Boolean = true,
    val motionItemEntrance: Boolean = true,
    val motionItemEntranceOnScroll: Boolean = false,
    val motionTopBar: Boolean = true,
    val motionArtScale: Boolean = false,
    val motionEdgeFade: Boolean = false,
    val motionEdgeFadeStrength: Int = 1,
    val launcherIconStyle: String = "DARK", // DARK or CREAM
    val customBackgroundUri: String = "",

    // Navigation & Home
    val startTab: NavTab = NavTab.HOME,
    val navOrderCsv: String = NavTab.entries.joinToString(",") { it.route },
    val hiddenNavCsv: String = "",
    val homeOrderCsv: String = HomeSection.entries.joinToString(",") { it.id },
    val hiddenHomeCsv: String = "",
    val homeCompactGrid: Boolean = false,
    val miniPlayerMusicOnly: Boolean = true,
    val miniPlayerLiquidFill: Boolean = true,
    val miniPlayerFlowStyle: MiniPlayerFlowStyle = MiniPlayerFlowStyle.LIQUID_WAVE,
    val miniPlayerDismissed: Boolean = false,
    val hideNavBarOnScroll: Boolean = true,
    val songViewStyle: SongViewStyle = SongViewStyle.LIST,
    val followPlayingSong: Boolean = true,
    val showAudioSpecs: Boolean = false,
    val showHdAudioBadge: Boolean = false,
    val showTrackDuration: Boolean = true,
    val showPlayCount: Boolean = false,
    val showNowPlayingAudioSpecs: Boolean = false,
    val hideShortSongsEnabled: Boolean = false,
    val hideShortSongsMinutes: Int = 1,
    val hideShortSongsSeconds: Int = 0,
    val hideCallRecordingsEnabled: Boolean = true,
    val showOpenFileLocation: Boolean = true,
    val hideShortVideosEnabled: Boolean = false,
    val hideShortVideosMinutes: Int = 1,
    val hideShortVideosSeconds: Int = 0,

    // Music Playback & Now Playing
    val zeroVolumeAutoPause: Boolean = true,
    val pauseOnHeadphoneDisconnect: Boolean = true,
    val autoResumeOnBluetoothReconnect: Boolean = false,
    val stopPlaybackOnAppClose: Boolean = true,
    val persistentQueue: Boolean = true,
    val crossfadeEnabled: Boolean = true,
    val crossfadeSeconds: Int = 3,
    val volumeNormalization: Boolean = false,
    val defaultPlaybackSpeed: Float = 1.0f,
    val activeProfileId: Long = 0L,
    val playerLayout: PlayerLayoutStyle = PlayerLayoutStyle.CREAM_BALANCED,
    val progressBarStyle: ProgressBarStyle = ProgressBarStyle.WAVY,
    val repeatMode: Int = 0, // Matches Player.REPEAT_MODE_OFF (0), ONE (1), ALL (2)
    val artworkRotation: Boolean = false,
    val artworkParallax: Boolean = true,
    val swipeArtworkToSkip: Boolean = true,
    val ambientGlow: Boolean = false,
    val lyricsDisplayMode: LyricsDisplayMode = LyricsDisplayMode.SEPARATE_VIEW,
    val autoDetectLyrics: Boolean = true,
    val onlineLyricsEnabled: Boolean = false,
    val onlineLyricsPromptDismissed: Boolean = false,
    val libraryLyricsDownloadEnabled: Boolean = false,
    val libraryLyricsWifiOnly: Boolean = true,
    val lyricsFolderUri: String? = null,
    val lyricsFolderPromptDismissed: Boolean = false,
    val lastTrackUri: String = "",
    val lastTrackPositionMs: Long = 0L,

    // Video Playback, Orientation & Gestures
    val videoAutoOrientation: Boolean = true,
    val videoGyroRotation: Boolean = true,
    val videoDefaultHwDecode: Boolean = true,
    val videoAutoPlayNext: Boolean = true,
    val videoSkipOpening: ChapterSkipMode = ChapterSkipMode.SHOW_BUTTON,
    val videoSkipEnding: ChapterSkipMode = ChapterSkipMode.SHOW_BUTTON,
    val videoSkipPreview: ChapterSkipMode = ChapterSkipMode.SHOW_BUTTON,
    val videoDoubleTapLeft: VideoGestureAction = VideoGestureAction.SEEK_BACKWARD,
    val videoDoubleTapRight: VideoGestureAction = VideoGestureAction.SEEK_FORWARD,
    val videoLeftVerticalSwipe: VideoGestureAction = VideoGestureAction.BRIGHTNESS,
    val videoRightVerticalSwipe: VideoGestureAction = VideoGestureAction.VOLUME,
    val videoHorizontalSwipe: VideoGestureAction = VideoGestureAction.SEEK_SCRUB,
    val videoLongPress: VideoGestureAction = VideoGestureAction.SPEED_BOOST,
    val videoPinchZoom: Boolean = true,
    val videoHiddenControlsCsv: String = "",
    val subtitleFontSizeSp: Int = 18,
    val subtitleColorHex: String = "#FFFFFF",
    val subtitleBgOpacity: Float = 0.55f,
    val videoSortOption: VideoSortOption = VideoSortOption.NAME_ASC,
    val videoLibraryGridView: Boolean = true,

    // Performance & Accessibility
    val performanceMode: PerformanceMode = PerformanceMode.AUTOMATIC,
    val lowRamMode: Boolean = false,
    val hapticFeedback: Boolean = true,

    // GitHub Release Updater
    val githubRepoSlug: String = "",
    val autoCheckUpdates: Boolean = true,
    val lastDismissedReleaseTag: String = "",
    val lastDismissedReleaseAt: Long = 0L,

    // Misc
    val languageCode: String = "en",
    val splashEnabled: Boolean = true,
    val seenNewSettingsIdsCsv: String = "",
    val lastSeenSettingsVersionCode: Int = -1
) {
    val seenNewSettingsIds: Set<String>
        get() = seenNewSettingsIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    fun activeAccentFor(isDark: Boolean): AccentPreset =
        if (!usePerThemeAccent) accentPreset
        else if (isDark) darkAccentPreset else lightAccentPreset

    fun activeCustomAccentFor(isDark: Boolean): Int? =
        if (!usePerThemeAccent) customAccentArgb
        else if (isDark) darkCustomAccentArgb else lightCustomAccentArgb

    val orderedNavTabs: List<NavTab>
        get() {
            val parsed = navOrderCsv.split(",")
                .mapNotNull { r -> NavTab.entries.find { it.route == r.trim() } }
            return (parsed + NavTab.entries).distinct()
        }

    val orderedHomeSections: List<HomeSection>
        get() {
            val hidden = hiddenHomeCsv.split(",").filter { it.isNotBlank() }.toSet()
            val parsed = homeOrderCsv.split(",").mapNotNull { id -> HomeSection.entries.find { it.id == id } }
            return (parsed + HomeSection.entries).distinct().filterNot { it.id in hidden }
        }

    val hiddenHomeSet: Set<String>
        get() = hiddenHomeCsv.split(",").filter { it.isNotBlank() }.toSet()

    val hiddenVideoControls: Set<String>
        get() = videoHiddenControlsCsv.split(",").filter { it.isNotBlank() }.toSet()
}

class YorunePreferencesRepository(private val context: Context) {
    private val updateMutex = Mutex()
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val LIGHT_ACCENT = stringPreferencesKey("light_accent")
        val DARK_ACCENT = stringPreferencesKey("dark_accent")
        val CUSTOM_ACCENT_ARGB = intPreferencesKey("custom_accent_argb")
        val LIGHT_CUSTOM_ACCENT_ARGB = intPreferencesKey("light_custom_accent_argb")
        val DARK_CUSTOM_ACCENT_ARGB = intPreferencesKey("dark_custom_accent_argb")
        val PER_THEME_ACCENT = booleanPreferencesKey("per_theme_accent")
        val DYNAMIC_ARTWORK = booleanPreferencesKey("dynamic_artwork")
        val FONT_CHOICE = stringPreferencesKey("font_choice")
        val CORNER_SCALE = floatPreferencesKey("corner_scale")
        val ANIM_SPEED = floatPreferencesKey("anim_speed")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val MOTION_MASTER = booleanPreferencesKey("motion_master")
        val MOTION_SCREEN_TRANSITIONS = booleanPreferencesKey("motion_screen_transitions")
        val MOTION_PLAYER = booleanPreferencesKey("motion_player")
        val MOTION_ITEM_ENTRANCE = booleanPreferencesKey("motion_item_entrance")
        val MOTION_ITEM_ENTRANCE_ON_SCROLL = booleanPreferencesKey("motion_item_entrance_on_scroll")
        val MOTION_TOP_BAR = booleanPreferencesKey("motion_top_bar")
        val MOTION_ART_SCALE = booleanPreferencesKey("motion_art_scale")
        val MOTION_EDGE_FADE = booleanPreferencesKey("motion_edge_fade")
        val MOTION_EDGE_FADE_STRENGTH = intPreferencesKey("motion_edge_fade_strength")
        val LAUNCHER_ICON = stringPreferencesKey("launcher_icon")
        val CUSTOM_BG_URI = stringPreferencesKey("custom_bg_uri")

        val START_TAB = stringPreferencesKey("start_tab")
        val NAV_ORDER = stringPreferencesKey("nav_order")
        val HIDDEN_NAV = stringPreferencesKey("hidden_nav")
        val HOME_ORDER = stringPreferencesKey("home_order")
        val HIDDEN_HOME = stringPreferencesKey("hidden_home")
        val HOME_COMPACT = booleanPreferencesKey("home_compact")
        val MINI_MUSIC_ONLY = booleanPreferencesKey("mini_music_only")
        val MINI_LIQUID = booleanPreferencesKey("mini_liquid")
        val MINI_FLOW_STYLE = stringPreferencesKey("mini_flow_style")
        val MINI_PLAYER_DISMISSED = booleanPreferencesKey("mini_player_dismissed")
        val HIDE_NAV_ON_SCROLL = booleanPreferencesKey("hide_nav_on_scroll")
        val SONG_VIEW_STYLE = stringPreferencesKey("song_view_style")
        val FOLLOW_PLAYING_SONG = booleanPreferencesKey("follow_playing_song")
        val SHOW_AUDIO_SPECS = booleanPreferencesKey("show_audio_specs")
        val SHOW_HD_AUDIO_BADGE = booleanPreferencesKey("show_hd_audio_badge")
        val SHOW_TRACK_DURATION = booleanPreferencesKey("show_track_duration")
        val SHOW_PLAY_COUNT = booleanPreferencesKey("show_play_count")
        val SHOW_NOW_PLAYING_AUDIO_SPECS = booleanPreferencesKey("show_now_playing_audio_specs")
        val HIDE_SHORT_SONGS_ENABLED = booleanPreferencesKey("hide_short_songs_enabled")
        val HIDE_SHORT_SONGS_MINUTES = intPreferencesKey("hide_short_songs_minutes")
        val HIDE_SHORT_SONGS_SECONDS = intPreferencesKey("hide_short_songs_seconds")
        val HIDE_CALL_RECORDINGS_ENABLED = booleanPreferencesKey("hide_call_recordings_enabled")
        val SHOW_OPEN_FILE_LOCATION = booleanPreferencesKey("show_open_file_location")
        val HIDE_SHORT_VIDEOS_ENABLED = booleanPreferencesKey("hide_short_videos_enabled")
        val HIDE_SHORT_VIDEOS_MINUTES = intPreferencesKey("hide_short_videos_minutes")
        val HIDE_SHORT_VIDEOS_SECONDS = intPreferencesKey("hide_short_videos_seconds")

        val ZERO_VOLUME = booleanPreferencesKey("zero_volume")
        val HEADPHONE_PAUSE = booleanPreferencesKey("headphone_pause")
        val BT_AUTO_RESUME = booleanPreferencesKey("bt_auto_resume")
        val STOP_ON_CLOSE = booleanPreferencesKey("stop_on_close")
        val PERSISTENT_QUEUE = booleanPreferencesKey("persistent_queue")
        val CROSSFADE_ENABLED = booleanPreferencesKey("crossfade_enabled")
        val CROSSFADE_SEC = intPreferencesKey("crossfade_sec")
        val NORMALIZE_VOL = booleanPreferencesKey("normalize_vol")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val ACTIVE_PROFILE_ID = longPreferencesKey("active_profile_id")
        val PLAYER_LAYOUT = stringPreferencesKey("player_layout")
        val PROGRESS_BAR_STYLE = stringPreferencesKey("progress_bar_style")
        val REPEAT_MODE = intPreferencesKey("repeat_mode")
        val ARTWORK_ROTATION = booleanPreferencesKey("artwork_rotation")
        val ARTWORK_PARALLAX = booleanPreferencesKey("artwork_parallax")
        val SWIPE_ARTWORK_TO_SKIP = booleanPreferencesKey("swipe_artwork_to_skip")
        val AMBIENT_GLOW = booleanPreferencesKey("ambient_glow")
        val LYRICS_MODE = stringPreferencesKey("lyrics_mode")
        val AUTO_DETECT_LYRICS = booleanPreferencesKey("auto_detect_lyrics")
        val ONLINE_LYRICS_ENABLED = booleanPreferencesKey("online_lyrics_enabled")
        val ONLINE_LYRICS_PROMPT_DISMISSED = booleanPreferencesKey("online_lyrics_prompt_dismissed")
        val LIBRARY_LYRICS_DOWNLOAD_ENABLED = booleanPreferencesKey("library_lyrics_download_enabled")
        val LIBRARY_LYRICS_WIFI_ONLY = booleanPreferencesKey("library_lyrics_wifi_only")
        val LYRICS_FOLDER_URI = stringPreferencesKey("lyrics_folder_uri")
        val LYRICS_FOLDER_PROMPT_DISMISSED = booleanPreferencesKey("lyrics_folder_prompt_dismissed")
        val LAST_TRACK_URI = stringPreferencesKey("last_track_uri")
        val LAST_TRACK_POS = longPreferencesKey("last_track_pos")

        val VIDEO_AUTO_ORIENT = booleanPreferencesKey("video_auto_orient")
        val VIDEO_GYRO = booleanPreferencesKey("video_gyro")
        val VIDEO_HW_DECODE = booleanPreferencesKey("video_hw_decode")
        val VIDEO_AUTO_PLAY_NEXT = booleanPreferencesKey("video_auto_play_next")
        val VIDEO_SKIP_OPENING = stringPreferencesKey("video_skip_opening")
        val VIDEO_SKIP_ENDING = stringPreferencesKey("video_skip_ending")
        val VIDEO_SKIP_PREVIEW = stringPreferencesKey("video_skip_preview")
        val VIDEO_DT_LEFT = stringPreferencesKey("video_dt_left")
        val VIDEO_DT_RIGHT = stringPreferencesKey("video_dt_right")
        val VIDEO_L_SWIPE = stringPreferencesKey("video_l_swipe")
        val VIDEO_R_SWIPE = stringPreferencesKey("video_r_swipe")
        val VIDEO_H_SWIPE = stringPreferencesKey("video_h_swipe")
        val VIDEO_LONG_PRESS = stringPreferencesKey("video_long_press")
        val VIDEO_PINCH = booleanPreferencesKey("video_pinch")
        val VIDEO_HIDDEN_CTRLS = stringPreferencesKey("video_hidden_ctrls")
        val SUB_FONT_SP = intPreferencesKey("sub_font_sp")
        val SUB_COLOR = stringPreferencesKey("sub_color")
        val SUB_BG_ALPHA = floatPreferencesKey("sub_bg_alpha")
        val VIDEO_SORT_OPTION = stringPreferencesKey("video_sort_option")
        val VIDEO_GRID_VIEW = booleanPreferencesKey("video_grid_view")

        val PERF_MODE = stringPreferencesKey("perf_mode")
        val LOW_RAM = booleanPreferencesKey("low_ram")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")

        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val AUTO_UPDATE = booleanPreferencesKey("auto_update")
        val DISMISSED_TAG = stringPreferencesKey("dismissed_tag")
        val DISMISSED_AT = longPreferencesKey("dismissed_at")

        val LANG_CODE = stringPreferencesKey("lang_code")
        val SPLASH_ENABLED = booleanPreferencesKey("splash_enabled")
        val SEEN_NEW_SETTINGS_IDS = stringPreferencesKey("seen_new_settings_ids")
        val LAST_SEEN_SETTINGS_VERSION_CODE = intPreferencesKey("last_seen_settings_version_code")
    }

    val settingsFlow: Flow<YoruneSettings> = context.yoruneDataStore.data.map { p ->
        YoruneSettings(
            themeMode = parseEnum(p[Keys.THEME_MODE], ThemeMode.LIGHT),
            accentPreset = parseEnum(p[Keys.ACCENT_PRESET], AccentPreset.CRIMSON),
            lightAccentPreset = parseEnum(p[Keys.LIGHT_ACCENT], AccentPreset.CRIMSON),
            darkAccentPreset = parseEnum(p[Keys.DARK_ACCENT], AccentPreset.CRIMSON),
            customAccentArgb = p[Keys.CUSTOM_ACCENT_ARGB],
            lightCustomAccentArgb = p[Keys.LIGHT_CUSTOM_ACCENT_ARGB],
            darkCustomAccentArgb = p[Keys.DARK_CUSTOM_ACCENT_ARGB],
            usePerThemeAccent = p[Keys.PER_THEME_ACCENT] ?: false,
            dynamicArtworkColors = p[Keys.DYNAMIC_ARTWORK] ?: false,
            fontChoice = parseEnum(p[Keys.FONT_CHOICE], FontChoice.MANROPE),
            cornerScale = p[Keys.CORNER_SCALE] ?: 1.0f,
            animationSpeed = p[Keys.ANIM_SPEED] ?: 1.0f,
            reducedMotion = p[Keys.REDUCED_MOTION] ?: false,
            motionMaster = p[Keys.MOTION_MASTER] ?: true,
            motionScreenTransitions = p[Keys.MOTION_SCREEN_TRANSITIONS] ?: true,
            motionPlayer = p[Keys.MOTION_PLAYER] ?: true,
            motionItemEntrance = p[Keys.MOTION_ITEM_ENTRANCE] ?: true,
            motionItemEntranceOnScroll = p[Keys.MOTION_ITEM_ENTRANCE_ON_SCROLL] ?: false,
            motionTopBar = p[Keys.MOTION_TOP_BAR] ?: true,
            motionArtScale = p[Keys.MOTION_ART_SCALE] ?: false,
            motionEdgeFade = p[Keys.MOTION_EDGE_FADE] ?: false,
            motionEdgeFadeStrength = (p[Keys.MOTION_EDGE_FADE_STRENGTH] ?: 1).let { if (it in 0..2) it else 1 },
            launcherIconStyle = p[Keys.LAUNCHER_ICON] ?: "DARK",
            customBackgroundUri = p[Keys.CUSTOM_BG_URI] ?: "",
            startTab = parseEnum(p[Keys.START_TAB], NavTab.HOME),
            navOrderCsv = p[Keys.NAV_ORDER] ?: NavTab.entries.joinToString(",") { it.route },
            hiddenNavCsv = p[Keys.HIDDEN_NAV] ?: "",
            homeOrderCsv = p[Keys.HOME_ORDER] ?: HomeSection.entries.joinToString(",") { it.id },
            hiddenHomeCsv = p[Keys.HIDDEN_HOME] ?: "",
            homeCompactGrid = p[Keys.HOME_COMPACT] ?: false,
            miniPlayerMusicOnly = p[Keys.MINI_MUSIC_ONLY] ?: true,
            miniPlayerLiquidFill = p[Keys.MINI_LIQUID] ?: true,
            miniPlayerFlowStyle = parseEnum(p[Keys.MINI_FLOW_STYLE], MiniPlayerFlowStyle.LIQUID_WAVE),
            miniPlayerDismissed = p[Keys.MINI_PLAYER_DISMISSED] ?: false,
            hideNavBarOnScroll = p[Keys.HIDE_NAV_ON_SCROLL] ?: true,
            songViewStyle = SongViewStyle.fromStored(p[Keys.SONG_VIEW_STYLE]),
            followPlayingSong = p[Keys.FOLLOW_PLAYING_SONG] ?: true,
            showAudioSpecs = p[Keys.SHOW_AUDIO_SPECS] ?: false,
            showHdAudioBadge = p[Keys.SHOW_HD_AUDIO_BADGE] ?: false,
            showTrackDuration = p[Keys.SHOW_TRACK_DURATION] ?: true,
            showPlayCount = p[Keys.SHOW_PLAY_COUNT] ?: false,
            showNowPlayingAudioSpecs = p[Keys.SHOW_NOW_PLAYING_AUDIO_SPECS] ?: false,
            hideShortSongsEnabled = p[Keys.HIDE_SHORT_SONGS_ENABLED] ?: false,
            hideShortSongsMinutes = (p[Keys.HIDE_SHORT_SONGS_MINUTES] ?: 1).coerceIn(0, 999),
            hideShortSongsSeconds = (p[Keys.HIDE_SHORT_SONGS_SECONDS] ?: 0).coerceIn(0, 59),
            hideCallRecordingsEnabled = p[Keys.HIDE_CALL_RECORDINGS_ENABLED] ?: true,
            showOpenFileLocation = p[Keys.SHOW_OPEN_FILE_LOCATION] ?: true,
            hideShortVideosEnabled = p[Keys.HIDE_SHORT_VIDEOS_ENABLED] ?: false,
            hideShortVideosMinutes = (p[Keys.HIDE_SHORT_VIDEOS_MINUTES] ?: 1).coerceIn(0, 999),
            hideShortVideosSeconds = (p[Keys.HIDE_SHORT_VIDEOS_SECONDS] ?: 0).coerceIn(0, 59),
            zeroVolumeAutoPause = p[Keys.ZERO_VOLUME] ?: true,
            pauseOnHeadphoneDisconnect = p[Keys.HEADPHONE_PAUSE] ?: true,
            autoResumeOnBluetoothReconnect = p[Keys.BT_AUTO_RESUME] ?: false,
            stopPlaybackOnAppClose = p[Keys.STOP_ON_CLOSE] ?: true,
            persistentQueue = p[Keys.PERSISTENT_QUEUE] ?: true,
            crossfadeEnabled = p[Keys.CROSSFADE_ENABLED] ?: true,
            crossfadeSeconds = p[Keys.CROSSFADE_SEC] ?: 3,
            volumeNormalization = p[Keys.NORMALIZE_VOL] ?: false,
            defaultPlaybackSpeed = p[Keys.DEFAULT_SPEED] ?: 1.0f,
            activeProfileId = p[Keys.ACTIVE_PROFILE_ID] ?: 0L,
            playerLayout = parseEnum(p[Keys.PLAYER_LAYOUT], PlayerLayoutStyle.CREAM_BALANCED),
            progressBarStyle = parseEnum(p[Keys.PROGRESS_BAR_STYLE], ProgressBarStyle.WAVY),
            repeatMode = (p[Keys.REPEAT_MODE] ?: 0).let { if (it in 0..2) it else 0 },
            artworkRotation = p[Keys.ARTWORK_ROTATION] ?: false,
            artworkParallax = p[Keys.ARTWORK_PARALLAX] ?: true,
            swipeArtworkToSkip = p[Keys.SWIPE_ARTWORK_TO_SKIP] ?: true,
            ambientGlow = p[Keys.AMBIENT_GLOW] ?: false,
            lyricsDisplayMode = parseEnum(p[Keys.LYRICS_MODE], LyricsDisplayMode.SEPARATE_VIEW),
            autoDetectLyrics = p[Keys.AUTO_DETECT_LYRICS] ?: true,
            onlineLyricsEnabled = p[Keys.ONLINE_LYRICS_ENABLED] ?: false,
            onlineLyricsPromptDismissed = p[Keys.ONLINE_LYRICS_PROMPT_DISMISSED] ?: false,
            libraryLyricsDownloadEnabled = p[Keys.LIBRARY_LYRICS_DOWNLOAD_ENABLED] ?: false,
            libraryLyricsWifiOnly = p[Keys.LIBRARY_LYRICS_WIFI_ONLY] ?: true,
            lyricsFolderUri = p[Keys.LYRICS_FOLDER_URI],
            lyricsFolderPromptDismissed = p[Keys.LYRICS_FOLDER_PROMPT_DISMISSED] ?: false,
            lastTrackUri = p[Keys.LAST_TRACK_URI] ?: "",
            lastTrackPositionMs = p[Keys.LAST_TRACK_POS] ?: 0L,
            videoAutoOrientation = p[Keys.VIDEO_AUTO_ORIENT] ?: true,
            videoGyroRotation = p[Keys.VIDEO_GYRO] ?: true,
            videoDefaultHwDecode = p[Keys.VIDEO_HW_DECODE] ?: true,
            videoAutoPlayNext = p[Keys.VIDEO_AUTO_PLAY_NEXT] ?: true,
            videoSkipOpening = parseEnum(p[Keys.VIDEO_SKIP_OPENING], ChapterSkipMode.SHOW_BUTTON),
            videoSkipEnding = parseEnum(p[Keys.VIDEO_SKIP_ENDING], ChapterSkipMode.SHOW_BUTTON),
            videoSkipPreview = parseEnum(p[Keys.VIDEO_SKIP_PREVIEW], ChapterSkipMode.SHOW_BUTTON),
            videoDoubleTapLeft = parseEnum(p[Keys.VIDEO_DT_LEFT], VideoGestureAction.SEEK_BACKWARD),
            videoDoubleTapRight = parseEnum(p[Keys.VIDEO_DT_RIGHT], VideoGestureAction.SEEK_FORWARD),
            videoLeftVerticalSwipe = parseEnum(p[Keys.VIDEO_L_SWIPE], VideoGestureAction.BRIGHTNESS),
            videoRightVerticalSwipe = parseEnum(p[Keys.VIDEO_R_SWIPE], VideoGestureAction.VOLUME),
            videoHorizontalSwipe = parseEnum(p[Keys.VIDEO_H_SWIPE], VideoGestureAction.SEEK_SCRUB),
            videoLongPress = parseEnum(p[Keys.VIDEO_LONG_PRESS], VideoGestureAction.SPEED_BOOST),
            videoPinchZoom = p[Keys.VIDEO_PINCH] ?: true,
            videoHiddenControlsCsv = p[Keys.VIDEO_HIDDEN_CTRLS] ?: "",
            subtitleFontSizeSp = p[Keys.SUB_FONT_SP] ?: 18,
            subtitleColorHex = p[Keys.SUB_COLOR] ?: "#FFFFFF",
            subtitleBgOpacity = p[Keys.SUB_BG_ALPHA] ?: 0.55f,
            videoSortOption = parseEnum(p[Keys.VIDEO_SORT_OPTION], VideoSortOption.NAME_ASC),
            videoLibraryGridView = p[Keys.VIDEO_GRID_VIEW] ?: true,
            performanceMode = parseEnum(p[Keys.PERF_MODE], PerformanceMode.AUTOMATIC),
            lowRamMode = p[Keys.LOW_RAM] ?: false,
            hapticFeedback = p[Keys.HAPTIC_FEEDBACK] ?: true,
            githubRepoSlug = p[Keys.GITHUB_REPO] ?: "",
            autoCheckUpdates = p[Keys.AUTO_UPDATE] ?: true,
            lastDismissedReleaseTag = p[Keys.DISMISSED_TAG] ?: "",
            lastDismissedReleaseAt = p[Keys.DISMISSED_AT] ?: 0L,
            languageCode = p[Keys.LANG_CODE] ?: "en",
            splashEnabled = p[Keys.SPLASH_ENABLED] ?: true,
            seenNewSettingsIdsCsv = p[Keys.SEEN_NEW_SETTINGS_IDS] ?: "",
            lastSeenSettingsVersionCode = p[Keys.LAST_SEEN_SETTINGS_VERSION_CODE] ?: -1
        )
    }

    suspend fun snapshot(): YoruneSettings = settingsFlow.first()

    suspend fun update(transform: (YoruneSettings) -> YoruneSettings) {
        updateMutex.withLock {
            val next = transform(snapshot())
            saveAll(next)
        }
    }

    suspend fun saveAll(s: YoruneSettings) {
        context.yoruneDataStore.edit { p ->
            p[Keys.THEME_MODE] = s.themeMode.name
            p[Keys.ACCENT_PRESET] = s.accentPreset.name
            p[Keys.LIGHT_ACCENT] = s.lightAccentPreset.name
            p[Keys.DARK_ACCENT] = s.darkAccentPreset.name
            if (s.customAccentArgb != null) p[Keys.CUSTOM_ACCENT_ARGB] = s.customAccentArgb else p.remove(Keys.CUSTOM_ACCENT_ARGB)
            if (s.lightCustomAccentArgb != null) p[Keys.LIGHT_CUSTOM_ACCENT_ARGB] = s.lightCustomAccentArgb else p.remove(Keys.LIGHT_CUSTOM_ACCENT_ARGB)
            if (s.darkCustomAccentArgb != null) p[Keys.DARK_CUSTOM_ACCENT_ARGB] = s.darkCustomAccentArgb else p.remove(Keys.DARK_CUSTOM_ACCENT_ARGB)
            p[Keys.PER_THEME_ACCENT] = s.usePerThemeAccent
            p[Keys.DYNAMIC_ARTWORK] = s.dynamicArtworkColors
            p[Keys.FONT_CHOICE] = s.fontChoice.name
            p[Keys.CORNER_SCALE] = s.cornerScale
            p[Keys.ANIM_SPEED] = s.animationSpeed
            p[Keys.REDUCED_MOTION] = s.reducedMotion
            p[Keys.MOTION_MASTER] = s.motionMaster
            p[Keys.MOTION_SCREEN_TRANSITIONS] = s.motionScreenTransitions
            p[Keys.MOTION_PLAYER] = s.motionPlayer
            p[Keys.MOTION_ITEM_ENTRANCE] = s.motionItemEntrance
            p[Keys.MOTION_ITEM_ENTRANCE_ON_SCROLL] = s.motionItemEntranceOnScroll
            p[Keys.MOTION_TOP_BAR] = s.motionTopBar
            p[Keys.MOTION_ART_SCALE] = s.motionArtScale
            p[Keys.MOTION_EDGE_FADE] = s.motionEdgeFade
            p[Keys.MOTION_EDGE_FADE_STRENGTH] = s.motionEdgeFadeStrength.let { if (it in 0..2) it else 1 }
            p[Keys.LAUNCHER_ICON] = s.launcherIconStyle
            p[Keys.CUSTOM_BG_URI] = s.customBackgroundUri
            p[Keys.START_TAB] = s.startTab.name
            p[Keys.NAV_ORDER] = s.navOrderCsv
            p[Keys.HIDDEN_NAV] = s.hiddenNavCsv
            p[Keys.HOME_ORDER] = s.homeOrderCsv
            p[Keys.HIDDEN_HOME] = s.hiddenHomeCsv
            p[Keys.HOME_COMPACT] = s.homeCompactGrid
            p[Keys.MINI_MUSIC_ONLY] = s.miniPlayerMusicOnly
            p[Keys.MINI_LIQUID] = s.miniPlayerLiquidFill
            p[Keys.MINI_FLOW_STYLE] = s.miniPlayerFlowStyle.name
            p[Keys.MINI_PLAYER_DISMISSED] = s.miniPlayerDismissed
            p[Keys.HIDE_NAV_ON_SCROLL] = s.hideNavBarOnScroll
            p[Keys.SONG_VIEW_STYLE] = (if (s.songViewStyle.isAvailable) s.songViewStyle else SongViewStyle.LIST).name
            p[Keys.FOLLOW_PLAYING_SONG] = s.followPlayingSong
            p[Keys.SHOW_AUDIO_SPECS] = s.showAudioSpecs
            p[Keys.SHOW_HD_AUDIO_BADGE] = s.showHdAudioBadge
            p[Keys.SHOW_TRACK_DURATION] = s.showTrackDuration
            p[Keys.SHOW_PLAY_COUNT] = s.showPlayCount
            p[Keys.SHOW_NOW_PLAYING_AUDIO_SPECS] = s.showNowPlayingAudioSpecs
            p[Keys.HIDE_SHORT_SONGS_ENABLED] = s.hideShortSongsEnabled
            p[Keys.HIDE_SHORT_SONGS_MINUTES] = s.hideShortSongsMinutes.coerceIn(0, 999)
            p[Keys.HIDE_SHORT_SONGS_SECONDS] = s.hideShortSongsSeconds.coerceIn(0, 59)
            p[Keys.HIDE_CALL_RECORDINGS_ENABLED] = s.hideCallRecordingsEnabled
            p[Keys.SHOW_OPEN_FILE_LOCATION] = s.showOpenFileLocation
            p[Keys.HIDE_SHORT_VIDEOS_ENABLED] = s.hideShortVideosEnabled
            p[Keys.HIDE_SHORT_VIDEOS_MINUTES] = s.hideShortVideosMinutes.coerceIn(0, 999)
            p[Keys.HIDE_SHORT_VIDEOS_SECONDS] = s.hideShortVideosSeconds.coerceIn(0, 59)
            p[Keys.ZERO_VOLUME] = s.zeroVolumeAutoPause
            p[Keys.HEADPHONE_PAUSE] = s.pauseOnHeadphoneDisconnect
            p[Keys.BT_AUTO_RESUME] = s.autoResumeOnBluetoothReconnect
            p[Keys.STOP_ON_CLOSE] = s.stopPlaybackOnAppClose
            p[Keys.PERSISTENT_QUEUE] = s.persistentQueue
            p[Keys.CROSSFADE_ENABLED] = s.crossfadeEnabled
            p[Keys.CROSSFADE_SEC] = s.crossfadeSeconds
            p[Keys.NORMALIZE_VOL] = s.volumeNormalization
            p[Keys.DEFAULT_SPEED] = s.defaultPlaybackSpeed
            p[Keys.ACTIVE_PROFILE_ID] = s.activeProfileId
            p[Keys.PLAYER_LAYOUT] = s.playerLayout.name
            p[Keys.PROGRESS_BAR_STYLE] = s.progressBarStyle.name
            p[Keys.REPEAT_MODE] = s.repeatMode.let { if (it in 0..2) it else 0 }
            p[Keys.ARTWORK_ROTATION] = s.artworkRotation
            p[Keys.ARTWORK_PARALLAX] = s.artworkParallax
            p[Keys.SWIPE_ARTWORK_TO_SKIP] = s.swipeArtworkToSkip
            p[Keys.AMBIENT_GLOW] = s.ambientGlow
            p[Keys.LYRICS_MODE] = s.lyricsDisplayMode.name
            p[Keys.AUTO_DETECT_LYRICS] = s.autoDetectLyrics
            p[Keys.ONLINE_LYRICS_ENABLED] = s.onlineLyricsEnabled
            p[Keys.ONLINE_LYRICS_PROMPT_DISMISSED] = s.onlineLyricsPromptDismissed
            p[Keys.LIBRARY_LYRICS_DOWNLOAD_ENABLED] = s.libraryLyricsDownloadEnabled
            p[Keys.LIBRARY_LYRICS_WIFI_ONLY] = s.libraryLyricsWifiOnly
            if (s.lyricsFolderUri != null) p[Keys.LYRICS_FOLDER_URI] = s.lyricsFolderUri else p.remove(Keys.LYRICS_FOLDER_URI)
            p[Keys.LYRICS_FOLDER_PROMPT_DISMISSED] = s.lyricsFolderPromptDismissed
            p[Keys.LAST_TRACK_URI] = s.lastTrackUri
            p[Keys.LAST_TRACK_POS] = s.lastTrackPositionMs
            p[Keys.VIDEO_AUTO_ORIENT] = s.videoAutoOrientation
            p[Keys.VIDEO_GYRO] = s.videoGyroRotation
            p[Keys.VIDEO_HW_DECODE] = s.videoDefaultHwDecode
            p[Keys.VIDEO_AUTO_PLAY_NEXT] = s.videoAutoPlayNext
            p[Keys.VIDEO_SKIP_OPENING] = s.videoSkipOpening.name
            p[Keys.VIDEO_SKIP_ENDING] = s.videoSkipEnding.name
            p[Keys.VIDEO_SKIP_PREVIEW] = s.videoSkipPreview.name
            p[Keys.VIDEO_DT_LEFT] = s.videoDoubleTapLeft.name
            p[Keys.VIDEO_DT_RIGHT] = s.videoDoubleTapRight.name
            p[Keys.VIDEO_L_SWIPE] = s.videoLeftVerticalSwipe.name
            p[Keys.VIDEO_R_SWIPE] = s.videoRightVerticalSwipe.name
            p[Keys.VIDEO_H_SWIPE] = s.videoHorizontalSwipe.name
            p[Keys.VIDEO_LONG_PRESS] = s.videoLongPress.name
            p[Keys.VIDEO_PINCH] = s.videoPinchZoom
            p[Keys.VIDEO_HIDDEN_CTRLS] = s.videoHiddenControlsCsv
            p[Keys.SUB_FONT_SP] = s.subtitleFontSizeSp
            p[Keys.SUB_COLOR] = s.subtitleColorHex
            p[Keys.SUB_BG_ALPHA] = s.subtitleBgOpacity
            p[Keys.VIDEO_SORT_OPTION] = s.videoSortOption.name
            p[Keys.VIDEO_GRID_VIEW] = s.videoLibraryGridView
            p[Keys.PERF_MODE] = s.performanceMode.name
            p[Keys.LOW_RAM] = s.lowRamMode
            p[Keys.HAPTIC_FEEDBACK] = s.hapticFeedback
            p[Keys.GITHUB_REPO] = s.githubRepoSlug
            p[Keys.AUTO_UPDATE] = s.autoCheckUpdates
            p[Keys.DISMISSED_TAG] = s.lastDismissedReleaseTag
            p[Keys.DISMISSED_AT] = s.lastDismissedReleaseAt
            p[Keys.LANG_CODE] = s.languageCode
            p[Keys.SPLASH_ENABLED] = s.splashEnabled
            p[Keys.SEEN_NEW_SETTINGS_IDS] = s.seenNewSettingsIdsCsv
            p[Keys.LAST_SEEN_SETTINGS_VERSION_CODE] = s.lastSeenSettingsVersionCode
        }
        WidgetStateStore.saveThemeFromSettings(context, s)
    }

    suspend fun resetAppearance() {
        update { s ->
            s.copy(
                themeMode = ThemeMode.LIGHT,
                accentPreset = AccentPreset.CRIMSON,
                lightAccentPreset = AccentPreset.CRIMSON,
                darkAccentPreset = AccentPreset.CRIMSON,
                customAccentArgb = null,
                lightCustomAccentArgb = null,
                darkCustomAccentArgb = null,
                usePerThemeAccent = false,
                dynamicArtworkColors = false,
                fontChoice = FontChoice.MANROPE,
                cornerScale = 1.0f,
                animationSpeed = 1.0f,
                reducedMotion = false,
                motionMaster = true,
                motionScreenTransitions = true,
                motionPlayer = true,
                motionItemEntrance = true,
                motionItemEntranceOnScroll = false,
                motionTopBar = true,
                motionArtScale = false,
                motionEdgeFade = false,
                motionEdgeFadeStrength = 1,
                launcherIconStyle = "DARK",
                splashEnabled = true,
                customBackgroundUri = "",
                playerLayout = PlayerLayoutStyle.CREAM_BALANCED,
                songViewStyle = SongViewStyle.LIST,
                followPlayingSong = true,
                artworkRotation = false,
                artworkParallax = true,
                ambientGlow = false
            )
        }
    }

    suspend fun setSongViewStyle(style: SongViewStyle) {
        val safeStyle = if (style.isAvailable) style else SongViewStyle.LIST
        update { it.copy(songViewStyle = safeStyle) }
    }

    suspend fun resetAll() {
        saveAll(YoruneSettings())
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T {
        if (raw.isNullOrBlank()) return fallback
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
    }
}
