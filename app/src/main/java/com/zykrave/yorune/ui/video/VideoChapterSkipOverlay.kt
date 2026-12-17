package com.zykrave.yorune.ui.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zykrave.yorune.R
import com.zykrave.yorune.ui.theme.CreamInkMotion
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.yoruneIconMotion
import com.zykrave.yorune.ui.theme.yorunePressScale
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal const val SKIP_PILL_COMPACT_DELAY_MS = 6_000L
internal const val SKIP_UNDO_SNACKBAR_DURATION_MS = 5_000L

/**
 * Floating Skip Opening / Ending / Preview / Next Episode pill button and Auto-Skip Undo snackbar.
 *
 * Rendered in its own overlay layer above [VideoControlsOverlay] so:
 * - It stays visible for the entire skippable chapter even when other controls are hidden.
 * - After 6 seconds with controls hidden, it gently shrinks and becomes slightly translucent,
 *   returning smoothly to full size whenever controls are shown.
 * - Showing/hiding never shifts the rest of the video player layout.
 */
@Composable
internal fun VideoChapterSkipOverlay(
    videoUri: String,
    skipPrompt: ActiveSkipPrompt?,
    controlsVisible: Boolean,
    suppressPill: Boolean,
    undoState: AutoSkipUndoState?,
    onSkipClick: (ActiveSkipPrompt) -> Unit,
    onUndoClick: (AutoSkipUndoState) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalYoruneExtras.current
    val safeOverlayInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)

    val pillVisible = skipPrompt != null && !suppressPill
    var lastRenderedPrompt by remember { mutableStateOf<ActiveSkipPrompt?>(null) }
    if (skipPrompt != null) {
        lastRenderedPrompt = skipPrompt
    }

    var lastRenderedUndo by remember { mutableStateOf<AutoSkipUndoState?>(null) }
    if (undoState != null) {
        lastRenderedUndo = undoState
    }

    // Track 6-second idle dim/shrink timer while controls are hidden; reset to full size on show
    val activeChapterKey = if (pillVisible) "${videoUri}_${skipPrompt?.chapter?.index}" else null
    var isCompact by remember(activeChapterKey) { mutableStateOf(false) }

    LaunchedEffect(activeChapterKey, controlsVisible) {
        if (activeChapterKey == null) {
            isCompact = false
        } else if (controlsVisible) {
            isCompact = false
        } else {
            isCompact = false
            delay(SKIP_PILL_COMPACT_DELAY_MS)
            isCompact = true
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(safeOverlayInsets)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Right-aligned pill directly above the seek bar (never shifts any other controls)
        SkipChapterPillSlot(
            visible = pillVisible,
            prompt = lastRenderedPrompt,
            isCompact = isCompact,
            reducedMotion = extras.reducedMotion,
            onSkipClick = {
                val active = skipPrompt ?: return@SkipChapterPillSlot
                onSkipClick(active)
            }
        )

        // Compact auto-skip undo snackbar (bottom-center, non-overlapping with controls or skip pill)
        val density = LocalDensity.current
        val targetLiftPx = with(density) {
            when {
                controlsVisible -> 106.dp.toPx()
                pillVisible -> 60.dp.toPx()
                else -> 0f
            }
        }
        val snackbarLiftPx = animateFloatAsState(
            targetValue = targetLiftPx,
            animationSpec = if (extras.reducedMotion) {
                CreamInkMotion.fadeTween(extras.animationSpeed, 0)
            } else {
                CreamInkMotion.movementSpring(extras.animationSpeed)
            },
            label = "skip_undo_snackbar_lift"
        )

        SkipUndoSnackbarSlot(
            visible = undoState != null && !suppressPill,
            undoState = lastRenderedUndo,
            reducedMotion = extras.reducedMotion,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 36.dp)
                .offset { IntOffset(0, -snackbarLiftPx.value.roundToInt()) },
            onUndoClick = {
                val active = undoState ?: return@SkipUndoSnackbarSlot
                onUndoClick(active)
            }
        )
    }
}

@Composable
private fun BoxScope.SkipChapterPillSlot(
    visible: Boolean,
    prompt: ActiveSkipPrompt?,
    isCompact: Boolean,
    reducedMotion: Boolean,
    onSkipClick: () -> Unit
) {
    val extras = LocalYoruneExtras.current
    val accentBg = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val pillShape = RoundedCornerShape(999.dp)

    val pillScale = animateFloatAsState(
        targetValue = if (isCompact) 0.88f else 1f,
        animationSpec = if (reducedMotion) {
            CreamInkMotion.fadeTween(extras.animationSpeed, 0)
        } else {
            CreamInkMotion.movementSpring(extras.animationSpeed)
        },
        label = "video_skip_pill_scale"
    )
    val pillAlpha = animateFloatAsState(
        targetValue = if (isCompact) 0.72f else 1f,
        animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, if (reducedMotion) 0 else 240),
        label = "video_skip_pill_alpha"
    )

    val enterAnim = if (reducedMotion) {
        fadeIn(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 150))
    } else {
        fadeIn(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 220)) + slideInHorizontally(
            animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 240),
            initialOffsetX = { it / 3 }
        )
    }
    val exitAnim = if (reducedMotion) {
        fadeOut(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 140))
    } else {
        fadeOut(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 200)) + slideOutHorizontally(
            animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 200),
            targetOffsetX = { it / 3 }
        )
    }

    AnimatedVisibility(
        visible = visible && prompt != null,
        enter = enterAnim,
        exit = exitAnim,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(bottom = 38.dp)
    ) {
        val activePrompt = prompt ?: return@AnimatedVisibility
        val label = resolveLocalizedSkipLabel(activePrompt)

        // Minimum 48dp interactive hit target wrapping the scrim-backed accent pill
        val skipInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .yorunePressScale(skipInteraction, pressedScale = 0.96f)
                .graphicsLayer {
                    scaleX = pillScale.value
                    scaleY = pillScale.value
                    alpha = pillAlpha.value
                    transformOrigin = TransformOrigin(1f, 0.5f)
                }
                .clip(pillShape)
                .clickable(
                    interactionSource = skipInteraction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onSkipClick
                )
                .semantics(mergeDescendants = true) { contentDescription = label }
                .testTag("video_skip_chapter_button"),
            contentAlignment = Alignment.Center
        ) {
            // Soft dark scrim backing so the accent pill stays crisp on bright scenes
            Box(
                modifier = Modifier
                    .then(
                        if (extras.enableShadows) {
                            Modifier.shadow(
                                elevation = 8.dp,
                                shape = pillShape,
                                ambientColor = Color.Black.copy(alpha = 0.55f),
                                spotColor = Color.Black.copy(alpha = 0.65f)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clip(pillShape)
                    .background(Color.Black.copy(alpha = 0.42f))
                    .padding(3.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(accentBg)
                        .border(1.dp, Color.Black.copy(alpha = 0.16f), pillShape)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = label,
                        color = onAccent,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = null,
                        tint = onAccent,
                        modifier = Modifier
                            .size(18.dp)
                            .yoruneIconMotion(skipInteraction, YoruneIconMotion.NUDGE_RIGHT)
                    )
                }
            }
        }
    }
}

@Composable
private fun SkipUndoSnackbarSlot(
    visible: Boolean,
    undoState: AutoSkipUndoState?,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    onUndoClick: () -> Unit
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val accentColor = MaterialTheme.colorScheme.primary
    val pillShape = RoundedCornerShape(999.dp)

    val enterAnim = if (reducedMotion) {
        fadeIn(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 150))
    } else {
        fadeIn(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 200)) + slideInVertically(
            animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 220),
            initialOffsetY = { it / 2 }
        )
    }
    val exitAnim = if (reducedMotion) {
        fadeOut(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 140))
    } else {
        fadeOut(animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 200)) + slideOutVertically(
            animationSpec = CreamInkMotion.fadeTween(extras.animationSpeed, 200),
            targetOffsetY = { it / 2 }
        )
    }

    AnimatedVisibility(
        visible = visible && undoState != null,
        enter = enterAnim,
        exit = exitAnim,
        modifier = modifier
    ) {
        val activeUndo = undoState ?: return@AnimatedVisibility
        val messageText = resolveLocalizedSkippedMessage(activeUndo.type)
        val undoLabel = stringResource(R.string.snackbar_action_undo)

        Row(
            modifier = Modifier
                .then(
                    if (extras.enableShadows) {
                        Modifier.shadow(
                            elevation = 6.dp,
                            shape = pillShape,
                            ambientColor = Color.Black.copy(alpha = 0.45f),
                            spotColor = Color.Black.copy(alpha = 0.55f)
                        )
                    } else {
                        Modifier
                    }
                )
                .clip(pillShape)
                .background(colors.overlay)
                .border(1.dp, colors.overlayBorder, pillShape)
                .padding(start = 16.dp, end = 6.dp)
                .testTag("video_skip_undo_snackbar"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = messageText,
                color = colors.onOverlay,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "·",
                color = colors.onOverlay.copy(alpha = 0.65f),
                style = MaterialTheme.typography.labelLarge
            )
            val undoInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .yorunePressScale(undoInteraction, pressedScale = 0.96f)
                    .clip(pillShape)
                    .clickable(
                        interactionSource = undoInteraction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onUndoClick
                    )
                    .padding(horizontal = 10.dp)
                    .testTag("video_skip_undo_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = undoLabel,
                    color = accentColor,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun resolveLocalizedSkipLabel(prompt: ActiveSkipPrompt): String {
    if (prompt.action == SkipTriggerAction.PLAY_NEXT_EPISODE) {
        return stringResource(R.string.video_skip_next_episode)
    }
    return when (prompt.type) {
        SkippableChapterType.OPENING -> stringResource(R.string.video_skip_opening)
        SkippableChapterType.ENDING -> stringResource(R.string.video_skip_ending)
        SkippableChapterType.PREVIEW -> stringResource(R.string.video_skip_preview)
    }
}

@Composable
private fun resolveLocalizedSkippedMessage(type: SkippableChapterType): String {
    return when (type) {
        SkippableChapterType.OPENING -> stringResource(R.string.video_skipped_opening)
        SkippableChapterType.ENDING -> stringResource(R.string.video_skipped_ending)
        SkippableChapterType.PREVIEW -> stringResource(R.string.video_skipped_preview)
    }
}
