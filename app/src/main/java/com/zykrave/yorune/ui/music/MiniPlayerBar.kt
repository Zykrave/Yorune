package com.zykrave.yorune.ui.music

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.R
import com.zykrave.yorune.data.local.MiniPlayerFlowStyle
import com.zykrave.yorune.playback.PlaybackUiState
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.theme.CreamInkMotion
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneAnimatedPlayPauseIcon
import com.zykrave.yorune.ui.theme.YoruneIconMotion
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkTonalPlateColor
import com.zykrave.yorune.ui.theme.rememberCreamInkHaptic
import com.zykrave.yorune.ui.theme.yoruneIconMotion
import com.zykrave.yorune.ui.theme.yorunePressScale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.sin

val MINI_PLAYER_HEIGHT = 64.dp

/**
 * Compact Cream Ink floating Mini-Player with 28dp floating bar radius, 1.5dp hairline border,
 * soft warm shadow, liquid-fill progress layer, 48dp touch targets for Previous/Play/Next,
 * horizontal swipe content translation support, and accessibility custom actions.
 */
@Composable
fun MiniPlayerBar(
    playbackState: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    liquidFillEnabled: Boolean,
    reducedMotion: Boolean,
    onExpand: () -> Unit,
    onSkipPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    contentOffsetX: Float = 0f,
    contentAlpha: Float = 1f,
    contentOffsetXProvider: () -> Float = { contentOffsetX },
    contentAlphaProvider: () -> Float = { contentAlpha },
    clickableEnabled: Boolean = true,
    drawCardChrome: Boolean = true,
    isVisible: Boolean = true,
    flowStyle: MiniPlayerFlowStyle = MiniPlayerFlowStyle.LIQUID_WAVE
) {
    val track = playbackState.currentTrack ?: return
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val triggerHaptic = rememberCreamInkHaptic()
    val shape = RoundedCornerShape(extras.modalRadius)
    val accent = MaterialTheme.colorScheme.primary
    val liquidAlpha = if (extras.isDark) 0.10f else 0.12f
    val durationMs = playbackState.durationMs.takeIf { it > 0L } ?: track.durationMs

    val miniPlayerDescription = stringResource(
        id = R.string.mini_player_cd_format,
        track.title,
        track.artist
    )
    val prevActionLabel = stringResource(id = R.string.mini_player_action_previous)
    val nextActionLabel = stringResource(id = R.string.mini_player_action_next)
    val closeActionLabel = stringResource(id = R.string.mini_player_action_close)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MINI_PLAYER_HEIGHT)
            .then(
                if (drawCardChrome) {
                    Modifier
                        .then(
                            if (extras.enableShadows) {
                                Modifier.shadow(
                                    elevation = 8.dp,
                                    shape = shape,
                                    ambientColor = colors.shadowTint,
                                    spotColor = colors.shadowTint
                                )
                            } else {
                                Modifier
                            }
                        )
                        .clip(shape)
                        .background(colors.cardSurface)
                        .then(
                            if (extras.isDark) {
                                Modifier.border(1.dp, colors.outlineSubtle, shape)
                            } else {
                                Modifier
                            }
                        )
                } else {
                    Modifier
                }
            )
            .semantics {
                contentDescription = miniPlayerDescription
                customActions = listOf(
                    CustomAccessibilityAction(label = prevActionLabel) {
                        onSkipPrevious()
                        true
                    },
                    CustomAccessibilityAction(label = nextActionLabel) {
                        onSkipNext()
                        true
                    },
                    CustomAccessibilityAction(label = closeActionLabel) {
                        onDismiss()
                        true
                    }
                )
            }
            .clickable(enabled = clickableEnabled, onClick = onExpand)
            .testTag("mini_player_bar")
    ) {
        // Isolated liquid-fill progress backdrop so 200ms position ticks & wave frames never recompose MiniPlayerBar
        MiniPlayerLiquidBackdrop(
            positionMsFlow = positionMsFlow,
            durationMs = durationMs,
            isPlaying = playbackState.isPlaying,
            isVisible = isVisible,
            liquidFillEnabled = liquidFillEnabled,
            flowStyle = flowStyle,
            reducedMotion = reducedMotion,
            accent = accent,
            liquidAlpha = liquidAlpha
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clipToBounds(),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationX = contentOffsetXProvider()
                            alpha = contentAlphaProvider().coerceIn(0f, 1f)
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MediaArtworkBox(
                        artworkUri = track.artworkUri,
                        contentDescription = track.title,
                        cornerRadius = extras.smallRadius,
                        decodeSizePx = 128,
                        audioTrackUri = track.uri,
                        audioSizeBytes = track.sizeBytes,
                        audioDefaultCoverKey = com.zykrave.yorune.ui.common.DefaultCoverGenerator.coverKey(track),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (playbackState.pausedByZeroVolume) "Paused · Volume at 0" else track.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (playbackState.pausedByZeroVolume) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Previous (48dp touch target)
            val prevInteractionSource = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .yorunePressScale(prevInteractionSource, pressedScale = 0.92f)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = prevInteractionSource,
                        indication = LocalIndication.current,
                        enabled = clickableEnabled,
                        role = Role.Button,
                        onClick = onSkipPrevious
                    )
                    .testTag("mini_player_previous"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = YoruneIcons.SkipPrevious,
                    contentDescription = stringResource(R.string.cd_previous),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .size(24.dp)
                        .yoruneIconMotion(prevInteractionSource, YoruneIconMotion.NUDGE_LEFT)
                )
            }

            // Main Play / Pause button on tonal squircle plate (14dp radius, 48dp touch target)
            val playPlateShape = RoundedCornerShape(14.dp)
            val playInteractionSource = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .yorunePressScale(playInteractionSource, pressedScale = 0.92f)
                    .clip(playPlateShape)
                    .clickable(
                        interactionSource = playInteractionSource,
                        indication = LocalIndication.current,
                        enabled = clickableEnabled,
                        role = Role.Button,
                        onClick = {
                            triggerHaptic()
                            onTogglePlayPause()
                        }
                    )
                    .testTag("mini_player_play_pause"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(playPlateShape)
                        .background(creamInkTonalPlateColor(onCard = true)),
                    contentAlignment = Alignment.Center
                ) {
                    YoruneAnimatedPlayPauseIcon(
                        isPlaying = playbackState.isPlaying,
                        tint = accent,
                        contentDescription = stringResource(if (playbackState.isPlaying) R.string.cd_pause else R.string.cd_play),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Next (48dp touch target)
            val nextInteractionSource = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .yorunePressScale(nextInteractionSource, pressedScale = 0.92f)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = nextInteractionSource,
                        indication = LocalIndication.current,
                        enabled = clickableEnabled,
                        role = Role.Button,
                        onClick = onSkipNext
                    )
                    .testTag("mini_player_next"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = YoruneIcons.SkipNext,
                    contentDescription = stringResource(R.string.cd_next),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .size(24.dp)
                        .yoruneIconMotion(nextInteractionSource, YoruneIconMotion.NUDGE_RIGHT)
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerLiquidBackdrop(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    isVisible: Boolean,
    liquidFillEnabled: Boolean,
    flowStyle: MiniPlayerFlowStyle,
    reducedMotion: Boolean,
    accent: Color,
    liquidAlpha: Float
) {
    val extras = LocalYoruneExtras.current
    val activeFlow = remember(positionMsFlow, isVisible) {
        if (isVisible) positionMsFlow else MutableStateFlow(positionMsFlow.value)
    }
    val positionMsState = activeFlow.collectAsStateWithLifecycle()

    val animateWave = liquidFillEnabled && isVisible && isPlaying && !reducedMotion && extras.enableWaveEffects
    val waveDurationMs = CreamInkMotion.scaledDurationMs(2400, extras.animationSpeed)
    val wavePhaseState = if (animateWave) {
        val infiniteTransition = rememberInfiniteTransition(label = "liquid_wave")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = waveDurationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wave_phase"
        )
    } else {
        null
    }

    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val wavePath = Path()
                val wavePath2 = Path()
                val ampPx = 4.dp.toPx()
                val strokePx = 3.dp.toPx()
                val lineOffsetPx = 2.dp.toPx()
                val liquidColor = accent.copy(alpha = liquidAlpha)
                val secondaryLiquidColor = accent.copy(alpha = liquidAlpha * 0.58f)
                val barColor = accent.copy(alpha = liquidAlpha * 1.9f)
                val glowStartColor = accent.copy(alpha = liquidAlpha * 0.35f)
                val glowEndColor = accent.copy(alpha = liquidAlpha * 1.15f)
                val glowPeakColor = accent.copy(alpha = (liquidAlpha * 2.4f).coerceAtMost(0.40f))
                val baseGlowColors = listOf(glowStartColor, glowEndColor)
                val edgeGlowColors = listOf(Color.Transparent, glowPeakColor, Color.Transparent)
                val steps = 16
                val tideSteps = 28
                val barWidthPx = 3.dp.toPx()
                val barGapPx = 4.dp.toPx()
                val barCorner = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)
                val edgeGlowW = 14.dp.toPx()
                val edgeGlowTail = 4.dp.toPx()

                onDrawBehind {
                    val fraction = if (durationMs > 0L) {
                        (positionMsState.value.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val fillWidth = (size.width * fraction).coerceIn(0f, size.width)
                    if (liquidFillEnabled && fillWidth > 2f) {
                        val phase = wavePhaseState?.value
                        when (flowStyle) {
                            MiniPlayerFlowStyle.LIQUID_WAVE -> {
                                if (phase == null) {
                                    drawRect(color = liquidColor, size = Size(fillWidth, size.height))
                                } else {
                                    wavePath.rewind()
                                    wavePath.moveTo(0f, 0f)
                                    wavePath.lineTo(fillWidth, 0f)
                                    for (i in 0..steps) {
                                        val y = size.height * (i.toFloat() / steps)
                                        val xOffset = sin(phase + i * 0.65f) * ampPx
                                        wavePath.lineTo((fillWidth + xOffset).coerceIn(0f, size.width), y)
                                    }
                                    wavePath.lineTo(0f, size.height)
                                    wavePath.close()
                                    drawPath(path = wavePath, color = liquidColor)
                                }
                            }

                            MiniPlayerFlowStyle.DUAL_LAYER_TIDE -> {
                                if (phase == null) {
                                    drawRect(color = liquidColor, size = Size(fillWidth, size.height))
                                } else {
                                    val baseH1 = size.height * 0.56f
                                    val baseH2 = size.height * 0.44f
                                    val hAmp = 5.dp.toPx()

                                    // Use integer phase multipliers (+1f, -1f) so 2π->0 wrap is completely seamless
                                    wavePath.rewind()
                                    wavePath.moveTo(0f, size.height)
                                    var prevX1 = 0f
                                    var prevY1 = (baseH1 + sin(phase) * hAmp).coerceIn(0f, size.height)
                                    wavePath.lineTo(prevX1, prevY1)
                                    for (i in 1..tideSteps) {
                                        val x = fillWidth * (i.toFloat() / tideSteps)
                                        val y = (baseH1 + sin(phase + i * 0.32f) * hAmp).coerceIn(0f, size.height)
                                        wavePath.quadraticTo(prevX1, prevY1, (prevX1 + x) * 0.5f, (prevY1 + y) * 0.5f)
                                        prevX1 = x
                                        prevY1 = y
                                    }
                                    wavePath.lineTo(fillWidth, prevY1)
                                    wavePath.lineTo(fillWidth, size.height)
                                    wavePath.close()
                                    drawPath(path = wavePath, color = secondaryLiquidColor)

                                    wavePath2.rewind()
                                    wavePath2.moveTo(0f, size.height)
                                    var prevX2 = 0f
                                    var prevY2 = (baseH2 + sin(-phase + 1.2f) * (hAmp * 0.85f)).coerceIn(0f, size.height)
                                    wavePath2.lineTo(prevX2, prevY2)
                                    for (i in 1..tideSteps) {
                                        val x = fillWidth * (i.toFloat() / tideSteps)
                                        val y = (baseH2 + sin(-phase + i * 0.42f + 1.2f) * (hAmp * 0.85f)).coerceIn(0f, size.height)
                                        wavePath2.quadraticTo(prevX2, prevY2, (prevX2 + x) * 0.5f, (prevY2 + y) * 0.5f)
                                        prevX2 = x
                                        prevY2 = y
                                    }
                                    wavePath2.lineTo(fillWidth, prevY2)
                                    wavePath2.lineTo(fillWidth, size.height)
                                    wavePath2.close()
                                    drawPath(path = wavePath2, color = liquidColor)
                                }
                            }

                            MiniPlayerFlowStyle.BOTTOM_RHYTHM_BARS -> {
                                val pitch = barWidthPx + barGapPx
                                val barCount = (size.width / pitch).toInt().coerceAtLeast(1)
                                val maxBarH = size.height * 0.42f
                                val baseBarH = 4.dp.toPx()
                                val barBottom = size.height - strokePx
                                for (i in 0 until barCount) {
                                    val x = i * pitch + barGapPx * 0.5f
                                    if (x > fillWidth) break
                                    val barH = if (phase == null) {
                                        baseBarH
                                    } else {
                                        val pulse = (sin(phase * 2f + i * 0.75f) + 1f) * 0.5f
                                        val harmonic = (sin(phase + i * 1.3f) + 1f) * 0.5f
                                        baseBarH + (maxBarH - baseBarH) * (pulse * 0.65f + harmonic * 0.35f)
                                    }
                                    drawRoundRect(
                                        color = barColor,
                                        topLeft = Offset(x, (barBottom - barH).coerceAtLeast(0f)),
                                        size = Size(barWidthPx, barH),
                                        cornerRadius = barCorner
                                    )
                                }
                            }

                            MiniPlayerFlowStyle.GLOWING_EDGE -> {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = baseGlowColors,
                                        startX = 0f,
                                        endX = fillWidth
                                    ),
                                    size = Size(fillWidth, size.height)
                                )
                                val glowStart = (fillWidth - edgeGlowW).coerceAtLeast(0f)
                                val glowEnd = (fillWidth + edgeGlowTail).coerceAtMost(size.width)
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = edgeGlowColors,
                                        startX = glowStart,
                                        endX = glowEnd
                                    ),
                                    topLeft = Offset(glowStart, 0f),
                                    size = Size(
                                        width = (glowEnd - glowStart).coerceAtLeast(0f),
                                        height = size.height
                                    )
                                )
                            }
                        }
                    }
                    drawLine(
                        color = accent,
                        start = Offset(0f, size.height - lineOffsetPx),
                        end = Offset(fillWidth, size.height - lineOffsetPx),
                        strokeWidth = strokePx
                    )
                }
            }
    )
}

