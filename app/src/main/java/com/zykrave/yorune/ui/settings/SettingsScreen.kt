package com.zykrave.yorune.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.data.media.RestoreMode
import com.zykrave.yorune.ui.common.CreamInkEmptyState
import com.zykrave.yorune.ui.home.HomeCustomizeSectionsSheet
import com.zykrave.yorune.ui.theme.CreamInkBackIconPlate
import com.zykrave.yorune.ui.theme.CreamInkBrushStroke
import com.zykrave.yorune.ui.theme.CreamInkButtonLabel
import com.zykrave.yorune.ui.theme.CreamInkMotion
import com.zykrave.yorune.ui.theme.CreamInkScrollDivider
import com.zykrave.yorune.ui.theme.CreamInkTextField
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkCardBorder
import com.zykrave.yorune.ui.theme.creamInkModalEdgeBorder
import com.zykrave.yorune.ui.theme.yoruneButtonColors
import com.zykrave.yorune.ui.theme.yoruneErrorButtonColors
import com.zykrave.yorune.ui.theme.yoruneIconMotion
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonBorder
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonColors
import com.zykrave.yorune.ui.theme.yorunePressScale
import com.zykrave.yorune.ui.theme.yoruneTextButtonColors
import com.zykrave.yorune.viewmodel.YoruneViewModel

private data class ResetConfirmationRequest(
    val title: String,
    val message: String,
    val confirmLabel: String = "Confirm Reset",
    val onConfirm: () -> Unit
)

@Composable
fun SettingsScreen(
    viewModel: YoruneViewModel,
    onBack: () -> Unit,
    onOpenFileManager: () -> Unit,
    onOpenStats: () -> Unit,
    onPickSafFolder: () -> Unit,
    onExitApp: () -> Unit,
    bottomPadding: PaddingValues = PaddingValues(bottom = 36.dp)
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val perfTier by viewModel.performanceTier.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val eqState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val scanFolders by viewModel.scanFolders.collectAsStateWithLifecycle()
    val scanStatus by viewModel.scanStatus.collectAsStateWithLifecycle()
    val profiles by viewModel.playbackProfiles.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val allVideos by viewModel.allVideos.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val totalAudioMs by viewModel.totalAudioMs.collectAsStateWithLifecycle()
    val totalVideoMs by viewModel.totalVideoMs.collectAsStateWithLifecycle()
    val achievements by viewModel.achievements.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()
    val updateStatus by viewModel.updateStatusMessage.collectAsStateWithLifecycle()

    var activeSectionName by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingTargetAnchor by remember { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val hubListState = rememberLazyListState()

    val activeSection = remember(activeSectionName) {
        activeSectionName?.let { name -> SettingsSection.entries.firstOrNull { it.name == name } }
    }

    // Fresh install guard: mark current version & existing highlights as seen so new users aren't flooded.
    LaunchedEffect(settings.lastSeenSettingsVersionCode) {
        if (settings.lastSeenSettingsVersionCode < 0) {
            val allExisting = SETTINGS_HIGHLIGHTS.map { it.id }.toSet()
            viewModel.updateSettings { s ->
                s.copy(
                    lastSeenSettingsVersionCode = com.zykrave.yorune.BuildConfig.VERSION_CODE,
                    seenNewSettingsIdsCsv = (s.seenNewSettingsIds + allExisting).joinToString(",")
                )
            }
        }
    }

    val liveUnseenHighlightIds = remember(settings.lastSeenSettingsVersionCode, settings.seenNewSettingsIdsCsv) {
        unseenHighlightIds(settings)
    }

    // Snapshot unseen IDs for the currently open sub-screen so badges remain visible during this visit,
    // while immediately persisting them as seen in DataStore so the hub badge clears when returning.
    var activeSectionHighlightSnapshot by remember(activeSection) {
        mutableStateOf(
            if (activeSection == null) emptySet()
            else SETTINGS_HIGHLIGHTS
                .filter { it.section == activeSection && it.id in liveUnseenHighlightIds }
                .mapTo(linkedSetOf()) { it.id }
        )
    }
    LaunchedEffect(activeSection) {
        val section = activeSection ?: return@LaunchedEffect
        val toMark = SETTINGS_HIGHLIGHTS
            .filter { it.section == section && it.id in liveUnseenHighlightIds }
            .mapTo(linkedSetOf()) { it.id }
        if (toMark.isNotEmpty()) {
            activeSectionHighlightSnapshot = toMark
            viewModel.updateSettings { s ->
                val merged = s.seenNewSettingsIds + toMark
                val allCurrentSeen = SETTINGS_HIGHLIGHTS
                    .filter { it.addedInVersionCode <= com.zykrave.yorune.BuildConfig.VERSION_CODE }
                    .all { it.id in merged }
                s.copy(
                    seenNewSettingsIdsCsv = merged.joinToString(","),
                    lastSeenSettingsVersionCode = if (allCurrentSeen) {
                        maxOf(s.lastSeenSettingsVersionCode, com.zykrave.yorune.BuildConfig.VERSION_CODE)
                    } else {
                        s.lastSeenSettingsVersionCode
                    }
                )
            }
        }
    }

    // Back from a sub-screen returns to the Settings Hub; back from the Hub closes Settings
    BackHandler {
        if (activeSection != null) {
            activeSectionName = null
            pendingTargetAnchor = null
        } else {
            onBack()
        }
    }

    // Modals & Dialogs state
    var showCustomizeHomeSheet by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var pendingBackupIncludeMedia by remember { mutableStateOf(false) }
    var pendingBackupPassword by remember { mutableStateOf("") }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var restorePassword by remember { mutableStateOf("") }
    var showSaveProfileDialog by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }
    var pendingReset by remember { mutableStateOf<ResetConfirmationRequest?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackup(uri, pendingBackupIncludeMedia, pendingBackupPassword.takeIf { it.isNotBlank() })
            pendingBackupPassword = ""
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
            restorePassword = ""
        }
    }

    val notificationsGranted = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val unlockedAchievements = remember(achievements) { achievements.count { it.unlockedAt != null } }

    val hubContext = remember(
        settings,
        extras.isDark,
        eqState,
        playbackState,
        profiles,
        scanFolders,
        perfTier,
        allTracks.size,
        allVideos.size,
        cacheSizeBytes,
        unlockedAchievements,
        achievements.size,
        updateStatus,
        notificationsGranted
    ) {
        SettingsHubContext(
            settings = settings,
            isDark = extras.isDark,
            eqState = eqState,
            playbackState = playbackState,
            profiles = profiles,
            scanFolders = scanFolders,
            perfTier = perfTier,
            trackCount = allTracks.size,
            videoCount = allVideos.size,
            cacheSizeBytes = cacheSizeBytes,
            unlockedAchievements = unlockedAchievements,
            totalAchievements = achievements.size,
            updateStatus = updateStatus,
            notificationsGranted = notificationsGranted
        )
    }

    val closeSubScreen: () -> Unit = {
        activeSectionName = null
        pendingTargetAnchor = null
    }

    val enhancedTransitions = extras.motionScreenTransitionsOn
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("settings_screen")
    ) {
        AnimatedContent(
            targetState = activeSection,
            transitionSpec = {
                val isForward = targetState != null
                if (enhancedTransitions) {
                    CreamInkMotion.drillInTransformEnhanced(
                        isForward = isForward,
                        animationSpeed = extras.animationSpeed
                    )
                } else {
                    CreamInkMotion.drillInTransform(
                        isForward = isForward,
                        animationSpeed = extras.animationSpeed,
                        reducedMotion = extras.reducedMotion
                    )
                }
            },
            label = "settings_hub_subscreen_transition"
        ) { section ->
            if (section == null) {
                SettingsHubContent(
                    listState = hubListState,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    hubContext = hubContext,
                    onOpenSection = { target, anchor ->
                        activeSectionName = target.name
                        pendingTargetAnchor = anchor
                    },
                    onBack = onBack,
                    bottomPadding = bottomPadding
                )
            } else {
                when (section) {
                    SettingsSection.APPEARANCE -> AppearanceSubScreen(
                        settings = settings,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onRequestResetAppearance = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset all appearance settings?",
                                message = "This restores theme mode, accent colors, font family, corner scale, animation speed, reduced motion, and player visuals to Cream Ink defaults.",
                                onConfirm = { viewModel.resetAppearanceSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding,
                        unseenHighlightIds = activeSectionHighlightSnapshot
                    )

                    SettingsSection.HOME_SCREEN -> HomeScreenSubScreen(
                        settings = settings,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onOpenCustomizeHome = { showCustomizeHomeSheet = true },
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset Home Screen settings?",
                                message = "Restores all Home sections in default order and disables compact grid mode.",
                                onConfirm = { viewModel.resetHomeScreenSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.NAVIGATION -> NavigationSubScreen(
                        settings = settings,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset Navigation settings?",
                                message = "Restores default bottom tab order, scroll auto-hide, and mini-player preferences.",
                                onConfirm = { viewModel.resetNavigationSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding,
                        unseenHighlightIds = activeSectionHighlightSnapshot
                    )

                    SettingsSection.MUSIC_PLAYBACK -> MusicPlaybackSubScreen(
                        settings = settings,
                        playbackState = playbackState,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset Music Playback settings?",
                                message = "Restores zero-volume pause, crossfade, normalization, speed, queue persistence, close behavior, and Now Playing visual defaults.",
                                onConfirm = { viewModel.resetMusicPlaybackSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding,
                        unseenHighlightIds = activeSectionHighlightSnapshot
                    )

                    SettingsSection.EQUALIZER_AUDIO -> EqualizerAudioSubScreen(
                        settings = settings,
                        eqState = eqState,
                        playbackState = playbackState,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset Equalizer & Audio?",
                                message = "Resets all EQ bands to Flat, clears bass and treble boosts, and turns off loudness normalization.",
                                onConfirm = { viewModel.resetEqualizerAndAudioSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.PLAYBACK_PROFILES -> PlaybackProfilesSubScreen(
                        settings = settings,
                        profiles = profiles,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onOpenSaveProfileDialog = {
                            newProfileName = ""
                            showSaveProfileDialog = true
                        },
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset Playback Profiles?",
                                message = "Deletes custom user profiles and resets active EQ and speed to defaults. Built-in profiles are kept.",
                                onConfirm = { viewModel.resetPlaybackProfilesSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.VIDEO_PLAYBACK -> VideoPlaybackSubScreen(
                        settings = settings,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset Video Playback settings?",
                                message = "Restores zero-volume pause, HW+ hardware decoding, orientation rules, and subtitle styling to defaults.",
                                onConfirm = { viewModel.resetVideoPlaybackSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.GESTURES -> GesturesSubScreen(
                        settings = settings,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset Gesture settings?",
                                message = "Restores pinch zoom, double-tap seek, swipe brightness/volume, and long-press speed hold defaults.",
                                onConfirm = { viewModel.resetGestureSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.LYRICS -> LyricsSubScreen(
                        settings = settings,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset Lyrics settings?",
                                message = "Restores lyrics display mode to Separate View. Saved lyrics remain intact.",
                                onConfirm = { viewModel.resetLyricsSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.LIBRARY_SCANNING -> LibraryScanningSubScreen(
                        scanFolders = scanFolders,
                        scanStatus = scanStatus,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onPickSafFolder = onPickSafFolder,
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset folder exclusions & scan rules?",
                                message = "Clears all excluded and custom folder rules, then triggers a fresh library scan.",
                                onConfirm = { viewModel.resetLibraryScanSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.FILE_MANAGER -> FileManagerSubScreen(
                        scanFolders = scanFolders,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onOpenFileManager = onOpenFileManager,
                        onPickSafFolder = onPickSafFolder,
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset linked SAF folders?",
                                message = "Removes saved SAF storage root links from Yorune. No files on your device are deleted.",
                                onConfirm = { viewModel.resetFileManagerSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.STORAGE_CACHE -> StorageCacheSubScreen(
                        trackCount = allTracks.size,
                        videoCount = allVideos.size,
                        playlistCount = playlists.size,
                        searchHistoryCount = searchHistory.size,
                        cacheSizeBytes = cacheSizeBytes,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Clear cache & search history?",
                                message = "Deletes temporary cached files and recent search queries. Media files and playlists are unaffected.",
                                onConfirm = { viewModel.resetStorageAndCacheSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.BACKUP_RESTORE -> BackupRestoreSubScreen(
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onOpenCreateBackup = { showBackupDialog = true },
                        onOpenRestoreBackup = { importBackupLauncher.launch(arrayOf("*/*")) },
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset all app settings?",
                                message = "Restores all Yorune settings to Cream Ink defaults. Your media files, playlists, and exported backup files are unaffected.",
                                onConfirm = { viewModel.resetAllSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.STATS_ACHIEVEMENTS -> StatsAchievementsSubScreen(
                        totalAudioMs = totalAudioMs,
                        totalVideoMs = totalVideoMs,
                        unlockedAchievements = unlockedAchievements,
                        totalAchievements = achievements.size,
                        historyCount = history.size,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onOpenStats = onOpenStats,
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset playback history?",
                                message = "Clears local listening and watching history sessions. Your media files and playlists are unaffected.",
                                onConfirm = { viewModel.clearPlaybackHistory() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.NOTIFICATIONS -> NotificationsSubScreen(
                        settings = settings,
                        notificationsGranted = notificationsGranted,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset Notification settings?",
                                message = "Restores default notification and close-app playback behavior.",
                                onConfirm = { viewModel.resetNotificationSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.PERFORMANCE_BATTERY -> PerformanceBatterySubScreen(
                        settings = settings,
                        perfTier = perfTier,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset Performance settings?",
                                message = "Restores Automatic performance mode and disables Force Low-RAM Mode.",
                                onConfirm = { viewModel.resetPerformanceSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.ACCESSIBILITY -> AccessibilitySubScreen(
                        settings = settings,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset Accessibility settings?",
                                message = "Restores standard motion, 1.0x animation speed, and 18sp subtitle font size.",
                                onConfirm = { viewModel.resetAccessibilitySettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.LANGUAGE -> LanguageSubScreen(
                        settings = settings,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset Language?",
                                message = "Restores the default English display language.",
                                onConfirm = { viewModel.resetLanguageSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.ABOUT -> AboutSubScreen(
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onRequestResetAll = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset All Settings?",
                                message = "This restores every Yorune preference back to Cream Ink defaults. Your media files and playlists are unaffected.",
                                onConfirm = { viewModel.resetAllSettings() }
                            )
                        },
                        onExitApp = onExitApp,
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )

                    SettingsSection.GITHUB_UPDATES -> GitHubUpdatesSubScreen(
                        settings = settings,
                        updateStatus = updateStatus,
                        viewModel = viewModel,
                        targetAnchor = pendingTargetAnchor,
                        onAnchorConsumed = { pendingTargetAnchor = null },
                        onRequestReset = {
                            pendingReset = ResetConfirmationRequest(
                                title = "Reset GitHub Update settings?",
                                message = "Clears any dismissed release cooldown and re-enables silent startup checks.",
                                onConfirm = { viewModel.resetGitHubUpdateSettings() }
                            )
                        },
                        onBack = closeSubScreen,
                        bottomPadding = bottomPadding
                    )
                }
            }
        }
    }

    if (showBackupDialog) {
        val dialogShape = RoundedCornerShape(extras.modalRadius)
        AlertDialog(
            onDismissRequest = { showBackupDialog = false },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text("Create Yorune Backup", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsSwitchRow(
                        title = "Include Media Files",
                        subtitle = "Embed accessible audio files inside archive",
                        checked = pendingBackupIncludeMedia,
                        onCheckedChange = { pendingBackupIncludeMedia = it }
                    )
                    CreamInkTextField(
                        value = pendingBackupPassword,
                        onValueChange = { pendingBackupPassword = it },
                        label = { Text("Password (optional AES-256)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = {
                        showBackupDialog = false
                        val ext = if (pendingBackupPassword.isNotBlank()) "yrnbak" else "zip"
                        exportBackupLauncher.launch("yorune-backup-${System.currentTimeMillis()}.$ext")
                    }
                ) { CreamInkButtonLabel("Save Backup") }
            },
            dismissButton = {
                TextButton(
                    colors = yoruneTextButtonColors(),
                    onClick = { showBackupDialog = false }
                ) { CreamInkButtonLabel("Cancel") }
            }
        )
    }

    pendingRestoreUri?.let { uri ->
        val dialogShape = RoundedCornerShape(extras.modalRadius)
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text("Restore Backup", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Backup integrity is verified via SHA-256 before applying. Choose whether to merge with existing data or replace it.",
                        color = colors.mutedText
                    )
                    CreamInkTextField(
                        value = restorePassword,
                        onValueChange = { restorePassword = it },
                        label = { Text("Password (if encrypted)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        shape = RoundedCornerShape(999.dp),
                        colors = yoruneOutlinedButtonColors(),
                        border = yoruneOutlinedButtonBorder(),
                        modifier = Modifier.heightIn(min = 48.dp),
                        onClick = {
                            viewModel.restoreBackup(uri, restorePassword.takeIf { it.isNotBlank() }, RestoreMode.MERGE) {}
                            pendingRestoreUri = null
                        }
                    ) { CreamInkButtonLabel("Merge") }
                    Button(
                        shape = RoundedCornerShape(999.dp),
                        colors = yoruneErrorButtonColors(),
                        modifier = Modifier.heightIn(min = 48.dp),
                        onClick = {
                            viewModel.restoreBackup(uri, restorePassword.takeIf { it.isNotBlank() }, RestoreMode.REPLACE) {}
                            pendingRestoreUri = null
                        }
                    ) { CreamInkButtonLabel("Replace") }
                }
            },
            dismissButton = {
                TextButton(
                    colors = yoruneTextButtonColors(),
                    onClick = { pendingRestoreUri = null }
                ) { CreamInkButtonLabel("Cancel") }
            }
        )
    }

    if (showSaveProfileDialog) {
        val dialogShape = RoundedCornerShape(extras.modalRadius)
        AlertDialog(
            onDismissRequest = { showSaveProfileDialog = false },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text("Save Playback Profile", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                CreamInkTextField(
                    value = newProfileName,
                    onValueChange = { newProfileName = it },
                    label = { Text("Profile name", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newProfileName.isNotBlank(),
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = {
                        viewModel.saveCurrentAsProfile(newProfileName)
                        showSaveProfileDialog = false
                    }
                ) { CreamInkButtonLabel("Save") }
            },
            dismissButton = {
                TextButton(
                    colors = yoruneTextButtonColors(),
                    onClick = { showSaveProfileDialog = false }
                ) { CreamInkButtonLabel("Cancel") }
            }
        )
    }

    pendingReset?.let { req ->
        val dialogShape = RoundedCornerShape(extras.modalRadius)
        AlertDialog(
            onDismissRequest = { pendingReset = null },
            modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
            shape = dialogShape,
            containerColor = colors.cardSurface,
            titleContentColor = colors.onSurface,
            textContentColor = colors.onSurface,
            title = { Text(req.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Text(
                    text = req.message,
                    color = colors.mutedText
                )
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneErrorButtonColors(),
                    modifier = Modifier.heightIn(min = 48.dp),
                    onClick = {
                        req.onConfirm()
                        pendingReset = null
                    }
                ) { CreamInkButtonLabel(req.confirmLabel) }
            },
            dismissButton = {
                TextButton(
                    colors = yoruneTextButtonColors(),
                    onClick = { pendingReset = null }
                ) { CreamInkButtonLabel("Cancel") }
            }
        )
    }

    if (showCustomizeHomeSheet) {
        HomeCustomizeSectionsSheet(
            viewModel = viewModel,
            onDismiss = { showCustomizeHomeSheet = false }
        )
    }
}

@Composable
private fun SettingsHubContent(
    listState: LazyListState,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    hubContext: SettingsHubContext,
    onOpenSection: (SettingsSection, String?) -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val searchResults = remember(searchQuery) { searchSettingsEntries(searchQuery) }
    val groupedSections = remember {
        SettingsGroup.entries.map { group ->
            group to SettingsSection.entries.filter { it.group == group }
        }
    }

    val showTopDivider by remember(listState) {
        derivedStateOf { listState.canScrollBackward }
    }
    val cardShape = RoundedCornerShape(extras.cardRadius)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 24.dp, top = 12.dp, bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CreamInkBackIconPlate(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button")
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineLarge,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    CreamInkBrushStroke(width = 40.dp, height = 4.dp)
                }
            }
        }

        CreamInkScrollDivider(visible = showTopDivider)

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = bottomPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "hub_search", contentType = "settings_search") {
                Box(modifier = Modifier.padding(horizontal = 24.dp)) {
                    CreamInkTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = {
                            Text(
                                text = "Search settings",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = YoruneIcons.Search,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                val clearInteractionSource = remember { MutableInteractionSource() }
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    interactionSource = clearInteractionSource,
                                    modifier = Modifier
                                        .yorunePressScale(clearInteractionSource, pressedScale = 0.92f)
                                        .size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = YoruneIcons.Close,
                                        contentDescription = "Clear search",
                                        modifier = Modifier
                                            .size(20.dp)
                                            .yoruneIconMotion(clearInteractionSource, YoruneIconMotion.BOUNCE)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_search_input")
                    )
                }
            }

            if (searchQuery.isNotBlank()) {
                item(key = "search_results_block", contentType = "settings_search_results") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .testTag("settings_search_results")
                    ) {
                        SettingsGroupLabel(
                            text = if (searchResults.isEmpty()) "Search results"
                            else "${searchResults.size} matching setting(s)"
                        )
                        if (searchResults.isEmpty()) {
                            CreamInkEmptyState(
                                message = "No settings match \"${searchQuery.trim()}\"",
                                actionLabel = "Clear Search",
                                onAction = { onSearchQueryChange("") }
                            )
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = cardShape,
                                color = colors.cardSurface,
                                border = creamInkCardBorder()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    searchResults.forEachIndexed { idx, entry ->
                                        SettingsHubRow(
                                            icon = entry.section.icon,
                                            title = entry.title,
                                            subtitle = entry.subtitle,
                                            badgeLabel = entry.section.title,
                                            onClick = { onOpenSection(entry.section, entry.anchorId) },
                                            modifier = Modifier.testTag("settings_search_result_${entry.id}")
                                        )
                                        if (idx < searchResults.lastIndex) {
                                            SettingsDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                groupedSections.forEach { (group, sections) ->
                    item(key = "group_${group.name}", contentType = "settings_group") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                        ) {
                            SettingsGroupLabel(text = group.label)
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = cardShape,
                                color = colors.cardSurface,
                                border = creamInkCardBorder()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    sections.forEachIndexed { idx, section ->
                                        val hubUnseen = remember(hubContext.settings.lastSeenSettingsVersionCode, hubContext.settings.seenNewSettingsIdsCsv) {
                                            unseenHighlightIds(hubContext.settings)
                                        }
                                        val hasNew = SETTINGS_HIGHLIGHTS.any {
                                            it.section == section && it.id in hubUnseen
                                        }
                                        SettingsHubRow(
                                            icon = section.icon,
                                            title = section.title,
                                            subtitle = buildSectionSubtitle(section, hubContext),
                                            onClick = { onOpenSection(section, null) },
                                            badgeLabel = if (hasNew) "New" else null,
                                            modifier = Modifier.testTag("settings_hub_row_${section.id}")
                                        )
                                        if (idx < sections.lastIndex) {
                                            SettingsDivider(modifier = Modifier.padding(horizontal = 16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
