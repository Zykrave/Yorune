package com.zykrave.yorune.ui.music

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.zykrave.yorune.ui.common.MediaArtworkBox
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras

/**
 * Vinyl Night disc: dark vinyl record with concentric grooves, subtle shine,
 * 55% center artwork label, and center spindle hole. Rotation is read strictly
 * inside graphicsLayer so paused state causes zero recompositions.
 */
@Composable
fun VinylNightDisc(
    artworkUri: String?,
    contentDescription: String?,
    maxArtworkPx: Int,
    rotationProvider: () -> Float,
    modifier: Modifier = Modifier,
    audioTrackUri: String? = null,
    audioSizeBytes: Long = 0L,
    audioDefaultCoverKey: String? = null
) {
    val colors = LocalYoruneColors.current

    Box(
        modifier = modifier.graphicsLayer {
            rotationZ = rotationProvider()
        },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
        ) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            // Dark vinyl base
            drawCircle(
                color = Color(0xFF10131F),
                radius = radius,
                center = center
            )

            // Subtle outer rim highlight
            drawCircle(
                color = Color.White.copy(alpha = 0.09f),
                radius = radius - 1.dp.toPx(),
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Thin concentric groove rings between label (55%) and outer edge
            val innerEdge = radius * 0.58f
            val outerEdge = radius * 0.96f
            val ringCount = 9
            for (i in 0 until ringCount) {
                val r = innerEdge + (outerEdge - innerEdge) * (i.toFloat() / (ringCount - 1))
                drawCircle(
                    color = Color.White.copy(alpha = if (i % 2 == 0) 0.045f else 0.025f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 0.8.dp.toPx())
                )
            }

            // Soft diagonal specular shine
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                ),
                radius = radius,
                center = center
            )
        }

        // Center artwork label (~55% of disc size)
        MediaArtworkBox(
            artworkUri = artworkUri,
            contentDescription = contentDescription,
            cornerRadius = 999.dp,
            decodeSizePx = maxArtworkPx,
            crossfade = false,
            placeholderIconSize = 40.dp,
            audioTrackUri = audioTrackUri,
            audioSizeBytes = audioSizeBytes,
            audioDefaultCoverKey = audioDefaultCoverKey,
            modifier = Modifier
                .fillMaxSize(0.55f)
                .clip(CircleShape)
        )

        // Center spindle hole + subtle collar
        Canvas(modifier = Modifier.fillMaxSize(0.10f)) {
            val holeRadius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                color = colors.background,
                radius = holeRadius * 0.62f,
                center = center
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = holeRadius * 0.68f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }
}

/**
 * Purely visual tonearm drawn at the top-right of the vinyl disc.
 * Pivots smoothly onto the disc when playing and lifts to rest when paused,
 * without intercepting any touch events.
 */
@Composable
fun VinylTonearm(
    isPlaying: Boolean,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalYoruneColors.current
    val extras = LocalYoruneExtras.current
    val targetAngle = if (isPlaying) 24f else -6f
    val armAngle by animateFloatAsState(
        targetValue = targetAngle,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 280),
        label = "vinyl_tonearm_angle"
    )

    val armColor = if (extras.isDark) Color(0xFFD8DEEA) else Color(0xFF434C6E)
    val pivotColor = if (extras.isDark) Color(0xFF2A3150) else Color(0xFFB4BDD0)

    Canvas(modifier = modifier) {
        val pivot = Offset(size.width * 0.78f, size.height * 0.14f)
        val armLength = size.minDimension * 0.56f

        // Pivot base
        drawCircle(
            color = pivotColor,
            radius = 10.dp.toPx(),
            center = pivot
        )
        drawCircle(
            color = armColor,
            radius = 5.dp.toPx(),
            center = pivot
        )

        rotate(degrees = armAngle, pivot = pivot) {
            val elbow = Offset(pivot.x, pivot.y + armLength * 0.78f)
            val tip = Offset(elbow.x - armLength * 0.18f, pivot.y + armLength)

            // Main arm shaft
            drawLine(
                color = armColor,
                start = pivot,
                end = elbow,
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Angled headshell
            drawLine(
                color = armColor,
                start = elbow,
                end = tip,
                strokeWidth = 4.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Cartridge tip accent
            drawCircle(
                color = colors.accent,
                radius = 3.dp.toPx(),
                center = tip
            )
        }
    }
}
