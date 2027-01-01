package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.ApertureStop
import com.example.core.AppScreen
import com.example.core.AspectRatioOption
import com.example.core.BokehStrengthLevel
import com.example.core.BokehStyle
import com.example.core.ColorProfile
import com.example.core.NoiseReductionLevel
import com.example.core.PortraitQuality
import com.example.core.SkinToneMode
import com.example.core.StabilizationMode
import com.example.core.TimerSetting
import com.example.core.VideoProfile
import com.example.ui.CameraViewModel
import com.example.ui.SharpScanUiState
import com.example.ui.components.StudioPillChip
import com.example.ui.theme.CoolSlate
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassPanel
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StatusHealthy
import com.example.ui.theme.TitaniumSilver
import com.example.ui.theme.TitaniumWhite

@Composable
fun SettingsScreen(
    state: SharpScanUiState,
    viewModel: CameraViewModel
) {
    BackHandler { viewModel.navigateTo(AppScreen.CAMERA) }
    val s = state.settings
    val cap = state.activeCameraCapability

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { viewModel.navigateTo(AppScreen.CAMERA) }) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = TitaniumWhite)
            }
            Text("Camera Settings", style = MaterialTheme.typography.titleLarge)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SettingsSection("GENERAL") {
                SettingSwitch("Composition Grid", "3×3 rule-of-thirds overlay", s.showGrid) { v ->
                    viewModel.updateSettings { it.copy(showGrid = v) }
                }
                SettingSwitch("Spirit Level", "Real-time roll indicator from accelerometer", s.showLevel) { v ->
                    viewModel.updateSettings { it.copy(showLevel = v) }
                }
                SettingSwitch("Shutter Sound", "Play acoustic capture feedback", s.shutterSound) { v ->
                    viewModel.updateSettings { it.copy(shutterSound = v) }
                }
                SettingSwitch("Haptic Feedback", "Subtle ticks on zoom wheel & shutter", s.hapticsEnabled) { v ->
                    viewModel.updateSettings { it.copy(hapticsEnabled = v) }
                }
                SettingSwitch("Volume Key Shutter", "Press volume keys to capture or record", s.volumeShutter) { v ->
                    viewModel.updateSettings { it.copy(volumeShutter = v) }
                }
                SettingChipRow("Default Timer", TimerSetting.entries.map { it.label }, s.timer.label) { label ->
                    TimerSetting.entries.firstOrNull { it.label == label }?.let(viewModel::setTimer)
                }
                SettingInfoRow("Save Location", "DCIM/${s.saveSubfolder} (MediaStore)")
            }

            SettingsSection("PHOTO") {
                SettingChipRow("Aspect Ratio", AspectRatioOption.entries.map { it.label }, s.aspectRatio.label) { label ->
                    AspectRatioOption.entries.firstOrNull { it.label == label }?.let(viewModel::setAspectRatio)
                }
                SettingSwitch("HDR Processing", "Balanced highlight & shadow recovery", s.hdrEnabled) { v ->
                    viewModel.updateSettings { it.copy(hdrEnabled = v) }
                }
                SettingSwitch("AI Optimization", "Offline scene tone refinement", s.aiOptimization) { v ->
                    viewModel.updateSettings { it.copy(aiOptimization = v) }
                }
                SettingSwitch(
                    "RAW (DNG) Capture",
                    if (cap?.supportsRaw == true) "Save unprocessed DNG alongside JPEG" else "Not supported by camera sensor",
                    s.rawEnabled && (cap?.supportsRaw == true),
                    enabled = cap?.supportsRaw == true
                ) { v ->
                    viewModel.updateSettings { it.copy(rawEnabled = v) }
                }
                SettingChipRow("Color Profile", ColorProfile.entries.map { it.label }, s.photoColorProfile.label) { label ->
                    ColorProfile.entries.firstOrNull { it.label == label }?.let { viewModel.setColorProfile(false, it) }
                }
                SettingChipRow("Noise Reduction", NoiseReductionLevel.entries.map { it.label }, s.photoNoiseReduction.label) { label ->
                    NoiseReductionLevel.entries.firstOrNull { it.label == label }?.let { viewModel.setNoiseReduction(false, it) }
                }
                SettingInfoRow("JPEG Quality", "${s.jpegQuality}%")
            }

            SettingsSection("PORTRAIT") {
                SettingChipRow("Default Bokeh Strength", BokehStrengthLevel.entries.map { it.label }, s.bokehStrength.label) { label ->
                    BokehStrengthLevel.entries.firstOrNull { it.label == label }?.let(viewModel::setBokehStrength)
                }
                SettingChipRow("Bokeh Style", BokehStyle.entries.map { it.label }, s.bokehStyle.label) { label ->
                    BokehStyle.entries.firstOrNull { it.label == label }?.let(viewModel::setBokehStyle)
                }
                SettingChipRow("Aperture Simulation", ApertureStop.entries.map { it.label }, s.apertureStop.label) { label ->
                    ApertureStop.entries.firstOrNull { it.label == label }?.let(viewModel::setAperture)
                }
                SettingChipRow("Skin Tone", SkinToneMode.entries.map { it.label }, s.skinToneMode.label) { label ->
                    SkinToneMode.entries.firstOrNull { it.label == label }?.let(viewModel::setSkinTone)
                }
                SettingSwitch("Live Portrait Preview", "Show real-time offline background blur before capture", s.livePortraitPreview) { v ->
                    viewModel.updateSettings { it.copy(livePortraitPreview = v) }
                }
                SettingChipRow("Processing Quality", PortraitQuality.entries.map { it.label }, s.portraitQuality.label) { label ->
                    PortraitQuality.entries.firstOrNull { it.label == label }?.let(viewModel::setPortraitQuality)
                }
            }

            SettingsSection("VIDEO") {
                SettingChipRow("Resolution & FPS", VideoProfile.entries.map { it.id }, s.videoProfile.id) { id ->
                    VideoProfile.entries.firstOrNull { it.id == id }?.let(viewModel::setVideoProfile)
                }
                SettingChipRow("Software Stabilization", StabilizationMode.entries.map { it.label }, s.videoStabilization.label) { label ->
                    StabilizationMode.entries.firstOrNull { it.label == label }?.let(viewModel::setStabilization)
                }
                SettingSwitch("Audio Recording", "Record stereo AAC audio at 48 kHz", s.videoAudioEnabled) { v ->
                    viewModel.updateSettings { it.copy(videoAudioEnabled = v) }
                }
                SettingSwitch(
                    "HEVC / H.265 Encoding",
                    if (state.hardwareReport?.hasHevcEncoder == true) "Smaller files when hardware encoder exists" else "Unavailable on this device",
                    s.useHevcIfSupported,
                    enabled = state.hardwareReport?.hasHevcEncoder == true
                ) { v ->
                    viewModel.updateSettings { it.copy(useHevcIfSupported = v) }
                }
                SettingSwitch("Cinematic Effects", "Enable temporal portrait bokeh preview in video", s.videoCinematicBokeh) { v ->
                    viewModel.updateSettings { it.copy(videoCinematicBokeh = v) }
                }
            }

            SettingsSection("AI — OFFLINE MODELS") {
                val loadedCount = state.offlineModels.count { it.loadedOk }
                SettingInfoRow("Bundled Model Status", "$loadedCount / ${state.offlineModels.size} Ready (100% Offline)", StatusHealthy)
                SettingSwitch("Prefer GPU Delegate", "Fall back safely to CPU if GPU unsupported", s.preferGpuAcceleration) { v ->
                    viewModel.updateSettings { it.copy(preferGpuAcceleration = v) }
                }
                SettingNavRow("Model Status & Mask Diagnostics", "Inspect SHA-256, latency, and delegates") {
                    viewModel.navigateTo(AppScreen.DIAGNOSTICS)
                }
            }

            SettingsSection("ADVANCED") {
                SettingInfoRow("Device", "${state.hardwareReport?.manufacturer ?: ""} ${state.hardwareReport?.deviceModel ?: ""}")
                SettingInfoRow("Android", "${state.hardwareReport?.androidVersion ?: ""} (API ${state.hardwareReport?.apiLevel ?: 0})")
                SettingInfoRow("Rear Camera ID", state.hardwareReport?.recommendedRearCameraId ?: "0")
                SettingInfoRow("Max Digital Zoom", "${String.format(java.util.Locale.ENGLISH, "%.0fx", cap?.maxDigitalZoomRatio ?: 20f)} (digital crop)")
                SettingInfoRow("Stabilization Status", state.hardwareReport?.stabilizationStatus?.label ?: "Auditing...")
                SettingNavRow("Full Hardware Compatibility Report", "IDs, resolutions, FPS, encoders, sensors") {
                    viewModel.navigateTo(AppScreen.DIAGNOSTICS)
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge.copy(color = CoolSlate), modifier = Modifier.padding(start = 6.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(GlassPanel)
                .border(0.75.dp, GlassBorder, RoundedCornerShape(20.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(color = if (enabled) TitaniumWhite else CoolSlate))
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianVoid,
                checkedTrackColor = TitaniumWhite,
                uncheckedThumbColor = TitaniumSilver,
                uncheckedTrackColor = Color(0x33FFFFFF)
            )
        )
    }
}

@Composable
private fun SettingChipRow(title: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { opt ->
                StudioPillChip(label = opt, selected = opt == selected, onClick = { onSelect(opt) })
            }
        }
    }
}

@Composable
private fun SettingInfoRow(title: String, value: String, valueColor: Color = TitaniumSilver) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyMedium.copy(color = TitaniumWhite))
        Text(value, style = MaterialTheme.typography.labelMedium.copy(color = valueColor))
    }
}

@Composable
private fun SettingNavRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp).testTag("open_diagnostics_row"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = TitaniumSilver)
    }
}
