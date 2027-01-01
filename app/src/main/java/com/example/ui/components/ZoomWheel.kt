package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CoolSlate
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderHighlight
import com.example.ui.theme.GlassPanel
import com.example.ui.theme.GlassSurfacePill
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TitaniumSilver
import com.example.ui.theme.TitaniumWhite
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.exp

/**
 * iPhone-inspired continuous press-and-drag zoom wheel with logarithmic interpolation,
 * haptic tick feedback, and honest digital zoom indicator.
 * Shows 0.6x ONLY when a real ultrawide rear lens is detected.
 */
@Composable
fun ZoomWheel(
    currentZoom: Float,
    minZoom: Float,
    maxZoom: Float,
    hasTrueUltrawide: Boolean,
    maxHardwareZoom: Float,
    hapticsEnabled: Boolean,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    var expandedWheel by remember { mutableStateOf(false) }
    var lastHapticLog by remember { mutableFloatStateOf(ln(currentZoom.coerceAtLeast(0.5f))) }

    val stops = remember(hasTrueUltrawide, maxZoom) {
        buildList {
            if (hasTrueUltrawide) add(0.6f)
            add(1f); add(2f); add(3f); add(5f); add(10f)
            if (maxZoom >= 19.5f) add(20f)
        }
    }
    val isDigital = currentZoom > maxHardwareZoom + 0.05f || currentZoom > 1.05f

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Honest Digital Zoom badge when above optical base
        AnimatedVisibility(visible = expandedWheel || isDigital, enter = fadeIn(), exit = fadeOut()) {
            val label = when {
                currentZoom >= 18f -> "${String.format(Locale.ENGLISH, "%.1f", currentZoom)}x · DIGITAL SUPER ZOOM"
                isDigital -> "${String.format(Locale.ENGLISH, "%.1f", currentZoom)}x · DIGITAL CROP"
                else -> "${String.format(Locale.ENGLISH, "%.1f", currentZoom)}x"
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(GlassPanel)
                    .border(0.75.dp, GlassBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (currentZoom >= 10f) StatusWarning else TitaniumSilver,
                        letterSpacing = 0.8.sp
                    )
                )
            }
        }

        // Expandable smooth drag ruler dial
        AnimatedVisibility(visible = expandedWheel) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(GlassPanel)
                    .border(0.75.dp, GlassBorderHighlight, RoundedCornerShape(22.dp))
                    .pointerInput(minZoom, maxZoom) {
                        detectHorizontalDragGestures(
                            onDragEnd = { },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                // Drag right to zoom in, drag left to zoom out (logarithmic smooth curve!)
                                val lnMin = ln(minZoom.coerceAtLeast(0.5f))
                                val lnMax = ln(maxZoom.coerceAtLeast(1.1f))
                                val currentLn = ln(currentZoom.coerceIn(minZoom, maxZoom))
                                val nextLn = (currentLn + dragAmount / 210f * (lnMax - lnMin)).coerceIn(lnMin, lnMax)
                                val nextZoom = exp(nextLn)
                                onZoomChange(nextZoom)
                                if (hapticsEnabled && abs(nextLn - lastHapticLog) > 0.14f) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    lastHapticLog = nextLn
                                }
                            }
                        )
                    }
                    .testTag("zoom_wheel_dial"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(30.dp)) {
                    val lnMin = ln(minZoom.coerceAtLeast(0.5f))
                    val lnMax = ln(maxZoom.coerceAtLeast(1.1f))
                    val curLn = ln(currentZoom.coerceIn(minZoom, maxZoom))
                    val cx = size.width / 2f
                    val tickCount = 36
                    for (i in 0..tickCount) {
                        val frac = i.toFloat() / tickCount
                        val tickLn = lnMin + frac * (lnMax - lnMin)
                        val offsetPx = (tickLn - curLn) * (size.width * 0.65f)
                        val x = cx + offsetPx
                        if (x in 12f..(size.width - 12f)) {
                            val isMajor = i % 6 == 0
                            drawLine(
                                color = if (isMajor) TitaniumWhite.copy(alpha = 0.8f) else CoolSlate.copy(alpha = 0.45f),
                                start = Offset(x, size.height * if (isMajor) 0.2f else 0.36f),
                                end = Offset(x, size.height * 0.85f),
                                strokeWidth = if (isMajor) 2.2f else 1.2f
                            )
                        }
                    }
                    // Center active hairline indicator
                    drawLine(
                        color = TitaniumWhite,
                        start = Offset(cx, 2f),
                        end = Offset(cx, size.height - 2f),
                        strokeWidth = 3f
                    )
                }
            }
        }

        // Compact pill row (drag horizontally right on the pill bar too!)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(GlassSurfacePill)
                .border(0.75.dp, GlassBorder, RoundedCornerShape(24.dp))
                .pointerInput(minZoom, maxZoom) {
                    detectHorizontalDragGestures(
                        onDragStart = { expandedWheel = true },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val lnMin = ln(minZoom.coerceAtLeast(0.5f))
                            val lnMax = ln(maxZoom.coerceAtLeast(1.1f))
                            val currentLn = ln(currentZoom.coerceIn(minZoom, maxZoom))
                            val nextLn = (currentLn + dragAmount / 240f * (lnMax - lnMin)).coerceIn(lnMin, lnMax)
                            val nextZoom = exp(nextLn)
                            onZoomChange(nextZoom)
                            if (hapticsEnabled && abs(nextLn - lastHapticLog) > 0.14f) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                lastHapticLog = nextLn
                            }
                        }
                    )
                }
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            stops.forEach { stop ->
                val isSelected = abs(currentZoom - stop) < if (stop < 2f) 0.25f else stop * 0.22f
                val text = if (stop == 0.6f) ".6" else "${stop.toInt()}x"
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(34.dp)
                        .width(if (stops.size > 6) 36.dp else 40.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(if (isSelected) TitaniumWhite else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable {
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (isSelected) expandedWheel = !expandedWheel
                            else onZoomChange(stop)
                        }
                        .testTag("zoom_stop_${text}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isSelected && currentZoom !in stops && stop >= 1f) {
                            String.format(Locale.ENGLISH, "%.1f", currentZoom)
                        } else text,
                        fontFamily = MonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) ObsidianVoid else TitaniumSilver
                    )
                }
            }
        }
    }
}
