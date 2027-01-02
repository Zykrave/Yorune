package com.zykrave.yorune.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.zykrave.yorune.BuildConfig
import com.zykrave.yorune.MainActivity
import com.zykrave.yorune.R
import com.zykrave.yorune.YoruneApplication
import com.zykrave.yorune.data.local.NavTab
import com.zykrave.yorune.data.local.YoruneDatabase
import com.zykrave.yorune.data.local.YorunePreferencesRepository
import com.zykrave.yorune.data.local.YoruneSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Shared coordinator for rendering both Yorune home screen widgets.
 * - Uses Android 12+ responsive RemoteViews(Map<SizeF, RemoteViews>) with safe API 29-30 fallback
 * - Applies exact Cream Ink theme tokens (Light, Dark, AMOLED) and user-selected accent colors
 * - Keeps all I/O and bitmap decoding off the main thread and recycles bitmaps after IPC push
 */
object YoruneWidgetUpdater {
    const val EXTRA_OPEN_NOW_PLAYING = "extra_open_now_playing"
    const val EXTRA_OPEN_TAB = "extra_open_tab"
    const val EXTRA_RESUME_VIDEO_URI = "extra_resume_video_uri"
    const val EXTRA_RESUME_VIDEO_POSITION_MS = "extra_resume_video_position_ms"

    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun onSettingsChanged(context: Context, settings: YoruneSettings) {
        val appContext = context.applicationContext
        WidgetStateStore.saveThemeFromSettings(appContext, settings)
        refreshAllWidgetsAsync(appContext)
    }

    fun updateMusicState(
        context: Context,
        trackUri: String?,
        title: String?,
        artist: String?,
        artworkUri: String?,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        defaultCoverKey: String? = null
    ) {
        val appContext = context.applicationContext
        val state = WidgetMusicState(
            trackUri = trackUri,
            title = title,
            artist = artist,
            artworkUri = artworkUri,
            isPlaying = isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            defaultCoverKey = defaultCoverKey
        )
        WidgetStateStore.saveMusicState(appContext, state)
        widgetScope.launch {
            ensureThemeSynced(appContext)
            pushMusicWidgets(appContext, state)
        }
    }

    fun updateVideoState(
        context: Context,
        videoUri: String?,
        title: String?,
        positionMs: Long,
        durationMs: Long
    ) {
        val appContext = context.applicationContext
        val state = WidgetVideoState(
            videoUri = videoUri,
            title = title,
            positionMs = positionMs,
            durationMs = durationMs
        )
        WidgetStateStore.saveVideoState(appContext, state)
        widgetScope.launch {
            ensureThemeSynced(appContext)
            pushVideoWidgets(appContext, state)
        }
    }

    fun refreshAllWidgetsAsync(context: Context, onComplete: (() -> Unit)? = null) {
        val appContext = context.applicationContext
        widgetScope.launch {
            try {
                ensureThemeSynced(appContext)
                refreshMusicWidgetsNow(appContext)
                refreshVideoWidgetsNow(appContext)
            } finally {
                onComplete?.invoke()
            }
        }
    }

    fun refreshMusicWidgetsAsync(context: Context, onComplete: (() -> Unit)? = null) {
        val appContext = context.applicationContext
        widgetScope.launch {
            try {
                ensureThemeSynced(appContext)
                refreshMusicWidgetsNow(appContext)
            } finally {
                onComplete?.invoke()
            }
        }
    }

    fun refreshVideoWidgetsAsync(context: Context, onComplete: (() -> Unit)? = null) {
        val appContext = context.applicationContext
        widgetScope.launch {
            try {
                ensureThemeSynced(appContext)
                refreshVideoWidgetsNow(appContext)
            } finally {
                onComplete?.invoke()
            }
        }
    }

    private suspend fun ensureThemeSynced(context: Context) {
        if (WidgetStateStore.isThemeInitialized(context)) return
        runCatching {
            val prefs = (context.applicationContext as? YoruneApplication)?.preferences
                ?: YorunePreferencesRepository(context)
            WidgetStateStore.saveThemeFromSettings(context, prefs.snapshot())
        }
    }

    internal suspend fun refreshMusicWidgetsNow(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, YoruneMusicWidgetProvider::class.java))
        if (ids.isEmpty()) return

        val app = context.applicationContext as? YoruneApplication
        val liveState = app?.audioPlaybackManager?.state?.value
        val candidate = if (liveState?.currentTrack != null) {
            WidgetMusicState(
                trackUri = liveState.currentTrack.uri,
                title = liveState.currentTrack.title,
                artist = liveState.currentTrack.artist,
                artworkUri = liveState.currentTrack.artworkUri,
                isPlaying = liveState.isPlaying,
                positionMs = app.audioPlaybackManager.positionMs.value,
                durationMs = liveState.durationMs.takeIf { it > 0L } ?: liveState.currentTrack.durationMs,
                defaultCoverKey = com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(liveState.currentTrack)
            ).also { WidgetStateStore.saveMusicState(context, it) }
        } else {
            val stored = WidgetStateStore.readMusicState(context)
            if (stored.hasActiveTrack && WidgetArtworkLoader.isMediaReadable(context, stored.trackUri)) {
                stored
            } else {
                // Fall back to DB's persisted last track if SharedPreferences was cleared
                val fromDb = resolvePersistedMusicFromDb(context)
                if (fromDb.hasActiveTrack) {
                    WidgetStateStore.saveMusicState(context, fromDb)
                    fromDb
                } else {
                    WidgetStateStore.clearMusicState(context)
                    WidgetMusicState()
                }
            }
        }
        pushMusicWidgets(context, candidate, ids)
    }

    private suspend fun resolvePersistedMusicFromDb(context: Context): WidgetMusicState {
        return runCatching {
            val app = context.applicationContext as? YoruneApplication
            val prefs = app?.preferences ?: YorunePreferencesRepository(context)
            val db = app?.database ?: YoruneDatabase.getInstance(context)
            val settings = prefs.snapshot()
            val lastUri = settings.lastTrackUri
            if (lastUri.isBlank()) return WidgetMusicState()
            val track = db.audioTrackDao().getByUri(lastUri) ?: return WidgetMusicState()
            if (!WidgetArtworkLoader.isMediaReadable(context, track.uri)) return WidgetMusicState()
            WidgetMusicState(
                trackUri = track.uri,
                title = track.title,
                artist = track.artist,
                artworkUri = track.artworkUri,
                isPlaying = false,
                positionMs = settings.lastTrackPositionMs,
                durationMs = track.durationMs,
                defaultCoverKey = com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(track)
            )
        }.getOrDefault(WidgetMusicState())
    }

    internal suspend fun refreshVideoWidgetsNow(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, YoruneVideoWidgetProvider::class.java))
        if (ids.isEmpty()) return

        val db = (context.applicationContext as? YoruneApplication)?.database
            ?: YoruneDatabase.getInstance(context)

        val candidate = runCatching {
            val entity = db.videoItemDao().getLatestContinueWatching()
                ?: db.videoItemDao().getLatestWatched()
            if (entity != null && WidgetArtworkLoader.isMediaReadable(context, entity.uri)) {
                WidgetVideoState(
                    videoUri = entity.uri,
                    title = entity.title,
                    positionMs = entity.lastPositionMs,
                    durationMs = entity.durationMs
                ).also { WidgetStateStore.saveVideoState(context, it) }
            } else {
                val stored = WidgetStateStore.readVideoState(context)
                if (stored.hasVideo && WidgetArtworkLoader.isMediaReadable(context, stored.videoUri)) {
                    stored
                } else {
                    WidgetStateStore.clearVideoState(context)
                    WidgetVideoState()
                }
            }
        }.getOrDefault(WidgetVideoState())

        pushVideoWidgets(context, candidate, ids)
    }

    private fun pushMusicWidgets(
        context: Context,
        state: WidgetMusicState,
        preFetchedIds: IntArray? = null
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = preFetchedIds
            ?: manager.getAppWidgetIds(ComponentName(context, YoruneMusicWidgetProvider::class.java))
        if (ids.isEmpty()) return

        val theme = WidgetStateStore.resolveTheme(context)
        val bitmapsToRecycle = mutableListOf<Bitmap>()

        try {
            val standardArt = if (state.hasActiveTrack) {
                WidgetArtworkLoader.loadMusicArtwork(
                    context = context,
                    artworkUri = state.artworkUri,
                    trackUri = state.trackUri,
                    targetWidthPx = 180,
                    targetHeightPx = 180,
                    cornerRadiusPx = 20f,
                    defaultCoverKey = state.defaultCoverKey
                )?.also { bitmapsToRecycle += it }
            } else {
                null
            }

            val compactArt = if (state.hasActiveTrack) {
                WidgetArtworkLoader.loadMusicArtwork(
                    context = context,
                    artworkUri = state.artworkUri,
                    trackUri = state.trackUri,
                    targetWidthPx = 120,
                    targetHeightPx = 120,
                    cornerRadiusPx = 18f,
                    defaultCoverKey = state.defaultCoverKey
                )?.also { bitmapsToRecycle += it }
            } else {
                null
            }

            val legacyProgress = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && state.hasActiveTrack) {
                WidgetArtworkLoader.createLegacyProgressBarBitmap(
                    widthPx = 320,
                    heightPx = 10,
                    progressPermille = state.progressPermille,
                    trackArgb = theme.hairlineArgb,
                    fillArgb = theme.accentArgb
                ).also { bitmapsToRecycle += it }
            } else {
                null
            }

            ids.forEach { appWidgetId ->
                val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val compactNarrow = buildMusicCompactViews(
                        context = context,
                        state = state,
                        theme = theme,
                        showPrevNext = false,
                        artwork = compactArt
                    )
                    val compactWide = buildMusicCompactViews(
                        context = context,
                        state = state,
                        theme = theme,
                        showPrevNext = true,
                        artwork = compactArt
                    )
                    val standard = buildMusicStandardViews(
                        context = context,
                        state = state,
                        theme = theme,
                        artwork = standardArt,
                        legacyProgress = null
                    )
                    RemoteViews(
                        mapOf(
                            SizeF(180f, 56f) to compactNarrow,
                            SizeF(250f, 56f) to compactWide,
                            SizeF(220f, 110f) to standard
                        )
                    )
                } else {
                    val options = manager.getAppWidgetOptions(appWidgetId)
                    val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                    val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
                    if (minH < 100) {
                        buildMusicCompactViews(
                            context = context,
                            state = state,
                            theme = theme,
                            showPrevNext = minW >= 240,
                            artwork = compactArt
                        )
                    } else {
                        buildMusicStandardViews(
                            context = context,
                            state = state,
                            theme = theme,
                            artwork = standardArt,
                            legacyProgress = legacyProgress
                        )
                    }
                }
                manager.updateAppWidget(appWidgetId, views)
            }
        } finally {
            bitmapsToRecycle.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    private fun buildMusicStandardViews(
        context: Context,
        state: WidgetMusicState,
        theme: ResolvedWidgetTheme,
        artwork: Bitmap?,
        legacyProgress: Bitmap?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_yorune_music)
        applyMusicCommon(
            context = context,
            views = views,
            state = state,
            theme = theme,
            artwork = artwork,
            showPrevNext = state.hasActiveTrack
        )
        if (state.hasActiveTrack) {
            views.setViewVisibility(R.id.widget_music_progress_container, View.VISIBLE)
            bindProgressBar(
                views = views,
                progressBarId = R.id.widget_music_progress,
                legacyImageId = R.id.widget_music_progress_legacy,
                permille = state.progressPermille,
                theme = theme,
                legacyBitmap = legacyProgress
            )
        } else {
            views.setViewVisibility(R.id.widget_music_progress_container, View.GONE)
        }
        return views
    }

    private fun buildMusicCompactViews(
        context: Context,
        state: WidgetMusicState,
        theme: ResolvedWidgetTheme,
        showPrevNext: Boolean,
        artwork: Bitmap?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_yorune_music_compact)
        applyMusicCommon(
            context = context,
            views = views,
            state = state,
            theme = theme,
            artwork = artwork,
            showPrevNext = showPrevNext && state.hasActiveTrack
        )
        return views
    }

    private fun applyMusicCommon(
        context: Context,
        views: RemoteViews,
        state: WidgetMusicState,
        theme: ResolvedWidgetTheme,
        artwork: Bitmap?,
        showPrevNext: Boolean
    ) {
        views.setInt(android.R.id.background, "setBackgroundResource", theme.backgroundRes)
        views.setInt(R.id.widget_music_art_container, "setBackgroundResource", theme.cardRes)

        if (!state.hasActiveTrack) {
            // Empty state: pink Y logo, "Nothing playing", "Tap to open Yorune", Play opens app
            views.setViewVisibility(R.id.widget_music_art, View.GONE)
            views.setViewVisibility(R.id.widget_music_placeholder_icon, View.GONE)
            views.setViewVisibility(R.id.widget_music_brand_logo, View.VISIBLE)
            views.setViewVisibility(R.id.widget_music_accent_dot, View.GONE)

            views.setTextViewText(R.id.widget_music_title, context.getString(R.string.widget_no_track))
            views.setTextViewText(R.id.widget_music_artist, context.getString(R.string.widget_tap_to_open))
        } else {
            views.setViewVisibility(R.id.widget_music_brand_logo, View.GONE)
            if (artwork != null) {
                views.setImageViewBitmap(R.id.widget_music_art, artwork)
                views.setViewVisibility(R.id.widget_music_art, View.VISIBLE)
                views.setViewVisibility(R.id.widget_music_placeholder_icon, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_music_art, View.GONE)
                views.setViewVisibility(R.id.widget_music_placeholder_icon, View.VISIBLE)
            }

            views.setTextViewText(R.id.widget_music_title, state.title)
            views.setTextViewText(
                R.id.widget_music_artist,
                state.artist?.takeIf { it.isNotBlank() } ?: context.getString(R.string.app_name)
            )
            views.setViewVisibility(
                R.id.widget_music_accent_dot,
                if (state.isPlaying) View.VISIBLE else View.GONE
            )
            views.setInt(R.id.widget_music_accent_dot, "setColorFilter", theme.accentArgb)
        }

        views.setTextColor(R.id.widget_music_title, theme.textArgb)
        views.setTextColor(R.id.widget_music_artist, theme.mutedTextArgb)

        // Controls styling
        views.setInt(R.id.widget_btn_play_bg, "setColorFilter", theme.accentArgb)
        views.setInt(R.id.widget_btn_play_icon, "setColorFilter", theme.onAccentArgb)
        val playIconRes = if (state.hasActiveTrack && state.isPlaying) {
            R.drawable.ic_widget_pause
        } else {
            R.drawable.ic_widget_play
        }
        views.setImageViewResource(R.id.widget_btn_play_icon, playIconRes)
        views.setContentDescription(
            R.id.widget_btn_play_container,
            when {
                !state.hasActiveTrack -> context.getString(R.string.cd_widget_open_app)
                state.isPlaying -> context.getString(R.string.cd_pause)
                else -> context.getString(R.string.cd_play)
            }
        )

        views.setViewVisibility(R.id.widget_btn_prev, if (showPrevNext) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.widget_btn_next, if (showPrevNext) View.VISIBLE else View.GONE)
        views.setInt(R.id.widget_btn_prev, "setColorFilter", theme.textArgb)
        views.setInt(R.id.widget_btn_next, "setColorFilter", theme.textArgb)

        // Click targets
        val openTargetIntent = if (state.hasActiveTrack) {
            openNowPlayingPendingIntent(context)
        } else {
            openHomePendingIntent(context)
        }
        views.setOnClickPendingIntent(android.R.id.background, openTargetIntent)
        views.setOnClickPendingIntent(R.id.widget_music_art_container, openTargetIntent)
        views.setOnClickPendingIntent(R.id.widget_music_text_block, openTargetIntent)

        if (state.hasActiveTrack) {
            views.setOnClickPendingIntent(
                R.id.widget_btn_play_container,
                musicCommandPendingIntent(context, YoruneMusicWidgetProvider.ACTION_PLAY_PAUSE, 102)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                musicCommandPendingIntent(context, YoruneMusicWidgetProvider.ACTION_PREV, 101)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                musicCommandPendingIntent(context, YoruneMusicWidgetProvider.ACTION_NEXT, 103)
            )
        } else {
            views.setOnClickPendingIntent(R.id.widget_btn_play_container, openHomePendingIntent(context))
        }
    }

    private fun pushVideoWidgets(
        context: Context,
        state: WidgetVideoState,
        preFetchedIds: IntArray? = null
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = preFetchedIds
            ?: manager.getAppWidgetIds(ComponentName(context, YoruneVideoWidgetProvider::class.java))
        if (ids.isEmpty()) return

        val theme = WidgetStateStore.resolveTheme(context)
        val bitmapsToRecycle = mutableListOf<Bitmap>()

        try {
            val standardThumb = if (state.hasVideo) {
                WidgetArtworkLoader.loadVideoThumbnail(
                    context = context,
                    videoUri = state.videoUri,
                    positionMs = state.positionMs,
                    targetWidthPx = 260,
                    targetHeightPx = 172,
                    cornerRadiusPx = 20f
                )?.also { bitmapsToRecycle += it }
            } else {
                null
            }

            val compactThumb = if (state.hasVideo) {
                WidgetArtworkLoader.loadVideoThumbnail(
                    context = context,
                    videoUri = state.videoUri,
                    positionMs = state.positionMs,
                    targetWidthPx = 220,
                    targetHeightPx = 220,
                    cornerRadiusPx = 20f
                )?.also { bitmapsToRecycle += it }
            } else {
                null
            }

            val legacyProgress = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && state.hasVideo) {
                WidgetArtworkLoader.createLegacyProgressBarBitmap(
                    widthPx = 320,
                    heightPx = 10,
                    progressPermille = state.progressPermille,
                    trackArgb = theme.hairlineArgb,
                    fillArgb = theme.accentArgb
                ).also { bitmapsToRecycle += it }
            } else {
                null
            }

            val legacyCompactProgress = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && state.hasVideo) {
                WidgetArtworkLoader.createLegacyProgressBarBitmap(
                    widthPx = 240,
                    heightPx = 10,
                    progressPermille = state.progressPermille,
                    trackArgb = 0x55E8ECF6,
                    fillArgb = theme.accentArgb
                ).also { bitmapsToRecycle += it }
            } else {
                null
            }

            ids.forEach { appWidgetId ->
                val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val compact = buildVideoCompactViews(
                        context = context,
                        state = state,
                        theme = theme,
                        thumb = compactThumb,
                        legacyProgress = null
                    )
                    val standard = buildVideoStandardViews(
                        context = context,
                        state = state,
                        theme = theme,
                        thumb = standardThumb,
                        legacyProgress = null
                    )
                    RemoteViews(
                        mapOf(
                            SizeF(110f, 110f) to compact,
                            SizeF(220f, 110f) to standard
                        )
                    )
                } else {
                    val options = manager.getAppWidgetOptions(appWidgetId)
                    val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                    if (minW < 220) {
                        buildVideoCompactViews(
                            context = context,
                            state = state,
                            theme = theme,
                            thumb = compactThumb,
                            legacyProgress = legacyCompactProgress
                        )
                    } else {
                        buildVideoStandardViews(
                            context = context,
                            state = state,
                            theme = theme,
                            thumb = standardThumb,
                            legacyProgress = legacyProgress
                        )
                    }
                }
                manager.updateAppWidget(appWidgetId, views)
            }
        } finally {
            bitmapsToRecycle.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    private fun buildVideoStandardViews(
        context: Context,
        state: WidgetVideoState,
        theme: ResolvedWidgetTheme,
        thumb: Bitmap?,
        legacyProgress: Bitmap?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_yorune_video)
        views.setInt(android.R.id.background, "setBackgroundResource", theme.backgroundRes)
        views.setInt(R.id.widget_video_thumb_container, "setBackgroundResource", theme.cardRes)
        views.setTextColor(R.id.widget_video_title, theme.textArgb)
        views.setTextColor(R.id.widget_video_meta, theme.mutedTextArgb)
        views.setInt(R.id.widget_btn_resume_bg, "setColorFilter", theme.accentArgb)
        views.setInt(R.id.widget_btn_resume_icon, "setColorFilter", theme.onAccentArgb)
        views.setTextColor(R.id.widget_btn_resume_text, theme.onAccentArgb)

        val openVideosPi = openVideosTabPendingIntent(context)
        views.setOnClickPendingIntent(android.R.id.background, openVideosPi)
        views.setOnClickPendingIntent(R.id.widget_video_thumb_container, openVideosPi)

        if (!state.hasVideo) {
            views.setViewVisibility(R.id.widget_video_thumb, View.GONE)
            views.setViewVisibility(R.id.widget_video_placeholder_icon, View.GONE)
            views.setViewVisibility(R.id.widget_video_brand_logo, View.VISIBLE)
            views.setViewVisibility(R.id.widget_video_progress_container, View.GONE)
            views.setViewVisibility(R.id.widget_btn_resume_icon, View.GONE)

            views.setTextViewText(R.id.widget_video_title, context.getString(R.string.widget_no_video))
            views.setTextViewText(R.id.widget_video_meta, context.getString(R.string.widget_no_video_subtitle))
            views.setTextViewText(R.id.widget_btn_resume_text, context.getString(R.string.widget_open_videos))
            views.setContentDescription(
                R.id.widget_btn_resume_container,
                context.getString(R.string.cd_widget_open_videos)
            )
            views.setOnClickPendingIntent(R.id.widget_btn_resume_container, openVideosPi)
        } else {
            views.setViewVisibility(R.id.widget_video_brand_logo, View.GONE)
            if (thumb != null) {
                views.setImageViewBitmap(R.id.widget_video_thumb, thumb)
                views.setViewVisibility(R.id.widget_video_thumb, View.VISIBLE)
                views.setViewVisibility(R.id.widget_video_placeholder_icon, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_video_thumb, View.GONE)
                views.setViewVisibility(R.id.widget_video_placeholder_icon, View.VISIBLE)
            }

            views.setTextViewText(R.id.widget_video_title, state.title)
            views.setTextViewText(R.id.widget_video_meta, state.formatMetaLabel())
            views.setViewVisibility(R.id.widget_video_progress_container, View.VISIBLE)
            bindProgressBar(
                views = views,
                progressBarId = R.id.widget_video_progress,
                legacyImageId = R.id.widget_video_progress_legacy,
                permille = state.progressPermille,
                theme = theme,
                legacyBitmap = legacyProgress
            )

            views.setViewVisibility(R.id.widget_btn_resume_icon, View.VISIBLE)
            views.setTextViewText(R.id.widget_btn_resume_text, context.getString(R.string.widget_resume))
            views.setContentDescription(
                R.id.widget_btn_resume_container,
                context.getString(R.string.cd_widget_resume_video)
            )
            val resumePi = resumeVideoPendingIntent(context, state.videoUri!!, state.positionMs)
            views.setOnClickPendingIntent(R.id.widget_btn_resume_container, resumePi)
        }
        return views
    }

    private fun buildVideoCompactViews(
        context: Context,
        state: WidgetVideoState,
        theme: ResolvedWidgetTheme,
        thumb: Bitmap?,
        legacyProgress: Bitmap?
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_yorune_video_compact)
        views.setInt(android.R.id.background, "setBackgroundResource", theme.backgroundRes)
        val openVideosPi = openVideosTabPendingIntent(context)
        views.setOnClickPendingIntent(android.R.id.background, openVideosPi)

        if (!state.hasVideo) {
            views.setViewVisibility(R.id.widget_video_active_container, View.GONE)
            views.setViewVisibility(R.id.widget_video_empty_container, View.VISIBLE)
            views.setTextColor(R.id.widget_video_empty_title, theme.textArgb)
            views.setTextColor(R.id.widget_video_empty_subtitle, theme.mutedTextArgb)
            views.setInt(R.id.widget_btn_open_videos_bg, "setColorFilter", theme.accentArgb)
            views.setTextColor(R.id.widget_btn_open_videos_text, theme.onAccentArgb)
            views.setOnClickPendingIntent(R.id.widget_btn_open_videos_container, openVideosPi)
        } else {
            views.setViewVisibility(R.id.widget_video_empty_container, View.GONE)
            views.setViewVisibility(R.id.widget_video_active_container, View.VISIBLE)
            views.setInt(R.id.widget_video_active_container, "setBackgroundResource", theme.cardRes)

            if (thumb != null) {
                views.setImageViewBitmap(R.id.widget_video_thumb, thumb)
                views.setViewVisibility(R.id.widget_video_thumb, View.VISIBLE)
                views.setViewVisibility(R.id.widget_video_placeholder_icon, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_video_thumb, View.GONE)
                views.setViewVisibility(R.id.widget_video_placeholder_icon, View.VISIBLE)
            }

            views.setTextViewText(R.id.widget_video_title, state.title)
            views.setInt(R.id.widget_btn_resume_bg, "setColorFilter", theme.accentArgb)
            views.setInt(R.id.widget_btn_resume_icon, "setColorFilter", theme.onAccentArgb)
            views.setTextColor(R.id.widget_btn_resume_text, theme.onAccentArgb)

            bindProgressBar(
                views = views,
                progressBarId = R.id.widget_video_progress,
                legacyImageId = R.id.widget_video_progress_legacy,
                permille = state.progressPermille,
                theme = theme,
                legacyBitmap = legacyProgress,
                trackOverrideArgb = 0x66E8ECF6
            )

            val resumePi = resumeVideoPendingIntent(context, state.videoUri!!, state.positionMs)
            views.setOnClickPendingIntent(R.id.widget_video_active_container, openVideosPi)
            views.setOnClickPendingIntent(R.id.widget_btn_resume_container, resumePi)
        }
        return views
    }

    private fun bindProgressBar(
        views: RemoteViews,
        progressBarId: Int,
        legacyImageId: Int,
        permille: Int,
        theme: ResolvedWidgetTheme,
        legacyBitmap: Bitmap?,
        trackOverrideArgb: Int? = null
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setViewVisibility(progressBarId, View.VISIBLE)
            views.setViewVisibility(legacyImageId, View.GONE)
            views.setProgressBar(progressBarId, 1000, permille.coerceIn(0, 1000), false)
            views.setColorStateList(
                progressBarId,
                "setProgressTintList",
                ColorStateList.valueOf(theme.accentArgb)
            )
            views.setColorStateList(
                progressBarId,
                "setProgressBackgroundTintList",
                ColorStateList.valueOf(trackOverrideArgb ?: theme.hairlineArgb)
            )
        } else {
            views.setViewVisibility(progressBarId, View.GONE)
            if (legacyBitmap != null) {
                views.setImageViewBitmap(legacyImageId, legacyBitmap)
                views.setViewVisibility(legacyImageId, View.VISIBLE)
            } else {
                views.setViewVisibility(legacyImageId, View.GONE)
            }
        }
    }

    private fun openHomePendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_OPEN_TAB, NavTab.HOME.name)
        }
        return PendingIntent.getActivity(
            context,
            200,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun openNowPlayingPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_OPEN_NOW_PLAYING, true)
        }
        return PendingIntent.getActivity(
            context,
            201,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun openVideosTabPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_OPEN_TAB, NavTab.VIDEOS.name)
        }
        return PendingIntent.getActivity(
            context,
            202,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun resumeVideoPendingIntent(
        context: Context,
        videoUri: String,
        positionMs: Long
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_RESUME_VIDEO_URI, videoUri)
            putExtra(EXTRA_RESUME_VIDEO_POSITION_MS, positionMs.coerceAtLeast(0L))
        }
        return PendingIntent.getActivity(
            context,
            203,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun musicCommandPendingIntent(
        context: Context,
        action: String,
        reqCode: Int
    ): PendingIntent {
        val intent = Intent(context, YoruneMusicWidgetProvider::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class YoruneMusicWidgetProvider : AppWidgetProvider() {

    companion object {
        val ACTION_PREV: String = "${BuildConfig.APPLICATION_ID}.WIDGET_PREV"
        val ACTION_PLAY_PAUSE: String = "${BuildConfig.APPLICATION_ID}.WIDGET_PLAY_PAUSE"
        val ACTION_NEXT: String = "${BuildConfig.APPLICATION_ID}.WIDGET_NEXT"
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        YoruneWidgetUpdater.refreshMusicWidgetsAsync(context) {
            runCatching { pendingResult.finish() }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val pendingResult = goAsync()
        YoruneWidgetUpdater.refreshMusicWidgetsAsync(context) {
            runCatching { pendingResult.finish() }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action != ACTION_PREV && action != ACTION_PLAY_PAUSE && action != ACTION_NEXT) return

        val app = context.applicationContext as? YoruneApplication ?: return
        val pendingResult = goAsync()
        app.audioPlaybackManager.handleWidgetCommand(action) {
            runCatching { pendingResult.finish() }
        }
    }
}

class YoruneVideoWidgetProvider : AppWidgetProvider() {

    companion object {
        const val EXTRA_RESUME_VIDEO_URI = YoruneWidgetUpdater.EXTRA_RESUME_VIDEO_URI
        const val EXTRA_RESUME_VIDEO_POSITION_MS = YoruneWidgetUpdater.EXTRA_RESUME_VIDEO_POSITION_MS
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        YoruneWidgetUpdater.refreshVideoWidgetsAsync(context) {
            runCatching { pendingResult.finish() }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        val pendingResult = goAsync()
        YoruneWidgetUpdater.refreshVideoWidgetsAsync(context) {
            runCatching { pendingResult.finish() }
        }
    }
}

/**
 * Restores both widgets cleanly after device reboot or app update without any background polling.
 */
class YoruneWidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        if (action == Intent.ACTION_BOOT_COMPLETED) {
            WidgetStateStore.markPlaybackStopped(context)
        }
        val pendingResult = goAsync()
        YoruneWidgetUpdater.refreshAllWidgetsAsync(context) {
            runCatching { pendingResult.finish() }
        }
    }
}
