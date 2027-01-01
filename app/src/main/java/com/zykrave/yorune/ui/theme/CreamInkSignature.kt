package com.zykrave.yorune.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zykrave.yorune.R

/**
 * Cream Ink signature tapered calligraphy brush stroke (solid accent fill, no gradient).
 * Used strictly once per section: under the active nav item, under every page title,
 * and under every section header on Home, Playlists, and Settings sub-screens.
 */
@Composable
fun CreamInkBrushStroke(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    width: Dp = 44.dp,
    height: Dp = 4.dp
) {
    Box(
        modifier = modifier
            .size(width = width, height = height)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val path = Path().apply {
                    moveTo(0f, h * 0.72f)
                    cubicTo(
                        w * 0.25f, h * 0.15f,
                        w * 0.72f, h * 0.05f,
                        w, h * 0.35f
                    )
                    cubicTo(
                        w * 0.76f, h * 0.85f,
                        w * 0.28f, h * 0.98f,
                        0f, h * 0.72f
                    )
                    close()
                }
                onDrawBehind {
                    drawPath(
                        path = path,
                        color = color,
                        style = Fill
                    )
                }
            }
    )
}

/**
 * Cream Ink tonal squircle icon plate with a guaranteed 48dp touch target and 20dp line icon.
 * Used consistently for Search, Settings, Back, Share, and key action plates.
 */
@Composable
fun CreamInkTopBarIconPlate(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onCard: Boolean = false,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    containerColor: Color = creamInkTonalPlateColor(onCard = onCard),
    cornerRadius: Dp = LocalYoruneExtras.current.smallRadius,
    motion: YoruneIconMotion = YoruneIconMotion.NONE
) {
    val plateShape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .yorunePressScale(interactionSource)
            .size(48.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(plateShape)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier
                    .size(20.dp)
                    .yoruneIconMotion(interactionSource, motion)
            )
        }
    }
}

/**
 * Standard Back button on a Cream Ink tonal squircle plate (12dp radius, 48dp touch target, 20dp icon).
 */
@Composable
fun CreamInkBackIconPlate(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = stringResource(id = R.string.cd_back),
    onCard: Boolean = false,
    icon: ImageVector = YoruneIcons.ArrowBack,
    motion: YoruneIconMotion = YoruneIconMotion.NUDGE_LEFT
) {
    CreamInkTopBarIconPlate(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
        onCard = onCard,
        motion = motion
    )
}

/**
 * Main Play/Pause button on a Cream Ink tonal squircle plate (14dp radius, >= 48dp touch target)
 * using the permitted solid [YoruneIcons.PlaySolid] / [YoruneIcons.PauseSolid] glyph.
 */
@Composable
fun CreamInkPlayIconPlate(
    isPlaying: Boolean,
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    plateSize: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    cornerRadius: Dp = 14.dp,
    onCard: Boolean = false,
    emphasized: Boolean = false
) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(cornerRadius)
    val bgColor = if (emphasized) cs.primary.copy(alpha = 0.20f) else creamInkTonalPlateColor(onCard = onCard)
    val borderMod = if (emphasized) Modifier.border(1.5.dp, cs.primary, shape) else Modifier
    val touchSize = plateSize.coerceAtLeast(48.dp)
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(touchSize)
            .yorunePressScale(interactionSource, pressedScale = 0.94f)
            .clip(shape)
            .background(bgColor)
            .then(borderMod)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
                role = Role.Button
            )
            .semantics {
                this.contentDescription = contentDescription
                this.role = Role.Button
            },
        contentAlignment = Alignment.Center
    ) {
        YoruneAnimatedPlayPauseIcon(
            isPlaying = isPlaying,
            tint = cs.primary,
            contentDescription = null,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Plain line-style icon button (24dp icon, 48dp touch target, no plate).
 * Used consistently for Refresh, View Toggle, Sort, and Overflow across every screen.
 */
@Composable
fun CreamInkPlainIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    motion: YoruneIconMotion = YoruneIconMotion.NONE,
    continuousSpin: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = modifier
            .yorunePressScale(interactionSource)
            .size(48.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .size(24.dp)
                .yoruneIconMotion(interactionSource, motion, continuousSpin = continuousSpin)
        )
    }
}

/**
 * Action descriptor for [CreamInkSegmentedIconBar].
 */
data class CreamInkSegmentedIconItem(
    val icon: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val tint: Color? = null,
    val motion: YoruneIconMotion = YoruneIconMotion.NONE,
    val continuousSpin: Boolean = false,
    val testTag: String? = null,
    val overlayContent: (@Composable () -> Unit)? = null
)

/**
 * Connected segmented pill bar for top-right header action icons.
 *
 * Matches [CreamInkSegmentedButtonBar]'s Cream Ink visual language with compact sizing
 * so up to 5 icons (e.g., Sort, Refresh, View toggle, Search, Settings) fit comfortably
 * alongside collapsing page titles on narrow phones.
 *
 * - Outer corners are fully rounded ([outerRadius]); inner adjacent corners are tighter ([innerRadius]).
 * - Single-item groups round all 4 corners to [outerRadius].
 * - Optional [CreamInkSegmentedIconItem.overlayContent] anchors dropdown menus directly to a segment.
 */
@Composable
fun CreamInkSegmentedIconBar(
    items: List<CreamInkSegmentedIconItem>,
    modifier: Modifier = Modifier,
    outerRadius: Dp = 20.dp,
    innerRadius: Dp = 7.dp,
    horizontalSpacing: Dp = 2.dp,
    segmentSize: Dp = 38.dp,
    onCard: Boolean = false,
    containerColorOverride: Color? = null,
    borderOverride: BorderStroke? = creamInkCardBorder()
) {
    if (items.isEmpty()) return

    val cs = MaterialTheme.colorScheme
    val count = items.size
    val containerColor = containerColorOverride ?: creamInkTonalPlateColor(onCard = onCard)
    val border = borderOverride

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val shape = segmentedButtonShape(
                index = index,
                count = count,
                outerRadius = outerRadius,
                innerRadius = innerRadius
            )
            val iconTint = when {
                !item.enabled -> cs.onSurfaceVariant.copy(alpha = 0.45f)
                item.tint != null -> item.tint
                else -> cs.onSurface
            }
            val interactionSource = remember { MutableInteractionSource() }

            Box {
                Surface(
                    shape = shape,
                    color = containerColor,
                    contentColor = iconTint,
                    border = border,
                    modifier = Modifier
                        .size(segmentSize)
                        .yorunePressScale(interactionSource, pressedScale = 0.94f)
                        .clip(shape)
                        .then(if (item.testTag != null) Modifier.testTag(item.testTag) else Modifier)
                        .clickable(
                            enabled = item.enabled,
                            role = Role.Button,
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            onClick = item.onClick
                        )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.contentDescription,
                            tint = iconTint,
                            modifier = Modifier
                                .size(20.dp)
                                .yoruneIconMotion(
                                    interactionSource = interactionSource,
                                    motion = item.motion,
                                    continuousSpin = item.continuousSpin
                                )
                        )
                    }
                }
                item.overlayContent?.invoke()
            }
        }
    }
}

/**
 * Standard top-right action pair for main tabs using [CreamInkSegmentedIconBar].
 * Right-to-left order: Settings gear on the far right, Search immediately to its left.
 */
@Composable
fun CreamInkTopBarSearchAndSettingsActions(
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    searchContentDescription: String = stringResource(id = R.string.cd_search),
    settingsContentDescription: String = stringResource(id = R.string.cd_settings),
    searchTestTag: String = "top_bar_search_button",
    settingsTestTag: String = "top_bar_settings_button",
    modifier: Modifier = Modifier
) {
    CreamInkSegmentedIconBar(
        items = listOf(
            CreamInkSegmentedIconItem(
                icon = YoruneIcons.Search,
                contentDescription = searchContentDescription,
                onClick = onOpenSearch,
                motion = YoruneIconMotion.TILT,
                testTag = searchTestTag
            ),
            CreamInkSegmentedIconItem(
                icon = YoruneIcons.Settings,
                contentDescription = settingsContentDescription,
                onClick = onOpenSettings,
                motion = YoruneIconMotion.GEAR,
                testTag = settingsTestTag
            )
        ),
        modifier = modifier
    )
}

object CreamInkCollapsingTopBarDefaults {
    val CompactBarHeight: Dp = 56.dp
    val ExpandedDropHeight: Dp = 48.dp
    val ExpandedTotalHeight: Dp = CompactBarHeight + ExpandedDropHeight
    val PinnedSubContentHeight: Dp = 52.dp
    val CollapseRange: Dp = 72.dp
}

/**
 * Computes a normalized collapse fraction in [0f, 1f] for a [LazyListState].
 * Call strictly inside `Modifier.graphicsLayer {}` so scrolling triggers zero recompositions.
 */
fun LazyListState.collapsingTopBarFraction(collapseRangePx: Float): Float {
    if (collapseRangePx <= 0f) return 0f
    return if (firstVisibleItemIndex > 0) 1f
    else (firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
}

/**
 * Computes a normalized collapse fraction in [0f, 1f] for a [LazyGridState].
 * Call strictly inside `Modifier.graphicsLayer {}` so scrolling triggers zero recompositions.
 */
fun LazyGridState.collapsingTopBarFraction(collapseRangePx: Float): Float {
    if (collapseRangePx <= 0f) return 0f
    return if (firstVisibleItemIndex > 0) 1f
    else (firstVisibleItemScrollOffset / collapseRangePx).coerceIn(0f, 1f)
}

/**
 * Large Headline collapsing top bar for Home, Music, Videos, and Playlists.
 *
 * Uses `Modifier.graphicsLayer` exclusively for the collapse transition (zero layout passes
 * or recompositions per scroll frame) so list/grid scrolling and [NavBarVisibility] hide-on-scroll
 * remain 60fps smooth. Action plates remain pinned on the right, and the signature
 * [CreamInkBrushStroke] moves smoothly beneath the title.
 */
@Composable
fun CreamInkCollapsingTopBar(
    title: String,
    collapseFraction: () -> Float,
    modifier: Modifier = Modifier,
    leadingContent: (@Composable () -> Unit)? = null,
    showTitleSparkle: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    pinnedSubContent: (@Composable () -> Unit)? = null
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val topBarMotionOn = extras.motionTopBarOn
    val shadowsEnabled = extras.enableShadows
    val density = LocalDensity.current
    val expandedDropPx = with(density) { CreamInkCollapsingTopBarDefaults.ExpandedDropHeight.toPx() }

    val collapsedShadowLiftModifier = if (topBarMotionOn && shadowsEnabled) {
        Modifier.graphicsLayer {
            val f = collapseFraction().coerceIn(0f, 1f)
            shadowElevation = 4.dp.toPx() * f
            shape = RectangleShape
            clip = false
            ambientShadowColor = colors.shadowTint
            spotShadowColor = colors.shadowTint
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
    ) {
        // Status bar + compact header backdrop that cross-fades cleanly as content scrolls underneath
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background)
                .statusBarsPadding()
                .height(CreamInkCollapsingTopBarDefaults.CompactBarHeight)
        )
        Box(
            modifier = Modifier
                .then(if (pinnedSubContent == null) collapsedShadowLiftModifier else Modifier)
                .fillMaxWidth()
                .graphicsLayer { alpha = collapseFraction().coerceIn(0f, 1f) }
                .background(colors.background)
                .statusBarsPadding()
                .height(CreamInkCollapsingTopBarDefaults.CompactBarHeight)
        ) {
            if (pinnedSubContent == null) {
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    thickness = 1.dp,
                    color = colors.outlineSubtle
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            // Expanded drop backdrop (fades out as title glides up into compact row)
            Box(
                modifier = Modifier
                    .padding(top = CreamInkCollapsingTopBarDefaults.CompactBarHeight)
                    .fillMaxWidth()
                    .height(CreamInkCollapsingTopBarDefaults.ExpandedDropHeight)
                    .graphicsLayer {
                        val f = collapseFraction().coerceIn(0f, 1f)
                        alpha = (1f - f).coerceIn(0f, 1f)
                    }
                    .background(colors.background)
            )

            // Pinned right-hand action icons (stationary at top-end, zero jitter)
            Row(
                modifier = Modifier
                    .then(
                        if (topBarMotionOn) {
                            Modifier.graphicsLayer {
                                val f = collapseFraction().coerceIn(0f, 1f)
                                val scale = 1f - 0.10f * f
                                scaleX = scale
                                scaleY = scale
                                transformOrigin = TransformOrigin(1f, 0.5f)
                                translationY = -2.dp.toPx() * f
                            }
                        } else {
                            Modifier
                        }
                    )
                    .fillMaxWidth()
                    .height(CreamInkCollapsingTopBarDefaults.CompactBarHeight)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                content = actions
            )

            // Large Headline + Brush Stroke that smoothly glides & scales up into the compact bar via graphicsLayer
            Row(
                modifier = Modifier
                    .then(
                        if (topBarMotionOn) {
                            Modifier.graphicsLayer {
                                val f = collapseFraction().coerceIn(0f, 1f)
                                alpha = when {
                                    f <= 0.25f -> 1f - 0.08f * (f / 0.25f)
                                    f < 0.60f -> 0.92f + 0.08f * ((f - 0.25f) / 0.35f)
                                    else -> 1f
                                }
                                translationY = -1.dp.toPx() * f
                            }
                        } else {
                            Modifier
                        }
                    )
                    .fillMaxWidth()
                    .heightIn(min = CreamInkCollapsingTopBarDefaults.CompactBarHeight)
                    .padding(start = 24.dp, end = 108.dp)
                    .graphicsLayer {
                        val f = collapseFraction().coerceIn(0f, 1f)
                        val scale = 1f - (0.28f * f)
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        translationY = expandedDropPx * (1f - f)
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (leadingContent != null) {
                    leadingContent()
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Column(verticalArrangement = Arrangement.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineLarge,
                            color = colors.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (showTitleSparkle) {
                            Spacer(modifier = Modifier.width(6.dp))
                            CreamInkSparkleMark(size = 12.dp)
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    CreamInkBrushStroke(width = 40.dp, height = 4.dp)
                }
            }

            // Optional pinned chip row that glides seamlessly upward via graphicsLayer (no layout pass)
            if (pinnedSubContent != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = CreamInkCollapsingTopBarDefaults.CompactBarHeight)
                        .graphicsLayer {
                            val f = collapseFraction().coerceIn(0f, 1f)
                            translationY = expandedDropPx * (1f - f)
                        }
                        .then(collapsedShadowLiftModifier)
                        .background(colors.background)
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (topBarMotionOn) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        val f = collapseFraction().coerceIn(0f, 1f)
                                        val t = ((f - 0.85f) / 0.15f).coerceIn(0f, 1f)
                                        val scale = 1f - 0.02f * t
                                        scaleX = scale
                                        scaleY = scale
                                        alpha = 1f - 0.04f * t
                                    }
                            ) {
                                pinnedSubContent()
                            }
                        } else {
                            pinnedSubContent()
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.graphicsLayer {
                            val f = collapseFraction().coerceIn(0f, 1f)
                            alpha = if (f > 0.01f) f else 0f
                        },
                        thickness = 1.dp,
                        color = colors.outlineSubtle
                    )
                }
            }
        }
    }
}

/**
 * Scroll-aware 1dp outlineSubtle bottom divider for static top app bars.
 * Hidden at the top of the list, visible once content scrolls underneath.
 */
@Composable
fun CreamInkScrollDivider(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .graphicsLayer { alpha = if (visible) 1f else 0f }
            .background(colors.outlineSubtle)
    )
}

/**
 * Standard uniform minimum height for filter chips across all chip rows.
 */
val CreamInkChipMinHeight: Dp = 36.dp

/**
 * Single-line button label that never wraps onto two lines.
 */
@Composable
fun CreamInkButtonLabel(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.labelLarge
) {
    Text(
        text = text,
        style = style,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/**
 * Places two buttons side-by-side when both single-line labels fit comfortably within the
 * available width, and stacks them vertically at full width otherwise so labels never wrap.
 */
@Composable
fun CreamInkAdaptiveButtonRow(
    primaryButton: @Composable () -> Unit,
    secondaryButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 10.dp,
    verticalSpacing: Dp = 10.dp
) {
    val density = LocalDensity.current
    val hGapPx = with(density) { horizontalSpacing.roundToPx() }
    val vGapPx = with(density) { verticalSpacing.roundToPx() }
    Layout(
        content = {
            primaryButton()
            secondaryButton()
        },
        modifier = modifier.fillMaxWidth()
    ) { measurables, constraints ->
        val maxW = constraints.maxWidth
        val first = measurables[0]
        val second = measurables[1]
        val naturalW1 = first.maxIntrinsicWidth(constraints.maxHeight)
        val naturalW2 = second.maxIntrinsicWidth(constraints.maxHeight)
        val fitsSideBySide = maxW != Constraints.Infinity &&
            (naturalW1 + hGapPx + naturalW2 <= maxW)

        if (fitsSideBySide) {
            val halfW = ((maxW - hGapPx) / 2).coerceAtLeast(0)
            val (w1, w2) = if (naturalW1 <= halfW && naturalW2 <= halfW) {
                halfW to (maxW - hGapPx - halfW)
            } else {
                val extra = (maxW - hGapPx - naturalW1 - naturalW2).coerceAtLeast(0)
                val alloc1 = naturalW1 + extra / 2
                alloc1 to (maxW - hGapPx - alloc1)
            }
            val p1 = first.measure(constraints.copy(minWidth = w1, maxWidth = w1))
            val p2 = second.measure(constraints.copy(minWidth = w2, maxWidth = w2))
            val rowH = maxOf(p1.height, p2.height)
            layout(maxW, rowH) {
                p1.placeRelative(0, (rowH - p1.height) / 2)
                p2.placeRelative(w1 + hGapPx, (rowH - p2.height) / 2)
            }
        } else {
            val fullConstraints = if (maxW != Constraints.Infinity) {
                constraints.copy(minWidth = maxW, maxWidth = maxW)
            } else {
                constraints
            }
            val p1 = first.measure(fullConstraints)
            val p2 = second.measure(fullConstraints)
            val totalH = p1.height + vGapPx + p2.height
            val outW = if (maxW != Constraints.Infinity) maxW else maxOf(p1.width, p2.width)
            layout(outW, totalH) {
                p1.placeRelative(0, 0)
                p2.placeRelative(0, p1.height + vGapPx)
            }
        }
    }
}

/**
 * Action descriptor for [CreamInkSegmentedButtonBar].
 */
data class CreamInkSegmentedButtonItem(
    val label: String,
    val onClick: () -> Unit,
    val icon: ImageVector? = null,
    val isPrimary: Boolean = false,
    val enabled: Boolean = true,
    val testTag: String? = null
)

/**
 * Material 3 expressive connected pill action bar styled for Cream Ink.
 *
 * - Outer corners are fully rounded ([outerRadius]) and inner adjacent corners are tighter
 *   ([innerRadius]), separated by [horizontalSpacing] (default 3.dp).
 * - If only 1 item is provided, all 4 corners are fully rounded.
 * - Primary items use high-contrast `onBackground` fill with `background` content.
 * - Secondary items use a subtle tonal plate fill with `onSurface` content and a 1.dp hairline border.
 * - Adaptively falls back to full-width stacked pill buttons ([verticalSpacing] = 8.dp) when
 *   narrow widths or large font scales prevent a comfortable single-row fit.
 */
@Composable
fun CreamInkSegmentedButtonBar(
    items: List<CreamInkSegmentedButtonItem>,
    modifier: Modifier = Modifier,
    outerRadius: Dp = 24.dp,
    innerRadius: Dp = 7.dp,
    horizontalSpacing: Dp = 3.dp,
    verticalSpacing: Dp = 8.dp,
    minHeight: Dp = 48.dp,
    onCard: Boolean = false,
    fillMaxWidth: Boolean = true,
    horizontalPadding: Dp = 16.dp
) {
    if (items.isEmpty()) return

    val density = LocalDensity.current
    val hGapPx = with(density) { horizontalSpacing.roundToPx() }
    val vGapPx = with(density) { verticalSpacing.roundToPx() }

    SubcomposeLayout(modifier = if (fillMaxWidth) modifier.fillMaxWidth() else modifier) { constraints ->
        val maxW = constraints.maxWidth
        val count = items.size

        // Subcompose horizontal variant first to measure exact natural single-line widths.
        val horizontalMeasurables = subcompose("segmented_horizontal") {
            items.forEachIndexed { index, item ->
                val shape = segmentedButtonShape(
                    index = index,
                    count = count,
                    outerRadius = outerRadius,
                    innerRadius = innerRadius
                )
                CreamInkSegmentedButtonSegment(
                    item = item,
                    shape = shape,
                    minHeight = minHeight,
                    onCard = onCard,
                    horizontalPadding = horizontalPadding
                )
            }
        }

        val naturalWidths = horizontalMeasurables.map { it.maxIntrinsicWidth(constraints.maxHeight) }
        val totalGapPx = hGapPx * (count - 1).coerceAtLeast(0)
        val totalNaturalPx = naturalWidths.sum() + totalGapPx
        val fitsSideBySide = count == 1 || (maxW != Constraints.Infinity && totalNaturalPx <= maxW)

        if (fitsSideBySide) {
            val widths = if (!fillMaxWidth || maxW == Constraints.Infinity || count == 1) {
                if (!fillMaxWidth || maxW == Constraints.Infinity) naturalWidths else listOf(maxW)
            } else {
                val availableForItems = (maxW - totalGapPx).coerceAtLeast(0)
                val equalShare = availableForItems / count
                if (naturalWidths.all { it <= equalShare }) {
                    List(count) { i ->
                        if (i == count - 1) availableForItems - equalShare * (count - 1) else equalShare
                    }
                } else {
                    val slack = (availableForItems - naturalWidths.sum()).coerceAtLeast(0)
                    val perItemSlack = slack / count
                    var allocated = 0
                    List(count) { i ->
                        val w = if (i == count - 1) {
                            (availableForItems - allocated).coerceAtLeast(naturalWidths[i])
                        } else {
                            naturalWidths[i] + perItemSlack
                        }
                        allocated += w
                        w
                    }
                }
            }

            val placeables = horizontalMeasurables.mapIndexed { i, measurable ->
                measurable.measure(constraints.copy(minWidth = widths[i], maxWidth = widths[i]))
            }
            val rowH = placeables.maxOf { it.height }
            val outW = if (fillMaxWidth && maxW != Constraints.Infinity) maxW else totalNaturalPx
            layout(outW, rowH) {
                var x = 0
                placeables.forEach { p ->
                    p.placeRelative(x, (rowH - p.height) / 2)
                    x += p.width + hGapPx
                }
            }
        } else {
            val stackedShape = RoundedCornerShape(outerRadius)
            val stackedMeasurables = subcompose("segmented_stacked") {
                items.forEach { item ->
                    CreamInkSegmentedButtonSegment(
                        item = item,
                        shape = stackedShape,
                        minHeight = minHeight,
                        onCard = onCard,
                        horizontalPadding = horizontalPadding
                    )
                }
            }
            val fullConstraints = if (maxW != Constraints.Infinity) {
                constraints.copy(minWidth = maxW, maxWidth = maxW)
            } else {
                constraints
            }
            val placeables = stackedMeasurables.map { it.measure(fullConstraints) }
            val totalH = placeables.sumOf { it.height } + vGapPx * (placeables.size - 1).coerceAtLeast(0)
            val outW = if (maxW != Constraints.Infinity) maxW else placeables.maxOf { it.width }
            layout(outW, totalH) {
                var y = 0
                placeables.forEach { p ->
                    p.placeRelative(0, y)
                    y += p.height + vGapPx
                }
            }
        }
    }
}

private fun segmentedButtonShape(
    index: Int,
    count: Int,
    outerRadius: Dp,
    innerRadius: Dp
): RoundedCornerShape {
    if (count <= 1) return RoundedCornerShape(outerRadius)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = outerRadius,
            bottomStart = outerRadius,
            topEnd = innerRadius,
            bottomEnd = innerRadius
        )
        count - 1 -> RoundedCornerShape(
            topStart = innerRadius,
            bottomStart = innerRadius,
            topEnd = outerRadius,
            bottomEnd = outerRadius
        )
        else -> RoundedCornerShape(innerRadius)
    }
}

@Composable
private fun CreamInkSegmentedButtonSegment(
    item: CreamInkSegmentedButtonItem,
    shape: RoundedCornerShape,
    minHeight: Dp,
    onCard: Boolean,
    horizontalPadding: Dp = 16.dp
) {
    val cs = MaterialTheme.colorScheme
    val containerColor = when {
        !item.enabled -> cs.surfaceContainerHigh
        item.isPrimary -> cs.onBackground
        else -> creamInkTonalPlateColor(onCard = onCard)
    }
    val contentColor = when {
        !item.enabled -> cs.onSurfaceVariant.copy(alpha = 0.55f)
        item.isPrimary -> cs.background
        else -> cs.onSurface
    }
    val border = if (item.isPrimary) null else creamInkCardBorder()
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = border,
        modifier = Modifier
            .heightIn(min = minHeight)
            .yorunePressScale(interactionSource, pressedScale = 0.97f)
            .clip(shape)
            .then(if (item.testTag != null) Modifier.testTag(item.testTag) else Modifier)
            .clickable(
                enabled = item.enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = item.onClick
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (item.icon != null) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            CreamInkButtonLabel(text = item.label)
        }
    }
}

/**
 * Baseline-aligned title + action header row (without brush stroke).
 * The action label never wraps, and the title ellipsizes first when horizontal space is tight.
 */
@Composable
fun CreamInkBaselineActionRow(
    title: String,
    actionLabel: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.titleMedium,
    titleColor: Color = MaterialTheme.colorScheme.onBackground,
    actionColor: Color = MaterialTheme.colorScheme.primary,
    actionTestTag: String? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = titleStyle,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .alignByBaseline()
        )
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .alignByBaseline()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(999.dp))
                .then(if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier)
                .clickable(onClick = onActionClick, role = Role.Button)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = actionColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Cream Ink section header with single signature brush stroke accent and optional See All button.
 */
@Composable
fun CreamInkSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = 24.dp,
                end = if (actionLabel != null && onActionClick != null) 16.dp else 24.dp,
                top = if (actionLabel != null && onActionClick != null) 2.dp else 8.dp,
                bottom = 8.dp
            )
    ) {
        if (actionLabel != null && onActionClick != null) {
            CreamInkBaselineActionRow(
                title = title,
                actionLabel = actionLabel,
                onActionClick = onActionClick,
                titleStyle = MaterialTheme.typography.titleLarge,
                titleColor = MaterialTheme.colorScheme.onBackground
            )
            CreamInkBrushStroke(width = 36.dp, height = 4.dp)
        } else {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            CreamInkBrushStroke(width = 36.dp, height = 4.dp)
        }
        if (subtitle != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Cream Ink tonal text field: tonal fill, no border when unfocused, and exact 1.5dp accent border
 * only when focused.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreamInkTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    shape: Shape = RoundedCornerShape(LocalYoruneExtras.current.smallRadius)
) {
    val cs = MaterialTheme.colorScheme
    val colors = yoruneTextFieldColors()
    val interactionSource = remember { MutableInteractionSource() }
    val mergedTextStyle = textStyle.merge(TextStyle(color = cs.onSurface))

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = mergedTextStyle,
        cursorBrush = SolidColor(if (isError) cs.error else cs.primary),
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        interactionSource = interactionSource,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        decorationBox = { innerTextField ->
            OutlinedTextFieldDefaults.DecorationBox(
                value = value,
                innerTextField = innerTextField,
                enabled = enabled,
                singleLine = singleLine,
                visualTransformation = visualTransformation,
                interactionSource = interactionSource,
                isError = isError,
                label = label,
                placeholder = placeholder,
                leadingIcon = leadingIcon,
                trailingIcon = trailingIcon,
                supportingText = supportingText,
                colors = colors,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                container = {
                    OutlinedTextFieldDefaults.Container(
                        enabled = enabled,
                        isError = isError,
                        interactionSource = interactionSource,
                        colors = colors,
                        shape = shape,
                        focusedBorderThickness = 1.5.dp,
                        unfocusedBorderThickness = 1.dp
                    )
                }
            )
        }
    )
}

/**
 * Calm tonal skeleton block for loading states (no spinners).
 * Respects reducedMotion by staying calmly static when reducedMotion is enabled.
 */
@Composable
fun CreamInkSkeletonBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = LocalYoruneExtras.current.smallRadius
) {
    val extras = LocalYoruneExtras.current
    val baseColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val staticMode = extras.reducedMotion || extras.isLowPerformance || !extras.enableComplexAnimations
    val alphaState = if (staticMode) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "cream_ink_skeleton")
        transition.animateFloat(
            initialValue = 0.55f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = CreamInkMotion.scaledDurationMs(1050, extras.animationSpeed),
                    easing = LinearEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "skeleton_alpha"
        )
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .graphicsLayer { this.alpha = alphaState?.value ?: 0.85f }
            .background(baseColor)
    )
}

/**
 * Calm tonal skeleton list placeholder shown while media is scanning or loading.
 */
@Composable
fun CreamInkMediaListSkeleton(
    rowCount: Int = 5,
    modifier: Modifier = Modifier
) {
    val extras = LocalYoruneExtras.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        repeat(rowCount) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CreamInkSkeletonBox(
                    modifier = Modifier.size(52.dp),
                    cornerRadius = extras.smallRadius
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CreamInkSkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(14.dp),
                        cornerRadius = 6.dp
                    )
                    CreamInkSkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth(0.42f)
                            .height(11.dp),
                        cornerRadius = 6.dp
                    )
                }
            }
        }
    }
}

/**
 * Cream Ink signature 6dp accent dot (for active navigation plate / playback indicator).
 */
@Composable
fun CreamInkAccentDot(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    Box(
        modifier = modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(color)
    )
}

/**
 * Cream Ink floating toast bar (28dp floating radius, soft warm shadow, no border).
 */
@Composable
fun CreamInkToast(
    message: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val toastShape = RoundedCornerShape(extras.modalRadius)
    val shadowMod = if (extras.enableShadows) {
        Modifier.shadow(
            elevation = 8.dp,
            shape = toastShape,
            ambientColor = colors.shadowTint,
            spotColor = colors.shadowTint
        )
    } else {
        Modifier
    }
    Surface(
        modifier = modifier.then(shadowMod),
        shape = toastShape,
        color = colors.toastSurface,
        contentColor = colors.onToastSurface,
        border = creamInkModalBorder()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = YoruneIcons.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.labelLarge,
                color = colors.onToastSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Cream Ink floating action snackbar (e.g. "Playback stopped" + "Undo") using semantic theme tokens
 * with guaranteed contrast across Cream Light, Charcoal Dark, and AMOLED Black.
 */
@Composable
fun CreamInkActionSnackbar(
    message: String,
    actionLabel: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier,
    actionTestTag: String = "snackbar_action_button"
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val snackbarShape = RoundedCornerShape(extras.modalRadius)
    val actionColor = if (extras.isDark) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.inversePrimary
    }
    val shadowMod = if (extras.enableShadows) {
        Modifier.shadow(
            elevation = 8.dp,
            shape = snackbarShape,
            ambientColor = colors.shadowTint,
            spotColor = colors.shadowTint
        )
    } else {
        Modifier
    }
    Surface(
        modifier = modifier.then(shadowMod),
        shape = snackbarShape,
        color = colors.toastSurface,
        contentColor = colors.onToastSurface,
        border = creamInkModalBorder()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onToastSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = onActionClick,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = actionColor
                ),
                modifier = Modifier.testTag(actionTestTag)
            ) {
                CreamInkButtonLabel(text = actionLabel)
            }
        }
    }
}
