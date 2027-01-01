package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FilterVintage
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MacroOff
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.PanoramaHorizontal
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShutterSpeed
import androidx.compose.material.icons.outlined.SlowMotionVideo
import androidx.compose.material.icons.outlined.Timelapse
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CameraCapabilityDetail
import com.example.core.CameraMode
import com.example.core.ColorTemperatureMath
import com.example.core.MeteringMode
import com.example.core.ProTab
import com.example.core.QrScanResult
import com.example.core.SharpScanSettings
import com.example.core.WhiteBalanceMode
import com.example.ui.theme.CoolSlate
import com.example.ui.theme.FocusLockIvory
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassPanel
import com.example.ui.theme.GlassPanelStrong
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StatusHealthy
import com.example.ui.theme.TitaniumSilver
import com.example.ui.theme.TitaniumWhite
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun CompositionGridOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val lineColor = Color.White.copy(alpha = 0.16f)
        val w = size.width
        val h = size.height
        drawLine(lineColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = 1f)
        drawLine(lineColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), strokeWidth = 1f)
        drawLine(lineColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = 1f)
        drawLine(lineColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), strokeWidth = 1f)
    }
}

@Composable
fun SpiritLevelOverlay(rollDeg: Float, modifier: Modifier = Modifier) {
    val isLevel = abs(rollDeg) < 1.5f
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(160.dp, 40.dp)) {
            val cy = size.height / 2f
            val color = if (isLevel) StatusHealthy else TitaniumWhite.copy(alpha = 0.55f)
            drawLine(color.copy(alpha = 0.4f), Offset(0f, cy), Offset(size.width * 0.34f, cy), strokeWidth = 2f)
            drawLine(color.copy(alpha = 0.4f), Offset(size.width * 0.66f, cy), Offset(size.width, cy), strokeWidth = 2f)
            val rad = Math.toRadians(rollDeg.coerceIn(-25f, 25f).toDouble())
            val dx = (kotlin.math.cos(rad) * 32f).toFloat()
            val dy = (kotlin.math.sin(rad) * 32f).toFloat()
            drawLine(color, Offset(size.width / 2f - dx, cy - dy), Offset(size.width / 2f + dx, cy + dy), strokeWidth = if (isLevel) 3f else 2f)
        }
    }
}

@Composable
fun FocusReticleOverlay(
    point: Offset,
    locked: Boolean,
    evIndex: Int,
    evMin: Int,
    evMax: Int,
    evStep: Float,
    onEvChange: (Int) -> Unit,
    onUnlock: () -> Unit
) {
    val ringColor = if (locked) FocusLockIvory else TitaniumWhite
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .offset { IntOffset((point.x - 44f).roundToInt(), (point.y - 44f).roundToInt()) },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .border(1.5.dp, ringColor, RoundedCornerShape(10.dp))
                    .clickable(enabled = locked) { onUnlock() },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(16.dp)) {
                    drawLine(ringColor, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 1.5f)
                    drawLine(ringColor, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1.5f)
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            if (locked) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(GlassPanelStrong)
                        .border(0.75.dp, FocusLockIvory, RoundedCornerShape(10.dp))
                        .clickable { onUnlock() }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Outlined.Lock, contentDescription = "AE/AF Locked", tint = FocusLockIvory, modifier = Modifier.size(10.dp))
                    Text("AE/AF LOCK", fontFamily = MonoFontFamily, fontSize = 9.sp, color = FocusLockIvory)
                }
            }
            Slider(
                value = evIndex.toFloat(),
                onValueChange = { onEvChange(it.roundToInt()) },
                valueRange = evMin.toFloat()..evMax.toFloat(),
                colors = SliderDefaults.colors(thumbColor = ringColor, activeTrackColor = ringColor, inactiveTrackColor = Color(0x44FFFFFF)),
                modifier = Modifier.width(120.dp).height(24.dp)
            )
            Text(
                String.format(Locale.ENGLISH, "%+.1f EV", evIndex * evStep),
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                color = ringColor
            )
        }
    }
}

@Composable
fun LiveHistogramView(bins: IntArray, iso: Int, exposureNs: Long, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(GlassPanel)
            .border(0.75.dp, GlassBorder, RoundedCornerShape(10.dp))
            .padding(6.dp)
    ) {
        Canvas(modifier = Modifier.width(96.dp).height(34.dp)) {
            val maxVal = (bins.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
            val barW = size.width / bins.size.coerceAtLeast(1)
            bins.forEachIndexed { idx, v ->
                val h = (v / maxVal) * size.height
                drawRect(
                    color = TitaniumSilver.copy(alpha = 0.78f),
                    topLeft = Offset(idx * barW, size.height - h),
                    size = androidx.compose.ui.geometry.Size(barW - 0.8f, h)
                )
            }
        }
        Text(
            text = "ISO $iso · ${ColorTemperatureMath.formatShutterSpeed(exposureNs)}",
            fontFamily = MonoFontFamily,
            fontSize = 8.sp,
            color = TitaniumSilver
        )
    }
}

@Composable
fun ProControlsBar(
    activeTab: ProTab,
    settings: SharpScanSettings,
    capability: CameraCapabilityDetail?,
    manualIso: Int?,
    manualShutterNs: Long?,
    manualFocusDiopters: Float?,
    onSelectTab: (ProTab) -> Unit,
    onIso: (Int?) -> Unit,
    onShutter: (Long?) -> Unit,
    onEv: (Int) -> Unit,
    onFocus: (Float?) -> Unit,
    onWb: (WhiteBalanceMode) -> Unit,
    onKelvin: (Int) -> Unit,
    onMetering: (MeteringMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val isoStops = listOf(null, 100, 200, 400, 800, 1600, 3200)
    val shutterStops = listOf<Long?>(null, 1_000_000L, 4_000_000L, 8_000_000L, 16_666_666L, 33_333_333L, 100_000_000L, 250_000_000L)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(GlassPanelStrong)
            .border(0.75.dp, GlassBorder, RoundedCornerShape(20.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ProTab.entries.forEach { t ->
                StudioPillChip(label = t.label, selected = t == activeTab, onClick = { onSelectTab(t) })
            }
        }
        when (activeTab) {
            ProTab.ISO -> Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                isoStops.forEach { iso ->
                    StudioPillChip(
                        label = iso?.toString() ?: "AUTO",
                        selected = manualIso == iso,
                        onClick = { onIso(iso) }
                    )
                }
            }
            ProTab.SHUTTER -> Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                shutterStops.forEach { ns ->
                    StudioPillChip(
                        label = if (ns == null) "AUTO" else ColorTemperatureMath.formatShutterSpeed(ns),
                        selected = manualShutterNs == ns,
                        onClick = { onShutter(ns) }
                    )
                }
            }
            ProTab.EV -> {
                val minEv = capability?.evMinIndex ?: -6
                val maxEv = capability?.evMaxIndex ?: 6
                Slider(
                    value = settings.photoEvIndex.toFloat(),
                    onValueChange = { onEv(it.roundToInt()) },
                    valueRange = minEv.toFloat()..maxEv.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = TitaniumWhite, activeTrackColor = TitaniumWhite, inactiveTrackColor = Color(0x33FFFFFF)),
                    modifier = Modifier.height(26.dp)
                )
            }
            ProTab.FOCUS -> {
                val maxD = capability?.minFocusDistanceDiopters ?: 10f
                if (maxD <= 0.1f) {
                    Text("Manual focus not supported on this lens.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StudioPillChip("AUTO", manualFocusDiopters == null, { onFocus(null) })
                        Slider(
                            value = manualFocusDiopters ?: 0f,
                            onValueChange = { onFocus(it) },
                            valueRange = 0f..maxD,
                            colors = SliderDefaults.colors(thumbColor = TitaniumWhite, activeTrackColor = TitaniumWhite, inactiveTrackColor = Color(0x33FFFFFF)),
                            modifier = Modifier.weight(1f).height(26.dp)
                        )
                    }
                }
            }
            ProTab.WB -> {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WhiteBalanceMode.entries.forEach { wb ->
                        StudioPillChip(wb.label, settings.photoWbMode == wb, { onWb(wb) })
                    }
                }
                if (settings.photoWbMode == WhiteBalanceMode.KELVIN) {
                    Slider(
                        value = settings.photoKelvin.toFloat(),
                        onValueChange = { onKelvin(it.roundToInt()) },
                        valueRange = 2000f..10000f,
                        colors = SliderDefaults.colors(thumbColor = TitaniumWhite, activeTrackColor = TitaniumWhite, inactiveTrackColor = Color(0x33FFFFFF)),
                        modifier = Modifier.height(26.dp)
                    )
                }
            }
            ProTab.METERING -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MeteringMode.entries.forEach { m ->
                    StudioPillChip(m.label, settings.photoMetering == m, { onMetering(m) })
                }
            }
        }
    }
}

@Composable
fun QrResultCard(
    result: QrScanResult,
    onOpenUrl: (String) -> Unit,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(GlassPanelStrong)
            .border(0.75.dp, TitaniumWhite.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("${result.formatLabel} · OFFLINE DETECTED", style = MaterialTheme.typography.labelSmall.copy(color = StatusHealthy))
            IconButton(onClick = onDismiss) {
                Icon(Icons.Outlined.Close, contentDescription = "Dismiss QR", tint = TitaniumSilver)
            }
        }
        Text(result.rawValue, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (result.isUrl) {
                Button(
                    onClick = { onOpenUrl(result.rawValue) },
                    colors = ButtonDefaults.buttonColors(containerColor = TitaniumWhite, contentColor = ObsidianVoid),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Link")
                }
            }
            Button(
                onClick = { onCopy(result.rawValue) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0x33FFFFFF), contentColor = TitaniumWhite),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy")
            }
        }
    }
}

@Composable
fun MoreModesSheet(
    currentMode: CameraMode,
    onSelectMode: (CameraMode) -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xBB050608))
            .clickable { onDismiss() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(GlassPanelStrong)
                .border(0.75.dp, GlassBorder, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(enabled = false) {}
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("ALL CAMERA MODES", style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close More Modes", tint = TitaniumWhite)
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.height(340.dp)
            ) {
                items(CameraMode.moreModes) { mode ->
                    val selected = mode == currentMode
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) TitaniumWhite else Color(0x1EFFFFFF))
                            .border(0.75.dp, if (selected) TitaniumWhite else GlassBorder, RoundedCornerShape(16.dp))
                            .clickable { onSelectMode(mode) }
                            .padding(vertical = 14.dp, horizontal = 6.dp)
                            .testTag("more_mode_${mode.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = iconForMode(mode),
                            contentDescription = mode.label,
                            tint = if (selected) ObsidianVoid else TitaniumWhite,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (selected) ObsidianVoid else TitaniumSilver,
                                fontSize = 10.sp
                            ),
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}

private fun iconForMode(mode: CameraMode): ImageVector = when (mode) {
    CameraMode.PANORAMA -> Icons.Outlined.PanoramaHorizontal
    CameraMode.MACRO -> Icons.Outlined.MacroOff
    CameraMode.SUPER_MOON -> Icons.Outlined.NightsStay
    CameraMode.SLOW_MOTION -> Icons.Outlined.SlowMotionVideo
    CameraMode.TIME_LAPSE -> Icons.Outlined.Timelapse
    CameraMode.PRO_VIDEO -> Icons.Outlined.Videocam
    CameraMode.FOOD -> Icons.Outlined.Restaurant
    CameraMode.DOCUMENT_SCANNER -> Icons.Outlined.DocumentScanner
    CameraMode.QR_SCANNER -> Icons.Outlined.QrCodeScanner
    CameraMode.LONG_EXPOSURE -> Icons.Outlined.ShutterSpeed
    CameraMode.GROUP_PORTRAIT -> Icons.Outlined.Groups
    CameraMode.CINEMATIC_VIDEO -> Icons.Outlined.Movie
    CameraMode.PORTRAIT_VIDEO -> Icons.Outlined.AutoAwesome
    else -> Icons.Outlined.FilterVintage
}

@Composable
fun PermissionGateView(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(GlassPanelStrong)
                .border(0.75.dp, GlassBorder, RoundedCornerShape(28.dp))
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color(0x22FFFFFF))
                    .border(1.dp, GlassBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.CameraAlt, contentDescription = null, tint = TitaniumWhite, modifier = Modifier.size(30.dp))
            }
            Text("SHARP SCAN", style = MaterialTheme.typography.displaySmall)
            Text(
                "Camera access is required to run native Camera2 live preview, offline full-body Portrait AI, Video Studio, QR scanner, and hardware diagnostics.",
                style = MaterialTheme.typography.bodyMedium.copy(color = CoolSlate),
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(containerColor = TitaniumWhite, contentColor = ObsidianVoid),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("grant_permission_btn")
            ) {
                Text("Grant Camera Access", fontWeight = FontWeight.SemiBold)
            }
            Text(
                text = "Open App Settings",
                style = MaterialTheme.typography.labelLarge.copy(color = TitaniumSilver),
                modifier = Modifier.clickable { onOpenSettings() }.padding(8.dp)
            )
        }
    }
}
