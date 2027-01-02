package com.zykrave.yorune.ui.settings

import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.R
import com.zykrave.yorune.data.local.ChapterSkipMode
import com.zykrave.yorune.data.local.HomeSection
import com.zykrave.yorune.data.local.LyricsDisplayMode
import com.zykrave.yorune.data.local.NavTab
import com.zykrave.yorune.data.local.PlaybackProfileEntity
import com.zykrave.yorune.data.local.PlayerLayoutStyle
import com.zykrave.yorune.data.local.SongViewStyle
import com.zykrave.yorune.data.local.VideoGestureAction
import com.zykrave.yorune.data.local.YoruneSettings
import com.zykrave.yorune.playback.EqualizerController
import com.zykrave.yorune.playback.EqualizerState
import com.zykrave.yorune.playback.PlaybackUiState
import com.zykrave.yorune.ui.common.EqualizerResponseCurveAndFaders
import com.zykrave.yorune.ui.common.EqualizerToneCards
import com.zykrave.yorune.ui.common.formatDuration
import com.zykrave.yorune.ui.theme.AccentOnLight
import com.zykrave.yorune.ui.theme.AccentPreset
import com.zykrave.yorune.ui.theme.CreamInkButtonLabel
import com.zykrave.yorune.ui.theme.CreamInkSegmentedButtonBar
import com.zykrave.yorune.ui.theme.CreamInkSegmentedButtonItem
import com.zykrave.yorune.ui.theme.CreamInkTextField
import com.zykrave.yorune.ui.theme.CreamLightInk
import com.zykrave.yorune.ui.theme.FontChoice
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.ThemeMode
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkModalEdgeBorder
import com.zykrave.yorune.ui.theme.creamInkTonalPlateColor
import com.zykrave.yorune.ui.theme.yoruneButtonColors
import com.zykrave.yorune.ui.theme.yoruneIconMotion
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonBorder
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonColors
import com.zykrave.yorune.ui.theme.yorunePressScale
import com.zykrave.yorune.ui.theme.yoruneSliderColors
import com.zykrave.yorune.ui.theme.yoruneTextButtonColors
import com.zykrave.yorune.viewmodel.YoruneViewModel
import kotlin.math.roundToInt

private data class SubtitleColorOption(val label: String, val hex: String)

private val ExpandedCardsSaver = listSaver<Set<String>, String>(
    save = { it.toList() },
    restore = { it.toSet() }
)

private val SUBTITLE_COLOR_OPTIONS = listOf(
    SubtitleColorOption("Pure White", "#FFFFFF"),
    SubtitleColorOption("Warm Cream", "#F2EBDD"),
    SubtitleColorOption("Amber Gold", "#F0B06A"),
    SubtitleColorOption("Soft Teal", "#5AD9C6")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceSubScreen(
    settings: YoruneSettings,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onRequestResetAppearance: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues,
    unseenHighlightIds: Set<String> = emptySet()
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val activeAccent = settings.activeAccentFor(extras.isDark)
    val activeCustomArgb = settings.activeCustomAccentFor(extras.isDark)
    var showCustomPicker by remember { mutableStateOf(false) }
    var expandedCards by rememberSaveable(stateSaver = ExpandedCardsSaver) {
        mutableStateOf(setOf("theme_mode"))
    }
    LaunchedEffect(targetAnchor) {
        if (targetAnchor != null) expandedCards = expandedCards + targetAnchor
    }
    val anchors = remember { listOf("theme_mode", "font_family", "shape_motion", "motion_effects", "song_view_style", "reset_appearance") }

    SettingsSubScreenScaffold(
        title = SettingsSection.APPEARANCE.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_appearance",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "theme_mode") {
            SettingsSectionCard(
                title = "Theme & Accent",
                subtitle = "Cream Ink surfaces & accent palette",
                highlighted = highlighted == "theme_mode"
            ) {
                SettingsChoiceChipsRow(
                    title = "Theme Mode",
                    options = ThemeMode.entries,
                    selected = settings.themeMode,
                    labelProvider = { it.label },
                    onSelect = { mode -> viewModel.updateSettings { it.copy(themeMode = mode) } },
                    chipTestTag = { "theme_${it.name.lowercase()}" }
                )

                SettingsDivider()

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val accentLabel = if (activeCustomArgb != null) {
                        stringResource(R.string.accent_custom_label)
                    } else {
                        activeAccent.label
                    }
                    Text(
                        text = "Accent Color · $accentLabel",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onSurface
                    )
                    Text(
                        text = "Default: Warm Ink Crimson",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedText
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AccentPreset.entries.forEach { preset ->
                            val selected = activeCustomArgb == null && activeAccent == preset
                            val swatchBg = if (extras.isDark) preset.darkColor else preset.lightColor
                            val checkTint = if (extras.isDark) preset.onDarkColor else preset.onLightColor
                            val swatchShape = RoundedCornerShape(extras.smallRadius)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(swatchShape)
                                    .background(if (selected) colors.onSurface else colors.surface)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) colors.onSurface else colors.outlineSubtle,
                                        shape = swatchShape
                                    )
                                    .clickable(role = Role.RadioButton) {
                                        viewModel.updateSettings { s ->
                                            s.copy(
                                                accentPreset = preset,
                                                lightAccentPreset = if (!s.usePerThemeAccent || !extras.isDark) preset else s.lightAccentPreset,
                                                darkAccentPreset = if (!s.usePerThemeAccent || extras.isDark) preset else s.darkAccentPreset,
                                                customAccentArgb = if (!s.usePerThemeAccent) null else s.customAccentArgb,
                                                lightCustomAccentArgb = if (!s.usePerThemeAccent || !extras.isDark) null else s.lightCustomAccentArgb,
                                                darkCustomAccentArgb = if (!s.usePerThemeAccent || extras.isDark) null else s.darkCustomAccentArgb
                                            )
                                        }
                                    }
                                    .testTag("accent_${preset.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (selected) 40.dp else 44.dp)
                                        .clip(swatchShape)
                                        .background(swatchBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = YoruneIcons.Check,
                                            contentDescription = preset.label,
                                            tint = checkTint,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }

                        val customSelected = activeCustomArgb != null
                        val swatchShape = RoundedCornerShape(extras.smallRadius)
                        val rainbowBrush = remember {
                            Brush.sweepGradient(
                                listOf(
                                    Color(0xFFD1243B),
                                    Color(0xFFF0B06A),
                                    Color(0xFF5AD9C6),
                                    Color(0xFF2952CC),
                                    Color(0xFFB3A6FF),
                                    Color(0xFFD1243B)
                                )
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(swatchShape)
                                .background(if (customSelected) colors.onSurface else colors.surface)
                                .border(
                                    width = 1.dp,
                                    color = if (customSelected) colors.onSurface else colors.outlineSubtle,
                                    shape = swatchShape
                                )
                                .clickable(role = Role.RadioButton) { showCustomPicker = true }
                                .testTag("accent_custom"),
                            contentAlignment = Alignment.Center
                        ) {
                            val innerModifier = if (activeCustomArgb != null) {
                                Modifier
                                    .size(40.dp)
                                    .clip(swatchShape)
                                    .background(Color(activeCustomArgb))
                            } else {
                                Modifier
                                    .size(44.dp)
                                    .clip(swatchShape)
                                    .background(rainbowBrush, alpha = 0.28f)
                            }
                            Box(
                                modifier = innerModifier,
                                contentAlignment = Alignment.Center
                            ) {
                                if (activeCustomArgb != null) {
                                    val c = Color(activeCustomArgb)
                                    Icon(
                                        imageVector = YoruneIcons.Check,
                                        contentDescription = stringResource(R.string.accent_custom_label),
                                        tint = if (c.luminance() > 0.45f) CreamLightInk else AccentOnLight,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = YoruneIcons.Add,
                                        contentDescription = stringResource(R.string.accent_custom_label),
                                        tint = colors.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsDivider()

                SettingsSwitchRow(
                    title = "Separate Light & Dark Accents",
                    subtitle = "Use independent accents per theme",
                    checked = settings.usePerThemeAccent,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(usePerThemeAccent = v) } }
                )
                SettingsSwitchRow(
                    title = "Dynamic Artwork Accent",
                    subtitle = "Tint accent from active album cover",
                    checked = settings.dynamicArtworkColors,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(dynamicArtworkColors = v) } }
                )
            }
        }

        item(key = "font_family") {
            SettingsSectionCard(
                title = "Typography",
                highlighted = highlighted == "font_family",
                isCollapsible = true,
                isExpanded = "font_family" in expandedCards,
                onToggleExpanded = {
                    expandedCards = if ("font_family" in expandedCards) expandedCards - "font_family" else expandedCards + "font_family"
                },
                collapsedSummary = settings.fontChoice.label
            ) {
                SettingsPickerRow(
                    title = "Font Family",
                    options = FontChoice.entries,
                    selected = settings.fontChoice,
                    labelProvider = { it.label },
                    onSelect = { fc -> viewModel.updateSettings { it.copy(fontChoice = fc) } },
                    optionTestTag = { "font_${it.name.lowercase()}" }
                )
            }
        }

        item(key = "shape_motion") {
            val shapeSummary = buildString {
                append("%.1fx corners".format(settings.cornerScale))
                append(" · ")
                append("%.2fx speed".format(settings.animationSpeed))
                if (settings.reducedMotion) append(" · Reduced motion")
            }
            SettingsSectionCard(
                title = "Shape & Motion",
                highlighted = highlighted == "shape_motion",
                isCollapsible = true,
                isExpanded = "shape_motion" in expandedCards,
                onToggleExpanded = {
                    expandedCards = if ("shape_motion" in expandedCards) expandedCards - "shape_motion" else expandedCards + "shape_motion"
                },
                collapsedSummary = shapeSummary
            ) {
                SettingsSliderRow(
                    title = "Corner Radius Scale",
                    valueLabel = "%.1fx".format(settings.cornerScale),
                    value = settings.cornerScale,
                    valueRange = 0.5f..1.4f,
                    onValueChange = { v -> viewModel.updateSettings { it.copy(cornerScale = v) } }
                )
                SettingsSliderRow(
                    title = "Animation Speed",
                    valueLabel = "%.2fx".format(settings.animationSpeed),
                    value = settings.animationSpeed,
                    valueRange = 0.5f..2.0f,
                    onValueChange = { v -> viewModel.updateSettings { it.copy(animationSpeed = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Reduced Motion",
                    subtitle = "Minimal transitions and subtle fades",
                    checked = settings.reducedMotion,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(reducedMotion = v) } }
                )
            }
        }

        item(key = "motion_effects") {
            val activeMotionCount = listOf(
                settings.motionMaster,
                settings.motionScreenTransitions,
                settings.motionPlayer,
                settings.motionItemEntrance,
                settings.motionItemEntranceOnScroll,
                settings.motionTopBar,
                settings.motionArtScale,
                settings.motionEdgeFade
            ).count { it }
            val motionSummary = when {
                settings.reducedMotion -> "Reduced motion on"
                !settings.motionMaster -> "Effects turned off"
                activeMotionCount == 8 -> "All 8 effects active"
                else -> "$activeMotionCount of 8 active"
            }
            SettingsSectionCard(
                title = "Motion effects",
                highlighted = highlighted == "motion_effects",
                isCollapsible = true,
                isExpanded = "motion_effects" in expandedCards,
                onToggleExpanded = {
                    expandedCards = if ("motion_effects" in expandedCards) expandedCards - "motion_effects" else expandedCards + "motion_effects"
                },
                collapsedSummary = motionSummary
            ) {
                SettingsSwitchRow(
                    title = "Motion effects",
                    subtitle = "Turn all extra motion effects on or off",
                    checked = settings.motionMaster,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(motionMaster = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Screen transitions",
                    subtitle = "Smooth transitions between tabs and screens",
                    checked = settings.motionScreenTransitions,
                    enabled = settings.motionMaster,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(motionScreenTransitions = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Player open and close motion",
                    subtitle = "Smooth motion when expanding or collapsing the player",
                    checked = settings.motionPlayer,
                    enabled = settings.motionMaster,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(motionPlayer = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "List items animate in",
                    subtitle = "Fade and slide items on screen open",
                    checked = settings.motionItemEntrance,
                    enabled = settings.motionMaster,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(motionItemEntrance = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Animate items while scrolling",
                    subtitle = "Uses more battery. Best for fast phones.",
                    checked = settings.motionItemEntranceOnScroll,
                    enabled = settings.motionMaster && settings.motionItemEntrance,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(motionItemEntranceOnScroll = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Top bar effects",
                    subtitle = "Motion effects when collapsing the top bar",
                    checked = settings.motionTopBar,
                    enabled = settings.motionMaster,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(motionTopBar = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Album art scale on scroll",
                    subtitle = "Subtle artwork scale while scrolling headers",
                    checked = settings.motionArtScale,
                    enabled = settings.motionMaster,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(motionArtScale = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Edge fade while scrolling",
                    subtitle = "Items fade and float at the top and bottom edges. Uses more battery. Best for fast phones.",
                    checked = settings.motionEdgeFade,
                    enabled = settings.motionMaster,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(motionEdgeFade = v) } }
                )
                SettingsDivider()
                SettingsChoiceChipsRow(
                    title = "Strength",
                    options = listOf(0, 1, 2),
                    selected = if (settings.motionEdgeFadeStrength in 0..2) settings.motionEdgeFadeStrength else 1,
                    labelProvider = {
                        when (it) {
                            0 -> "Soft"
                            2 -> "Strong"
                            else -> "Medium"
                        }
                    },
                    onSelect = { s -> viewModel.updateSettings { it.copy(motionEdgeFadeStrength = s) } },
                    enabled = settings.motionMaster && settings.motionEdgeFade
                )
                if (settings.reducedMotion || extras.isLowPerformance) {
                    SettingsDivider()
                    Text(
                        text = "Some effects are off because Reduce motion or a low performance mode is on.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedText,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }

        item(key = "song_view_style") {
            val activeSongView = if (settings.songViewStyle.isAvailable) settings.songViewStyle else SongViewStyle.LIST
            val metaTagCount = listOf(
                settings.showTrackDuration,
                settings.showAudioSpecs,
                settings.showHdAudioBadge,
                settings.showPlayCount
            ).count { it }
            SettingsSectionCard(
                title = "Music Library",
                subtitle = "Default layout for the Music tab Songs list",
                highlighted = highlighted == "song_view_style",
                isCollapsible = true,
                isExpanded = "song_view_style" in expandedCards,
                onToggleExpanded = {
                    expandedCards = if ("song_view_style" in expandedCards) expandedCards - "song_view_style" else expandedCards + "song_view_style"
                },
                collapsedSummary = "${activeSongView.label} · ${if (metaTagCount == 1) "1 metadata tag" else "$metaTagCount metadata tags"}"
            ) {
                SettingsPickerRow(
                    title = "Song view style",
                    options = SongViewStyle.availableEntries,
                    selected = activeSongView,
                    labelProvider = { it.label },
                    onSelect = { style -> viewModel.setSongViewStyle(style) },
                    optionTestTag = { "song_view_style_${it.name.lowercase()}" }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Follow playing song",
                    subtitle = "Scroll the list to the song that is playing.",
                    checked = settings.followPlayingSong,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(followPlayingSong = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Show track duration in lists",
                    subtitle = "Display song length alongside the artist name",
                    checked = settings.showTrackDuration,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(showTrackDuration = v) } },
                    isNew = "show_track_duration" in unseenHighlightIds
                )
                SettingsSwitchRow(
                    title = "Show audio specs in track lists",
                    subtitle = "Show format and bitrate (e.g., FLAC • 1024 kbps)",
                    checked = settings.showAudioSpecs,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(showAudioSpecs = v) } },
                    isNew = "show_audio_specs" in unseenHighlightIds
                )
                SettingsSwitchRow(
                    title = "Show HD audio badge",
                    subtitle = "Show HQ badge on lossless or 320+ kbps tracks",
                    checked = settings.showHdAudioBadge,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(showHdAudioBadge = v) } },
                    isNew = "show_hd_audio_badge" in unseenHighlightIds
                )
                SettingsSwitchRow(
                    title = "Show play count in song items",
                    subtitle = "Show how many times each played song has been heard",
                    checked = settings.showPlayCount,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(showPlayCount = v) } },
                    isNew = "show_play_count" in unseenHighlightIds
                )
            }
        }

        item(key = "reset_appearance") {
            SettingsResetCard(
                buttonLabel = "Reset all appearance settings",
                description = "Restores theme mode, accents, font, corner scale, motion, and player visuals to Cream Ink defaults.",
                onResetClick = onRequestResetAppearance,
                testTag = "settings_reset_all_appearance",
                highlighted = highlighted == "reset_appearance"
            )
        }
    }

    if (showCustomPicker) {
        val initialArgb = activeCustomArgb ?: (if (extras.isDark) activeAccent.darkColor else activeAccent.lightColor).toArgb()
        CustomAccentPickerDialog(
            initialArgb = initialArgb,
            onApply = { argb ->
                viewModel.updateSettings { s ->
                    s.copy(
                        customAccentArgb = if (!s.usePerThemeAccent) argb else s.customAccentArgb,
                        lightCustomAccentArgb = if (!s.usePerThemeAccent || !extras.isDark) argb else s.lightCustomAccentArgb,
                        darkCustomAccentArgb = if (!s.usePerThemeAccent || extras.isDark) argb else s.darkCustomAccentArgb
                    )
                }
                showCustomPicker = false
            },
            onReset = {
                viewModel.updateSettings { s ->
                    s.copy(
                        customAccentArgb = if (!s.usePerThemeAccent) null else s.customAccentArgb,
                        lightCustomAccentArgb = if (!s.usePerThemeAccent || !extras.isDark) null else s.lightCustomAccentArgb,
                        darkCustomAccentArgb = if (!s.usePerThemeAccent || extras.isDark) null else s.darkCustomAccentArgb
                    )
                }
                showCustomPicker = false
            },
            onDismiss = { showCustomPicker = false }
        )
    }
}

@Composable
private fun CustomAccentPickerDialog(
    initialArgb: Int,
    onApply: (Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val dialogShape = RoundedCornerShape(extras.modalRadius)
    val initialHsv = remember(initialArgb) {
        FloatArray(3).apply { AndroidColor.colorToHSV(initialArgb, this) }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember { mutableFloatStateOf(initialHsv[1]) }
    var value by remember { mutableFloatStateOf(initialHsv[2]) }
    var hexInput by remember { mutableStateOf(String.format("#%06X", 0xFFFFFF and initialArgb)) }
    var isHexValid by remember { mutableStateOf(true) }

    val currentColor = remember(hue, sat, value) {
        Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)))
    }
    val hueColor = remember(hue) {
        Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
    }

    val syncHexFromHsv: (Float, Float, Float) -> Unit = { h, s, v ->
        val argb = AndroidColor.HSVToColor(floatArrayOf(h, s, v))
        hexInput = String.format("#%06X", 0xFFFFFF and argb)
        isHexValid = true
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
        shape = dialogShape,
        containerColor = colors.cardSurface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurface,
        title = {
            Text(
                text = stringResource(R.string.accent_picker_title),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val panelShape = RoundedCornerShape(extras.smallRadius)

                // Saturation / Brightness square
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(panelShape)
                        .border(1.dp, colors.outlineSubtle, panelShape)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val s = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val v = 1f - (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                sat = s
                                value = v
                                syncHexFromHsv(hue, s, v)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val s = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val v = 1f - (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                sat = s
                                value = v
                                syncHexFromHsv(hue, s, v)
                            }
                        }
                ) {
                    drawRect(brush = Brush.horizontalGradient(listOf(Color.White, hueColor)))
                    drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val cx = (sat * size.width).coerceIn(0f, size.width)
                    val cy = ((1f - value) * size.height).coerceIn(0f, size.height)
                    drawCircle(
                        color = Color.White,
                        radius = 9.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.55f),
                        radius = 10.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }

                // Hue slider
                Text(
                    text = stringResource(R.string.accent_picker_hue),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.mutedText
                )
                val hueColors = remember {
                    listOf(
                        Color(0xFFFF0000),
                        Color(0xFFFFFF00),
                        Color(0xFF00FF00),
                        Color(0xFF00FFFF),
                        Color(0xFF0000FF),
                        Color(0xFFFF00FF),
                        Color(0xFFFF0000)
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .border(1.dp, colors.outlineSubtle, RoundedCornerShape(999.dp))
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val h = ((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f) * 360f)
                                    .coerceIn(0f, 359.9f)
                                hue = h
                                syncHexFromHsv(h, sat, value)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val h = ((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f) * 360f)
                                    .coerceIn(0f, 359.9f)
                                hue = h
                                syncHexFromHsv(h, sat, value)
                            }
                        }
                ) {
                    drawRect(brush = Brush.horizontalGradient(hueColors))
                    val tx = ((hue / 360f) * size.width).coerceIn(0f, size.width)
                    drawCircle(
                        color = Color.White,
                        radius = 10.dp.toPx(),
                        center = Offset(tx, size.height / 2f),
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                }

                // Live preview + Hex input
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(panelShape)
                            .background(currentColor)
                            .border(1.dp, colors.outlineSubtle, panelShape)
                    )
                    CreamInkTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            val sanitized = raw.take(7)
                            hexInput = sanitized
                            val normalized = if (sanitized.startsWith("#")) sanitized else "#$sanitized"
                            val valid = normalized.matches(Regex("^#[0-9A-Fa-f]{6}$"))
                            isHexValid = valid
                            if (valid) {
                                val parsed = runCatching { AndroidColor.parseColor(normalized) }.getOrNull()
                                if (parsed != null) {
                                    val hsv = FloatArray(3)
                                    AndroidColor.colorToHSV(parsed, hsv)
                                    hue = hsv[0]
                                    sat = hsv[1]
                                    value = hsv[2]
                                }
                            }
                        },
                        label = { Text(stringResource(R.string.accent_picker_hex_label)) },
                        isError = !isHexValid,
                        supportingText = if (!isHexValid) {
                            { Text(stringResource(R.string.accent_picker_hex_error)) }
                        } else {
                            null
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = onReset,
                    colors = yoruneTextButtonColors()
                ) {
                    CreamInkButtonLabel(stringResource(R.string.accent_picker_reset))
                }
                Button(
                    onClick = { onApply(currentColor.toArgb()) },
                    enabled = isHexValid,
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors()
                ) {
                    CreamInkButtonLabel(stringResource(R.string.accent_picker_apply))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = yoruneTextButtonColors()
            ) {
                CreamInkButtonLabel(stringResource(R.string.accent_picker_cancel))
            }
        }
    )
}

@Composable
fun HomeScreenSubScreen(
    settings: YoruneSettings,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onOpenCustomizeHome: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val extras = LocalYoruneExtras.current
    val anchors = remember { listOf("customize_home", "reset_home") }
    val visibleSections = settings.orderedHomeSections

    SettingsSubScreenScaffold(
        title = SettingsSection.HOME_SCREEN.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_home_screen",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "customize_home") {
            SettingsSectionCard(
                title = "Home Dashboard",
                subtitle = "Control which sections appear on Home and their display order",
                highlighted = highlighted == "customize_home"
            ) {
                SettingsNavigationRow(
                    title = "Customize Home screen",
                    subtitle = "Reorder or show and hide Home dashboard sections",
                    icon = YoruneIcons.Tune,
                    onClick = onOpenCustomizeHome,
                    trailingText = "${visibleSections.size}/${HomeSection.entries.size}",
                    modifier = Modifier.testTag("settings_customize_home_row")
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Compact Home Grid",
                    subtitle = "Use denser card spacing on the Home dashboard",
                    checked = settings.homeCompactGrid,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(homeCompactGrid = v) } }
                )
                SettingsInfoRow(
                    title = "Visible Sections",
                    value = "${visibleSections.size} of ${HomeSection.entries.size}",
                    subtitle = visibleSections.take(3).joinToString(" · ") { it.title }
                )
            }
        }

        item(key = "reset_home") {
            SettingsResetCard(
                buttonLabel = "Reset Home Screen Settings",
                description = "Restores all Home sections in their default order and resets grid density.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_home_screen",
                highlighted = highlighted == "reset_home"
            )
        }
    }
}

@Composable
fun NavigationSubScreen(
    settings: YoruneSettings,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues,
    unseenHighlightIds: Set<String> = emptySet()
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val allNavOrdered = settings.orderedNavTabs
    val anchors = remember { listOf("mini_player", "bottom_bar", "reset_navigation") }

    SettingsSubScreenScaffold(
        title = SettingsSection.NAVIGATION.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_navigation",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "mini_player") {
            SettingsSectionCard(
                title = "Mini-Player",
                highlighted = highlighted == "mini_player"
            ) {
                SettingsSwitchRow(
                    title = "Mini-Player on Music Screens Only",
                    subtitle = "Hide music mini-player on Videos",
                    checked = settings.miniPlayerMusicOnly,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(miniPlayerMusicOnly = v) } }
                )
                SettingsSwitchRow(
                    title = "Liquid-Fill Mini-Player Progress",
                    subtitle = "Animated wave progress behind mini-player",
                    checked = settings.miniPlayerLiquidFill,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(miniPlayerLiquidFill = v) } }
                )
                SettingsChoiceChipsRow(
                    title = "Mini-Player Flow Style",
                    options = com.zykrave.yorune.data.local.MiniPlayerFlowStyle.entries,
                    selected = settings.miniPlayerFlowStyle,
                    labelProvider = { it.label },
                    onSelect = { style -> viewModel.updateSettings { it.copy(miniPlayerFlowStyle = style) } }
                )
            }
        }

        item(key = "bottom_bar") {
            SettingsSectionCard(
                title = "Bottom Bar Destinations",
                subtitle = "Behavior and order of the four main tabs",
                highlighted = highlighted == "bottom_bar"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Start tab",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurface
                        )
                        if ("start_tab" in unseenHighlightIds) {
                            CreamInkNewBadge()
                        }
                    }
                    Text(
                        text = "Choose which tab opens when Yorune launches",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedText
                    )
                    CreamInkSegmentedButtonBar(
                        items = NavTab.entries.map { tab ->
                            CreamInkSegmentedButtonItem(
                                label = tab.label,
                                isPrimary = settings.startTab == tab,
                                onClick = { viewModel.updateSettings { it.copy(startTab = tab) } },
                                testTag = "settings_start_tab_${tab.name.lowercase()}"
                            )
                        },
                        outerRadius = 20.dp,
                        innerRadius = 6.dp,
                        horizontalSpacing = 2.dp,
                        minHeight = 40.dp,
                        onCard = true,
                        horizontalPadding = 10.dp
                    )
                }
                SettingsDivider()
                SettingsSwitchRow(
                    title = stringResource(id = R.string.settings_hide_nav_bar_title),
                    subtitle = stringResource(id = R.string.settings_hide_nav_bar_desc),
                    checked = settings.hideNavBarOnScroll,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(hideNavBarOnScroll = v) } },
                    switchTestTag = "settings_hide_nav_on_scroll_switch"
                )
                SettingsDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        colors = yoruneTextButtonColors(),
                        onClick = {
                            viewModel.updateSettings {
                                it.copy(
                                    navOrderCsv = NavTab.entries.joinToString(",") { t -> t.route },
                                    hiddenNavCsv = ""
                                )
                            }
                        },
                        modifier = Modifier.testTag("settings_nav_restore_defaults")
                    ) {
                        CreamInkButtonLabel("Restore Defaults")
                    }
                }
                allNavOrdered.forEachIndexed { idx, tab ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tab.label,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val upInteraction = remember { MutableInteractionSource() }
                        IconButton(
                            enabled = idx > 0,
                            interactionSource = upInteraction,
                            onClick = {
                                val m = allNavOrdered.toMutableList()
                                val item = m.removeAt(idx)
                                m.add(idx - 1, item)
                                viewModel.updateSettings { s -> s.copy(navOrderCsv = m.joinToString(",") { it.route }) }
                            },
                            modifier = Modifier
                                .yorunePressScale(upInteraction, pressedScale = 0.92f)
                                .testTag("nav_order_up_${tab.route}")
                        ) {
                            Icon(
                                YoruneIcons.ArrowUpward,
                                contentDescription = "Move ${tab.label} up",
                                tint = if (idx > 0) colors.onSurface else colors.mutedText.copy(alpha = 0.4f),
                                modifier = Modifier
                                    .size(20.dp)
                                    .yoruneIconMotion(upInteraction, YoruneIconMotion.BOUNCE)
                            )
                        }
                        val downInteraction = remember { MutableInteractionSource() }
                        IconButton(
                            enabled = idx < allNavOrdered.lastIndex,
                            interactionSource = downInteraction,
                            onClick = {
                                val m = allNavOrdered.toMutableList()
                                val item = m.removeAt(idx)
                                m.add(idx + 1, item)
                                viewModel.updateSettings { s -> s.copy(navOrderCsv = m.joinToString(",") { it.route }) }
                            },
                            modifier = Modifier
                                .yorunePressScale(downInteraction, pressedScale = 0.92f)
                                .testTag("nav_order_down_${tab.route}")
                        ) {
                            Icon(
                                YoruneIcons.ArrowDownward,
                                contentDescription = "Move ${tab.label} down",
                                tint = if (idx < allNavOrdered.lastIndex) colors.onSurface else colors.mutedText.copy(alpha = 0.4f),
                                modifier = Modifier
                                    .size(20.dp)
                                    .yoruneIconMotion(downInteraction, YoruneIconMotion.BOUNCE)
                            )
                        }
                    }
                    if (idx < allNavOrdered.lastIndex) SettingsDivider()
                }
            }
        }

        item(key = "reset_navigation") {
            SettingsResetCard(
                buttonLabel = "Reset Navigation Settings",
                description = "Restores default tab order, scroll auto-hide, and mini-player display preferences.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_navigation",
                highlighted = highlighted == "reset_navigation"
            )
        }
    }
}

@Composable
fun MusicPlaybackSubScreen(
    settings: YoruneSettings,
    playbackState: PlaybackUiState,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues,
    unseenHighlightIds: Set<String> = emptySet()
) {
    val extras = LocalYoruneExtras.current
    var expandedCards by rememberSaveable(stateSaver = ExpandedCardsSaver) {
        mutableStateOf(setOf("transitions_audio"))
    }
    LaunchedEffect(targetAnchor) {
        if (targetAnchor != null) expandedCards = expandedCards + targetAnchor
    }
    val anchors = remember {
        listOf(
            "zero_volume_pause",
            "transitions_audio",
            "queue_sleep",
            "close_devices",
            "now_playing_visuals",
            "reset_music_playback"
        )
    }

    SettingsSubScreenScaffold(
        title = SettingsSection.MUSIC_PLAYBACK.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_music_playback",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "zero_volume_pause") {
            SettingsSectionCard(
                title = "Zero-Volume Pause",
                subtitle = "Synced with Video Playback",
                highlighted = highlighted == "zero_volume_pause",
                isCollapsible = true,
                isExpanded = "zero_volume_pause" in expandedCards,
                onToggleExpanded = {
                    expandedCards = if ("zero_volume_pause" in expandedCards) expandedCards - "zero_volume_pause" else expandedCards + "zero_volume_pause"
                },
                collapsedSummary = if (settings.zeroVolumeAutoPause) "On · Synced with video" else "Off"
            ) {
                SettingsSwitchRow(
                    title = "Zero-Volume Auto-Pause & Resume",
                    subtitle = "Auto-pauses music & video at volume 0 and resumes only if paused by this rule (active while app/service runs)",
                    checked = settings.zeroVolumeAutoPause,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(zeroVolumeAutoPause = v) } },
                    switchTestTag = "music_zero_volume_switch"
                )
            }
        }

        item(key = "transitions_audio") {
            SettingsSectionCard(
                title = "Transitions, Normalization & Speed",
                highlighted = highlighted == "transitions_audio"
            ) {
                SettingsSwitchRow(
                    title = "Crossfade Transitions",
                    subtitle = "Smooth volume fade between tracks (${settings.crossfadeSeconds}s)",
                    checked = settings.crossfadeEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(crossfadeEnabled = v) } }
                )
                if (settings.crossfadeEnabled) {
                    SettingsSliderRow(
                        title = "Crossfade Duration",
                        valueLabel = "${settings.crossfadeSeconds}s",
                        value = settings.crossfadeSeconds.toFloat(),
                        valueRange = 1f..8f,
                        steps = 6,
                        onValueChange = { v ->
                            viewModel.updateSettings { it.copy(crossfadeSeconds = v.roundToInt().coerceIn(1, 8)) }
                        }
                    )
                }
                SettingsSwitchRow(
                    title = "Gapless Playback",
                    subtitle = "Seamless track-to-track playback via Media3 ExoPlayer when crossfade is off",
                    checked = !settings.crossfadeEnabled,
                    onCheckedChange = { gapless -> viewModel.updateSettings { it.copy(crossfadeEnabled = !gapless) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Volume Normalization",
                    subtitle = "Keep track loudness balanced using Android LoudnessEnhancer",
                    checked = settings.volumeNormalization,
                    onCheckedChange = { v ->
                        viewModel.equalizer.setLoudnessNormalization(v)
                        viewModel.updateSettings { it.copy(volumeNormalization = v) }
                    }
                )
                SettingsSliderRow(
                    title = "Default Playback Speed",
                    valueLabel = "%.2fx".format(settings.defaultPlaybackSpeed),
                    value = settings.defaultPlaybackSpeed,
                    valueRange = 0.5f..2.0f,
                    steps = 5,
                    onValueChange = { v ->
                        val snapped = (v * 4f).roundToInt() / 4f
                        viewModel.playback.setPlaybackSpeed(snapped)
                        viewModel.updateSettings { it.copy(defaultPlaybackSpeed = snapped) }
                    }
                )
            }
        }

        item(key = "queue_sleep") {
            val sleepSummary = if (playbackState.sleepTimerRemainingMs > 0L) {
                "Sleep ${formatDuration(playbackState.sleepTimerRemainingMs)}"
            } else {
                "Sleep off"
            }
            SettingsSectionCard(
                title = "Queue & Sleep Timer",
                highlighted = highlighted == "queue_sleep",
                isCollapsible = true,
                isExpanded = "queue_sleep" in expandedCards,
                onToggleExpanded = {
                    expandedCards = if ("queue_sleep" in expandedCards) expandedCards - "queue_sleep" else expandedCards + "queue_sleep"
                },
                collapsedSummary = "${if (settings.persistentQueue) "Persistent queue" else "No queue restore"} · $sleepSummary"
            ) {
                SettingsSwitchRow(
                    title = "Persistent Queue",
                    subtitle = "Restore queue and track position across restarts",
                    checked = settings.persistentQueue,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(persistentQueue = v) } }
                )
                SettingsDivider()
                val sleepOptions = listOf(0, 15, 30, 45, 60)
                val activeSleepMin = if (playbackState.sleepTimerRemainingMs <= 0L) 0 else {
                    val remMin = ((playbackState.sleepTimerRemainingMs + 59_999L) / 60_000L).toInt()
                    sleepOptions.filter { it > 0 }.minByOrNull { kotlin.math.abs(it - remMin) } ?: 0
                }
                SettingsChoiceChipsRow(
                    title = "Sleep Timer",
                    subtitle = if (playbackState.sleepTimerRemainingMs > 0L) {
                        "Active · ${formatDuration(playbackState.sleepTimerRemainingMs)} remaining"
                    } else {
                        "Automatically pause music after a set duration"
                    },
                    options = sleepOptions,
                    selected = activeSleepMin,
                    labelProvider = { mins -> if (mins == 0) "Off" else "${mins} min" },
                    onSelect = { mins ->
                        viewModel.playback.setSleepTimer(mins)
                        viewModel.showToast(if (mins == 0) "Sleep timer turned off" else "Sleep timer set for $mins min")
                    }
                )
            }
        }

        item(key = "close_devices") {
            SettingsSectionCard(
                title = "Headphones & Close Behavior",
                highlighted = highlighted == "close_devices",
                isCollapsible = true,
                isExpanded = "close_devices" in expandedCards,
                onToggleExpanded = {
                    expandedCards = if ("close_devices" in expandedCards) expandedCards - "close_devices" else expandedCards + "close_devices"
                },
                collapsedSummary = "${if (settings.pauseOnHeadphoneDisconnect) "Pause on disconnect" else "Keep playing"} · ${if (settings.stopPlaybackOnAppClose) "Stop on close" else "Keep alive"}"
            ) {
                SettingsSwitchRow(
                    title = "Pause on Headphone / BT Disconnect",
                    subtitle = "Never auto-resumes on Bluetooth reconnect",
                    checked = settings.pauseOnHeadphoneDisconnect,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(pauseOnHeadphoneDisconnect = v) } }
                )
                SettingsSwitchRow(
                    title = "Stop Playback When App Closed",
                    subtitle = "Stops background playback when swiped from Recents",
                    checked = settings.stopPlaybackOnAppClose,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(stopPlaybackOnAppClose = v) } }
                )
            }
        }

        item(key = "now_playing_visuals") {
            SettingsSectionCard(
                title = "Now Playing Visuals",
                highlighted = highlighted == "now_playing_visuals",
                isCollapsible = true,
                isExpanded = "now_playing_visuals" in expandedCards,
                onToggleExpanded = {
                    expandedCards = if ("now_playing_visuals" in expandedCards) expandedCards - "now_playing_visuals" else expandedCards + "now_playing_visuals"
                },
                collapsedSummary = "${settings.progressBarStyle.label} progress · ${settings.playerLayout.label}"
            ) {
                SettingsSwitchRow(
                    title = "Artwork Rotation",
                    subtitle = "Slow vinyl-style artwork spin in Now Playing",
                    checked = settings.artworkRotation,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(artworkRotation = v) } }
                )
                SettingsSwitchRow(
                    title = "Artwork Parallax",
                    subtitle = "Subtle depth motion on Now Playing cover art",
                    checked = settings.artworkParallax,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(artworkParallax = v) } }
                )
                SettingsSwitchRow(
                    title = "Swipe artwork to change song",
                    subtitle = "Swipe the Now Playing artwork to skip tracks",
                    checked = settings.swipeArtworkToSkip,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(swipeArtworkToSkip = v) } },
                    isNew = "swipe_artwork_to_skip" in unseenHighlightIds
                )
                SettingsSwitchRow(
                    title = "Show audio specs pill on Now Playing",
                    subtitle = "Display format and bitrate above the seekbar",
                    checked = settings.showNowPlayingAudioSpecs,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(showNowPlayingAudioSpecs = v) } },
                    isNew = "show_now_playing_audio_specs" in unseenHighlightIds
                )
                SettingsSwitchRow(
                    title = "Ambient glow",
                    subtitle = "Waves around the cover that move with the music",
                    checked = settings.ambientGlow,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(ambientGlow = v) } }
                )
                SettingsDivider()
                SettingsPickerRow(
                    title = "Now Playing Layout",
                    options = PlayerLayoutStyle.entries,
                    selected = settings.playerLayout,
                    labelProvider = { it.label },
                    onSelect = { lay -> viewModel.updateSettings { it.copy(playerLayout = lay) } }
                )
                SettingsDivider()
                SettingsPickerRow(
                    title = "Progress Bar Style",
                    options = com.zykrave.yorune.data.local.ProgressBarStyle.entries,
                    selected = settings.progressBarStyle,
                    labelProvider = { it.label },
                    onSelect = { style -> viewModel.updateSettings { it.copy(progressBarStyle = style) } }
                )
            }
        }

        item(key = "reset_music_playback") {
            SettingsResetCard(
                buttonLabel = "Reset Music Playback Settings",
                description = "Restores zero-volume pause, transitions, queue, close behavior, speed, and Now Playing visual defaults.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_music_playback",
                highlighted = highlighted == "reset_music_playback"
            )
        }
    }
}

@Composable
fun EqualizerAudioSubScreen(
    settings: YoruneSettings,
    eqState: EqualizerState,
    playbackState: PlaybackUiState,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val extras = LocalYoruneExtras.current
    var outputRefreshKey by remember { mutableIntStateOf(0) }
    val audioOutputs = remember(outputRefreshKey, playbackState.activeAudioOutput) {
        viewModel.playback.getAvailableAudioOutputs()
    }
    val anchors = remember { listOf("eq_controls", "eq_tone", "audio_output", "reset_equalizer") }

    SettingsSubScreenScaffold(
        title = SettingsSection.EQUALIZER_AUDIO.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_equalizer_audio",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "eq_controls") {
            SettingsSectionCard(
                title = "Equalizer",
                subtitle = eqState.engineName,
                highlighted = highlighted == "eq_controls"
            ) {
                SettingsSwitchRow(
                    title = "Enable Equalizer",
                    subtitle = eqState.capabilityNote.ifBlank { "Apply 10-band EQ to audio playback" },
                    checked = eqState.enabled,
                    enabled = eqState.isSupported,
                    onCheckedChange = { viewModel.equalizer.setEnabled(it) }
                )
                SettingsDivider()
                val presetNames = remember { EqualizerController.BUILT_IN_PRESETS.keys.toList() }
                SettingsChoiceChipsRow(
                    title = "Built-In Presets",
                    options = presetNames,
                    selected = eqState.activePresetName,
                    labelProvider = { it },
                    onSelect = { name ->
                        EqualizerController.BUILT_IN_PRESETS[name]?.let { levels ->
                            viewModel.equalizer.applyPreset(name, levels)
                        }
                    }
                )
                SettingsDivider()
                EqualizerResponseCurveAndFaders(
                    eqState = eqState,
                    onBandLevelChange = { idx, level -> viewModel.equalizer.setBandLevel(idx, level) }
                )
            }
        }

        item(key = "eq_tone") {
            SettingsSectionCard(
                title = "Tone & Loudness",
                highlighted = highlighted == "eq_tone"
            ) {
                EqualizerToneCards(
                    eqState = eqState,
                    onBassBoostChange = { viewModel.equalizer.setBassBoost(it) },
                    onTrebleBoostChange = { viewModel.equalizer.setTrebleBoost(it) }
                )
                SettingsSwitchRow(
                    title = "Volume Normalization",
                    subtitle = "Balances quieter and louder tracks via LoudnessEnhancer",
                    checked = settings.volumeNormalization,
                    onCheckedChange = { enabled ->
                        viewModel.equalizer.setLoudnessNormalization(enabled)
                        viewModel.updateSettings { it.copy(volumeNormalization = enabled) }
                    }
                )
            }
        }

        item(key = "audio_output") {
            SettingsSectionCard(
                title = "Audio Output",
                subtitle = "Active route & detected hardware outputs",
                highlighted = highlighted == "audio_output"
            ) {
                SettingsInfoRow(
                    title = "Active Output",
                    value = playbackState.activeAudioOutput
                )
                if (audioOutputs.isNotEmpty()) {
                    SettingsDivider()
                    audioOutputs.forEach { dev ->
                        SettingsInfoRow(
                            title = dev.name,
                            value = dev.typeLabel
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        viewModel.playback.refreshAudioOutputs()
                        outputRefreshKey++
                        viewModel.showToast("Audio outputs refreshed")
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneOutlinedButtonColors(),
                    border = yoruneOutlinedButtonBorder(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(YoruneIcons.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    CreamInkButtonLabel("Refresh Audio Outputs")
                }
            }
        }

        item(key = "reset_equalizer") {
            SettingsResetCard(
                buttonLabel = "Reset Equalizer & Audio",
                description = "Resets all EQ bands to Flat, clears bass/treble boosts, and disables loudness normalization.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_equalizer_audio",
                highlighted = highlighted == "reset_equalizer"
            )
        }
    }
}

@Composable
fun PlaybackProfilesSubScreen(
    settings: YoruneSettings,
    profiles: List<PlaybackProfileEntity>,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onOpenSaveProfileDialog: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val cs = MaterialTheme.colorScheme
    val anchors = remember { listOf("profiles_list", "reset_profiles") }

    SettingsSubScreenScaffold(
        title = SettingsSection.PLAYBACK_PROFILES.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_playback_profiles",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "profiles_list") {
            SettingsSectionCard(
                title = "Playback Profiles",
                subtitle = "One-tap EQ, speed, crossfade, and normalization presets",
                highlighted = highlighted == "profiles_list"
            ) {
                Button(
                    onClick = onOpenSaveProfileDialog,
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneButtonColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("settings_save_profile_btn")
                ) {
                    Icon(YoruneIcons.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    CreamInkButtonLabel("Save Current Setup as Profile")
                }

                if (profiles.isEmpty()) {
                    Text(
                        text = "No playback profiles saved yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedText
                    )
                } else {
                    SettingsDivider()
                    profiles.forEachIndexed { idx, prof ->
                        val selected = settings.activeProfileId == prof.id
                        val rowShape = RoundedCornerShape(extras.smallRadius)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(rowShape)
                                .background(
                                    if (selected) cs.primaryContainer
                                    else creamInkTonalPlateColor(onCard = true)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) cs.primary else colors.outlineSubtle,
                                    shape = rowShape
                                )
                                .clickable(role = Role.Button) { viewModel.applyPlaybackProfile(prof) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = prof.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (selected) cs.onPrimaryContainer else colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (selected) {
                                        Surface(
                                            color = cs.primary,
                                            contentColor = cs.onPrimary,
                                            shape = RoundedCornerShape(extras.smallRadius)
                                        ) {
                                            Text(
                                                text = "Active",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = cs.onPrimary,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "Speed %.2fx · Crossfade %ds · %s".format(
                                        prof.playbackSpeed,
                                        prof.crossfadeSeconds,
                                        if (prof.eqEnabled) "EQ On" else "EQ Off"
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!prof.isBuiltIn) {
                                val deleteInteraction = remember { MutableInteractionSource() }
                                IconButton(
                                    onClick = { viewModel.deletePlaybackProfile(prof.id) },
                                    interactionSource = deleteInteraction,
                                    modifier = Modifier
                                        .yorunePressScale(deleteInteraction, pressedScale = 0.92f)
                                        .size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = YoruneIcons.Delete,
                                        contentDescription = "Delete ${prof.name}",
                                        tint = colors.mutedText,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .yoruneIconMotion(deleteInteraction, YoruneIconMotion.WIGGLE)
                                    )
                                }
                            }
                        }
                        if (idx < profiles.lastIndex) Spacer(modifier = Modifier.size(4.dp))
                    }
                }
            }
        }

        item(key = "reset_profiles") {
            SettingsResetCard(
                buttonLabel = "Reset Playback Profiles",
                description = "Removes custom user profiles and restores built-in profiles and default speed.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_playback_profiles",
                highlighted = highlighted == "reset_profiles"
            )
        }
    }
}

@Composable
fun VideoPlaybackSubScreen(
    settings: YoruneSettings,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val extras = LocalYoruneExtras.current
    var expandedCards by rememberSaveable(stateSaver = ExpandedCardsSaver) {
        mutableStateOf(setOf("video_decoder", "zero_volume_pause", "video_orientation"))
    }
    LaunchedEffect(targetAnchor) {
        if (targetAnchor != null) expandedCards = expandedCards + targetAnchor
    }
    val anchors = remember {
        listOf(
            "zero_volume_pause",
            "video_decoder",
            "video_chapter_skip",
            "video_orientation",
            "video_subtitles",
            "reset_video_playback"
        )
    }

    SettingsSubScreenScaffold(
        title = SettingsSection.VIDEO_PLAYBACK.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_video_playback",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "zero_volume_pause") {
            SettingsSectionCard(
                title = "Zero-Volume Pause",
                subtitle = "Synced with Music Playback",
                highlighted = highlighted == "zero_volume_pause"
            ) {
                SettingsSwitchRow(
                    title = "Zero-Volume Auto-Pause & Resume",
                    subtitle = "Auto-pauses music & video at volume 0 and resumes only if paused by this rule (active while app/service runs)",
                    checked = settings.zeroVolumeAutoPause,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(zeroVolumeAutoPause = v) } },
                    switchTestTag = "video_zero_volume_switch"
                )
            }
        }

        item(key = "video_decoder") {
            SettingsSectionCard(
                title = "Playback & Decoder",
                highlighted = highlighted == "video_decoder"
            ) {
                SettingsSwitchRow(
                    title = "Play next video automatically",
                    subtitle = "Advance to the next video in the folder or playlist when one finishes",
                    checked = settings.videoAutoPlayNext,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(videoAutoPlayNext = v) } },
                    switchTestTag = "video_auto_play_next_switch"
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Hardware Decoding (HW) by Default",
                    subtitle = "Automatically falls back to software decoding if hardware decoding fails",
                    checked = settings.videoDefaultHwDecode,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(videoDefaultHwDecode = v) } }
                )
                SettingsInfoRow(
                    title = "Playback Engine",
                    value = if (settings.videoDefaultHwDecode) "HW Preferred" else "SW Preferred",
                    subtitle = "Supports local MKV, MP4, WebM, audio tracks, and bookmarks"
                )
            }
        }

        item(key = "video_chapter_skip") {
            val skipSummary = "Opening: ${settings.videoSkipOpening.label} · Ending: ${settings.videoSkipEnding.label}"
            SettingsSectionCard(
                title = stringResource(id = R.string.settings_skip_section_title),
                subtitle = stringResource(id = R.string.settings_skip_section_subtitle),
                highlighted = highlighted == "video_chapter_skip",
                isCollapsible = true,
                isExpanded = "video_chapter_skip" in expandedCards,
                onToggleExpanded = {
                    expandedCards = if ("video_chapter_skip" in expandedCards) expandedCards - "video_chapter_skip" else expandedCards + "video_chapter_skip"
                },
                collapsedSummary = skipSummary
            ) {
                SettingsPickerRow(
                    title = stringResource(id = R.string.settings_skip_opening),
                    options = ChapterSkipMode.entries,
                    selected = settings.videoSkipOpening,
                    labelProvider = { it.label },
                    onSelect = { mode -> viewModel.updateSettings { it.copy(videoSkipOpening = mode) } },
                    optionTestTag = { "settings_skip_opening_${it.name.lowercase()}" }
                )
                SettingsDivider()
                SettingsPickerRow(
                    title = stringResource(id = R.string.settings_skip_ending),
                    options = ChapterSkipMode.entries,
                    selected = settings.videoSkipEnding,
                    labelProvider = { it.label },
                    onSelect = { mode -> viewModel.updateSettings { it.copy(videoSkipEnding = mode) } },
                    optionTestTag = { "settings_skip_ending_${it.name.lowercase()}" }
                )
                SettingsDivider()
                SettingsPickerRow(
                    title = stringResource(id = R.string.settings_skip_preview),
                    options = ChapterSkipMode.entries,
                    selected = settings.videoSkipPreview,
                    labelProvider = { it.label },
                    onSelect = { mode -> viewModel.updateSettings { it.copy(videoSkipPreview = mode) } },
                    optionTestTag = { "settings_skip_preview_${it.name.lowercase()}" }
                )
            }
        }

        item(key = "video_orientation") {
            SettingsSectionCard(
                title = "Orientation & Rotation",
                highlighted = highlighted == "video_orientation"
            ) {
                SettingsSwitchRow(
                    title = "Aspect-Ratio-Aware Orientation",
                    subtitle = "Portrait videos prefer portrait; landscape prefer landscape",
                    checked = settings.videoAutoOrientation,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(videoAutoOrientation = v) } }
                )
                SettingsSwitchRow(
                    title = "Gyro / Sensor Auto-Rotation",
                    subtitle = "Follows physical phone rotation with anti-flicker hysteresis",
                    checked = settings.videoGyroRotation,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(videoGyroRotation = v) } }
                )
            }
        }

        item(key = "video_subtitles") {
            val currentSubColor = SUBTITLE_COLOR_OPTIONS.firstOrNull {
                it.hex.equals(settings.subtitleColorHex, ignoreCase = true)
            } ?: SUBTITLE_COLOR_OPTIONS.first()
            SettingsSectionCard(
                title = "Subtitles",
                highlighted = highlighted == "video_subtitles",
                isCollapsible = true,
                isExpanded = "video_subtitles" in expandedCards,
                onToggleExpanded = {
                    expandedCards = if ("video_subtitles" in expandedCards) expandedCards - "video_subtitles" else expandedCards + "video_subtitles"
                },
                collapsedSummary = "${settings.subtitleFontSizeSp}sp · ${currentSubColor.label} · ${(settings.subtitleBgOpacity * 100f).roundToInt()}% bg"
            ) {
                SettingsSliderRow(
                    title = "Subtitle Font Size",
                    valueLabel = "${settings.subtitleFontSizeSp}sp",
                    value = settings.subtitleFontSizeSp.toFloat(),
                    valueRange = 12f..32f,
                    onValueChange = { v ->
                        viewModel.updateSettings { it.copy(subtitleFontSizeSp = v.roundToInt().coerceIn(12, 32)) }
                    }
                )
                SettingsSliderRow(
                    title = "Subtitle Background Opacity",
                    valueLabel = "${(settings.subtitleBgOpacity * 100f).roundToInt()}%",
                    value = settings.subtitleBgOpacity,
                    valueRange = 0f..1f,
                    onValueChange = { v ->
                        viewModel.updateSettings { it.copy(subtitleBgOpacity = v.coerceIn(0f, 1f)) }
                    }
                )
                SettingsDivider()
                SettingsPickerRow(
                    title = "Subtitle Text Color",
                    options = SUBTITLE_COLOR_OPTIONS,
                    selected = currentSubColor,
                    labelProvider = { it.label },
                    onSelect = { opt -> viewModel.updateSettings { it.copy(subtitleColorHex = opt.hex) } }
                )
            }
        }

        item(key = "reset_video_playback") {
            SettingsResetCard(
                buttonLabel = "Reset Video Playback Settings",
                description = "Restores zero-volume pause, HW+ decoder, skip opening/ending/preview, orientation, and subtitle styling to defaults.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_video_playback",
                highlighted = highlighted == "reset_video_playback"
            )
        }
    }
}

@Composable
fun GesturesSubScreen(
    settings: YoruneSettings,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val extras = LocalYoruneExtras.current
    val anchors = remember { listOf("gesture_zoom", "gesture_taps", "gesture_swipes", "reset_gestures") }

    SettingsSubScreenScaffold(
        title = SettingsSection.GESTURES.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_gestures",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "gesture_zoom") {
            SettingsSectionCard(
                title = "Zoom & Hold",
                highlighted = highlighted == "gesture_zoom"
            ) {
                SettingsSwitchRow(
                    title = "Pinch-to-Zoom Gesture",
                    subtitle = "Two-finger zoom inside video playback",
                    checked = settings.videoPinchZoom,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(videoPinchZoom = v) } }
                )
                SettingsDivider()
                SettingsChoiceChipsRow(
                    title = "Long-Press Action",
                    options = listOf(VideoGestureAction.SPEED_BOOST, VideoGestureAction.NONE),
                    selected = settings.videoLongPress,
                    labelProvider = { it.label },
                    onSelect = { act -> viewModel.updateSettings { it.copy(videoLongPress = act) } }
                )
            }
        }

        item(key = "gesture_taps") {
            SettingsSectionCard(
                title = "Double-Tap Actions",
                highlighted = highlighted == "gesture_taps"
            ) {
                SettingsChoiceChipsRow(
                    title = "Double-Tap Left Action",
                    options = listOf(VideoGestureAction.SEEK_BACKWARD, VideoGestureAction.PLAY_PAUSE, VideoGestureAction.NONE),
                    selected = settings.videoDoubleTapLeft,
                    labelProvider = { it.label },
                    onSelect = { act -> viewModel.updateSettings { it.copy(videoDoubleTapLeft = act) } }
                )
                SettingsDivider()
                SettingsChoiceChipsRow(
                    title = "Double-Tap Right Action",
                    options = listOf(VideoGestureAction.SEEK_FORWARD, VideoGestureAction.PLAY_PAUSE, VideoGestureAction.NONE),
                    selected = settings.videoDoubleTapRight,
                    labelProvider = { it.label },
                    onSelect = { act -> viewModel.updateSettings { it.copy(videoDoubleTapRight = act) } }
                )
            }
        }

        item(key = "gesture_swipes") {
            SettingsSectionCard(
                title = "Swipe Actions",
                highlighted = highlighted == "gesture_swipes"
            ) {
                SettingsChoiceChipsRow(
                    title = "Left Vertical Swipe",
                    options = listOf(VideoGestureAction.BRIGHTNESS, VideoGestureAction.VOLUME, VideoGestureAction.NONE),
                    selected = settings.videoLeftVerticalSwipe,
                    labelProvider = { it.label },
                    onSelect = { act -> viewModel.updateSettings { it.copy(videoLeftVerticalSwipe = act) } }
                )
                SettingsDivider()
                SettingsChoiceChipsRow(
                    title = "Right Vertical Swipe",
                    options = listOf(VideoGestureAction.VOLUME, VideoGestureAction.BRIGHTNESS, VideoGestureAction.NONE),
                    selected = settings.videoRightVerticalSwipe,
                    labelProvider = { it.label },
                    onSelect = { act -> viewModel.updateSettings { it.copy(videoRightVerticalSwipe = act) } }
                )
                SettingsDivider()
                SettingsChoiceChipsRow(
                    title = "Horizontal Swipe",
                    options = listOf(VideoGestureAction.SEEK_SCRUB, VideoGestureAction.NONE),
                    selected = settings.videoHorizontalSwipe,
                    labelProvider = { it.label },
                    onSelect = { act -> viewModel.updateSettings { it.copy(videoHorizontalSwipe = act) } }
                )
            }
        }

        item(key = "reset_gestures") {
            SettingsResetCard(
                buttonLabel = "Reset Gesture Settings",
                description = "Restores pinch zoom, double-tap seek, swipe brightness/volume, and 2x speed hold defaults.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_gestures",
                highlighted = highlighted == "reset_gestures"
            )
        }
    }
}

@Composable
fun LyricsSubScreen(
    settings: YoruneSettings,
    viewModel: YoruneViewModel,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onRequestReset: () -> Unit,
    onBack: () -> Unit,
    bottomPadding: PaddingValues
) {
    val extras = LocalYoruneExtras.current
    val anchors = remember { listOf("lyrics_display", "lyrics_info", "reset_lyrics") }

    val context = LocalContext.current
    val colors = LocalYoruneColors.current
    val lyricsFolderAvailable by viewModel.lyricsFolderAvailable.collectAsStateWithLifecycle()
    val lyricsFolderCount by viewModel.lyricsFolderCount.collectAsStateWithLifecycle()
    val suggestedLyricsFolder by viewModel.suggestedLyricsFolder.collectAsStateWithLifecycle()
    val libraryLyricsProgress by viewModel.libraryLyricsProgress.collectAsStateWithLifecycle()
    var showOnlineLyricsDialog by remember { mutableStateOf(false) }
    var showLibraryLyricsDialog by remember { mutableStateOf(false) }
    val lyricsFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.setLyricsFolder(treeUri)
        }
    }

    SettingsSubScreenScaffold(
        title = SettingsSection.LYRICS.title,
        anchorOrder = anchors,
        targetAnchor = targetAnchor,
        onAnchorConsumed = onAnchorConsumed,
        onBack = onBack,
        reducedMotion = extras.reducedMotion,
        testTag = "settings_section_lyrics",
        bottomPadding = bottomPadding
    ) { highlighted ->
        item(key = "lyrics_display") {
            SettingsSectionCard(
                title = "Lyrics Display",
                subtitle = "Choose how lyrics appear while listening",
                highlighted = highlighted == "lyrics_display"
            ) {
                SettingsChoiceChipsRow(
                    title = "Display Mode",
                    options = LyricsDisplayMode.entries,
                    selected = settings.lyricsDisplayMode,
                    labelProvider = { it.label },
                    onSelect = { mode -> viewModel.updateSettings { it.copy(lyricsDisplayMode = mode) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Auto-detect lyrics",
                    subtitle = "Find lyrics inside song files automatically",
                    checked = settings.autoDetectLyrics,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoDetectLyrics = v) } }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Fetch lyrics online",
                    subtitle = "Sends song title, artist, album, and duration to LRCLIB when no local lyrics exist",
                    checked = settings.onlineLyricsEnabled,
                    onCheckedChange = { v ->
                        if (v) {
                            showOnlineLyricsDialog = true
                        } else {
                            viewModel.updateSettings {
                                it.copy(
                                    onlineLyricsEnabled = false,
                                    libraryLyricsDownloadEnabled = false
                                )
                            }
                        }
                    }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Download lyrics for library",
                    subtitle = when {
                        !settings.onlineLyricsEnabled -> "Turn on Fetch lyrics online first"
                        else -> "Checks songs in the background one at a time"
                    },
                    checked = settings.onlineLyricsEnabled && settings.libraryLyricsDownloadEnabled,
                    enabled = settings.onlineLyricsEnabled,
                    onCheckedChange = { v ->
                        if (v) {
                            showLibraryLyricsDialog = true
                        } else {
                            viewModel.updateSettings { it.copy(libraryLyricsDownloadEnabled = false) }
                        }
                    }
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "Wi-Fi only",
                    subtitle = "Pause background downloads on mobile data",
                    checked = settings.libraryLyricsWifiOnly,
                    enabled = settings.onlineLyricsEnabled && settings.libraryLyricsDownloadEnabled,
                    onCheckedChange = { v ->
                        viewModel.updateSettings { it.copy(libraryLyricsWifiOnly = v) }
                    }
                )
                if (settings.onlineLyricsEnabled && settings.libraryLyricsDownloadEnabled) {
                    SettingsDivider()
                    val statusLabel = when (libraryLyricsProgress.status) {
                        com.zykrave.yorune.data.media.LibraryLyricsSyncPolicy.LibraryLyricsStatus.RUNNING -> "Downloading"
                        com.zykrave.yorune.data.media.LibraryLyricsSyncPolicy.LibraryLyricsStatus.PAUSED_WAITING -> "Waiting to retry"
                        com.zykrave.yorune.data.media.LibraryLyricsSyncPolicy.LibraryLyricsStatus.COMPLETED -> "Up to date"
                        com.zykrave.yorune.data.media.LibraryLyricsSyncPolicy.LibraryLyricsStatus.IDLE -> "Queued"
                    }
                    val progressText = if (libraryLyricsProgress.total > 0) {
                        "${libraryLyricsProgress.done} / ${libraryLyricsProgress.total} · ${libraryLyricsProgress.found} found"
                    } else {
                        "Preparing library..."
                    }
                    SettingsInfoRow(
                        title = "Library download progress",
                        value = statusLabel,
                        subtitle = progressText
                    )
                }
                SettingsDivider()
                val folderUriStr = settings.lyricsFolderUri
                val folderSubtitle = when {
                    folderUriStr.isNullOrBlank() -> suggestedLyricsFolder?.let { "Not set - suggested: ${it.displayName}" } ?: "Not set"
                    !lyricsFolderAvailable -> "Folder not available"
                    lyricsFolderCount == 0 -> "No .lrc files found"
                    else -> DocumentFile.fromTreeUri(context, Uri.parse(folderUriStr))?.name
                        ?: Uri.parse(folderUriStr).lastPathSegment
                        ?: "Selected Folder"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { lyricsFolderLauncher.launch(suggestedLyricsFolder?.initialUri) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = YoruneIcons.Folder,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Lyrics folder",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = folderSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!folderUriStr.isNullOrBlank()) {
                        val clearFolderInteraction = remember { MutableInteractionSource() }
                        IconButton(
                            onClick = { viewModel.clearLyricsFolder() },
                            interactionSource = clearFolderInteraction,
                            modifier = Modifier.yorunePressScale(clearFolderInteraction, pressedScale = 0.92f)
                        ) {
                            Icon(
                                imageVector = YoruneIcons.Close,
                                contentDescription = "Remove lyrics folder",
                                tint = colors.mutedText,
                                modifier = Modifier.yoruneIconMotion(clearFolderInteraction, YoruneIconMotion.WIGGLE)
                            )
                        }
                    }
                }
            }
        }

        item(key = "lyrics_info") {
            SettingsSectionCard(
                title = "Offline LRC Support",
                highlighted = highlighted == "lyrics_info"
            ) {
                SettingsInfoRow(
                    title = "Synchronized LRC Editor",
                    value = "Built-In",
                    subtitle = "Open any track in Now Playing and tap the Lyrics button to edit or stamp timestamps offline."
                )
            }
        }

        item(key = "reset_lyrics") {
            SettingsResetCard(
                buttonLabel = "Reset Lyrics Settings",
                description = "Restores lyrics display mode to Separate View and turns off online lyrics. Saved track lyrics are preserved.",
                onResetClick = onRequestReset,
                testTag = "settings_reset_lyrics",
                highlighted = highlighted == "reset_lyrics"
            )
        }
    }

    if (showOnlineLyricsDialog) {
        OnlineLyricsConsentDialog(
            onConfirm = {
                showOnlineLyricsDialog = false
                viewModel.updateSettings {
                    it.copy(
                        onlineLyricsEnabled = true,
                        onlineLyricsPromptDismissed = true
                    )
                }
            },
            onDismiss = {
                showOnlineLyricsDialog = false
            }
        )
    }

    if (showLibraryLyricsDialog) {
        LibraryLyricsConsentDialog(
            onConfirm = {
                showLibraryLyricsDialog = false
                viewModel.updateSettings { it.copy(libraryLyricsDownloadEnabled = true) }
            },
            onDismiss = {
                showLibraryLyricsDialog = false
            }
        )
    }
}

@Composable
private fun LibraryLyricsConsentDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val dialogShape = RoundedCornerShape(extras.modalRadius)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
        shape = dialogShape,
        containerColor = colors.cardSurface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurface,
        title = { Text("Download lyrics for library?", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Text(
                "Yorune will send the title, artist, album and length of every song in your library without lyrics to LRCLIB. " +
                    "This runs in the background and uses internet data. You can keep Wi-Fi only turned on to avoid mobile data usage."
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(999.dp),
                colors = yoruneButtonColors()
            ) {
                CreamInkButtonLabel("Turn on")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = yoruneTextButtonColors()
            ) {
                CreamInkButtonLabel("Cancel")
            }
        }
    )
}

@Composable
fun OnlineLyricsConsentDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val dialogShape = RoundedCornerShape(extras.modalRadius)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
        shape = dialogShape,
        containerColor = colors.cardSurface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurface,
        title = { Text("Fetch lyrics online?", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        text = {
            Text(
                "Yorune will send the song's title, artist, album and length to LRCLIB to find lyrics. " +
                    "Some songs may have no lyrics because LRCLIB doesn't have them, the file name or tags are unclear, " +
                    "your file is a different version or length, or there's no internet. " +
                    "Some lyrics may not scroll or may be slightly out of time."
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(999.dp),
                colors = yoruneButtonColors()
            ) {
                CreamInkButtonLabel("Turn on")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = yoruneTextButtonColors()
            ) {
                CreamInkButtonLabel("Cancel")
            }
        }
    )
}
