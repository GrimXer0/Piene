package com.piene.app.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.util.Locale

private val HueSpectrumColors = listOf(
    Color(0xFFFF0000),
    Color(0xFFFFFF00),
    Color(0xFF00FF00),
    Color(0xFF00FFFF),
    Color(0xFF0000FF),
    Color(0xFFFF00FF),
    Color(0xFFFF0000)
)

private val QuickAccentPresets = listOf(
    0xFFF4B8A0L,
    0xFFFFFFFFL,
    0xFF90CAF9L,
    0xFFA5D6A7L,
    0xFFFFCC80L,
    0xFFCE93D8L,
    0xFFFF8A80L
)

@Composable
fun PieneColorPickerDialog(
    initialColorArgb: Long,
    title: String = "Handle color",
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val initialHsv = remember(initialColorArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(initialColorArgb.toInt(), it) }
    }
    var hue by remember(initialColorArgb) { mutableFloatStateOf(initialHsv[0].coerceIn(0f, 360f)) }
    var saturation by remember(initialColorArgb) { mutableFloatStateOf(initialHsv[1].coerceIn(0f, 1f)) }
    var brightness by remember(initialColorArgb) { mutableFloatStateOf(initialHsv[2].coerceIn(0f, 1f)) }

    val selectedInt = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness))
    val selectedArgb = selectedInt.toLong() and 0xFFFFFFFFL
    val selectedColor = Color(selectedInt)
    val pureHueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
    val hexCode = String.format(Locale.US, "#%06X", selectedInt and 0xFFFFFF)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .testTag("handle_color_picker_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header: Title + live color preview & hex badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(selectedColor)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        )
                        Text(
                            text = hexCode,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 2D Saturation × Brightness area
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(192.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(18.dp)
                        )
                        .semantics { contentDescription = "Saturation and brightness picker" }
                        .testTag("color_picker_sv_panel")
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                fun updateFrom(pos: Offset) {
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    saturation = (pos.x / w).coerceIn(0f, 1f)
                                    brightness = (1f - (pos.y / h)).coerceIn(0f, 1f)
                                }
                                down.consume()
                                updateFrom(down.position)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    change.consume()
                                    updateFrom(change.position)
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.White, pureHueColor)
                            )
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black)
                            )
                        )

                        val reticleCenter = Offset(
                            x = (saturation * size.width).coerceIn(0f, size.width),
                            y = ((1f - brightness) * size.height).coerceIn(0f, size.height)
                        )
                        val r = 11.dp.toPx()
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.45f),
                            radius = r + 2.dp.toPx(),
                            center = reticleCenter,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        drawCircle(
                            color = selectedColor,
                            radius = r,
                            center = reticleCenter
                        )
                        drawCircle(
                            color = Color.White,
                            radius = r,
                            center = reticleCenter,
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                    }
                }

                // Hue spectrum bar (48dp touch target around a crisp pill bar)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .semantics { contentDescription = "Hue slider" }
                        .testTag("color_picker_hue_bar")
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                fun updateHue(pos: Offset) {
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    hue = ((pos.x / w).coerceIn(0f, 1f) * 360f).coerceIn(0f, 359.9f)
                                }
                                down.consume()
                                updateHue(down.position)
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    change.consume()
                                    updateHue(change.position)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                    ) {
                        val barH = 16.dp.toPx()
                        val barTop = (size.height - barH) / 2f
                        drawRoundRect(
                            brush = Brush.horizontalGradient(HueSpectrumColors),
                            topLeft = Offset(0f, barTop),
                            size = Size(size.width, barH),
                            cornerRadius = CornerRadius(barH / 2f, barH / 2f)
                        )
                        val thumbR = 11.dp.toPx()
                        val thumbX = ((hue / 360f) * (size.width - thumbR * 2f) + thumbR)
                            .coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR))
                        val thumbCenter = Offset(thumbX, size.height / 2f)
                        drawCircle(
                            color = Color.Black.copy(alpha = 0.35f),
                            radius = thumbR + 1.5.dp.toPx(),
                            center = thumbCenter
                        )
                        drawCircle(
                            color = pureHueColor,
                            radius = thumbR,
                            center = thumbCenter
                        )
                        drawCircle(
                            color = Color.White,
                            radius = thumbR,
                            center = thumbCenter,
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                    }
                }

                // Quick-start swatches for one-tap jump before fine-tuning
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuickAccentPresets.forEach { presetArgb ->
                        val isMatch = (presetArgb and 0xFFFFFFL) == (selectedArgb and 0xFFFFFFL)
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(presetArgb))
                                .border(
                                    width = if (isMatch) 2.5.dp else 1.dp,
                                    color = if (isMatch) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    shape = CircleShape
                                )
                                .clickable {
                                    val hsv = FloatArray(3)
                                    AndroidColor.colorToHSV(presetArgb.toInt(), hsv)
                                    hue = hsv[0]
                                    saturation = hsv[1]
                                    brightness = hsv[2]
                                }
                        )
                    }
                }

                // Dialog actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("color_picker_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(selectedArgb) },
                        modifier = Modifier.testTag("color_picker_apply_button")
                    ) {
                        Text("Apply")
                    }
                }
            }
        }
    }
}
