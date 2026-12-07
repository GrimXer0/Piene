package com.piene.app.ui.screens

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import com.piene.app.ui.components.PieneIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.piene.app.model.PieneConfig
import com.piene.app.overlay.EdgeHandleView
import com.piene.app.overlay.PieOverlayView

@Composable
fun PracticeOverlayScreen(
    config: PieneConfig,
    onClose: () -> Unit,
    onBrightnessPermissionNeeded: () -> Unit = {}
) {
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val onAccent = MaterialTheme.colorScheme.onPrimary.toArgb()
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
    val onSurface = MaterialTheme.colorScheme.onSurface.toArgb()
    var lastTriggered by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Center instructions
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Swipe inward from either edge",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Slide onto a slice, expand a ring, or drag the outer Brightness / Volume arcs. Lift your thumb to trigger.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (lastTriggered != null) {
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Triggered: $lastTriggered",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Live embedded EdgeHandleView + PieOverlayView sandbox!
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val root = FrameLayout(ctx)
                val dm = ctx.resources.displayMetrics
                val density = dm.density
                var pieView: PieOverlayView? = null

                fun showPie(rightEdge: Boolean, rawX: Float, rawY: Float) {
                    pieView?.let { root.removeView(it) }
                    val pv = PieOverlayView(
                        context = ctx,
                        config = config,
                        accentColor = accent,
                        onAccentColor = onAccent,
                        surfaceColor = surface,
                        onSurfaceColor = onSurface,
                        onSliceSelected = { slice -> lastTriggered = slice.label },
                        onDismissed = {
                            pieView?.let { root.removeView(it) }
                            pieView = null
                        },
                        onBrightnessPermissionNeeded = onBrightnessPermissionNeeded
                    )
                    pieView = pv
                    root.addView(
                        pv,
                        FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT
                        )
                    )
                    pv.openAt(rightEdge, rawX, rawY, root.width, root.height)
                }

                fun forwardMove(rawX: Float, rawY: Float) {
                    pieView?.handlePointerMove(rawX, rawY)
                }

                fun forwardUp(rawX: Float, rawY: Float) {
                    pieView?.handlePointerUp(rawX, rawY)
                }

                fun cancelPie() {
                    pieView?.let { root.removeView(it) }
                    pieView = null
                }

                val h = config.handle
                val handleH = (h.lengthDp * density).toInt().coerceAtLeast((56 * density).toInt())
                val handleW = (h.thicknessDp.coerceAtLeast(52) * density).toInt()
                val topMargin = ((dm.heightPixels * (h.heightPercent / 100f)) - handleH / 2f).toInt().coerceAtLeast(0)

                // Force visible preview alpha in practice sandbox even if user set 0%
                val practiceConfig = config.copy(
                    handle = h.copy(visibilityPercent = h.visibilityPercent.coerceAtLeast(35))
                )

                if (h.leftEdgeEnabled) {
                    val left = EdgeHandleView(
                        context = ctx,
                        isRightEdge = false,
                        config = practiceConfig,
                        accentColor = accent,
                        onSurfaceColor = onSurface,
                        onSwipeOpenPie = ::showPie,
                        onDragUpdate = ::forwardMove,
                        onDragRelease = ::forwardUp,
                        onDragCancel = ::cancelPie
                    )
                    val lp = FrameLayout.LayoutParams(handleW, handleH, Gravity.START or Gravity.TOP).apply {
                        this.topMargin = topMargin
                    }
                    root.addView(left, lp)
                }

                if (h.rightEdgeEnabled || !h.leftEdgeEnabled) {
                    val right = EdgeHandleView(
                        context = ctx,
                        isRightEdge = true,
                        config = practiceConfig,
                        accentColor = accent,
                        onSurfaceColor = onSurface,
                        onSwipeOpenPie = ::showPie,
                        onDragUpdate = ::forwardMove,
                        onDragRelease = ::forwardUp,
                        onDragCancel = ::cancelPie
                    )
                    val lp = FrameLayout.LayoutParams(handleW, handleH, Gravity.END or Gravity.TOP).apply {
                        this.topMargin = topMargin
                    }
                    root.addView(right, lp)
                }

                root
            }
        )

        // Top close button
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(16.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        ) {
            Icon(
                imageVector = PieneIcons.Close,
                contentDescription = "Exit practice",
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
