package com.piene.app.overlay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import com.piene.app.model.PieColorStyle
import com.piene.app.model.PieThemeId
import com.piene.app.model.SliderKind
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Shared geometry, color resolution, shadow, bevel, and curved slider drawing
 * used by both the live [PieOverlayView] and all in-app live previews so they
 * render with 1:1 visual parity.
 */
object PieMenuGeometry {

    data class PieResolvedColors(
        val idle: Int,
        val active: Int,
        val onIdle: Int,
        val onActive: Int
    )

    fun isDarkSurface(surfaceColor: Int): Boolean =
        ColorUtils.calculateLuminance(surfaceColor) < 0.5

    fun resolvePieColors(
        style: PieColorStyle,
        accentColor: Int,
        onAccentColor: Int,
        surfaceColor: Int,
        onSurfaceColor: Int,
        idleAlphaMul: Float = 1f,
        activeAlphaMul: Float = 1f,
        theme: PieThemeId = PieThemeId.EXPRESSIVE
    ): PieResolvedColors {
        val isDark = isDarkSurface(surfaceColor)
        val baseIdle: Int
        val baseActive: Int
        val baseOnIdle: Int
        val baseOnActive: Int

        if (theme == PieThemeId.NEURAL_EXPRESSIVE) {
            when (style) {
                PieColorStyle.TONAL -> {
                    if (isDark) {
                        baseIdle = Color.argb(255, 20, 25, 44)
                        baseActive = Color.argb(255, 86, 120, 255)
                        baseOnIdle = Color.argb(255, 228, 236, 255)
                        baseOnActive = Color.WHITE
                    } else {
                        baseIdle = Color.argb(255, 237, 241, 255)
                        baseActive = Color.argb(255, 68, 110, 248)
                        baseOnIdle = Color.argb(255, 24, 31, 58)
                        baseOnActive = Color.WHITE
                    }
                }
                PieColorStyle.VIBRANT -> {
                    if (isDark) {
                        baseIdle = Color.argb(255, 27, 24, 56)
                        baseActive = Color.argb(255, 128, 102, 255)
                        baseOnIdle = Color.argb(255, 240, 236, 255)
                        baseOnActive = Color.WHITE
                    } else {
                        baseIdle = Color.argb(255, 232, 234, 255)
                        baseActive = Color.argb(255, 96, 82, 246)
                        baseOnIdle = Color.argb(255, 26, 23, 64)
                        baseOnActive = Color.WHITE
                    }
                }
                PieColorStyle.MONOCHROME -> {
                    if (isDark) {
                        baseIdle = Color.argb(255, 26, 29, 40)
                        baseActive = Color.argb(255, 236, 242, 255)
                        baseOnIdle = Color.argb(255, 232, 237, 248)
                        baseOnActive = Color.argb(255, 16, 20, 32)
                    } else {
                        baseIdle = Color.argb(255, 234, 238, 248)
                        baseActive = Color.argb(255, 24, 29, 46)
                        baseOnIdle = Color.argb(255, 24, 29, 46)
                        baseOnActive = Color.WHITE
                    }
                }
            }
        } else {
            when (style) {
                PieColorStyle.TONAL -> {
                    baseIdle = surfaceColor
                    baseActive = accentColor
                    baseOnIdle = onSurfaceColor
                    baseOnActive = onAccentColor
                }
                PieColorStyle.VIBRANT -> {
                    baseIdle = ColorUtils.blendARGB(surfaceColor, accentColor, if (isDark) 0.24f else 0.18f)
                    val hsv = FloatArray(3)
                    Color.colorToHSV(accentColor, hsv)
                    hsv[1] = (hsv[1] * 1.32f + 0.10f).coerceIn(0f, 1f)
                    hsv[2] = if (isDark) (hsv[2] * 1.06f).coerceIn(0f, 1f) else (hsv[2] * 0.94f).coerceIn(0f, 1f)
                    baseActive = Color.HSVToColor(hsv)
                    baseOnIdle = onSurfaceColor
                    baseOnActive = if (ColorUtils.calculateLuminance(baseActive) > 0.45) {
                        Color.argb(255, 22, 16, 14)
                    } else {
                        Color.WHITE
                    }
                }
                PieColorStyle.MONOCHROME -> {
                    if (isDark) {
                        baseIdle = Color.argb(255, 42, 42, 45)
                        baseActive = Color.WHITE
                        baseOnIdle = Color.argb(255, 240, 240, 244)
                        baseOnActive = Color.argb(255, 20, 20, 22)
                    } else {
                        baseIdle = Color.argb(255, 228, 228, 232)
                        baseActive = Color.argb(255, 28, 28, 30)
                        baseOnIdle = Color.argb(255, 28, 28, 30)
                        baseOnActive = Color.WHITE
                    }
                }
            }
        }

        return PieResolvedColors(
            idle = withAlpha(baseIdle, idleAlphaMul),
            active = withAlpha(baseActive, activeAlphaMul),
            onIdle = withAlpha(baseOnIdle, idleAlphaMul),
            onActive = withAlpha(baseOnActive, activeAlphaMul)
        )
    }

    fun withAlpha(color: Int, alphaMul: Float): Int {
        val a = (255f * alphaMul).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    fun createNeuralActiveShader(
        cx: Float,
        cy: Float,
        style: PieColorStyle,
        isDark: Boolean,
        alphaMul: Float,
        phaseDeg: Float = 0f
    ): Shader {
        val rawColors = when (style) {
            PieColorStyle.TONAL -> intArrayOf(
                Color.rgb(56, 182, 255),   // Sky cyan spark
                Color.rgb(66, 133, 244),   // Google sapphire blue
                Color.rgb(107, 114, 255),  // Neural indigo
                Color.rgb(155, 114, 203),  // Gemini amethyst
                Color.rgb(217, 101, 112),  // Warm neural orchid-coral
                Color.rgb(122, 138, 255),  // Periwinkle bridge
                Color.rgb(56, 182, 255)    // Seamless wrap
            )
            PieColorStyle.VIBRANT -> intArrayOf(
                Color.rgb(34, 211, 238),   // Luminous cyan
                Color.rgb(59, 130, 246),   // Electric blue
                Color.rgb(139, 92, 246),   // Vivid violet
                Color.rgb(217, 70, 239),   // Iridescent orchid
                Color.rgb(244, 114, 182),  // Rose sparkle
                Color.rgb(99, 102, 241),   // Deep indigo
                Color.rgb(34, 211, 238)
            )
            PieColorStyle.MONOCHROME -> if (isDark) {
                intArrayOf(
                    Color.rgb(212, 224, 255),
                    Color.rgb(255, 255, 255),
                    Color.rgb(196, 210, 248),
                    Color.rgb(240, 244, 255),
                    Color.rgb(212, 224, 255)
                )
            } else {
                intArrayOf(
                    Color.rgb(24, 30, 50),
                    Color.rgb(54, 66, 104),
                    Color.rgb(28, 34, 58),
                    Color.rgb(66, 78, 118),
                    Color.rgb(24, 30, 50)
                )
            }
        }
        val colors = IntArray(rawColors.size) { withAlpha(rawColors[it], alphaMul) }
        val shader = SweepGradient(cx, cy, colors, null)
        val matrix = Matrix().apply { setRotate(phaseDeg - 35f, cx, cy) }
        shader.setLocalMatrix(matrix)
        return shader
    }

    fun createNeuralIdleShader(
        cx: Float,
        cy: Float,
        innerR: Float,
        outerR: Float,
        style: PieColorStyle,
        isDark: Boolean,
        alphaMul: Float
    ): Shader {
        val safeOuter = outerR.coerceAtLeast(16f)
        val innerStop = (innerR / safeOuter).coerceIn(0f, 0.85f)
        val rawColors = when (style) {
            PieColorStyle.TONAL -> if (isDark) {
                intArrayOf(
                    Color.rgb(17, 21, 38),
                    Color.rgb(25, 32, 56),
                    Color.rgb(34, 42, 74)
                )
            } else {
                intArrayOf(
                    Color.rgb(230, 236, 255),
                    Color.rgb(242, 245, 255),
                    Color.rgb(251, 252, 255)
                )
            }
            PieColorStyle.VIBRANT -> if (isDark) {
                intArrayOf(
                    Color.rgb(22, 19, 48),
                    Color.rgb(34, 29, 72),
                    Color.rgb(48, 38, 96)
                )
            } else {
                intArrayOf(
                    Color.rgb(224, 228, 255),
                    Color.rgb(238, 240, 255),
                    Color.rgb(250, 248, 255)
                )
            }
            PieColorStyle.MONOCHROME -> if (isDark) {
                intArrayOf(
                    Color.rgb(22, 24, 34),
                    Color.rgb(32, 36, 48),
                    Color.rgb(44, 49, 64)
                )
            } else {
                intArrayOf(
                    Color.rgb(226, 230, 242),
                    Color.rgb(238, 241, 250),
                    Color.rgb(249, 250, 254)
                )
            }
        }
        val colors = IntArray(rawColors.size) { withAlpha(rawColors[it], alphaMul) }
        val stops = floatArrayOf(innerStop, (innerStop + 1f) * 0.52f, 1f)
        return RadialGradient(cx, cy, safeOuter, colors, stops, Shader.TileMode.CLAMP)
    }

    fun createNeuralRimShader(
        cx: Float,
        cy: Float,
        style: PieColorStyle,
        isDark: Boolean,
        isActive: Boolean,
        alphaMul: Float,
        phaseDeg: Float = 0f
    ): Shader {
        val rimAlpha = if (isActive) {
            (if (isDark) 0.94f else 0.88f) * alphaMul
        } else {
            (if (isDark) 0.52f else 0.56f) * alphaMul
        }
        val rawColors = when (style) {
            PieColorStyle.MONOCHROME -> if (isDark) {
                intArrayOf(
                    Color.rgb(255, 255, 255),
                    Color.rgb(176, 194, 232),
                    Color.rgb(236, 242, 255),
                    Color.rgb(164, 182, 224),
                    Color.rgb(255, 255, 255)
                )
            } else {
                intArrayOf(
                    Color.rgb(92, 108, 152),
                    Color.rgb(156, 170, 210),
                    Color.rgb(74, 88, 130),
                    Color.rgb(144, 160, 202),
                    Color.rgb(92, 108, 152)
                )
            }
            PieColorStyle.VIBRANT -> intArrayOf(
                Color.rgb(125, 243, 255),
                Color.rgb(96, 165, 250),
                Color.rgb(192, 132, 252),
                Color.rgb(249, 168, 212),
                Color.rgb(129, 140, 248),
                Color.rgb(125, 243, 255)
            )
            PieColorStyle.TONAL -> if (isActive) {
                intArrayOf(
                    Color.rgb(186, 236, 255),
                    Color.rgb(124, 179, 255),
                    Color.rgb(196, 162, 255),
                    Color.rgb(255, 178, 194),
                    Color.rgb(148, 184, 255),
                    Color.rgb(186, 236, 255)
                )
            } else {
                intArrayOf(
                    Color.rgb(96, 200, 255),
                    Color.rgb(98, 146, 255),
                    Color.rgb(174, 132, 232),
                    Color.rgb(228, 134, 156),
                    Color.rgb(112, 160, 255),
                    Color.rgb(96, 200, 255)
                )
            }
        }
        val colors = IntArray(rawColors.size) { withAlpha(rawColors[it], rimAlpha) }
        val shader = SweepGradient(cx, cy, colors, null)
        val matrix = Matrix().apply { setRotate(phaseDeg + 15f, cx, cy) }
        shader.setLocalMatrix(matrix)
        return shader
    }

    fun drawNeuralAuraBackdrop(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        outerR: Float,
        style: PieColorStyle,
        isDark: Boolean,
        alphaMul: Float,
        phaseDeg: Float = 0f
    ) {
        if (alphaMul <= 0.02f) return
        val auraR = (outerR * 1.42f).coerceAtLeast(24f)
        val peakAlpha = (if (isDark) 0.30f else 0.20f) * alphaMul
        val midAlpha = (if (isDark) 0.16f else 0.10f) * alphaMul
        val (c1, c2) = when (style) {
            PieColorStyle.MONOCHROME -> Color.rgb(148, 168, 220) to Color.rgb(192, 204, 238)
            PieColorStyle.VIBRANT -> Color.rgb(99, 102, 241) to Color.rgb(217, 70, 239)
            PieColorStyle.TONAL -> Color.rgb(66, 133, 244) to Color.rgb(155, 114, 203)
        }
        val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                auraR,
                intArrayOf(
                    withAlpha(c1, peakAlpha),
                    withAlpha(c2, midAlpha),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0.28f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, auraR, auraPaint)

        // Subtle luminous neural shimmer ring orbiting just beneath the outer edge
        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = (outerR * 0.085f).coerceAtLeast(4f)
            shader = createNeuralRimShader(cx, cy, style, isDark, isActive = false, alphaMul = alphaMul * 0.24f, phaseDeg = phaseDeg)
        }
        canvas.drawCircle(cx, cy, outerR * 0.94f, ringPaint)
    }

    fun applyNeuralShadow(
        paint: Paint,
        shadowPercent: Int,
        shadowSoftnessPercent: Int,
        unitPx: Float,
        isActive: Boolean,
        isDark: Boolean,
        alphaMul: Float = 1f
    ) {
        if (shadowPercent <= 0 || alphaMul <= 0.02f) {
            paint.clearShadowLayer()
            return
        }
        val strength = (shadowPercent / 100f).coerceIn(0f, 1f)
        val radius = (2.5f + (shadowSoftnessPercent / 100f) * 18f) * unitPx
        val dy = (if (isActive) 1.5f else 1.8f + (shadowSoftnessPercent / 100f) * 3.0f) * unitPx
        val glowColor = if (isActive) {
            val a = ((strength * 175f + 35f) * alphaMul).toInt().coerceIn(0, 215)
            if (isDark) Color.argb(a, 108, 126, 255) else Color.argb(a, 78, 108, 248)
        } else {
            val a = (strength * 140f * alphaMul).toInt().coerceIn(0, 180)
            if (isDark) Color.argb(a, 8, 12, 32) else Color.argb(a, 54, 72, 148)
        }
        paint.setShadowLayer(radius.coerceAtLeast(0.5f), 0f, dy, glowColor)
    }

    fun drawNeuralStyledPath(
        canvas: Canvas,
        path: Path,
        fillPaint: Paint,
        strokePaint: Paint,
        cx: Float,
        cy: Float,
        innerR: Float,
        outerR: Float,
        isActive: Boolean,
        style: PieColorStyle,
        isDark: Boolean,
        alphaMul: Float,
        phaseDeg: Float,
        unitPx: Float,
        bevelEnabled: Boolean,
        shadowPercent: Int,
        shadowSoftnessPercent: Int
    ) {
        applyNeuralShadow(fillPaint, shadowPercent, shadowSoftnessPercent, unitPx, isActive, isDark, alphaMul)
        fillPaint.shader = if (isActive) {
            createNeuralActiveShader(cx, cy, style, isDark, alphaMul, phaseDeg)
        } else {
            createNeuralIdleShader(cx, cy, innerR, outerR, style, isDark, alphaMul)
        }
        canvas.drawPath(path, fillPaint)
        fillPaint.shader = null

        // Signature Gemini iridescent rim lighting
        val rimWidth = (if (isActive) 1.65f else 1.2f) * unitPx
        strokePaint.shader = createNeuralRimShader(cx, cy, style, isDark, isActive, alphaMul, phaseDeg)
        strokePaint.strokeWidth = rimWidth.coerceAtLeast(0.95f)
        canvas.drawPath(path, strokePaint)
        strokePaint.shader = null

        if (bevelEnabled) {
            strokePaint.color = Color.argb(((if (isActive) 92f else 54f) * alphaMul).toInt().coerceIn(0, 255), 255, 255, 255)
            strokePaint.strokeWidth = (0.85f * unitPx).coerceAtLeast(0.65f)
            canvas.drawPath(path, strokePaint)
        }
    }

    fun drawNeuralStyledHub(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        hubR: Float,
        hubPaint: Paint,
        strokePaint: Paint,
        style: PieColorStyle,
        isDark: Boolean,
        alphaMul: Float,
        phaseDeg: Float,
        unitPx: Float,
        bevelEnabled: Boolean,
        shadowPercent: Int,
        shadowSoftnessPercent: Int
    ) {
        applyNeuralShadow(hubPaint, shadowPercent, shadowSoftnessPercent, unitPx, isActive = false, isDark = isDark, alphaMul = alphaMul)
        hubPaint.shader = createNeuralIdleShader(cx, cy, 0f, hubR, style, isDark, alphaMul)
        canvas.drawCircle(cx, cy, hubR, hubPaint)
        hubPaint.shader = null

        // Luminous iridescent Gemini ring around the center orb
        strokePaint.shader = createNeuralRimShader(cx, cy, style, isDark, isActive = true, alphaMul = alphaMul * 0.78f, phaseDeg = phaseDeg)
        strokePaint.strokeWidth = (1.55f * unitPx).coerceAtLeast(1.0f)
        canvas.drawCircle(cx, cy, hubR, strokePaint)
        strokePaint.shader = null

        if (bevelEnabled) {
            strokePaint.color = Color.argb((64 * alphaMul).toInt().coerceIn(0, 255), 255, 255, 255)
            strokePaint.strokeWidth = (0.85f * unitPx).coerceAtLeast(0.65f)
            canvas.drawCircle(cx, cy, (hubR - 1.2f * unitPx).coerceAtLeast(2f), strokePaint)
        }
    }

    fun computeTotalSpanDeg(sliceCount: Int, fillTheEdge: Boolean): Float {
        if (fillTheEdge) return 175f
        return (sliceCount.coerceAtLeast(1) * 28f).coerceIn(72f, 175f)
    }

    fun computeSliceGapDeg(isSolidMerged: Boolean, sliceGapDp: Int): Float {
        if (isSolidMerged) return 0f
        if (sliceGapDp <= 0) return 0.4f
        return (sliceGapDp * 0.42f).coerceIn(0.6f, 6f)
    }

    fun applyShadow(
        paint: Paint,
        shadowPercent: Int,
        shadowSoftnessPercent: Int,
        unitPx: Float,
        alphaMul: Float = 1f
    ) {
        if (shadowPercent <= 0 || alphaMul <= 0.02f) {
            paint.clearShadowLayer()
            return
        }
        val alpha = ((shadowPercent / 100f) * 145f * alphaMul).toInt().coerceIn(0, 185)
        val radius = (1.5f + (shadowSoftnessPercent / 100f) * 16f) * unitPx
        val dy = (1.2f + (shadowSoftnessPercent / 100f) * 3.8f) * unitPx
        paint.setShadowLayer(radius.coerceAtLeast(0.5f), 0f, dy, Color.argb(alpha, 0, 0, 0))
    }

    fun centroidRadius(innerR: Float, outerR: Float, sweepDeg: Float): Float {
        val denom = (outerR * outerR - innerR * innerR).coerceAtLeast(1f)
        val radialCentroid = (2f / 3f) * (outerR * outerR * outerR - innerR * innerR * innerR) / denom
        val halfRad = Math.toRadians((sweepDeg * 0.5).coerceAtLeast(0.5))
        val angularFactor = (sin(halfRad) / halfRad).toFloat()
        return radialCentroid * angularFactor
    }

    fun buildRoundedAnnularSector(
        cx: Float,
        cy: Float,
        innerR: Float,
        outerR: Float,
        startAngleDeg: Float,
        sweepAngleDeg: Float,
        cornerRadius: Float,
        startEdgeCornerRadius: Float = cornerRadius,
        endEdgeCornerRadius: Float = cornerRadius
    ): Path {
        val path = Path()
        val safeInner = innerR.coerceAtLeast(2f)
        val safeOuter = outerR.coerceAtLeast(safeInner + 4f)
        val safeSweep = sweepAngleDeg.coerceAtLeast(1f)
        val radialThickness = (safeOuter - safeInner).coerceAtLeast(4f)
        val sweepRad = Math.toRadians(safeSweep.toDouble()).toFloat()
        val outerArcLen = (safeOuter * sweepRad).coerceAtLeast(4f)
        val innerArcLen = (safeInner * sweepRad).coerceAtLeast(4f)

        val maxOuterCorner = min(radialThickness * 0.56f, outerArcLen * 0.52f).coerceAtLeast(1.5f)
        val maxInnerCorner = min(radialThickness * 0.44f, innerArcLen * 0.46f).coerceAtLeast(1.5f)

        var outerCr0 = startEdgeCornerRadius.coerceIn(1.5f, maxOuterCorner)
        var innerCr0 = startEdgeCornerRadius.coerceIn(1.5f, maxInnerCorner)
        if (outerCr0 + innerCr0 > radialThickness * 0.94f) {
            val scale = (radialThickness * 0.94f) / (outerCr0 + innerCr0)
            outerCr0 *= scale
            innerCr0 *= scale
        }

        var outerCr1 = endEdgeCornerRadius.coerceIn(1.5f, maxOuterCorner)
        var innerCr1 = endEdgeCornerRadius.coerceIn(1.5f, maxInnerCorner)
        if (outerCr1 + innerCr1 > radialThickness * 0.94f) {
            val scale = (radialThickness * 0.94f) / (outerCr1 + innerCr1)
            outerCr1 *= scale
            innerCr1 *= scale
        }

        var outerAngOff0 = Math.toDegrees((outerCr0 / safeOuter).toDouble()).toFloat()
        var outerAngOff1 = Math.toDegrees((outerCr1 / safeOuter).toDouble()).toFloat()
        if (outerAngOff0 + outerAngOff1 > safeSweep * 0.92f) {
            val scale = (safeSweep * 0.92f) / (outerAngOff0 + outerAngOff1).coerceAtLeast(0.01f)
            outerAngOff0 *= scale
            outerAngOff1 *= scale
        }

        var innerAngOff0 = Math.toDegrees((innerCr0 / safeInner).toDouble()).toFloat()
        var innerAngOff1 = Math.toDegrees((innerCr1 / safeInner).toDouble()).toFloat()
        if (innerAngOff0 + innerAngOff1 > safeSweep * 0.92f) {
            val scale = (safeSweep * 0.92f) / (innerAngOff0 + innerAngOff1).coerceAtLeast(0.01f)
            innerAngOff0 *= scale
            innerAngOff1 *= scale
        }

        val a0 = startAngleDeg
        val a1 = startAngleDeg + safeSweep

        fun pt(r: Float, deg: Float): Pair<Float, Float> {
            val rad = Math.toRadians(deg.toDouble())
            return (cx + cos(rad).toFloat() * r) to (cy + sin(rad).toFloat() * r)
        }

        val outerRect = RectF(cx - safeOuter, cy - safeOuter, cx + safeOuter, cy + safeOuter)
        val innerRect = RectF(cx - safeInner, cy - safeInner, cx + safeInner, cy + safeInner)

        val (sx, sy) = pt(safeInner + innerCr0, a0)
        val (o0BeforeX, o0BeforeY) = pt(safeOuter - outerCr0, a0)
        val (o0CtrlX, o0CtrlY) = pt(safeOuter, a0)
        val (o0AfterX, o0AfterY) = pt(safeOuter, a0 + outerAngOff0)

        val (o1CtrlX, o1CtrlY) = pt(safeOuter, a1)
        val (o1AfterX, o1AfterY) = pt(safeOuter - outerCr1, a1)

        val (i1BeforeX, i1BeforeY) = pt(safeInner + innerCr1, a1)
        val (i1CtrlX, i1CtrlY) = pt(safeInner, a1)
        val (i1AfterX, i1AfterY) = pt(safeInner, a1 - innerAngOff1)

        val (i0CtrlX, i0CtrlY) = pt(safeInner, a0)

        path.moveTo(sx, sy)
        path.lineTo(o0BeforeX, o0BeforeY)
        path.quadTo(o0CtrlX, o0CtrlY, o0AfterX, o0AfterY)
        path.arcTo(outerRect, a0 + outerAngOff0, (safeSweep - outerAngOff0 - outerAngOff1).coerceAtLeast(0.5f), false)
        path.quadTo(o1CtrlX, o1CtrlY, o1AfterX, o1AfterY)
        path.lineTo(i1BeforeX, i1BeforeY)
        path.quadTo(i1CtrlX, i1CtrlY, i1AfterX, i1AfterY)
        path.arcTo(innerRect, a1 - innerAngOff1, -(safeSweep - innerAngOff0 - innerAngOff1).coerceAtLeast(0.5f), false)
        path.quadTo(i0CtrlX, i0CtrlY, sx, sy)
        path.close()
        return path
    }

    fun buildSliderSegmentPath(
        cx: Float,
        cy: Float,
        innerR: Float,
        outerR: Float,
        fromDeg: Float,
        toDeg: Float,
        pillAtFrom: Boolean,
        pillAtTo: Boolean,
        unitPx: Float
    ): Path {
        val a0: Float
        val a1: Float
        val roundStart: Boolean
        val roundEnd: Boolean
        if (toDeg >= fromDeg) {
            a0 = fromDeg
            a1 = toDeg
            roundStart = pillAtFrom
            roundEnd = pillAtTo
        } else {
            a0 = toDeg
            a1 = fromDeg
            roundStart = pillAtTo
            roundEnd = pillAtFrom
        }

        val safeInner = innerR.coerceAtLeast(2f)
        val safeOuter = outerR.coerceAtLeast(safeInner + 4f)
        val sweep = (a1 - a0).coerceAtLeast(0.5f)
        val midR = (safeInner + safeOuter) * 0.5f
        val pillR = (safeOuter - safeInner) * 0.5f
        val flatCorner = (3.5f * unitPx).coerceAtMost(pillR * 0.45f)
        val flatOuterOff = Math.toDegrees((flatCorner / safeOuter).toDouble()).toFloat().coerceAtMost(sweep * 0.35f)
        val flatInnerOff = Math.toDegrees((flatCorner / safeInner).toDouble()).toFloat().coerceAtMost(sweep * 0.35f)

        val outerRect = RectF(cx - safeOuter, cy - safeOuter, cx + safeOuter, cy + safeOuter)
        val innerRect = RectF(cx - safeInner, cy - safeInner, cx + safeInner, cy + safeInner)

        fun pt(r: Float, deg: Float): Pair<Float, Float> {
            val rad = Math.toRadians(deg.toDouble())
            return (cx + cos(rad).toFloat() * r) to (cy + sin(rad).toFloat() * r)
        }

        val path = Path()
        val outerStart = if (roundStart) a0 else a0 + flatOuterOff
        val outerEnd = if (roundEnd) a1 else a1 - flatOuterOff
        val innerStart = if (roundStart) a0 else a0 + flatInnerOff
        val innerEnd = if (roundEnd) a1 else a1 - flatInnerOff

        val (osX, osY) = pt(safeOuter, outerStart)
        path.moveTo(osX, osY)

        if (outerEnd > outerStart) {
            path.arcTo(outerRect, outerStart, outerEnd - outerStart, false)
        }

        if (roundEnd) {
            val (cX, cY) = pt(midR, a1)
            val capRect = RectF(cX - pillR, cY - pillR, cX + pillR, cY + pillR)
            path.arcTo(capRect, a1, 180f, false)
        } else {
            val (oCtrlX, oCtrlY) = pt(safeOuter, a1)
            val (oInX, oInY) = pt(safeOuter - flatCorner, a1)
            val (iOutX, iOutY) = pt(safeInner + flatCorner, a1)
            val (iCtrlX, iCtrlY) = pt(safeInner, a1)
            val (iEndX, iEndY) = pt(safeInner, innerEnd)
            path.quadTo(oCtrlX, oCtrlY, oInX, oInY)
            path.lineTo(iOutX, iOutY)
            path.quadTo(iCtrlX, iCtrlY, iEndX, iEndY)
        }

        if (innerEnd > innerStart) {
            path.arcTo(innerRect, innerEnd, -(innerEnd - innerStart), false)
        }

        if (roundStart) {
            val (cX, cY) = pt(midR, a0)
            val capRect = RectF(cX - pillR, cY - pillR, cX + pillR, cY + pillR)
            path.arcTo(capRect, a0 + 180f, 180f, false)
        } else {
            val (iCtrlX, iCtrlY) = pt(safeInner, a0)
            val (iOutX, iOutY) = pt(safeInner + flatCorner, a0)
            val (oInX, oInY) = pt(safeOuter - flatCorner, a0)
            val (oCtrlX, oCtrlY) = pt(safeOuter, a0)
            path.quadTo(iCtrlX, iCtrlY, iOutX, iOutY)
            path.lineTo(oInX, oInY)
            path.quadTo(oCtrlX, oCtrlY, osX, osY)
        }

        path.close()
        return path
    }

    enum class SliderBandSlot { TOP, MIDDLE, BOTTOM }

    data class SliderBandLayout(
        val slot: SliderBandSlot,
        val kind: SliderKind,
        val startRel: Float,
        val endRel: Float,
        val hitMinRel: Float,
        val hitMaxRel: Float
    )

    fun computeSliderBandLayouts(
        top: SliderKind,
        middle: SliderKind,
        bottom: SliderKind,
        fillLeftToRight: Boolean = false
    ): List<SliderBandLayout> {
        val active = buildList {
            if (top != SliderKind.OFF) add(SliderBandSlot.TOP to top)
            if (middle != SliderKind.OFF) add(SliderBandSlot.MIDDLE to middle)
            if (bottom != SliderKind.OFF) add(SliderBandSlot.BOTTOM to bottom)
        }
        if (active.isEmpty()) return emptyList()

        fun makeBand(
            slot: SliderBandSlot,
            kind: SliderKind,
            minRel: Float,
            maxRel: Float,
            hitMin: Float,
            hitMax: Float
        ): SliderBandLayout = SliderBandLayout(
            slot = slot,
            kind = kind,
            startRel = if (fillLeftToRight) minRel else maxRel,
            endRel = if (fillLeftToRight) maxRel else minRel,
            hitMinRel = hitMin,
            hitMaxRel = hitMax
        )

        return when (active.size) {
            1 -> {
                val (slot, kind) = active[0]
                listOf(makeBand(slot, kind, -87.5f, 87.5f, -180f, 180f))
            }
            2 -> {
                val (s0, k0) = active[0]
                val (s1, k1) = active[1]
                listOf(
                    makeBand(s0, k0, -87.5f, -2.0f, -180f, 0f),
                    makeBand(s1, k1, 2.0f, 87.5f, 0f, 180f)
                )
            }
            else -> {
                val (s0, k0) = active[0]
                val (s1, k1) = active[1]
                val (s2, k2) = active[2]
                listOf(
                    makeBand(s0, k0, -87.5f, -31.5f, -180f, -29.5f),
                    makeBand(s1, k1, -27.5f, 27.5f, -29.5f, 29.5f),
                    makeBand(s2, k2, 31.5f, 87.5f, 29.5f, 180f)
                )
            }
        }
    }

    fun pickSliderBand(
        layouts: List<SliderBandLayout>,
        relAngleDeg: Float
    ): SliderBandLayout? {
        if (layouts.isEmpty()) return null
        if (layouts.size == 1) return layouts[0]
        return layouts.firstOrNull { relAngleDeg >= it.hitMinRel && relAngleDeg <= it.hitMaxRel }
            ?: layouts.minByOrNull { abs(relAngleDeg - (it.startRel + it.endRel) * 0.5f) }
    }

    fun drawSingleCurvedSlider(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        innerR: Float,
        outerR: Float,
        kind: SliderKind,
        fraction: Float,
        startRel: Float,
        endRel: Float,
        unitPx: Float,
        fillPaint: Paint,
        trackPaint: Paint,
        thumbPaint: Paint,
        dotPaint: Paint,
        bevelPaint: Paint?,
        activeIconTint: Int,
        idleIconTint: Int,
        relToCanvasCenter: (Float) -> Float
    ) {
        val midR = (innerR + outerR) * 0.5f
        val thickness = (outerR - innerR).coerceAtLeast(2f)
        val capHalfDeg = Math.toDegrees((thickness * 0.5 / midR.coerceAtLeast(1f))).toFloat()

        val cStartRaw = relToCanvasCenter(startRel)
        val cEndRaw = relToCanvasCenter(endRel)
        val rawSweep = cEndRaw - cStartRaw
        val dir = if (rawSweep >= 0f) 1f else -1f
        val rawAbsSpan = abs(rawSweep).coerceAtLeast(1f)

        val cStart = cStartRaw + dir * capHalfDeg
        val cEnd = cEndRaw - dir * capHalfDeg
        val clampedFrac = fraction.coerceIn(0f, 1f)

        val splitCanvas = cStartRaw + dir * (rawAbsSpan * clampedFrac)
        val gapHalfDeg = 1.8f

        val iconPassSpan = (capHalfDeg * 3.8f).coerceAtMost(rawAbsSpan * 0.55f)
        val fillDistFromRawStart = abs(splitCanvas - cStartRaw)
        val iconProgress = (fillDistFromRawStart / iconPassSpan.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val easedRoundProgress = iconProgress * iconProgress * (3f - 2f * iconProgress)

        val fillEndCanvas = splitCanvas - dir * gapHalfDeg
        val fillSweep = (fillEndCanvas - cStartRaw) * dir
        if (fillSweep > 1.2f) {
            val fillPath = if (iconProgress >= 0.99f) {
                buildSliderSegmentPath(
                    cx = cx,
                    cy = cy,
                    innerR = innerR,
                    outerR = outerR,
                    fromDeg = cStart,
                    toDeg = fillEndCanvas,
                    pillAtFrom = true,
                    pillAtTo = false,
                    unitPx = unitPx
                )
            } else {
                val edgeCornerR = thickness * (0.14f + 0.34f * easedRoundProgress)
                val innerCornerR = 4.5f * unitPx
                val isStartAtA0 = dir > 0f
                buildRoundedAnnularSector(
                    cx = cx,
                    cy = cy,
                    innerR = innerR,
                    outerR = outerR,
                    startAngleDeg = minOf(cStartRaw, fillEndCanvas),
                    sweepAngleDeg = abs(fillEndCanvas - cStartRaw),
                    cornerRadius = innerCornerR,
                    startEdgeCornerRadius = if (isStartAtA0) edgeCornerR else innerCornerR,
                    endEdgeCornerRadius = if (isStartAtA0) innerCornerR else edgeCornerR
                )
            }
            canvas.drawPath(fillPath, fillPaint)
            if (bevelPaint != null) canvas.drawPath(fillPath, bevelPaint)
        }

        val emptyStartCanvas = splitCanvas + dir * gapHalfDeg
        val emptySweep = (cEndRaw - emptyStartCanvas) * dir
        if (emptySweep > 1.2f) {
            val emptyDistFromRawEnd = abs(cEndRaw - splitCanvas)
            val emptyEndProgress = (emptyDistFromRawEnd / iconPassSpan.coerceAtLeast(1f)).coerceIn(0f, 1f)
            val easedEmptyRound = emptyEndProgress * emptyEndProgress * (3f - 2f * emptyEndProgress)

            val emptyPath = if (emptyEndProgress >= 0.99f) {
                buildSliderSegmentPath(
                    cx = cx,
                    cy = cy,
                    innerR = innerR,
                    outerR = outerR,
                    fromDeg = emptyStartCanvas,
                    toDeg = cEnd,
                    pillAtFrom = false,
                    pillAtTo = true,
                    unitPx = unitPx
                )
            } else {
                val edgeCornerR = thickness * (0.14f + 0.34f * easedEmptyRound)
                val innerCornerR = 4.5f * unitPx
                val isEndAtA0 = dir < 0f
                buildRoundedAnnularSector(
                    cx = cx,
                    cy = cy,
                    innerR = innerR,
                    outerR = outerR,
                    startAngleDeg = minOf(emptyStartCanvas, cEndRaw),
                    sweepAngleDeg = abs(cEndRaw - emptyStartCanvas),
                    cornerRadius = innerCornerR,
                    startEdgeCornerRadius = if (isEndAtA0) edgeCornerR else innerCornerR,
                    endEdgeCornerRadius = if (isEndAtA0) innerCornerR else edgeCornerR
                )
            }
            canvas.drawPath(emptyPath, trackPaint)
            if (bevelPaint != null) canvas.drawPath(emptyPath, bevelPaint)

            if (emptySweep > capHalfDeg * 1.15f) {
                val endRad = Math.toRadians(cEnd.toDouble())
                canvas.drawCircle(
                    cx + cos(endRad).toFloat() * midR,
                    cy + sin(endRad).toFloat() * midR,
                    (2.5f * unitPx).coerceAtLeast(1.6f),
                    dotPaint
                )
            }
        }

        // Thumb divider tick
        val divRad = Math.toRadians(splitCanvas.toDouble())
        val tickExtend = (5.5f * unitPx).coerceAtLeast(2.2f)
        val tickInner = innerR - tickExtend
        val tickOuter = outerR + tickExtend
        canvas.drawLine(
            cx + cos(divRad).toFloat() * tickInner,
            cy + sin(divRad).toFloat() * tickInner,
            cx + cos(divRad).toFloat() * tickOuter,
            cy + sin(divRad).toFloat() * tickOuter,
            thumbPaint
        )

        // Start icon
        val iconRad = Math.toRadians(cStart.toDouble())
        val ix = cx + cos(iconRad).toFloat() * midR
        val iy = cy + sin(iconRad).toFloat() * midR
        val iconTint = if (fillDistFromRawStart >= capHalfDeg * 1.15f) activeIconTint else idleIconTint
        val iconSize = (thickness * 0.52f).coerceAtLeast(5f)
        PieCanvasIcons.drawSliderIcon(canvas, kind, ix, iy, iconSize, iconTint)
    }

    fun drawOutwardChevron(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        canvasDeg: Float,
        color: Int,
        alpha: Int,
        unitPx: Float
    ) {
        val indAngle = Math.toRadians(canvasDeg.toDouble())
        val bx = cx + cos(indAngle).toFloat() * radius
        val by = cy + sin(indAngle).toFloat() * radius
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = (1.9f * unitPx).coerceAtLeast(1.1f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            this.alpha = alpha.coerceIn(0, 255)
        }
        val s = (3.6f * unitPx).coerceAtLeast(2.0f)
        canvas.save()
        canvas.translate(bx, by)
        canvas.rotate(canvasDeg)
        canvas.drawLine(-s * 0.6f, -s, s * 0.6f, 0f, badgePaint)
        canvas.drawLine(s * 0.6f, 0f, -s * 0.6f, s, badgePaint)
        canvas.restore()
    }

    /**
     * Draws the active option label inside the center hub circle using the same
     * typographic styling and anchor geometry as the Clock / Battery / Date modes.
     */
    fun drawCenterHubLabel(
        canvas: Canvas,
        textPaint: Paint,
        label: String,
        cy: Float,
        hubR: Float,
        tx: Float,
        isBottomEdge: Boolean,
        maxTextWidth: Float,
        color: Int,
        alphaMul: Float,
        minTextSizePx: Float,
        maxTextSizePx: Float,
        allowTwoLines: Boolean = true
    ) {
        val clean = label.removeSuffix(" ›").removeSuffix("›").trim()
        if (clean.isEmpty() || alphaMul <= 0.01f) return

        val safeMaxW = maxTextWidth.coerceAtLeast(16f)
        val baseBoldSize = (hubR * 0.255f).coerceIn(minTextSizePx, maxTextSizePx)
        val baseSubSize = (hubR * 0.175f).coerceIn(minTextSizePx * 0.82f, maxTextSizePx * 0.72f)

        var primary: String
        var secondary: String? = null
        var secondaryIsMuted = false

        when {
            clean.contains(" · ") -> {
                val parts = clean.split(" · ", limit = 2)
                if (parts[1].endsWith("%")) {
                    primary = parts[1].trim()
                    secondary = parts[0].trim()
                } else {
                    primary = parts[0].trim()
                    secondary = parts[1].trim()
                }
                secondaryIsMuted = true
            }
            clean.contains(" / ") -> {
                val parts = clean.split(" / ", limit = 2)
                primary = parts[0].trim()
                secondary = "/ ${parts[1].trim()}"
                secondaryIsMuted = true
            }
            else -> {
                textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textPaint.textSize = baseBoldSize
                if (textPaint.measureText(clean) <= safeMaxW || !allowTwoLines || !clean.contains(' ')) {
                    primary = clean
                } else {
                    val split = splitBalancedTwoLines(clean)
                    primary = split.first
                    secondary = split.second
                    secondaryIsMuted = false
                }
            }
        }

        if (!allowTwoLines) {
            secondary = null
        }

        textPaint.color = color
        textPaint.textAlign = Paint.Align.CENTER

        if (secondary.isNullOrBlank()) {
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            val (fittedText, fittedSize) = fitSingleLine(
                paint = textPaint,
                text = primary,
                maxWidth = safeMaxW,
                startSize = baseBoldSize,
                minSize = minTextSizePx
            )
            textPaint.textSize = fittedSize
            textPaint.alpha = (255 * alphaMul).toInt().coerceIn(0, 255)
            val y = if (isBottomEdge) {
                cy - hubR * 0.34f
            } else {
                cy + fittedSize * 0.34f
            }
            canvas.drawText(fittedText, tx, y, textPaint)
        } else if (secondaryIsMuted) {
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            val (pText, pSize) = fitSingleLine(
                paint = textPaint,
                text = primary,
                maxWidth = safeMaxW,
                startSize = (hubR * 0.285f).coerceIn(minTextSizePx, maxTextSizePx),
                minSize = minTextSizePx
            )
            textPaint.typeface = Typeface.DEFAULT
            val (sText, sSize) = fitSingleLine(
                paint = textPaint,
                text = secondary,
                maxWidth = safeMaxW,
                startSize = baseSubSize,
                minSize = minTextSizePx * 0.80f
            )
            val primaryY = if (isBottomEdge) {
                cy - hubR * 0.46f
            } else {
                cy + pSize * 0.04f
            }
            val secondaryY = primaryY + pSize * 0.92f

            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textPaint.textSize = pSize
            textPaint.alpha = (255 * alphaMul).toInt().coerceIn(0, 255)
            canvas.drawText(pText, tx, primaryY, textPaint)

            textPaint.typeface = Typeface.DEFAULT
            textPaint.textSize = sSize
            textPaint.alpha = (185 * alphaMul).toInt().coerceIn(0, 255)
            canvas.drawText(sText, tx, secondaryY, textPaint)
        } else {
            // Balanced 2-line bold label (e.g. "Quick" / "Settings")
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            val startSize = (hubR * 0.23f).coerceIn(minTextSizePx, maxTextSizePx * 0.90f)
            val (p1, s1) = fitSingleLine(textPaint, primary, safeMaxW, startSize, minTextSizePx * 0.88f)
            val (p2, s2) = fitSingleLine(textPaint, secondary, safeMaxW, startSize, minTextSizePx * 0.88f)
            val sharedSize = min(s1, s2)
            textPaint.textSize = sharedSize
            textPaint.alpha = (255 * alphaMul).toInt().coerceIn(0, 255)

            val lineGap = sharedSize * 1.15f
            val primaryY = if (isBottomEdge) {
                cy - hubR * 0.49f
            } else {
                cy - sharedSize * 0.14f
            }
            canvas.drawText(p1, tx, primaryY, textPaint)
            canvas.drawText(p2, tx, primaryY + lineGap, textPaint)
        }
    }

    private fun splitBalancedTwoLines(text: String): Pair<String, String> {
        val mid = text.length / 2
        var bestIdx = -1
        var bestDist = Int.MAX_VALUE
        for (i in text.indices) {
            if (text[i] == ' ') {
                val dist = abs(i - mid)
                if (dist < bestDist) {
                    bestDist = dist
                    bestIdx = i
                }
            }
        }
        return if (bestIdx > 0 && bestIdx < text.lastIndex) {
            text.substring(0, bestIdx).trim() to text.substring(bestIdx + 1).trim()
        } else {
            text to ""
        }
    }

    private fun fitSingleLine(
        paint: Paint,
        text: String,
        maxWidth: Float,
        startSize: Float,
        minSize: Float
    ): Pair<String, Float> {
        paint.textSize = startSize
        val measured = paint.measureText(text)
        if (measured <= maxWidth || measured <= 0f) return text to startSize

        val scaled = (startSize * (maxWidth / measured)).coerceAtLeast(minSize)
        paint.textSize = scaled
        if (paint.measureText(text) <= maxWidth) return text to scaled

        // Ellipsize gracefully if even at minSize a single word exceeds hub width
        val ellipsis = "…"
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end).trimEnd() + ellipsis) > maxWidth) {
            end--
        }
        val clipped = if (end > 1) text.substring(0, end).trimEnd() + ellipsis else text.take(1) + ellipsis
        return clipped to scaled
    }
}
