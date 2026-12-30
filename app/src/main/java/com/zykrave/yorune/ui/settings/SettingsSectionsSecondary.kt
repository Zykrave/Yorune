package com.zykrave.yorune.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.BuildConfig
import com.zykrave.yorune.R
import com.zykrave.yorune.data.local.PerformanceMode
import com.zykrave.yorune.data.local.ScanFolderEntity
import com.zykrave.yorune.data.local.YoruneSettings
import com.zykrave.yorune.data.media.GitHubUpdateChecker
import com.zykrave.yorune.data.media.ScanStatus
import com.zykrave.yorune.domain.EffectivePerformanceTier
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.common.formatFileSize
import com.zykrave.yorune.ui.theme.CreamInkAdaptiveButtonRow
import com.zykrave.yorune.ui.theme.CreamInkButtonLabel
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.yoruneButtonColors
import com.zykrave.yorune.ui.theme.yoruneErrorButtonColors
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonBorder
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonColors
import com.zykrave.yorune.ui.theme.yorunePressScale
import com.zykrave.yorune.ui.theme.yoruneTextButtonColors
import com.zykrave.yorune.ui.theme.performCreamInkLightHaptic
import com.zykrave.yorune.viewmodel.YoruneViewModel
import kotlin.math.roundToInt

@Composable
fun LibraryScanningSubScreen(
    scanFolders: List<ScanFolderEntity>,
    scanStatus: ScanStatus,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onPickSafFolder: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var showShortSongsDurationPicker by remember { mutableStateOf(false) }
    var showShortVideosDurationPicker by remember { mutableStateOf(false) }
    val anchors = remember { listOf("library_scan_actions", "hide_short_songs", "folder_exclusions", "reset_library") }

    SettingsSubScreenScaffold(
        title = SettingsSection.LIBRARY_SCANNING.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_library_scanning",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "library_scan_actions") {
            SettingsSectionCard(
                title = "Library Scanning",
                subtitle = scanStatus.lastScanMessage.ifBlank { "Scan local audio and video libraries" },
                highlighted = highlighted == "library_scan_actions"
            ) {
                Button(
                    onClick = { viewModel.scanLibrary() },
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_rescan_all_btn")
                ) {
                    Icon(YoruneIcons.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    CreamInkButtonLabel(if (scanStatus.isScanning) "Scanning..." else "Rescan All")
                }
                OutlinedButton(
                    onClick = onPickSafFolder,
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneOutlinedButtonColors(),
                    border = yoruneOutlinedButtonBorder(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_add_saf_folder_btn")
                ) {
                    CreamInkButtonLabel("+ Add Storage Folder (SAF)")
                }
            }
        }

        item(key = "hide_short_songs") {
            SettingsSectionCard(
                title = "Library Filtering",
                subtitle = "Control which audio files appear in your library",
                highlighted = highlighted == "hide_short_songs"
            ) {
                SettingsSwitchRow(
                    title = "Hide short songs",
                    subtitle = "Songs shorter than the set duration will not show in the app",
                    checked = settings.hideShortSongsEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.updateSettings { it.copy(hideShortSongsEnabled = enabled) }
                    },
                    switchTestTag = "settings_hide_short_songs_switch"
                )
                if (settings.hideShortSongsEnabled) {
                    SettingsDivider()
                    val rowInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .yorunePressScale(rowInteraction, pressedScale = 0.98f)
                            .clickable(
                                interactionSource = rowInteraction,
                                indication = LocalIndication.current,
                                role = Role.Button,
                                onClick = { showShortSongsDurationPicker = true }
                            )
                            .padding(vertical = 4.dp)
                            .testTag("settings_hide_short_songs_duration_row"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Minimum duration",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        )
                        val minVal = settings.hideShortSongsMinutes.coerceIn(0, 999)
                        val secVal = settings.hideShortSongsSeconds.coerceIn(0, 59)
                        val durationLabel = when {
                            minVal == 0 && secVal == 0 -> "Off (0)"
                            minVal > 0 && secVal > 0 -> "$minVal min $secVal sec"
                            minVal > 0 -> "$minVal min"
                            else -> "$secVal sec"
                        }
                        Text(
                            text = durationLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Hide call recordings",
                    subtitle = "Phone call recordings will not show in the app",
                    checked = settings.hideCallRecordingsEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.updateSettings { it.copy(hideCallRecordingsEnabled = enabled) }
                    },
                    switchTestTag = "settings_hide_call_recordings_switch"
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Hide short videos",
                    subtitle = "Videos shorter than the set duration will not show in the app",
                    checked = settings.hideShortVideosEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.updateSettings { it.copy(hideShortVideosEnabled = enabled) }
                    },
                    switchTestTag = "settings_hide_short_videos_switch"
                )
                if (settings.hideShortVideosEnabled) {
                    SettingsDivider()
                    val videoRowInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .yorunePressScale(videoRowInteraction, pressedScale = 0.98f)
                            .clickable(
                                interactionSource = videoRowInteraction,
                                indication = LocalIndication.current,
                                role = Role.Button,
                                onClick = { showShortVideosDurationPicker = true }
                            )
                            .padding(vertical = 4.dp)
                            .testTag("settings_hide_short_videos_duration_row"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Minimum video duration",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        )
                        val vMin = settings.hideShortVideosMinutes.coerceIn(0, 999)
                        val vSec = settings.hideShortVideosSeconds.coerceIn(0, 59)
                        val videoDurationLabel = when {
                            vMin == 0 && vSec == 0 -> "Off (0)"
                            vMin > 0 && vSec > 0 -> "$vMin min $vSec sec"
                            vMin > 0 -> "$vMin min"
                            else -> "$vSec sec"
                        }
                        Text(
                            text = videoDurationLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Show Open file location",
                    subtitle = "Adds an option to the song menu that opens the folder in your file manager",
                    checked = settings.showOpenFileLocation,
                    onCheckedChange = { enabled ->
                        viewModel.updateSettings { it.copy(showOpenFileLocation = enabled) }
                    },
                    switchTestTag = "settings_show_open_file_location_switch"
                )
            }
        }

        item(key = "folder_exclusions") {
            SettingsSectionCard(
                title = "Managed & Excluded Folders",
                subtitle = "${scanFolders.size} configured folder rule(s)",
                highlighted = highlighted == "folder_exclusions"
            ) {
                if (scanFolders.isEmpty()) {
                    Text(
                        text = "No custom folders or exclusions configured yet. All standard media folders are scanned.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedText
                    )
                } else {
                    scanFolders.forEachIndexed { idx, sf ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = sf.displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (sf.isExcluded) "Excluded from library" else "Included (${sf.storageType})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                colors = yoruneTextButtonColors(),
                                onClick = { viewModel.toggleFolderExclusion(sf.folderUriOrPath, !sf.isExcluded) }
                            ) {
                                CreamInkButtonLabel(if (sf.isExcluded) "Restore" else "Exclude")
                            }
                        }
                        if (idx < scanFolders.lastIndex) SettingsDivider()
                    }
                }
            }
        }

        item(key = "reset_library") {
            SettingsResetCard(
                buttonLabel = "Reset Folder Rules & Rescan",
                description = "Clears all folder exclusions and custom scan overrides, then rescans your library.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_library_scanning",
                highlighted = highlighted == "reset_library"
            )
        }
    }

    if (showShortSongsDurationPicker) {
        DurationWheelPickerDialog(
            title = "Minimum duration",
            currentMinutes = settings.hideShortSongsMinutes,
            currentSeconds = settings.hideShortSongsSeconds,
            onConfirm = { minutes, seconds ->
                viewModel.updateSettings {
                    it.copy(
                        hideShortSongsMinutes = minutes,
                        hideShortSongsSeconds = seconds
                    )
                }
                showShortSongsDurationPicker = false
            },
            onDismiss = { showShortSongsDurationPicker = false }
        )
    }

    if (showShortVideosDurationPicker) {
        DurationWheelPickerDialog(
            title = "Minimum video duration",
            currentMinutes = settings.hideShortVideosMinutes,
            currentSeconds = settings.hideShortVideosSeconds,
            onConfirm = { minutes, seconds ->
                viewModel.updateSettings {
                    it.copy(
                        hideShortVideosMinutes = minutes,
                        hideShortVideosSeconds = seconds
                    )
                }
                showShortVideosDurationPicker = false
            },
            onDismiss = { showShortVideosDurationPicker = false }
        )
    }
}

@Composable
fun FileManagerSubScreen(
    scanFolders: List<ScanFolderEntity>,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onOpenFileManager: () -> Unit,
    onPickSafFolder: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val extras = LocalYoruneExtras.current
    val safFolders = remember(scanFolders) { scanFolders.filter { it.storageType == "SAF" } }
    val anchors = remember { listOf("file_manager_launch", "reset_file_manager") }

    SettingsSubScreenScaffold(
        title = SettingsSection.FILE_MANAGER.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_file_manager",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "file_manager_launch") {
            SettingsSectionCard(
                title = "Offline File Manager",
                subtitle = "Browse audio, video, and folders directly on your device",
                highlighted = highlighted == "file_manager_launch"
            ) {
                SettingsNavigationRow(
                    title = "Open File Manager",
                    subtitle = "Explore internal storage, SD card, and USB folders",
                    icon = YoruneIcons.Folder,
                    onClick = onOpenFileManager,
                    modifier = Modifier.testTag("open_file_manager_btn")
                )
                SettingsDivider()
                SettingsInfoRow(
                    title = "Linked SAF Storage Roots",
                    value = "${safFolders.size}",
                    subtitle = if (safFolders.isEmpty()) "None added yet" else safFolders.joinToString(", ") { it.displayName }
                )
                OutlinedButton(
                    onClick = onPickSafFolder,
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneOutlinedButtonColors(),
                    border = yoruneOutlinedButtonBorder(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    CreamInkButtonLabel("+ Grant Folder Access (SAF)")
                }
            }
        }

        item(key = "reset_file_manager") {
            SettingsResetCard(
                buttonLabel = "Reset Linked SAF Folders",
                description = "Removes custom SAF storage root links from Yorune without modifying any files on disk.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_file_manager",
                highlighted = highlighted == "reset_file_manager"
            )
        }
    }
}

@Composable
fun StorageCacheSubScreen(
    trackCount: Int,
    videoCount: Int,
    playlistCount: Int,
    searchHistoryCount: Int,
    cacheSizeBytes: Long,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val extras = LocalYoruneExtras.current
    val anchors = remember { listOf("storage_overview", "cache_actions", "reset_storage") }

    LaunchedEffect(Unit) {
        viewModel.refreshCacheSize()
    }

    SettingsSubScreenScaffold(
        title = SettingsSection.STORAGE_CACHE.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_storage_cache",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "storage_overview") {
            SettingsSectionCard(
                title = "Library & Cache Overview",
                highlighted = highlighted == "storage_overview"
            ) {
                SettingsInfoRow(title = "Indexed Audio Tracks", value = "$trackCount")
                SettingsDivider()
                SettingsInfoRow(title = "Indexed Videos", value = "$videoCount")
                SettingsDivider()
                SettingsInfoRow(title = "Playlists", value = "$playlistCount")
                SettingsDivider()
                SettingsInfoRow(
                    title = "Temporary App Cache",
                    value = formatFileSize(cacheSizeBytes),
                    subtitle = "Decoded artwork & temporary buffers"
                )
            }
        }

        item(key = "cache_actions") {
            SettingsSectionCard(
                title = "Cache & Search History",
                highlighted = highlighted == "cache_actions"
            ) {
                OutlinedButton(
                    onClick = { viewModel.clearAppCache() },
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneOutlinedButtonColors(),
                    border = yoruneOutlinedButtonBorder(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(YoruneIcons.CleaningServices, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    CreamInkButtonLabel("Clear Cache (${formatFileSize(cacheSizeBytes)})")
                }
                OutlinedButton(
                    onClick = { viewModel.clearSearchHistory() },
                    enabled = searchHistoryCount > 0,
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneOutlinedButtonColors(),
                    border = yoruneOutlinedButtonBorder(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    CreamInkButtonLabel("Clear Search History ($searchHistoryCount)")
                }
            }
        }

        item(key = "reset_storage") {
            SettingsResetCard(
                buttonLabel = "Reset Cache & Search History",
                description = "Clears temporary image/disk cache and search history. Media files and playlists are untouched.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_storage_cache",
                highlighted = highlighted == "reset_storage"
            )
        }
    }
}

@Composable
fun BackupRestoreSubScreen(
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onOpenCreateBackup: () -> Unit,
    onOpenRestoreBackup: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val anchors = remember { listOf("backup_actions", "reset_backup") }

    SettingsSubScreenScaffold(
        title = SettingsSection.BACKUP_RESTORE.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_backup_restore",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "backup_actions") {
            SettingsSectionCard(
                title = "Encrypted & Plain Backups",
                subtitle = "100% local archives — no cloud account required",
                highlighted = highlighted == "backup_actions"
            ) {
                Text(
                    text = "Export playlists, library metadata, playback positions, favorites, bookmarks, lyrics, EQ profiles, themes, statistics, and achievements as plain ZIP or AES-256-GCM encrypted backup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedText
                )
                CreamInkAdaptiveButtonRow(
                    primaryButton = {
                        Button(
                            onClick = onOpenCreateBackup,
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneButtonColors(),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("backup_create_btn")
                        ) {
                            CreamInkButtonLabel("Create Backup")
                        }
                    },
                    secondaryButton = {
                        OutlinedButton(
                            onClick = onOpenRestoreBackup,
                            shape = RoundedCornerShape(999.dp),
                            colors = yoruneOutlinedButtonColors(),
                            border = yoruneOutlinedButtonBorder(),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("backup_restore_btn")
                        ) {
                            CreamInkButtonLabel("Restore Backup")
                        }
                    }
                )
            }
        }

        item(key = "reset_backup") {
            SettingsResetCard(
                buttonLabel = "Reset All App Settings",
                description = "Restores all Yorune settings to defaults without deleting backup files, playlists, or media.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_backup_restore",
                highlighted = highlighted == "reset_backup"
            )
        }
    }
}

@Composable
fun StatsAchievementsSubScreen(
    totalAudioMs: Long,
    totalVideoMs: Long,
    unlockedAchievements: Int,
    totalAchievements: Int,
    historyCount: Int,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onOpenStats: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val extras = LocalYoruneExtras.current
    val anchors = remember { listOf("stats_overview", "reset_stats") }

    SettingsSubScreenScaffold(
        title = SettingsSection.STATS_ACHIEVEMENTS.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_stats_achievements",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "stats_overview") {
            SettingsSectionCard(
                title = "Activity Overview",
                subtitle = "Tracked locally on this device only",
                highlighted = highlighted == "stats_overview"
            ) {
                SettingsInfoRow(title = "Total Audio Listening", value = formatDuration(totalAudioMs))
                SettingsDivider()
                SettingsInfoRow(title = "Total Video Watch Time", value = formatDuration(totalVideoMs))
                SettingsDivider()
                SettingsInfoRow(
                    title = "Achievements Unlocked",
                    value = "$unlockedAchievements / $totalAchievements"
                )
                SettingsDivider()
                SettingsInfoRow(title = "Recorded Sessions", value = "$historyCount")
                SettingsDivider()
                SettingsNavigationRow(
                    title = "Open Statistics & Achievements",
                    subtitle = "View charts, streaks, top tracks, and unlocked milestones",
                    icon = YoruneIcons.BarChart,
                    onClick = onOpenStats,
                    modifier = Modifier.testTag("settings_open_stats_row")
                )
            }
        }

        item(key = "reset_stats") {
            SettingsResetCard(
                buttonLabel = "Reset Playback History",
                description = "Clears recorded listening and watching history sessions. Your media files and playlists are unaffected.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_stats_achievements",
                highlighted = highlighted == "reset_stats"
            )
        }
    }
}

@Composable
fun NotificationsSubScreen(
    settings: YoruneSettings,
    notificationsGranted: Boolean,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val context = LocalContext.current
    val extras = LocalYoruneExtras.current
    val anchors = remember { listOf("notif_status", "reset_notifications") }

    SettingsSubScreenScaffold(
        title = SettingsSection.NOTIFICATIONS.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_notifications",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "notif_status") {
            SettingsSectionCard(
                title = "Media & Playback Notifications",
                subtitle = "Lock-screen transport controls powered by Media3 MediaSession",
                highlighted = highlighted == "notif_status"
            ) {
                SettingsInfoRow(
                    title = "Notification Permission",
                    value = if (notificationsGranted) "Allowed" else "Disabled",
                    subtitle = "Required on Android 13+ for foreground playback notification"
                )
                SettingsNavigationRow(
                    title = "System Notification Settings",
                    subtitle = "Manage Yorune channels and lock-screen visibility in Android",
                    icon = YoruneIcons.Notifications,
                    onClick = {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                        runCatching { context.startActivity(intent) }
                            .onFailure { viewModel.showToast("Open Android Settings -> Apps -> Yorune -> Notifications") }
                    }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Stop Playback & Notification on Close",
                    subtitle = "Dismisses background playback when Yorune is swiped from Recents",
                    checked = settings.stopPlaybackOnAppClose,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(stopPlaybackOnAppClose = v) } }
                )
            }
        }

        item(key = "reset_notifications") {
            SettingsResetCard(
                buttonLabel = "Reset Notification Settings",
                description = "Restores default close-app notification behavior.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_notifications",
                highlighted = highlighted == "reset_notifications"
            )
        }
    }
}

@Composable
fun PerformanceBatterySubScreen(
    settings: YoruneSettings,
    perfTier: EffectivePerformanceTier,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val extras = LocalYoruneExtras.current
    val anchors = remember { listOf("perf_mode", "reset_performance") }

    SettingsSubScreenScaffold(
        title = SettingsSection.PERFORMANCE_BATTERY.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_performance_battery",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "perf_mode") {
            SettingsSectionCard(
                title = "Performance Governor",
                subtitle = "Balances visual effects, artwork resolution, and battery draw",
                highlighted = highlighted == "perf_mode"
            ) {
                SettingsInfoRow(
                    title = "Active Tier",
                    value = perfTier.tier.label,
                    subtitle = "Max Art ${perfTier.maxArtworkPx}px · Blur ${if (perfTier.enableBlur) "On" else "Off"}"
                )
                SettingsDivider()
                SettingsChoiceChipsRow(
                    title = "Performance Mode",
                    options = PerformanceMode.entries,
                    selected = settings.performanceMode,
                    labelProvider = { it.label },
                    onSelect = { pm -> viewModel.updateSettings { it.copy(performanceMode = pm) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Force Low-RAM Mode",
                    subtitle = "Reduces artwork cache, disables blur & crossfade for older devices",
                    checked = settings.lowRamMode,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(lowRamMode = v) } }
                )
            }
        }

        item(key = "reset_performance") {
            SettingsResetCard(
                buttonLabel = "Reset Performance Settings",
                description = "Restores Automatic performance tier detection and turns off Force Low-RAM Mode.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_performance_battery",
                highlighted = highlighted == "reset_performance"
            )
        }
    }
}

@Composable
fun AccessibilitySubScreen(
    settings: YoruneSettings,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val extras = LocalYoruneExtras.current
    val view = LocalView.current
    val anchors = remember { listOf("a11y_motion", "a11y_contrast", "reset_accessibility") }

    SettingsSubScreenScaffold(
        title = SettingsSection.ACCESSIBILITY.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_accessibility",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "a11y_motion") {
            SettingsSectionCard(
                title = "Motion, Haptics & Readability",
                highlighted = highlighted == "a11y_motion"
            ) {
                SettingsSwitchRow(
                    title = "Haptic feedback",
                    subtitle = "Light tactile ticks on play/pause, tab change, favorite toggle, and seek commit",
                    checked = settings.hapticFeedback,
                    onCheckedChange = { v ->
                        viewModel.updateSettings { it.copy(hapticFeedback = v) }
                        if (v) performCreamInkLightHaptic(view, enabled = true)
                    },
                    modifier = Modifier.testTag("settings_haptic_feedback_switch")
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Reduced Motion",
                    subtitle = "Minimal transitions and subtle fades (synced with Appearance)",
                    checked = settings.reducedMotion,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(reducedMotion = v) } }
                )
                SettingsSliderRow(
                    title = "Animation Speed",
                    valueLabel = "%.2fx".format(settings.animationSpeed),
                    value = settings.animationSpeed,
                    valueRange = 0.5f..2.0f,
                    onValueChange = { v -> viewModel.updateSettings { it.copy(animationSpeed = v) } }
                )
                SettingsDivider()
                SettingsSliderRow(
                    title = "Subtitle Font Size",
                    subtitle = "Synced with Video Playback subtitles",
                    valueLabel = "${settings.subtitleFontSizeSp}sp",
                    value = settings.subtitleFontSizeSp.toFloat(),
                    valueRange = 12f..32f,
                    onValueChange = { v ->
                        viewModel.updateSettings { it.copy(subtitleFontSizeSp = v.roundToInt().coerceIn(12, 32)) }
                    }
                )
            }
        }

        item(key = "a11y_contrast") {
            SettingsSectionCard(
                title = "Contrast & Touch Targets",
                highlighted = highlighted == "a11y_contrast"
            ) {
                SettingsInfoRow(
                    title = "Cream Ink Contrast",
                    value = "WCAG AA",
                    subtitle = "Verified across Cream Light, Charcoal Dark, and AMOLED Black modes"
                )
                SettingsDivider()
                SettingsInfoRow(
                    title = "System Font Scaling",
                    value = "Supported",
                    subtitle = "All typography respects Android system font size and display scaling"
                )
            }
        }

        item(key = "reset_accessibility") {
            SettingsResetCard(
                buttonLabel = "Reset Accessibility Settings",
                description = "Restores haptic feedback on, standard motion, 1.0x animation speed, and 18sp subtitle size.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_accessibility",
                highlighted = highlighted == "reset_accessibility"
            )
        }
    }
}

@Composable
fun LanguageSubScreen(
    settings: YoruneSettings,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val anchors = remember { listOf("language_choice", "reset_language") }

    SettingsSubScreenScaffold(
        title = SettingsSection.LANGUAGE.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_language",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "language_choice") {
            SettingsSectionCard(
                title = "App Language",
                highlighted = highlighted == "language_choice"
            ) {
                SettingsChoiceChipsRow(
                    title = "Display Language",
                    options = listOf("en"),
                    selected = settings.languageCode.ifBlank { "en" },
                    labelProvider = { "English (Default)" },
                    onSelect = { code -> viewModel.updateSettings { it.copy(languageCode = code) } }
                )
                Text(
                    text = "Yorune currently ships with English UI strings. Date and file size formats follow your Android system locale.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedText
                )
            }
        }

        item(key = "reset_language") {
            SettingsResetCard(
                buttonLabel = "Reset Language",
                description = "Restores the default English language selection.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_language",
                highlighted = highlighted == "reset_language"
            )
        }
    }
}

private const val FEEDBACK_FORM_URL = "https://forms.gle/Cb4SpjUZ7oD1K1Xg7"

@Composable
fun AboutSubScreen(
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onRequestResetAll: () -> Unit,
    onExitApp: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val context = LocalContext.current
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val anchors = remember { listOf("about_brand", "about_session") }

    SettingsSubScreenScaffold(
        title = SettingsSection.ABOUT.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_about",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "about_brand") {
            SettingsSectionCard(
                title = "Yorune",
                highlighted = highlighted == "about_brand"
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.yorune_logo_color),
                        contentDescription = "Yorune Logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(96.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Yorune v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Offline-first · Zero Accounts · Zero Ads · Zero Tracking",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.mutedText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                SettingsDivider()
                SettingsInfoRow(title = "Design System", value = "Cream Ink")
                SettingsInfoRow(title = "Language", value = "English (Default)")
                SettingsDivider()
                SettingsNavigationRow(
                    title = "Send Feedback",
                    subtitle = "Report bugs or share ideas for Yorune",
                    icon = Icons.Outlined.Feedback,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(FEEDBACK_FORM_URL))
                            )
                        }
                    },
                    modifier = Modifier.testTag("settings_about_feedback_row")
                )
                SettingsNavigationRow(
                    title = "Telegram",
                    subtitle = "t.me/Pixel_Purity",
                    icon = YoruneIcons.Telegram,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/Pixel_Purity"))
                            )
                        }
                    },
                    modifier = Modifier.testTag("settings_about_telegram_row")
                )
                SettingsNavigationRow(
                    title = "GitHub",
                    subtitle = "github.com/Zykrave",
                    icon = YoruneIcons.GitHub,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Zykrave"))
                            )
                        }
                    },
                    modifier = Modifier.testTag("settings_about_github_row")
                )
                SettingsNavigationRow(
                    title = "YouTube",
                    subtitle = "youtube.com/@zykrave",
                    icon = YoruneIcons.YouTube,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://youtube.com/@zykrave"))
                            )
                        }
                    },
                    modifier = Modifier.testTag("settings_about_youtube_row")
                )
                SettingsNavigationRow(
                    title = "Website",
                    subtitle = "zykrave-omniverse.vercel.app",
                    icon = YoruneIcons.Language,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://zykrave-omniverse.vercel.app/"))
                            )
                        }
                    },
                    modifier = Modifier.testTag("settings_about_website_row")
                )
                SettingsNavigationRow(
                    title = "Support on Patreon",
                    subtitle = "patreon.com/Zykrave/membership",
                    icon = YoruneIcons.FavoriteBorder,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.patreon.com/Zykrave/membership"))
                            )
                        }
                    },
                    modifier = Modifier.testTag("settings_about_patreon_row")
                )
                SettingsNavigationRow(
                    title = "Discord Community",
                    subtitle = "discord.gg/nRMsPqwfES",
                    icon = Icons.Outlined.Forum,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://discord.gg/nRMsPqwfES"))
                            )
                        }
                    },
                    modifier = Modifier.testTag("settings_about_discord_community_row")
                )
                SettingsNavigationRow(
                    title = "Telegram Community",
                    subtitle = "t.me/Zykrave_omniverse",
                    icon = YoruneIcons.Telegram,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/Zykrave_omniverse"))
                            )
                        }
                    },
                    modifier = Modifier.testTag("settings_about_telegram_community_row")
                )
            }
        }

        item(key = "about_session") {
            SettingsSectionCard(
                title = "Session & Reset",
                highlighted = highlighted == "about_session"
            ) {
                OutlinedButton(
                    onClick = onRequestResetAll,
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneOutlinedButtonColors(),
                    border = yoruneOutlinedButtonBorder(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_reset_all_btn")
                ) {
                    Icon(YoruneIcons.Restore, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    CreamInkButtonLabel("Reset All Settings")
                }
                Button(
                    onClick = onExitApp,
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneErrorButtonColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_exit_app_btn")
                ) {
                    Icon(YoruneIcons.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    CreamInkButtonLabel("Exit Yorune")
                }
            }
        }

        item(key = "about_footer") {
            Text(
                text = "This project supports Palestine 🇵🇸",
                style = MaterialTheme.typography.labelMedium,
                color = colors.mutedText,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 8.dp)
            )
        }
    }
}

@Composable
fun GitHubUpdatesSubScreen(
    settings: YoruneSettings,
    updateStatus: String,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val context = LocalContext.current
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val anchors = remember { listOf("github_config", "reset_updates") }

    SettingsSubScreenScaffold(
        title = SettingsSection.GITHUB_UPDATES.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_github_updates",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "github_config") {
            SettingsSectionCard(
                title = "GitHub Release Updates",
                subtitle = "Checks ${GitHubUpdateChecker.REPO_SLUG} releases. Core playback stays 100% offline.",
                highlighted = highlighted == "github_config"
            ) {
                SettingsSwitchRow(
                    title = "Silent Startup Check",
                    subtitle = "Check once at launch when online (7-day dismiss cooldown)",
                    checked = settings.autoCheckUpdates,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoCheckUpdates = v) } }
                )
                SettingsDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = updateStatus.ifBlank { "Installed: v${BuildConfig.VERSION_NAME}" },
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.mutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = { viewModel.checkUpdatesManually() },
                        shape = RoundedCornerShape(999.dp),
                        colors = yoruneButtonColors(),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_check_updates_btn")
                    ) {
                        CreamInkButtonLabel("Check Now")
                    }
                }
                SettingsDivider()
                SettingsNavigationRow(
                    title = "GitHub",
                    subtitle = "Open ${GitHubUpdateChecker.REPO_SLUG} releases page",
                    icon = YoruneIcons.OpenInNew,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(GitHubUpdateChecker.RELEASES_PAGE_URL))
                            )
                        }
                    },
                    modifier = Modifier.testTag("settings_updates_github_row")
                )
            }
        }

        item(key = "reset_updates") {
            SettingsResetCard(
                buttonLabel = "Reset GitHub Update Settings",
                description = "Clears any dismissed release cooldown and restores silent startup checks.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_github_updates",
                highlighted = highlighted == "reset_updates"
            )
        }
    }
}
