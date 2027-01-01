package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.core.AppScreen
import com.example.core.StabilizationStatus
import com.example.core.VideoProfile
import com.example.ui.CameraViewModel
import com.example.ui.SharpScanUiState
import com.example.ui.theme.CoolSlate
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassPanel
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusHealthy
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TitaniumSilver
import com.example.ui.theme.TitaniumWhite
import java.util.Locale

@Composable
fun DiagnosticsScreen(
    state: SharpScanUiState,
    viewModel: CameraViewModel
) {
    BackHandler { viewModel.navigateTo(AppScreen.SETTINGS) }
    val report = state.hardwareReport

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.navigateTo(AppScreen.SETTINGS) }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = TitaniumWhite)
                }
                Text("Diagnostics & Offline AI", style = MaterialTheme.typography.titleLarge)
            }
            IconButton(onClick = { viewModel.runHardwareAudit() }) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Re-run Audit", tint = TitaniumWhite)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Offline Bundled AI Models Card
            DiagCard("BUNDLED OFFLINE AI MODELS") {
                state.offlineModels.forEach { m ->
                    val color = if (m.loadedOk) StatusHealthy else StatusError
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(m.displayName, style = MaterialTheme.typography.bodyMedium.copy(color = TitaniumWhite))
                            Text(if (m.loadedOk) m.delegateActive else "ERROR", style = MaterialTheme.typography.labelSmall.copy(color = color))
                        }
                        val sizeStr = if (m.sizeBytes > 0) String.format(Locale.ENGLISH, "%.2f MB", m.sizeBytes / (1024f * 1024f)) else "AAR-bundled"
                        Text("${m.version} · $sizeStr · SHA-256: ${m.sha256Short} · Last: ${m.lastInferenceMs}ms", style = MaterialTheme.typography.labelSmall)
                        Text(m.statusNote, style = MaterialTheme.typography.bodySmall)
                    }
                }
                DiagRow("Last Mask Model", state.lastMaskModelUsed)
                DiagRow("Last Mask Latency", "${state.lastMaskInferenceMs} ms")
                DiagRow("Subject Coverage", "${(state.lastSubjectCoverage * 100).toInt()}%")
            }

            if (report == null) {
                DiagCard("HARDWARE AUDIT") {
                    Text("Inspecting Camera2, sensors, and MediaCodec encoders...", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                // 2. Device Summary
                DiagCard("DEVICE & SENSORS") {
                    DiagRow("Device", "${report.manufacturer} ${report.deviceModel}")
                    DiagRow("SoC / Hardware", report.socHardware)
                    DiagRow("Android", "${report.androidVersion} (API ${report.apiLevel})")
                    DiagRow("CPU / RAM", "${report.cpuCores} cores · ${report.totalRamMb} MB")
                    DiagRow("Gyroscope", if (report.hasGyroscope) "Present" else "Absent", if (report.hasGyroscope) StatusHealthy else StatusWarning)
                    DiagRow("Accelerometer", if (report.hasAccelerometer) "Present" else "Absent", if (report.hasAccelerometer) StatusHealthy else StatusError)
                    DiagRow("Rotation Vector", if (report.hasRotationVector) "Present" else "Absent")
                    DiagRow(
                        "Software Stabilization",
                        report.stabilizationStatus.label,
                        when (report.stabilizationStatus) {
                            StabilizationStatus.ACTIVE -> StatusHealthy
                            StabilizationStatus.PARTIALLY_ACTIVE -> StatusWarning
                            StabilizationStatus.UNAVAILABLE -> StatusError
                        }
                    )
                }

                // 3. Honest Audit Notes
                if (report.auditNotes.isNotEmpty()) {
                    DiagCard("COMPATIBILITY AUDIT NOTES") {
                        report.auditNotes.forEach { note ->
                            Text("• $note", style = MaterialTheme.typography.bodySmall.copy(color = StatusWarning))
                        }
                    }
                }

                // 4. Camera Sensors
                report.cameras.forEach { cam ->
                    DiagCard("CAMERA ID ${cam.cameraId} · ${cam.lensFacing.name} (${cam.hardwareLevel})") {
                        DiagRow("Sensor Array", cam.sensorPixelArray)
                        DiagRow("Physical Size", cam.sensorPhysicalSizeMm)
                        DiagRow("Orientation", "${cam.sensorOrientationDeg}°")
                        DiagRow("Focal Lengths", cam.focalLengthsMm.joinToString { "${String.format(Locale.ENGLISH, "%.2f", it)}mm" })
                        DiagRow("Dedicated Ultrawide", if (cam.hasTrueUltrawide) "Detected" else "Not Detected", if (cam.hasTrueUltrawide) StatusHealthy else CoolSlate)
                        DiagRow("Manual Focus", if (cam.supportsManualFocus) "Supported (${cam.minFocusDistanceDiopters} D)" else "Unavailable")
                        DiagRow("RAW (DNG)", if (cam.supportsRaw) "Supported" else "Unavailable", if (cam.supportsRaw) StatusHealthy else CoolSlate)
                        DiagRow("Hardware OIS / EIS", "${if (cam.supportsHardwareOis) "OIS" else "No OIS"} · ${if (cam.supportsHardwareEis) "EIS" else "No EIS"}")
                        DiagRow("AE / AWB Lock", "${if (cam.supportsAeLock) "AE Lock" else "—"} · ${if (cam.supportsAwbLock) "AWB Lock" else "—"}")
                        DiagRow("Zoom Range", "${cam.minZoomRatio}x – ${cam.maxHardwareZoomRatio}x HW / ${cam.maxDigitalZoomRatio}x Digital")
                        DiagRow("ISO Range", cam.isoRangeLabel)
                        DiagRow("EV Steps", "${cam.evMinIndex} .. +${cam.evMaxIndex} (step ${String.format(Locale.ENGLISH, "%.2f", cam.evStepFloat)})")
                        DiagRow("FPS Ranges", cam.supportedFpsRanges.joinToString(" "))
                        if (cam.supportedHighSpeedSizes.isNotEmpty()) {
                            DiagRow("High-Speed 60fps", cam.supportedHighSpeedSizes.joinToString(", "))
                        }
                        Text("Video Profiles Matrix:", style = MaterialTheme.typography.labelSmall.copy(color = TitaniumWhite))
                        VideoProfile.entries.forEach { vp ->
                            val ok = cam.supportedVideoProfiles.contains(vp)
                            val reason = cam.unsupportedVideoReasons[vp]
                            DiagRow(
                                vp.label,
                                if (ok) "SUPPORTED" else (reason ?: "UNAVAILABLE"),
                                if (ok) StatusHealthy else StatusWarning
                            )
                        }
                        Text("Top Photo Output Sizes: ${cam.supportedPhotoSizes.take(5).joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                    }
                }

                // 5. Video Encoders
                DiagCard("HARDWARE & SOFTWARE VIDEO ENCODERS") {
                    report.availableEncoders.take(12).forEach { enc ->
                        Text("• $enc", style = MaterialTheme.typography.labelSmall.copy(color = TitaniumSilver))
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun DiagCard(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge.copy(color = CoolSlate), modifier = Modifier.padding(start = 6.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(GlassPanel)
                .border(0.75.dp, GlassBorder, RoundedCornerShape(18.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun DiagRow(label: String, value: String, valueColor: Color = TitaniumSilver) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall.copy(color = CoolSlate), modifier = Modifier.weight(0.45f))
        Text(value, style = MaterialTheme.typography.labelSmall.copy(color = valueColor), modifier = Modifier.weight(0.55f))
    }
}
