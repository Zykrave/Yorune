package com.zykrave.yorune.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zykrave.yorune.ui.theme.CreamInkBackIconPlate
import com.zykrave.yorune.ui.theme.CreamInkBrushStroke
import com.zykrave.yorune.ui.theme.CreamInkButtonLabel
import com.zykrave.yorune.ui.theme.CreamInkChipMinHeight
import com.zykrave.yorune.ui.theme.CreamInkScrollDivider
import com.zykrave.yorune.ui.theme.CreamInkTextField
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkCardBorder
import com.zykrave.yorune.ui.theme.creamInkModalEdgeBorder
import com.zykrave.yorune.ui.theme.creamInkTonalPlateColor
import com.zykrave.yorune.ui.theme.performCreamInkLightHaptic
import com.zykrave.yorune.ui.theme.yoruneButtonColors
import com.zykrave.yorune.ui.theme.yoruneFilterChipBorder
import com.zykrave.yorune.ui.theme.yoruneFilterChipColors
import com.zykrave.yorune.ui.theme.yoruneIconMotion
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonBorder
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonColors
import com.zykrave.yorune.ui.theme.yorunePressScale
import com.zykrave.yorune.ui.theme.yoruneSliderColors
import com.zykrave.yorune.ui.theme.yoruneSwitchColors
import com.zykrave.yorune.ui.theme.yoruneTextButtonColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun SettingsGroupLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = colors.mutedText,
        modifier = modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
fun SettingsIconPlate(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    interactionSource: InteractionSource? = null,
    motion: YoruneIconMotion = YoruneIconMotion.BOUNCE
) {
    val extras = LocalYoruneExtras.current
    val cs = MaterialTheme.colorScheme
    val plateShape = RoundedCornerShape(extras.smallRadius)
    Box(
        modifier = modifier
            .size(42.dp)
            .clip(plateShape)
            .background(cs.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = cs.primary,
            modifier = Modifier
                .size(20.dp)
                .then(
                    if (interactionSource != null) {
                        Modifier.yoruneIconMotion(interactionSource, motion)
                    } else {
                        Modifier
                    }
                )
        )
    }
}

@Composable
fun SettingsHubRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeLabel: String? = null
) {
    val colors = LocalYoruneColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .yorunePressScale(interactionSource, pressedScale = 0.98f)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsIconPlate(icon = icon, interactionSource = interactionSource)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (badgeLabel != null) {
                    CreamInkNewBadge(label = badgeLabel)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = YoruneIcons.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.mutedText,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun SettingsSubScreenScaffold(
    title: String,
    anchorOrder: List<String>,
    targetAnchor: String?,
    onAnchorConsumed: () -> Unit,
    onBack: () -> Unit,
    reducedMotion: Boolean,
    testTag: String,
    bottomPadding: PaddingValues = PaddingValues(bottom = 36.dp),
    content: LazyListScope.(highlightedAnchor: String?) -> Unit
) {
    val colors = LocalYoruneColors.current
    val listState = rememberLazyListState()
    val showTopDivider by remember(listState) {
        derivedStateOf { listState.canScrollBackward }
    }
    var highlightedAnchor by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(targetAnchor, anchorOrder) {
        if (targetAnchor != null) {
            val idx = anchorOrder.indexOf(targetAnchor)
            if (idx >= 0) {
                if (reducedMotion) {
                    listState.scrollToItem(idx)
                } else {
                    listState.animateScrollToItem(idx)
                }
                highlightedAnchor = targetAnchor
                onAnchorConsumed()
                delay(2200L)
                if (highlightedAnchor == targetAnchor) {
                    highlightedAnchor = null
                }
            } else {
                onAnchorConsumed()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag(testTag)
    ) {
        // Sub-screen Top Bar: Back button, large title, Cream Ink brush stroke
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
                    modifier = Modifier.testTag("settings_subscreen_back_button")
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = colors.onBackground,
                        maxLines = 2,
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
                start = 24.dp,
                end = 24.dp,
                top = 8.dp,
                bottom = bottomPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            content(highlightedAnchor)
        }
    }
}

@Composable
fun SettingsSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    highlighted: Boolean = false,
    isCollapsible: Boolean = false,
    isExpanded: Boolean = true,
    onToggleExpanded: (() -> Unit)? = null,
    collapsedSummary: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val cs = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(extras.cardRadius)
    val containerColor by animateColorAsState(
        targetValue = if (highlighted) cs.primaryContainer else colors.cardSurface,
        animationSpec = tween(durationMillis = if (extras.reducedMotion) 0 else 280),
        label = "settings_card_highlight_container"
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = if (extras.reducedMotion) 0 else 220),
        label = "settings_card_chevron_rotation"
    )

    val effectiveExpanded = !isCollapsible || isExpanded
    val headerModifier = if (isCollapsible && onToggleExpanded != null) {
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onToggleExpanded)
            .padding(horizontal = 4.dp, vertical = 6.dp)
    } else {
        Modifier.fillMaxWidth()
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = cardShape,
        color = containerColor,
        contentColor = colors.onSurface,
        border = creamInkCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isCollapsible) {
                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    } else {
                        Modifier.padding(16.dp)
                    }
                )
        ) {
            Row(
                modifier = headerModifier,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    CreamInkBrushStroke(width = 32.dp, height = 3.dp)
                    val shownSubtitle = if (isCollapsible && !effectiveExpanded && !collapsedSummary.isNullOrBlank()) {
                        collapsedSummary
                    } else {
                        subtitle
                    }
                    if (!shownSubtitle.isNullOrBlank()) {
                        Text(
                            text = shownSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mutedText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                        )
                    }
                }
                if (isCollapsible) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = YoruneIcons.KeyboardArrowDown,
                        contentDescription = if (effectiveExpanded) "Collapse section" else "Expand section",
                        tint = colors.mutedText,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { rotationZ = chevronRotation }
                    )
                }
            }
            if (isCollapsible) {
                AnimatedVisibility(
                    visible = effectiveExpanded,
                    enter = if (extras.reducedMotion) fadeIn(tween(1))
                    else expandVertically(tween(220)) + fadeIn(tween(180)),
                    exit = if (extras.reducedMotion) fadeOut(tween(1))
                    else shrinkVertically(tween(200)) + fadeOut(tween(140))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = content
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )
            }
        }
    }
}

/**
 * Compact single-line picker row displaying the label, current selection in a subtle Cream Ink
 * pill badge, and a trailing chevron. Tapping opens a rounded Cream Ink [ModalBottomSheet].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SettingsPickerRow(
    title: String,
    options: List<T>,
    selected: T,
    labelProvider: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    optionTestTag: ((T) -> String)? = null,
    isNew: Boolean = false
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val cs = MaterialTheme.colorScheme
    var showSheet by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .yorunePressScale(interactionSource, pressedScale = 0.985f)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = { showSheet = true }
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isNew) {
                    CreamInkNewBadge()
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = creamInkTonalPlateColor(onCard = true),
            border = creamInkCardBorder()
        ) {
            Text(
                text = labelProvider(selected),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.mutedText,
            modifier = Modifier.size(18.dp)
        )
    }

    if (showSheet) {
        val sheetShape = RoundedCornerShape(topStart = extras.modalRadius, topEnd = extras.modalRadius)
        ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            shape = sheetShape,
            containerColor = colors.cardSurface,
            contentColor = colors.onSurface,
            scrimColor = colors.scrim,
            dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outlineSubtle) }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedText,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(options, key = { idx, _ -> idx }) { _, option ->
                        val isSelected = option == selected
                        val rowShape = RoundedCornerShape(14.dp)
                        Surface(
                            shape = rowShape,
                            color = if (isSelected) cs.primary.copy(alpha = 0.12f) else Color.Transparent,
                            border = if (isSelected) BorderStroke(1.dp, cs.primary.copy(alpha = 0.35f)) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (optionTestTag != null) Modifier.testTag(optionTestTag(option)) else Modifier)
                                .clip(rowShape)
                                .clickable {
                                    onSelect(option)
                                    showSheet = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = null,
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = cs.primary,
                                        unselectedColor = colors.mutedText
                                    )
                                )
                                Text(
                                    text = labelProvider(option),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (isSelected) cs.primary else colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = LocalYoruneColors.current.outlineSubtle
    )
}

@Composable
fun CreamInkNewBadge(
    modifier: Modifier = Modifier,
    label: String = "New"
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        shape = CircleShape,
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    switchTestTag: String? = null,
    isNew: Boolean = false
) {
    val colors = LocalYoruneColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .yorunePressScale(interactionSource, pressedScale = 0.98f)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (enabled) colors.onSurface else colors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isNew) {
                    CreamInkNewBadge()
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = yoruneSwitchColors(),
            modifier = if (switchTestTag != null) Modifier.testTag(switchTestTag) else Modifier
        )
    }
}

@Composable
fun SettingsSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    steps: Int = 0,
    enabled: Boolean = true,
    sliderTestTag: String? = null
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (enabled) colors.onSurface else colors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                color = cs.primaryContainer,
                contentColor = cs.onPrimaryContainer,
                shape = RoundedCornerShape(extras.smallRadius)
            ) {
                Text(
                    text = valueLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            colors = yoruneSliderColors(),
            modifier = if (sliderTestTag != null) Modifier.fillMaxWidth().testTag(sliderTestTag) else Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> SettingsChoiceChipsRow(
    title: String,
    options: List<T>,
    selected: T,
    labelProvider: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    chipTestTag: ((T) -> String)? = null
) {
    val colors = LocalYoruneColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) colors.onSurface else colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                val tag = chipTestTag?.invoke(option)
                val chipInteractionSource = remember(option) { MutableInteractionSource() }
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelect(option) },
                    enabled = enabled,
                    label = {
                        Text(
                            text = labelProvider(option),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    interactionSource = chipInteractionSource,
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneFilterChipColors(),
                    border = yoruneFilterChipBorder(selected = isSelected),
                    modifier = Modifier
                        .heightIn(min = CreamInkChipMinHeight)
                        .yorunePressScale(chipInteractionSource, pressedScale = 0.96f, enabled = enabled)
                        .let { if (tag != null) it.testTag(tag) else it }
                )
            }
        }
    }
}

@Composable
fun SettingsNavigationRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingText: String? = null
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val cs = MaterialTheme.colorScheme
    val rowShape = RoundedCornerShape(extras.smallRadius)
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .yorunePressScale(interactionSource, pressedScale = 0.98f)
            .clip(rowShape)
            .background(creamInkTonalPlateColor(onCard = true))
            .border(1.dp, colors.outlineSubtle, rowShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = cs.primary,
            modifier = Modifier
                .size(20.dp)
                .yoruneIconMotion(interactionSource, YoruneIconMotion.BOUNCE)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!trailingText.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium,
                color = colors.mutedText,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(end = 4.dp)
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = YoruneIcons.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.mutedText,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun SettingsInfoRow(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    val colors = LocalYoruneColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = colors.accent,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SettingsResetCard(
    buttonLabel: String,
    description: String,
    onResetClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    SettingsSectionCard(
        title = "Reset",
        subtitle = description,
        highlighted = highlighted,
        modifier = modifier
    ) {
        OutlinedButton(
            onClick = onResetClick,
            shape = RoundedCornerShape(999.dp),
            colors = yoruneOutlinedButtonColors(),
            border = yoruneOutlinedButtonBorder(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag(testTag)
        ) {
            Icon(
                imageVector = YoruneIcons.Restore,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            CreamInkButtonLabel(buttonLabel)
        }
    }
}

@Composable
fun DurationWheelPickerDialog(
    title: String,
    currentMinutes: Int,
    currentSeconds: Int,
    minutesRange: IntRange = 0..999,
    secondsRange: IntRange = 0..59,
    minutesUnitLabel: String = "min",
    secondsUnitLabel: String = "sec",
    onConfirm: (minutes: Int, seconds: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val scope = rememberCoroutineScope()

    val minuteValues = remember(minutesRange) { minutesRange.toList() }
    val secondValues = remember(secondsRange) { secondsRange.toList() }
    val initialMin = currentMinutes.coerceIn(minutesRange)
    val initialSec = currentSeconds.coerceIn(secondsRange)

    var selectedMinutes by remember { mutableIntStateOf(initialMin) }
    var selectedSeconds by remember { mutableIntStateOf(initialSec) }
    var minutesInput by remember { mutableStateOf(initialMin.toString()) }
    var secondsInput by remember { mutableStateOf(initialSec.toString()) }

    val minListState = rememberLazyListState(
        initialFirstVisibleItemIndex = minuteValues.indexOf(initialMin).coerceAtLeast(0)
    )
    val secListState = rememberLazyListState(
        initialFirstVisibleItemIndex = secondValues.indexOf(initialSec).coerceAtLeast(0)
    )

    val dialogShape = RoundedCornerShape(extras.modalRadius)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.creamInkModalEdgeBorder(dialogShape),
        shape = dialogShape,
        containerColor = colors.cardSurface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurface,
        title = {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DurationNumberWheel(
                        values = minuteValues,
                        listState = minListState,
                        selectedValue = selectedMinutes,
                        unitLabel = minutesUnitLabel,
                        onValueChanged = { next ->
                            selectedMinutes = next
                            minutesInput = next.toString()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("duration_wheel_minutes_list")
                    )
                    DurationNumberWheel(
                        values = secondValues,
                        listState = secListState,
                        selectedValue = selectedSeconds,
                        unitLabel = secondsUnitLabel,
                        onValueChanged = { next ->
                            selectedSeconds = next
                            secondsInput = next.toString()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("duration_wheel_seconds_list")
                    )
                }

                Text(
                    text = "0 $minutesUnitLabel 0 $secondsUnitLabel = nothing is hidden",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CreamInkTextField(
                        value = minutesInput,
                        onValueChange = { raw ->
                            if (raw.isEmpty()) {
                                minutesInput = ""
                            } else {
                                val parsed = raw.toIntOrNull()
                                if (parsed != null && parsed in minutesRange) {
                                    minutesInput = raw
                                    selectedMinutes = parsed
                                    val targetIndex = (parsed - minutesRange.first).coerceIn(0, minuteValues.lastIndex)
                                    scope.launch { minListState.animateScrollToItem(targetIndex) }
                                }
                            }
                        },
                        label = { Text(minutesUnitLabel) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("duration_wheel_minutes_input")
                    )
                    CreamInkTextField(
                        value = secondsInput,
                        onValueChange = { raw ->
                            if (raw.isEmpty()) {
                                secondsInput = ""
                            } else {
                                val parsed = raw.toIntOrNull()
                                if (parsed != null && parsed in secondsRange) {
                                    secondsInput = raw
                                    selectedSeconds = parsed
                                    val targetIndex = (parsed - secondsRange.first).coerceIn(0, secondValues.lastIndex)
                                    scope.launch { secListState.animateScrollToItem(targetIndex) }
                                }
                            }
                        },
                        label = { Text(secondsUnitLabel) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("duration_wheel_seconds_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                shape = RoundedCornerShape(999.dp),
                colors = yoruneButtonColors(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("duration_wheel_save_btn"),
                onClick = { onConfirm(selectedMinutes, selectedSeconds) }
            ) {
                CreamInkButtonLabel("Save")
            }
        },
        dismissButton = {
            TextButton(
                colors = yoruneTextButtonColors(),
                onClick = onDismiss
            ) {
                CreamInkButtonLabel("Cancel")
            }
        }
    )
}

@Composable
private fun DurationNumberWheel(
    values: List<Int>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    selectedValue: Int,
    unitLabel: String,
    onValueChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val itemHeight = 42.dp

    val centeredIndex by remember(listState, values.size) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
            layoutInfo.visibleItemsInfo.minByOrNull { item ->
                abs((item.offset + item.size / 2) - viewportCenter)
            }?.index ?: 0
        }
    }

    var hasInitializedHaptic by remember { mutableStateOf(false) }
    LaunchedEffect(centeredIndex) {
        val nextValue = values.getOrNull(centeredIndex) ?: return@LaunchedEffect
        if (!hasInitializedHaptic) {
            hasInitializedHaptic = true
            return@LaunchedEffect
        }
        if (nextValue != selectedValue) {
            onValueChanged(nextValue)
            performCreamInkLightHaptic(view, enabled = extras.hapticFeedback)
        }
    }

    Box(
        modifier = modifier.height(itemHeight * 5),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(itemHeight)
                .clip(RoundedCornerShape(extras.smallRadius))
                .background(creamInkTonalPlateColor(onCard = true))
                .border(1.dp, colors.outlineSubtle, RoundedCornerShape(extras.smallRadius))
        )
        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = itemHeight * 2),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(
                items = values,
                key = { _, value -> value }
            ) { index, value ->
                val distance = abs(index - centeredIndex)
                val isCentered = distance == 0
                val targetAlpha = when (distance) {
                    0 -> 1f
                    1 -> 0.58f
                    else -> 0.28f
                }
                val targetScale = when (distance) {
                    0 -> 1f
                    1 -> 0.86f
                    else -> 0.74f
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { scope.launch { listState.animateScrollToItem(index) } }
                        )
                        .graphicsLayer {
                            alpha = targetAlpha
                            scaleX = targetScale
                            scaleY = targetScale
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isCentered && unitLabel.isNotBlank()) "$value $unitLabel" else "$value",
                        style = if (isCentered) {
                            MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp)
                        },
                        color = if (isCentered) MaterialTheme.colorScheme.primary else colors.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
