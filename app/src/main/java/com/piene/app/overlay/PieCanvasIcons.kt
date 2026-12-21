package com.piene.app.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import com.piene.app.engine.AppAndShortcutRepository
import com.piene.app.engine.ModuleDataProvider
import com.piene.app.model.PieSliceItem
import com.piene.app.model.SliceKind
import com.piene.app.model.SliderKind
import com.piene.app.ui.components.PieneIcons
import com.piene.app.ui.components.sliceIcon
import java.util.concurrent.ConcurrentHashMap

/**
 * Renders official Material Rounded icons (via Compose ImageVector -> Android Path)
 * and real app/media icons onto Android Canvas for the live pie overlay & previews.
 */
object PieCanvasIcons {

    private val pathCache = ConcurrentHashMap<String, List<Path>>()
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val reusableClipPath = Path()
    private val reusableDstRect = RectF()
    private val reusableSrcRect = Rect()

    fun drawSliceIcon(
        context: Context,
        canvas: Canvas,
        slice: PieSliceItem,
        cx: Float,
        cy: Float,
        sizePx: Float,
        tintColor: Int,
        ringIconKey: String? = null
    ) {
        when (slice.kind) {
            SliceKind.APP, SliceKind.SHORTCUT -> {
                val pkg = slice.appPackage
                if (!pkg.isNullOrBlank()) {
                    val bmp = AppAndShortcutRepository.loadAppIconBitmap(context, pkg)
                    if (bmp != null) {
                        drawBitmapClippedCircle(canvas, bmp, cx, cy, sizePx * 0.56f)
                        return
                    }
                }
                drawMaterialIcon(canvas, sliceIcon(slice, ringIconKey), cx, cy, sizePx, tintColor)
            }
            else -> {
                drawMaterialIcon(canvas, sliceIcon(slice, ringIconKey), cx, cy, sizePx, tintColor)
            }
        }
    }

    fun drawSliderIcon(
        canvas: Canvas,
        kind: SliderKind,
        cx: Float,
        cy: Float,
        sizePx: Float,
        tintColor: Int
    ) {
        val vector = when (kind) {
            SliderKind.BRIGHTNESS -> PieneIcons.Brightness
            SliderKind.MEDIA_VOLUME -> PieneIcons.VolumeUp
            SliderKind.RING_VOLUME -> PieneIcons.Notifications
            SliderKind.ALARM_VOLUME -> PieneIcons.Alarm
            SliderKind.FLASHLIGHT -> PieneIcons.Flashlight
            SliderKind.MEDIA_SEEK -> PieneIcons.Play
            SliderKind.OFF -> return
        }
        drawMaterialIcon(canvas, vector, cx, cy, sizePx, tintColor)
    }

    fun drawRadialModuleIcon(
        context: Context,
        canvas: Canvas,
        node: ModuleDataProvider.RadialModuleNode,
        cx: Float,
        cy: Float,
        sizePx: Float,
        tintColor: Int
    ) {
        if (node.glyph == ModuleDataProvider.RadialGlyph.APP_ICON && !node.appPackage.isNullOrBlank()) {
            val bmp = AppAndShortcutRepository.loadAppIconBitmap(context, node.appPackage)
            if (bmp != null) {
                drawBitmapClippedCircle(canvas, bmp, cx, cy, sizePx * 0.60f)
                return
            }
        }
        if (node.glyph == ModuleDataProvider.RadialGlyph.CUSTOM_ICON && node.customDrawable != null) {
            val half = (sizePx * 0.52f).toInt().coerceAtLeast(1)
            val d = node.customDrawable.mutate()
            d.colorFilter = PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
            d.setBounds((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt())
            d.draw(canvas)
            return
        }
        val vector = when (node.glyph) {
            ModuleDataProvider.RadialGlyph.PREV -> PieneIcons.SkipPrev
            ModuleDataProvider.RadialGlyph.PLAY -> PieneIcons.Play
            ModuleDataProvider.RadialGlyph.PAUSE -> PieneIcons.Pause
            ModuleDataProvider.RadialGlyph.NEXT -> PieneIcons.SkipNext
            ModuleDataProvider.RadialGlyph.HEART, ModuleDataProvider.RadialGlyph.CUSTOM_ICON -> PieneIcons.Heart
            ModuleDataProvider.RadialGlyph.CALENDAR -> PieneIcons.Calendar
            ModuleDataProvider.RadialGlyph.PLUS -> PieneIcons.Add
            ModuleDataProvider.RadialGlyph.DIRECTIONS -> PieneIcons.Directions
            ModuleDataProvider.RadialGlyph.LINK -> PieneIcons.Link
            ModuleDataProvider.RadialGlyph.SHARE -> PieneIcons.Share
            ModuleDataProvider.RadialGlyph.OPEN -> PieneIcons.OpenInNew
            ModuleDataProvider.RadialGlyph.APP_ICON -> PieneIcons.Apps
            ModuleDataProvider.RadialGlyph.FORCE_STOP -> PieneIcons.StopCircle
            ModuleDataProvider.RadialGlyph.APP_INFO -> PieneIcons.Info
            ModuleDataProvider.RadialGlyph.SPLIT_SCREEN -> PieneIcons.SplitScreen
            ModuleDataProvider.RadialGlyph.NOTIFICATIONS -> PieneIcons.Notifications
            ModuleDataProvider.RadialGlyph.MEDIA_OUTPUT -> PieneIcons.VolumeUp
            ModuleDataProvider.RadialGlyph.MODE_ON -> PieneIcons.Sparkles
            ModuleDataProvider.RadialGlyph.MODE_OFF -> PieneIcons.Dnd
            ModuleDataProvider.RadialGlyph.MODE_BEDTIME -> PieneIcons.Bedtime
            ModuleDataProvider.RadialGlyph.MODE_DRIVING -> PieneIcons.DirectionsCar
            ModuleDataProvider.RadialGlyph.MODES_SETTINGS -> PieneIcons.Tune
        }
        drawMaterialIcon(canvas, vector, cx, cy, sizePx, tintColor)
    }

    fun drawMaterialIcon(
        canvas: Canvas,
        vector: ImageVector,
        cx: Float,
        cy: Float,
        sizePx: Float,
        tintColor: Int
    ) {
        val paths = pathCache.getOrPut(vector.name) {
            val out = mutableListOf<Path>()
            collectPaths(vector.root, out)
            out
        }
        if (paths.isEmpty()) return

        val vw = vector.viewportWidth.coerceAtLeast(1f)
        val vh = vector.viewportHeight.coerceAtLeast(1f)
        val scale = sizePx / maxOf(vw, vh)

        canvas.save()
        canvas.translate(cx - (vw * scale) / 2f, cy - (vh * scale) / 2f)
        canvas.scale(scale, scale)
        iconPaint.color = tintColor
        for (p in paths) {
            canvas.drawPath(p, iconPaint)
        }
        canvas.restore()
    }

    private fun collectPaths(node: VectorNode, out: MutableList<Path>) {
        when (node) {
            is VectorPath -> {
                if (node.pathData.isNotEmpty()) {
                    val composePath = PathParser().addPathNodes(node.pathData).toPath()
                    val androidPath = composePath.asAndroidPath()
                    androidPath.fillType = if (node.pathFillType == PathFillType.EvenOdd) {
                        Path.FillType.EVEN_ODD
                    } else {
                        Path.FillType.WINDING
                    }
                    out.add(androidPath)
                }
            }
            is VectorGroup -> {
                for (i in 0 until node.size) {
                    val before = out.size
                    collectPaths(node[i], out)
                    if (node.translationX != 0f || node.translationY != 0f) {
                        for (j in before until out.size) {
                            out[j].offset(node.translationX, node.translationY)
                        }
                    }
                }
            }
        }
    }

    fun drawDrawableClippedCircle(
        canvas: Canvas,
        drawable: Drawable,
        cx: Float,
        cy: Float,
        radius: Float
    ) {
        reusableClipPath.rewind()
        reusableClipPath.addCircle(cx, cy, radius, Path.Direction.CW)
        val r = radius.toInt().coerceAtLeast(1)
        canvas.save()
        canvas.clipPath(reusableClipPath)
        drawable.setBounds((cx - r).toInt(), (cy - r).toInt(), (cx + r).toInt(), (cy + r).toInt())
        drawable.draw(canvas)
        canvas.restore()
    }

    fun drawBitmapClippedCircle(
        canvas: Canvas,
        bitmap: Bitmap,
        cx: Float,
        cy: Float,
        radius: Float,
        alpha: Int = 255
    ) {
        reusableClipPath.rewind()
        reusableClipPath.addCircle(cx, cy, radius, Path.Direction.CW)
        reusableDstRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
        val side = minOf(bitmap.width, bitmap.height)
        val srcLeft = (bitmap.width - side) / 2
        val srcTop = (bitmap.height - side) / 2
        reusableSrcRect.set(srcLeft, srcTop, srcLeft + side, srcTop + side)
        bitmapPaint.alpha = alpha.coerceIn(0, 255)
        canvas.save()
        canvas.clipPath(reusableClipPath)
        canvas.drawBitmap(bitmap, reusableSrcRect, reusableDstRect, bitmapPaint)
        canvas.restore()
    }

    fun drawBitmapClippedRoundedRect(
        canvas: Canvas,
        bitmap: Bitmap,
        cx: Float,
        cy: Float,
        size: Float,
        cornerRadius: Float,
        alpha: Int = 255
    ) {
        val half = size * 0.5f
        reusableDstRect.set(cx - half, cy - half, cx + half, cy + half)
        reusableClipPath.rewind()
        reusableClipPath.addRoundRect(reusableDstRect, cornerRadius, cornerRadius, Path.Direction.CW)
        val side = minOf(bitmap.width, bitmap.height)
        val srcLeft = (bitmap.width - side) / 2
        val srcTop = (bitmap.height - side) / 2
        reusableSrcRect.set(srcLeft, srcTop, srcLeft + side, srcTop + side)
        bitmapPaint.alpha = alpha.coerceIn(0, 255)
        canvas.save()
        canvas.clipPath(reusableClipPath)
        canvas.drawBitmap(bitmap, reusableSrcRect, reusableDstRect, bitmapPaint)
        canvas.restore()
    }
}
