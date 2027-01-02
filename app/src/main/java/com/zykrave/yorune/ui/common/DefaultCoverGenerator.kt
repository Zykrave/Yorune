package com.zykrave.yorune.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.zykrave.yorune.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Deterministic, stateless procedural album cover generator.
 *
 * Maps any [String] key onto 10 designs × 5 backgrounds (50 combinations) via
 * `seed = Math.floorMod(key.hashCode(), 50); design = seed % 10; colour = seed / 10`,
 * while seeding a [Random] from the full `key.hashCode()` so keys sharing a slot still
 * produce visibly distinct artwork.
 */
object DefaultCoverGenerator {

    enum class Design(val index: Int) {
        Y_MARK(0),
        BRUSH_STROKE(1),
        VINYL_RINGS(2),
        SOUND_WAVE_BARS(3),
        CRESCENT_MOON_STARS(4),
        KANJI_OTO(5),
        OVERLAPPING_GEOMETRY(6),
        LAYERED_WAVES(7),
        CONTOUR_LINES(8),
        SOFT_GLOWING_ORBS(9);

        companion object {
            fun fromIndex(index: Int): Design = entries[Math.floorMod(index, entries.size)]
        }
    }

    val BACKGROUND_COLORS: IntArray = intArrayOf(
        Color.parseColor("#1E3A8A"),
        Color.parseColor("#26305A"),
        Color.parseColor("#2A4A7F"),
        Color.parseColor("#3451A8"),
        Color.parseColor("#171D33")
    )

    val ARTWORK_COLOR: Int = Color.parseColor("#E8ECF6")

    data class Spec(
        val seed: Int,
        val designIndex: Int,
        val colorIndex: Int,
        val design: Design,
        val backgroundColor: Int
    )

    /**
     * Builds the stable default-cover key from folder path and file name (matches CustomCoverStore),
     * independent of artist, album, or library order.
     */
    fun coverKey(folderPath: String, displayName: String): String {
        val cleanFolder = folderPath.trim().trim('/')
        val rawPath = if (cleanFolder.isNotEmpty()) {
            "$cleanFolder/${displayName.trim()}"
        } else {
            displayName.trim()
        }
        return rawPath.lowercase()
    }

    /** Convenience overload for an [com.zykrave.yorune.data.local.AudioTrackEntity]. */
    fun coverKey(track: com.zykrave.yorune.data.local.AudioTrackEntity): String =
        coverKey(track.folderPath, track.displayName)

    /** Resolves seed, design, and colour indices from [key] (safe for negative hash codes). */
    fun resolveSpec(key: String): Spec {
        val seed = Math.floorMod(key.hashCode(), 50)
        val designIndex = seed % 10
        val colorIndex = seed / 10
        return Spec(
            seed = seed,
            designIndex = designIndex,
            colorIndex = colorIndex,
            design = Design.fromIndex(designIndex),
            backgroundColor = BACKGROUND_COLORS[colorIndex]
        )
    }

    /**
     * Generates a square [sizePx] × [sizePx] default cover [Bitmap] drawn with [Canvas].
     * When [context] is supplied, [Design.Y_MARK] reuses `R.drawable.yorune_logo_white`.
     */
    fun generate(
        key: String,
        sizePx: Int,
        context: Context? = null
    ): Bitmap {
        val safeSize = sizePx.coerceAtLeast(1)
        val spec = resolveSpec(key)
        val rng = Random(key.hashCode())
        val bitmap = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val s = safeSize.toFloat()

        drawBackgroundGradient(canvas, s, spec.backgroundColor, rng)

        when (spec.design) {
            Design.Y_MARK -> drawYMark(canvas, s, rng, context)
            Design.BRUSH_STROKE -> drawBrushStroke(canvas, s, rng)
            Design.VINYL_RINGS -> drawVinylRings(canvas, s, rng)
            Design.SOUND_WAVE_BARS -> drawSoundWaveBars(canvas, s, rng)
            Design.CRESCENT_MOON_STARS -> drawCrescentMoonStars(canvas, s, rng)
            Design.KANJI_OTO -> drawKanjiOto(canvas, s, rng)
            Design.OVERLAPPING_GEOMETRY -> drawOverlappingGeometry(canvas, s, rng)
            Design.LAYERED_WAVES -> drawLayeredWaves(canvas, s, rng)
            Design.CONTOUR_LINES -> drawContourLines(canvas, s, rng)
            Design.SOFT_GLOWING_ORBS -> drawSoftGlowingOrbs(canvas, s, rng)
        }

        return bitmap
    }

    private fun drawBackgroundGradient(canvas: Canvas, s: Float, baseColor: Int, rng: Random) {
        val angleRad = rng.nextFloat() * 2f * PI.toFloat()
        val dx = cos(angleRad) * s * 0.65f
        val dy = sin(angleRad) * s * 0.65f
        val cx = s * 0.5f
        val cy = s * 0.5f
        val lightShift = rng.nextFloatRange(0.08f, 0.20f)
        val darkShift = rng.nextFloatRange(0.14f, 0.30f)
        val startColor = blendColors(baseColor, Color.WHITE, lightShift)
        val endColor = blendColors(baseColor, Color.BLACK, darkShift)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - dx, cy - dy,
                cx + dx, cy + dy,
                startColor, endColor,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, s, s, paint)
    }

    // Design 0: Y mark — never mirrored or distorted; vary only size, position, slight rotation, and accents.
    private fun drawYMark(canvas: Canvas, s: Float, rng: Random, context: Context?) {
        val accentRingCount = rng.nextInt(1, 4)
        val accentAlpha = rng.nextInt(28, 70)
        val cx = s * rng.nextFloatRange(0.38f, 0.62f)
        val cy = s * rng.nextFloatRange(0.38f, 0.62f)
        val logoSize = s * rng.nextFloatRange(0.40f, 0.60f)
        val rotationDeg = rng.nextFloatRange(-12f, 12f)

        val accentPaint = strokePaint(alpha = accentAlpha, width = s * rng.nextFloatRange(0.008f, 0.018f))
        for (i in 0 until accentRingCount) {
            val r = logoSize * (0.58f + i * rng.nextFloatRange(0.14f, 0.24f))
            canvas.drawCircle(cx, cy, r, accentPaint)
        }

        // Subtle corner accent dots
        val dotPaint = fillPaint(alpha = rng.nextInt(55, 130))
        val dotCount = rng.nextInt(2, 6)
        for (i in 0 until dotCount) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            val dist = logoSize * rng.nextFloatRange(0.55f, 0.90f)
            canvas.drawCircle(
                cx + cos(a) * dist,
                cy + sin(a) * dist,
                s * rng.nextFloatRange(0.012f, 0.032f),
                dotPaint
            )
        }

        val half = logoSize / 2f
        val dst = Rect(
            (cx - half).toInt(),
            (cy - half).toInt(),
            (cx + half).toInt(),
            (cy + half).toInt()
        )
        canvas.save()
        canvas.rotate(rotationDeg, cx, cy)
        val drawable = context?.let { ContextCompat.getDrawable(it, R.drawable.yorune_logo_white)?.mutate() }
        if (drawable != null) {
            val aspect = if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight.toFloat()
            } else {
                1f
            }
            val drawW: Float
            val drawH: Float
            if (aspect >= 1f) {
                drawW = logoSize
                drawH = logoSize / aspect
            } else {
                drawH = logoSize
                drawW = logoSize * aspect
            }
            drawable.setBounds(
                (cx - drawW / 2f).toInt(),
                (cy - drawH / 2f).toInt(),
                (cx + drawW / 2f).toInt(),
                (cy + drawH / 2f).toInt()
            )
            drawable.colorFilter = PorterDuffColorFilter(ARTWORK_COLOR, PorterDuff.Mode.SRC_IN)
            drawable.draw(canvas)
        } else {
            // Context-free fallback Y glyph (keeps proportions intact)
            val yPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ARTWORK_COLOR
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = logoSize * 0.14f
            }
            val path = Path().apply {
                moveTo(dst.left + logoSize * 0.20f, dst.top + logoSize * 0.14f)
                lineTo(cx, cy + logoSize * 0.06f)
                moveTo(dst.right - logoSize * 0.20f, dst.top + logoSize * 0.14f)
                lineTo(cx, cy + logoSize * 0.06f)
                lineTo(cx, dst.bottom - logoSize * 0.14f)
            }
            canvas.drawPath(path, yPaint)
        }
        canvas.restore()
    }

    // Design 1: Calligraphic brush strokes
    private fun drawBrushStroke(canvas: Canvas, s: Float, rng: Random) {
        val strokeCount = rng.nextInt(3, 6)
        val baseAngle = rng.nextFloatRange(-42f, 42f)
        val centerOffsetX = s * rng.nextFloatRange(-0.12f, 0.12f)
        val centerOffsetY = s * rng.nextFloatRange(-0.12f, 0.12f)

        canvas.save()
        canvas.rotate(baseAngle, s * 0.5f, s * 0.5f)
        for (i in 0 until strokeCount) {
            val t = if (strokeCount == 1) 0.5f else i.toFloat() / (strokeCount - 1)
            val yBase = s * (0.20f + t * 0.60f) + centerOffsetY + s * rng.nextFloatRange(-0.04f, 0.04f)
            val xStart = s * rng.nextFloatRange(-0.08f, 0.16f) + centerOffsetX
            val xEnd = s * rng.nextFloatRange(0.82f, 1.08f) + centerOffsetX
            val arch = s * rng.nextFloatRange(-0.12f, 0.12f)
            val thickness = s * rng.nextFloatRange(0.032f, 0.105f)
            val alpha = rng.nextInt(75, 225)

            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorWithAlpha(ARTWORK_COLOR, alpha)
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = thickness
            }
            val midX = (xStart + xEnd) * rng.nextFloatRange(0.38f, 0.62f)
            val path = Path().apply {
                moveTo(xStart, yBase)
                quadTo(midX, yBase + arch, xEnd, yBase - arch * rng.nextFloatRange(0.2f, 0.9f))
            }
            canvas.drawPath(path, paint)

            // Dry-brush trailing highlight line
            if (rng.nextBoolean()) {
                val thinPaint = strokePaint(
                    alpha = (alpha * 0.55f).toInt().coerceAtLeast(24),
                    width = thickness * 0.16f
                )
                val thinPath = Path().apply {
                    moveTo(xStart + s * 0.06f, yBase + thickness * 0.72f)
                    quadTo(midX, yBase + arch + thickness * 0.72f, xEnd - s * 0.04f, yBase + thickness * 0.5f)
                }
                canvas.drawPath(thinPath, thinPaint)
            }
        }
        canvas.restore()
    }

    // Design 2: Vinyl rings
    private fun drawVinylRings(canvas: Canvas, s: Float, rng: Random) {
        val cx = s * rng.nextFloatRange(0.28f, 0.72f)
        val cy = s * rng.nextFloatRange(0.28f, 0.72f)
        val outerR = s * rng.nextFloatRange(0.46f, 0.64f)
        val labelR = outerR * rng.nextFloatRange(0.24f, 0.36f)
        val ringCount = rng.nextInt(7, 14)

        // Outer disc body (subtle tint)
        canvas.drawCircle(cx, cy, outerR, fillPaint(alpha = rng.nextInt(26, 48)))

        // Concentric grooves
        val gap = (outerR - labelR) / ringCount.toFloat()
        for (i in 0 until ringCount) {
            val r = labelR + gap * (i + 0.5f)
            val alpha = rng.nextInt(55, 165)
            val w = s * rng.nextFloatRange(0.006f, 0.016f)
            canvas.drawCircle(cx, cy, r, strokePaint(alpha = alpha, width = w))
        }

        // Angled specular arc wedge
        val shineStart = rng.nextFloat() * 360f
        val shineSweep = rng.nextFloatRange(28f, 70f)
        val arcRect = RectF(cx - outerR * 0.90f, cy - outerR * 0.90f, cx + outerR * 0.90f, cy + outerR * 0.90f)
        val arcPaint = strokePaint(alpha = rng.nextInt(60, 120), width = outerR * 0.22f)
        canvas.drawArc(arcRect, shineStart, shineSweep, false, arcPaint)
        canvas.drawArc(arcRect, shineStart + 180f, shineSweep * 0.8f, false, arcPaint)

        // Center label + spindle hole
        canvas.drawCircle(cx, cy, labelR, fillPaint(alpha = rng.nextInt(205, 245)))
        val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = blendColors(Color.BLACK, ARTWORK_COLOR, 0.15f)
            alpha = 180
        }
        canvas.drawCircle(cx, cy, labelR * rng.nextFloatRange(0.18f, 0.28f), holePaint)
    }

    // Design 3: Sound wave bars
    private fun drawSoundWaveBars(canvas: Canvas, s: Float, rng: Random) {
        val barCount = rng.nextInt(5, 12)
        val spanFraction = rng.nextFloatRange(0.62f, 0.86f)
        val gapRatio = rng.nextFloatRange(0.28f, 0.52f)
        val centerY = s * rng.nextFloatRange(0.38f, 0.62f)
        val angleDeg = rng.nextFloatRange(-16f, 16f)
        val totalSpan = s * spanFraction
        val slot = totalSpan / barCount.toFloat()
        val barW = slot * (1f - gapRatio)
        val startX = (s - totalSpan) / 2f + (slot - barW) / 2f
        val peakHeight = s * rng.nextFloatRange(0.42f, 0.72f)
        val phase = rng.nextFloat() * 2f * PI.toFloat()
        val freq = rng.nextFloatRange(0.9f, 2.6f)
        val alignedBottom = rng.nextBoolean()

        canvas.save()
        canvas.rotate(angleDeg, s * 0.5f, centerY)
        for (i in 0 until barCount) {
            val u = if (barCount == 1) 0.5f else i.toFloat() / (barCount - 1)
            val envelope = 0.28f + 0.72f * sin(u * PI.toFloat())
            val wave = 0.45f + 0.55f * (0.5f + 0.5f * sin(u * freq * PI.toFloat() + phase))
            val jitter = rng.nextFloatRange(0.75f, 1.15f)
            val h = (peakHeight * envelope * wave * jitter).coerceIn(s * 0.06f, s * 0.78f)
            val x = startX + i * slot
            val top = if (alignedBottom) centerY + peakHeight * 0.38f - h else centerY - h / 2f
            val bottom = top + h
            val r = min(barW, h) * 0.5f
            val paint = fillPaint(alpha = rng.nextInt(155, 248))
            canvas.drawRoundRect(RectF(x, top, x + barW, bottom), r, r, paint)
        }
        canvas.restore()
    }

    // Design 4: Crescent moon with stars
    private fun drawCrescentMoonStars(canvas: Canvas, s: Float, rng: Random) {
        val cx = s * rng.nextFloatRange(0.32f, 0.68f)
        val cy = s * rng.nextFloatRange(0.32f, 0.64f)
        val moonR = s * rng.nextFloatRange(0.20f, 0.32f)
        val cutAngle = rng.nextFloatRange(-65f, 65f) * (PI.toFloat() / 180f)
        val cutDist = moonR * rng.nextFloatRange(0.36f, 0.58f)
        val cutR = moonR * rng.nextFloatRange(0.80f, 0.96f)

        val outerPath = Path().apply { addCircle(cx, cy, moonR, Path.Direction.CW) }
        val innerPath = Path().apply {
            addCircle(cx + cos(cutAngle) * cutDist, cy + sin(cutAngle) * cutDist, cutR, Path.Direction.CW)
        }
        outerPath.op(innerPath, Path.Op.DIFFERENCE)

        canvas.save()
        canvas.rotate(rng.nextFloatRange(-30f, 30f), cx, cy)
        canvas.drawPath(outerPath, fillPaint(alpha = rng.nextInt(215, 250)))
        canvas.restore()

        // Four-point sparkle stars
        val sparkleCount = rng.nextInt(3, 7)
        for (i in 0 until sparkleCount) {
            val sx = s * rng.nextFloatRange(0.12f, 0.88f)
            val sy = s * rng.nextFloatRange(0.12f, 0.88f)
            val sr = s * rng.nextFloatRange(0.025f, 0.068f)
            drawFourPointStar(canvas, sx, sy, sr, rng.nextInt(130, 240))
        }

        // Small background star dots
        val dotCount = rng.nextInt(6, 15)
        for (i in 0 until dotCount) {
            val dx = s * rng.nextFloatRange(0.08f, 0.92f)
            val dy = s * rng.nextFloatRange(0.08f, 0.92f)
            val dr = s * rng.nextFloatRange(0.008f, 0.022f)
            canvas.drawCircle(dx, dy, dr, fillPaint(alpha = rng.nextInt(70, 190)))
        }
    }

    private fun drawFourPointStar(canvas: Canvas, cx: Float, cy: Float, r: Float, alpha: Int) {
        val inner = r * 0.24f
        val path = Path().apply {
            moveTo(cx, cy - r)
            quadTo(cx + inner * 0.35f, cy - inner * 0.35f, cx + r, cy)
            quadTo(cx + inner * 0.35f, cy + inner * 0.35f, cx, cy + r)
            quadTo(cx - inner * 0.35f, cy + inner * 0.35f, cx - r, cy)
            quadTo(cx - inner * 0.35f, cy - inner * 0.35f, cx, cy - r)
            close()
        }
        canvas.drawPath(path, fillPaint(alpha))
    }

    // Design 5: Large kanji 音 — never mirrored or distorted; vary only size, position, slight rotation, and accents.
    private fun drawKanjiOto(canvas: Canvas, s: Float, rng: Random) {
        val cx = s * rng.nextFloatRange(0.40f, 0.60f)
        val cy = s * rng.nextFloatRange(0.40f, 0.60f)
        val textSize = s * rng.nextFloatRange(0.46f, 0.68f)
        val rotationDeg = rng.nextFloatRange(-10f, 10f)

        // Framing accents
        val frameStyle = rng.nextInt(3)
        val accentPaint = strokePaint(alpha = rng.nextInt(55, 130), width = s * rng.nextFloatRange(0.010f, 0.020f))
        when (frameStyle) {
            0 -> {
                val r = textSize * rng.nextFloatRange(0.62f, 0.78f)
                canvas.drawCircle(cx, cy, r, accentPaint)
            }
            1 -> {
                val half = textSize * rng.nextFloatRange(0.56f, 0.72f)
                val rect = RectF(cx - half, cy - half, cx + half, cy + half)
                canvas.drawRoundRect(rect, s * 0.05f, s * 0.05f, accentPaint)
            }
            else -> {
                val span = textSize * 0.56f
                val offset = textSize * rng.nextFloatRange(0.46f, 0.58f)
                canvas.drawLine(cx - span, cy - offset, cx + span, cy - offset, accentPaint)
                canvas.drawLine(cx - span, cy + offset, cx + span, cy + offset, accentPaint)
            }
        }

        // Corner decorative dots
        val dotCount = rng.nextInt(2, 5)
        for (i in 0 until dotCount) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            val d = textSize * rng.nextFloatRange(0.56f, 0.80f)
            canvas.drawCircle(cx + cos(a) * d, cy + sin(a) * d, s * rng.nextFloatRange(0.014f, 0.028f), fillPaint(alpha = rng.nextInt(70, 150)))
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ARTWORK_COLOR
            textAlign = Paint.Align.CENTER
            this.textSize = textSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bounds = Rect()
        textPaint.getTextBounds("音", 0, 1, bounds)
        val baselineY = cy - bounds.exactCenterY()

        canvas.save()
        canvas.rotate(rotationDeg, cx, cy)
        canvas.drawText("音", cx, baselineY, textPaint)
        canvas.restore()
    }

    // Design 6: Overlapping geometric shapes
    private fun drawOverlappingGeometry(canvas: Canvas, s: Float, rng: Random) {
        val shapeCount = rng.nextInt(4, 7)
        for (i in 0 until shapeCount) {
            val cx = s * rng.nextFloatRange(0.16f, 0.84f)
            val cy = s * rng.nextFloatRange(0.16f, 0.84f)
            val sz = s * rng.nextFloatRange(0.22f, 0.46f)
            val alpha = rng.nextInt(42, 165)
            val isStroke = i == shapeCount - 1 || rng.nextFloat() < 0.25f
            val paint = if (isStroke) {
                strokePaint(alpha = (alpha + 40).coerceAtMost(220), width = s * rng.nextFloatRange(0.012f, 0.026f))
            } else {
                fillPaint(alpha = alpha)
            }

            canvas.save()
            canvas.rotate(rng.nextFloatRange(0f, 360f), cx, cy)
            when (rng.nextInt(3)) {
                0 -> canvas.drawCircle(cx, cy, sz * 0.5f, paint)
                1 -> {
                    val halfW = sz * rng.nextFloatRange(0.40f, 0.58f)
                    val halfH = sz * rng.nextFloatRange(0.32f, 0.55f)
                    val rr = min(halfW, halfH) * rng.nextFloatRange(0.08f, 0.45f)
                    canvas.drawRoundRect(RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH), rr, rr, paint)
                }
                else -> {
                    val path = Path().apply {
                        val r = sz * 0.56f
                        for (v in 0 until 3) {
                            val a = (-90f + v * 120f) * (PI.toFloat() / 180f)
                            val vx = cx + cos(a) * r
                            val vy = cy + sin(a) * r
                            if (v == 0) moveTo(vx, vy) else lineTo(vx, vy)
                        }
                        close()
                    }
                    canvas.drawPath(path, paint)
                }
            }
            canvas.restore()
        }
    }

    // Design 7: Layered waves
    private fun drawLayeredWaves(canvas: Canvas, s: Float, rng: Random) {
        val waveCount = rng.nextInt(3, 6)
        val steps = 28
        val tilt = rng.nextFloatRange(-18f, 18f)

        canvas.save()
        canvas.rotate(tilt, s * 0.5f, s * 0.5f)
        for (i in 0 until waveCount) {
            val t = i.toFloat() / waveCount.toFloat()
            val baseY = s * (0.28f + t * 0.54f) + s * rng.nextFloatRange(-0.04f, 0.04f)
            val amp = s * rng.nextFloatRange(0.05f, 0.14f)
            val freq = rng.nextFloatRange(1.2f, 3.0f)
            val phase = rng.nextFloat() * 2f * PI.toFloat()
            val alpha = (48 + (t * 155).toInt()).coerceIn(42, 225)

            val path = Path().apply {
                val left = -s * 0.25f
                val right = s * 1.25f
                val span = right - left
                moveTo(left, s * 1.35f)
                for (step in 0..steps) {
                    val u = step.toFloat() / steps.toFloat()
                    val x = left + span * u
                    val y = baseY + sin(u * freq * PI.toFloat() + phase) * amp
                    lineTo(x, y)
                }
                lineTo(right, s * 1.35f)
                close()
            }
            canvas.drawPath(path, fillPaint(alpha = alpha))
        }
        canvas.restore()
    }

    // Design 8: Contour lines
    private fun drawContourLines(canvas: Canvas, s: Float, rng: Random) {
        val cx = s * rng.nextFloatRange(0.24f, 0.76f)
        val cy = s * rng.nextFloatRange(0.24f, 0.76f)
        val ringCount = rng.nextInt(6, 12)
        val wobbleFreq1 = rng.nextInt(2, 5).toFloat()
        val wobbleFreq2 = rng.nextInt(3, 7).toFloat()
        val phase1 = rng.nextFloat() * 2f * PI.toFloat()
        val phase2 = rng.nextFloat() * 2f * PI.toFloat()
        val wobbleAmp = rng.nextFloatRange(0.08f, 0.22f)
        val maxR = s * rng.nextFloatRange(0.58f, 0.88f)
        val stepR = maxR / ringCount.toFloat()
        val segments = 64

        for (i in 1..ringCount) {
            val baseR = stepR * i
            val alpha = (225 - i * (145 / ringCount)).coerceIn(55, 225)
            val width = s * rng.nextFloatRange(0.008f, 0.018f)
            val path = Path()
            for (seg in 0..segments) {
                val a = (seg.toFloat() / segments.toFloat()) * 2f * PI.toFloat()
                val mod = 1f + wobbleAmp * (0.65f * sin(a * wobbleFreq1 + phase1) + 0.35f * cos(a * wobbleFreq2 + phase2))
                val r = baseR * mod
                val x = cx + cos(a) * r
                val y = cy + sin(a) * r
                if (seg == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            canvas.drawPath(path, strokePaint(alpha = alpha, width = width))
        }
    }

    // Design 9: Soft glowing orbs (radial gradients only, no blur effects)
    private fun drawSoftGlowingOrbs(canvas: Canvas, s: Float, rng: Random) {
        val orbCount = rng.nextInt(3, 6)
        for (i in 0 until orbCount) {
            val cx = s * rng.nextFloatRange(0.12f, 0.88f)
            val cy = s * rng.nextFloatRange(0.12f, 0.88f)
            val r = s * rng.nextFloatRange(0.24f, 0.52f)
            val centerAlpha = rng.nextInt(120, 225)
            val midAlpha = (centerAlpha * 0.42f).toInt()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, r,
                    intArrayOf(
                        colorWithAlpha(ARTWORK_COLOR, centerAlpha),
                        colorWithAlpha(ARTWORK_COLOR, midAlpha),
                        colorWithAlpha(ARTWORK_COLOR, 0)
                    ),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, r, paint)
        }
    }

    private fun fillPaint(alpha: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorWithAlpha(ARTWORK_COLOR, alpha)
        style = Paint.Style.FILL
    }

    private fun strokePaint(alpha: Int, width: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colorWithAlpha(ARTWORK_COLOR, alpha)
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = width
    }

    private fun colorWithAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun blendColors(from: Int, to: Int, ratio: Float): Int {
        val r = ratio.coerceIn(0f, 1f)
        val inv = 1f - r
        return Color.rgb(
            (Color.red(from) * inv + Color.red(to) * r).toInt(),
            (Color.green(from) * inv + Color.green(to) * r).toInt(),
            (Color.blue(from) * inv + Color.blue(to) * r).toInt()
        )
    }

    private fun Random.nextFloatRange(min: Float, max: Float): Float =
        min + nextFloat() * (max - min)
}

@Preview(name = "Default Covers — All 50 + 12 Variations", widthDp = 420, heightDp = 1120)
@Composable
private fun DefaultCoverGeneratorPreview() {
    val context = LocalContext.current
    val all50Keys = remember {
        val found = arrayOfNulls<String>(50)
        var i = 0
        while (found.any { it == null } && i < 100_000) {
            val candidate = "preview_combo_$i"
            val s = DefaultCoverGenerator.resolveSpec(candidate).seed
            if (found[s] == null) found[s] = candidate
            i++
        }
        found.mapIndexed { idx, k -> k ?: "fallback_$idx" }
    }
    val sameComboKeys = remember {
        val targetSeed = 12 // Vinyl rings on #5B3DF5
        val list = mutableListOf<String>()
        var i = 0
        while (list.size < 12 && i < 100_000) {
            val candidate = "variation_track_$i"
            if (DefaultCoverGenerator.resolveSpec(candidate).seed == targetSeed) {
                list.add(candidate)
            }
            i++
        }
        list
    }

    Column(
        modifier = Modifier
            .background(androidx.compose.ui.graphics.Color(0xFF10131F))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "All 50 (10 designs × 5 colours)",
            color = androidx.compose.ui.graphics.Color(0xFFE8ECF6),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        all50Keys.chunked(5).forEach { rowKeys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowKeys.forEach { key ->
                    val bmp = remember(key) {
                        DefaultCoverGenerator.generate(key, sizePx = 128, context = context).asImageBitmap()
                    }
                    Image(
                        bitmap = bmp,
                        contentDescription = key,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "12 keys sharing one combination (Vinyl · #5B3DF5)",
            color = androidx.compose.ui.graphics.Color(0xFFE8ECF6),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        sameComboKeys.chunked(4).forEach { rowKeys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowKeys.forEach { key ->
                    val bmp = remember(key) {
                        DefaultCoverGenerator.generate(key, sizePx = 128, context = context).asImageBitmap()
                    }
                    Image(
                        bitmap = bmp,
                        contentDescription = key,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
            }
        }
    }
}
